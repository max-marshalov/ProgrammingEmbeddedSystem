package luch.checker

import luch.CompileResult
import luch.Compiler
import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class VolatileBuiltinTest {
    @TempDir lateinit var temp: Path

    private fun ir(source: String): String = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("main.luch", source.toByteArray()), source).llvmIr

    private fun fails(source: String, expected: CheckCode) {
        val failure = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("main.luch", source.toByteArray()), source)
        assertTrue(failure.diagnostics.any { it.code == expected.name }, failure.diagnostics.toString())
    }

    @Test fun `all scalar builtin signatures produce exact volatile widths`() {
        val source = listOf("u8", "i8", "u16", "i16", "u32", "i32").joinToString("\n") { type ->
            "fn r_$type(a: u32) -> $type { return @read_volatile_$type(a); } " +
                "fn w_$type(a: u32, v: $type) { @write_volatile_$type(a, v); }"
        }
        val ir = ir(source)
        for ((bits, alignment) in listOf(8 to 1, 16 to 2, 32 to 4)) {
            assertEquals(2, Regex("load volatile i$bits, ptr [^\\n]+, align $alignment").findAll(ir).count())
            assertEquals(2, Regex("store volatile i$bits [^\\n]+, ptr [^\\n]+, align $alignment").findAll(ir).count())
        }
        assertTrue(ir.contains("inttoptr i32"))
        assertTrue(ir.contains("call void @llvm.trap()"))
    }

    @Test fun `builtin validation rejects bad names signatures and constant alignment`() {
        fails("fn f() { @not_a_builtin(); }", CheckCode.UNKNOWN_BUILTIN)
        fails("fn f() { @read_volatile_bool(0); }", CheckCode.UNKNOWN_BUILTIN)
        fails("fn f() { @dmb(1); }", CheckCode.WRONG_ARGUMENT_COUNT)
        fails("fn f() { @read_volatile_u32(); }", CheckCode.WRONG_ARGUMENT_COUNT)
        fails("fn f() { @write_volatile_u8(0, 1, 2); }", CheckCode.WRONG_ARGUMENT_COUNT)
        fails("fn f() { let x: u32 = @read_volatile_u32(4i32); }", CheckCode.TYPE_MISMATCH)
        fails("fn f() { @write_volatile_u8(4, 1u16); }", CheckCode.TYPE_MISMATCH)
        fails("fn f() { let x: u8 = @write_volatile_u8(0, 1); }", CheckCode.VOID_VALUE)
        fails("fn f() { let x: u8 = @dmb(); }", CheckCode.VOID_VALUE)
        fails("fn f() { @read_volatile_u16(0x20000001); }", CheckCode.UNALIGNED_ADDRESS)
        fails("fn f() { @write_volatile_u32(0x20000002, 1); }", CheckCode.UNALIGNED_ADDRESS)
        fails("fn f() { @read_volatile_i32(0x20000000u32 + 1u32); }", CheckCode.UNALIGNED_ADDRESS)
        ir("fn f() { @read_volatile_u8(0x20000001); @read_volatile_u16(0x20000002); @read_volatile_u32(0x20000004); }")
    }

    @Test fun `optimized IR retains volatile accesses and compiler barrier`() {
        val bin = llvmBin() ?: return
        val source = "fn f(a: u32) -> u32 { let x: u32 = @read_volatile_u32(a); " +
            "@dmb(); let y: u32 = @read_volatile_u32(a); @write_volatile_u32(a, x); @write_volatile_u32(a, y); return y; }"
        val input = temp.resolve("volatile.ll")
        val output = temp.resolve("optimized.ll")
        Files.writeString(input, ir(source))
        val result = command(executable(bin, "clang"), "-O2", "-S", "-emit-llvm", "-x", "ir", input.toString(), "-o", output.toString())
        assertEquals(0, result.first, result.second)
        val optimized = Files.readString(output)
        assertEquals(2, Regex("load volatile i32").findAll(optimized).count())
        assertEquals(2, Regex("store volatile i32").findAll(optimized).count())
        val first = optimized.indexOf("load volatile i32")
        val barrier = optimized.indexOf("asm sideeffect \"dmb sy\", \"~{memory}\"")
        val second = optimized.indexOf("load volatile i32", first + 1)
        assertTrue(first >= 0 && barrier > first && second > barrier, optimized)
    }

    @Test fun `ARM lowering emits exact access widths and faults with UDF not BKPT`() {
        val bin = llvmBin() ?: return
        val input = temp.resolve("arm.ll")
        val output = temp.resolve("arm.s")
        val source = listOf("u8", "i8", "u16", "i16", "u32", "i32").joinToString("\n") { type ->
            "fn r_$type(a: u32) -> $type { return @read_volatile_$type(a); } " +
                "fn w_$type(a: u32, v: $type) { @write_volatile_$type(a, v); }"
        } + "\nfn barrier() { @dmb(); }\nfn r_zero() -> u32 { return @read_volatile_u32(0u32); }"
        Files.writeString(input, ir(source))
        val result = command(executable(bin, "clang"), "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
            "-O2", "-S", "-x", "ir", input.toString(), "-o", output.toString())
        assertEquals(0, result.first, result.second)
        val assembly = Files.readString(output).lowercase()
        // LLVM 23 печатает UDF #254 как сырую Thumb-инструкцию .inst.n 0xdefe.
        assertTrue(Regex("\\budf\\b").containsMatchIn(assembly) ||
            Regex("\\.inst\\.n\\s+0xdefe\\b").containsMatchIn(assembly), assembly)
        assertFalse(Regex("\\bbkpt\\b").containsMatchIn(assembly), assembly)
        assertTrue(Regex("\\bdmb\\b").containsMatchIn(assembly), assembly)
        val zeroBody = assembly.substringAfter("luch_r_zero:").substringBefore(".lfunc_end")
        assertTrue(Regex("(?m)^\\s*ldr(?:\\.w)?\\s").containsMatchIn(zeroBody), zeroBody)
        for (type in listOf("u8", "i8", "u16", "i16", "u32", "i32")) {
            val expected = when {
                type.endsWith("8") -> "b"
                type.endsWith("16") -> "h"
                else -> ""
            }
            for ((prefix, instruction) in listOf("r" to "ldr", "w" to "str")) {
                val functionName = "luch_${prefix}_$type:"
                assertTrue(assembly.contains(functionName), assembly)
                val body = assembly.substringAfter(functionName).substringBefore(".lfunc_end")
                val access = Regex("(?m)^\\s*$instruction$expected(?:eq|ne)?(?:\\.w)?\\s")
                assertEquals(1, access.findAll(body).count(), "Unexpected $functionName body:\n$body")
                if (expected != "b") assertFalse(Regex("(?m)^\\s*${instruction}b(?:eq|ne)?(?:\\.w)?\\s").containsMatchIn(body), body)
                if (expected == "") assertFalse(Regex("(?m)^\\s*${instruction}h(?:eq|ne)?(?:\\.w)?\\s").containsMatchIn(body), body)
            }
        }
    }

    @Test fun `QEMU SRAM exercises widths signed values and alignment faults`() {
        val llvm = llvmBin() ?: return
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU to QEMU")
        val source = """
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn main() {
                @write_volatile_u32(0x20008000, 0x89ABCDEFu32);
                @dmb();
                if @read_volatile_u32(0x20008000) != 0x89ABCDEFu32 { fail(); }
                @write_volatile_i32(0x20008004, -2147483648i32);
                if @read_volatile_i32(0x20008004) != -2147483648i32 { fail(); }
                @write_volatile_u16(0x20008008, 0xABCDu16);
                if @read_volatile_u16(0x20008008) != 0xABCDu16 { fail(); }
                @write_volatile_i16(0x2000800A, -32768i16);
                if @read_volatile_i16(0x2000800A) != -32768i16 { fail(); }
                @write_volatile_u8(0x2000800C, 0xFFu8);
                if @read_volatile_u8(0x2000800C) != 0xFFu8 { fail(); }
                @write_volatile_i8(0x2000800D, -128i8);
                if @read_volatile_i8(0x2000800D) != -128i8 { fail(); }
                let invalid: u32 = 0x20008001;
                if false && @read_volatile_u16(invalid) == 0u16 { fail(); }
            }
        """.trimIndent()
        val misaligned = """
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn main() {
                @write_volatile_u32(0x20008010, 0x20008001);
                let p: u32 = @read_volatile_u32(0x20008010);
                let v: u16 = @read_volatile_u16(p);
                fail();
            }
        """.trimIndent()
        val misalignedWrite = """
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn main() {
                @write_volatile_u32(0x20008010, 0x20008001);
                let p: u32 = @read_volatile_u32(0x20008010);
                @write_volatile_i32(p, 1);
                fail();
            }
        """.trimIndent()
        for ((index, test) in listOf(source to listOf("--state", "2"),
            misaligned to listOf("--state", "4", "--error", "0"),
            misalignedWrite to listOf("--state", "4", "--error", "0")).withIndex()) {
            val built = FirmwareBuilder.build(ir(test.first), FirmwareProfile.QEMU, Path.of("runtime"), binPath(llvm))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
            val elf = temp.resolve("$index.elf")
            val binary = temp.resolve("$index.bin")
            Files.write(elf, image.elf)
            Files.write(binary, image.binary)
            val result = command(*((listOf("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
                "--elf", elf.toString(), "--bin", binary.toString()) + test.second).toTypedArray()))
            assertEquals(0, result.first, result.second)
        }
    }

    private fun llvmBin(): String? {
        val bin = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!bin.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        return bin
    }
    private fun binPath(path: String): Path = Path.of(path)
    private fun executable(path: String, name: String): String = Path.of(path).resolve(
        name + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else ""
    ).toString()
    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
