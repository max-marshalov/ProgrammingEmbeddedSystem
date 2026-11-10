package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class CoreExecutionTest {
    @TempDir lateinit var temp: Path

    @Test fun `constant zero divisor is rejected for every integer type and operator`() {
        for (type in listOf("i8", "i16", "i32", "u8", "u16", "u32")) {
            for (operator in listOf("/", "%")) {
                val source = "fn f(x: $type) -> $type { return x $operator 0$type; }"
                val result = Compiler.compile("test.luch", source.toByteArray())
                val failure = assertInstanceOf(CompileResult.Failure::class.java, result, "$type $operator")
                assertTrue(failure.diagnostics.any { it.code == "DIVISION_BY_ZERO" }, "$type $operator: $failure")
            }
        }
    }

    @Test fun `integer operations preserve width and signed division boundaries on ARM`() {
        val source = """
            fn signed8(max: i8, min: i8, minus_one: i8) -> bool {
                return max + 1i8 == min && min - 1i8 == max && max * 2i8 == -2i8
                    && min / minus_one == min && min % minus_one == 0i8
                    && -7i8 / 3i8 == -2i8 && -7i8 % 3i8 == -1i8;
            }
            fn signed16(max: i16, min: i16, minus_one: i16) -> bool {
                return max + 1i16 == min && min - 1i16 == max && max * 2i16 == -2i16
                    && min / minus_one == min && min % minus_one == 0i16;
            }
            fn signed32(max: i32, min: i32, minus_one: i32) -> bool {
                return max + 1i32 == min && min - 1i32 == max && max * 2i32 == -2i32
                    && min / minus_one == min && min % minus_one == 0i32;
            }
            fn unsigned8(max: u8, zero: u8) -> bool {
                return max + 1u8 == zero && zero - 1u8 == max && max * 2u8 == 254u8;
            }
            fn unsigned16(max: u16, zero: u16) -> bool {
                return max + 1u16 == zero && zero - 1u16 == max && max * 2u16 == 65534u16;
            }
            fn unsigned32(max: u32, zero: u32) -> bool {
                return max + 1u32 == zero && zero - 1u32 == max && max * 2u32 == 4294967294u32
                    && max / 2u32 == 2147483647u32 && max % 2u32 == 1u32;
            }
            fn main() {
                if !signed8(127i8, -128i8, -1i8) || !signed16(32767i16, -32768i16, -1i16)
                    || !signed32(2147483647i32, -2147483648i32, -1i32)
                    || !unsigned8(255u8, 0u8) || !unsigned16(65535u16, 0u16)
                    || !unsigned32(4294967295u32, 0u32) {
                    let zero: i32 = 0;
                    let failure: i32 = 1 / zero;
                }
            }
        """.trimIndent()
        runQemu(source, 2)
    }

    @Test fun `dynamic division and remainder by zero report runtime error`() {
        for (type in listOf("i32", "u32")) {
            for (operator in listOf("/", "%")) {
                val source = """
                    fn calculate(a: $type, b: $type) -> $type { return a $operator b; }
                    fn main() { let result: $type = calculate(1$type, 0$type); }
                """.trimIndent()
                runQemu(source, 4, 1, "${type}_${if (operator == "/") "div" else "rem"}")
            }
        }
    }

    @Test fun `bounded recursive and nested calls preserve values across stack frames`() {
        val source = """
            fn inner(value: i32) -> i32 { return value + 1; }
            fn recurse(depth: i32, seed: i32) -> i32 {
                if depth == 0 { return seed; }
                let saved: i32 = inner(seed);
                return recurse(depth - 1, saved) + depth;
            }
            fn main() {
                let result: i32 = recurse(64, 7);
                if result != 2151 {
                    let zero: i32 = 0;
                    let failure: i32 = 1 / zero;
                }
            }
        """.trimIndent()
        runQemu(source, 2)
    }

    private fun runQemu(source: String, state: Int, error: Int? = null, name: String = "program") {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val compiled = Compiler.compileProgram("main.luch", source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        val built = FirmwareBuilder.build(ir, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val elf = temp.resolve("$name.elf")
        val binary = temp.resolve("$name.bin")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val command = mutableListOf("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", state.toString())
        error?.let { command.addAll(listOf("--error", it.toString())) }
        val log = temp.resolve("$name.log")
        val process = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("QEMU test timed out: $name")
        }
        assertEquals(0, process.exitValue(), "$name: ${Files.readString(log)}")
    }
}
