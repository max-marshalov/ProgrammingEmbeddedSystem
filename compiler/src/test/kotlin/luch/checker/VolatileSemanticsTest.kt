package luch.checker

import luch.CompileResult
import luch.Compiler
import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class VolatileSemanticsTest {
    @TempDir lateinit var temp: Path

    private fun compile(source: String): String = assertInstanceOf(
        CompileResult.Success::class.java,
        Compiler.compile("main.luch", source.toByteArray()),
        source,
    ).llvmIr

    @Test fun `constant address expressions respect 32 bit range and alignment`() {
        val invalid = listOf(
            "@read_volatile_u32(0x20000004u32 + 2u32)" to CheckCode.UNALIGNED_ADDRESS,
            "@write_volatile_i16(0x20000004u32 + 1u32, 0i16)" to CheckCode.UNALIGNED_ADDRESS,
            "@read_volatile_u8(4294967296u32)" to CheckCode.LITERAL_OUT_OF_RANGE,
            "@read_volatile_u8(1i32)" to CheckCode.TYPE_MISMATCH,
        )
        for ((expression, code) in invalid) {
            val result = assertInstanceOf(
                CompileResult.Failure::class.java,
                Compiler.compile("main.luch", "fn f() { $expression; }".toByteArray()),
            )
            assertTrue(result.diagnostics.any { it.code == code.name }, "$expression: ${result.diagnostics}")
        }
        compile("fn f() { @read_volatile_u8(0xFFFFFFFFu32); @read_volatile_u16(0xFFFFFFFEu32); @read_volatile_u32(0xFFFFFFFCu32); }")
    }

    @Test fun `optimization keeps unused reads and repeated writes in order`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val input = temp.resolve("effects.ll")
        val output = temp.resolve("effects-optimized.ll")
        Files.writeString(input, compile("""
            fn effects(a: u32) {
                @read_volatile_u8(a);
                @read_volatile_u8(a);
                @write_volatile_u8(a, 17u8);
                @write_volatile_u8(a, 34u8);
                @read_volatile_u8(a);
            }
        """.trimIndent()))
        val clang = Path.of(checkNotNull(llvm)).resolve(
            "clang" + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else ""
        )
        val result = command(clang.toString(), "-O2", "-S", "-emit-llvm", "-x", "ir", input.toString(), "-o", output.toString())
        assertEquals(0, result.first, result.second)
        val body = Files.readString(output).substringAfter("@luch_effects(").substringBefore("\n}")
        val accesses = body.lineSequence().map(String::trim)
            .filter { it.contains("load volatile i8") || it.contains("store volatile i8") }.toList()
        assertEquals(5, accesses.size, body)
        assertTrue(accesses[0].contains("load volatile"), body)
        assertTrue(accesses[1].contains("load volatile"), body)
        assertTrue(accesses[2].contains("store volatile i8 17"), body)
        assertTrue(accesses[3].contains("store volatile i8 34"), body)
        assertTrue(accesses[4].contains("load volatile"), body)
    }

    @Test fun `QEMU volatile address expressions execute once and short circuit avoids a fault`() {
        runQemu("""
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn next_address() -> u32 {
                let count: u32 = @read_volatile_u32(0x20008000);
                @write_volatile_u32(0x20008000, count + 1u32);
                return 0x20008004u32;
            }
            fn bad() -> bool {
                let address: u32 = 0x20008001;
                return @read_volatile_u32(address) == 0u32;
            }
            fn both(a: bool) -> bool { return a && bad(); }
            fn either(a: bool) -> bool { return a || bad(); }
            fn main() {
                @write_volatile_u32(0x20008000, 0u32);
                @write_volatile_u32(next_address(), 42u32);
                if @read_volatile_u32(next_address()) != 42u32 { fail(); }
                if @read_volatile_u32(0x20008000) != 2u32 { fail(); }
                if both(false) { fail(); }
                if !either(true) { fail(); }
            }
        """.trimIndent(), "2", "0")
    }

    @Test fun `QEMU evaluated volatile expression faults on a dynamic unaligned address`() {
        runQemu("""
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn bad() -> bool {
                let address: u32 = @read_volatile_u32(0x20008010);
                return @read_volatile_u32(address) == 0u32;
            }
            fn both(a: bool) -> bool { return a && bad(); }
            fn main() {
                @write_volatile_u32(0x20008010, 0x20008001);
                let result: bool = both(true);
                fail();
            }
        """.trimIndent(), "4", "0")
    }

    private fun runQemu(source: String, state: String, error: String) {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU to QEMU")
        val built = FirmwareBuilder.build(compile(source), FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val elf = temp.resolve("test.elf")
        val binary = temp.resolve("test.bin")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", state, "--error", error)
        assertEquals(0, result.first, result.second)
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
