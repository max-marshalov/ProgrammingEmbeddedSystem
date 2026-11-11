package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class ConstExecutionTest {
    @TempDir lateinit var temp: Path

    private val source = """
        const LIMIT: u32 = BASE + 2u32;
        static STATE: u32 = INIT;
        const BASE: u32 = 4u32;
        const INIT: u32 = LIMIT + 1u32;
        const START: i32 = -7;
        const DIVISOR: i32 = 3;
        const LARGE: u32 = 4294967295u32;
        const FLAG: bool = (LIMIT == 6u32) && !false;
        const SCALE: float = 1.25 * 2.0;
        const NARROW: i32 = -128i8 as i32;
        fn sum(n: u32) -> u32 {
            let result: u32 = 0u32;
            for (let i: u32 = 0u32; i < LIMIT && i < n; i = i + 1u32) {
                if i == 2u32 { continue; }
                result = result + i;
            }
            return result;
        }
        fn shadow() -> u32 {
            let LIMIT: u32 = LIMIT + 1u32;
            LIMIT = LIMIT + 1u32;
            { let LIMIT: bool = false; if LIMIT { return 0u32; } }
            return LIMIT;
        }
        fn update() -> u32 { STATE = STATE + LIMIT; return STATE; }
        fn scale(x: float) -> float { return x * SCALE; }
        fn signed(x: i32) -> i32 { return x / DIVISOR + START; }
        fn logical(x: bool) -> bool { return FLAG && x; }
        fn large() -> u32 { return LARGE; }
        fn branch() -> i32 { if FLAG { return NARROW; } }
        fn fail(zero: i32) { let x: i32 = 1 / zero; }
        fn main() {
            if sum(10u32) != 13u32 || sum(3u32) != 1u32 { fail(0); }
            if shadow() != 8u32 || update() != 13u32 { fail(0); }
            if scale(2.0) != 5.0 || signed(-7) != -9 { fail(0); }
            if logical(false) || !logical(true) || large() != 4294967295u32 { fail(0); }
            if branch() != -128 { fail(0); }
        }
    """.trimIndent()

    private fun ir(): String = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compileProgram("main.luch", source.toByteArray())).llvmIr

    @Test fun `const values become immediates and only static owns storage`() {
        val ir = ir()
        assertTrue(ir.contains("@luch.static.STATE = internal global i32 7"), ir)
        assertEquals(1, Regex("(?m)^@.* = internal global ").findAll(ir).count(), ir)
        for (name in listOf("LIMIT", "BASE", "INIT", "START", "DIVISOR", "LARGE", "FLAG", "SCALE", "NARROW"))
            assertFalse(ir.contains("@$name") || ir.contains("@luch.static.$name"), ir)
        assertTrue(ir.contains("ret i32 4294967295"), ir)
    }

    @Test fun `const program executes on host at O0`() = host("-O0")
    @Test fun `const program executes on host at O2`() = host("-O2")

    private fun host(level: String) {
        val ir = ir()
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang is unavailable")
        val module = temp.resolve("const.ll")
        val harness = temp.resolve("harness.c")
        val executable = temp.resolve("const${level.last()}.exe")
        Files.writeString(module, ir)
        Files.writeString(harness, """
            #include <stdlib.h>
            void luch_main(void);
            void __luch_runtime_error(int code) { exit(100 + code); }
            int main(void) { luch_main(); return 0; }
        """.trimIndent())
        val built = command("clang", level, module.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        val executed = command(executable.toString())
        assertEquals(0, executed.first, executed.second)
    }

    @Test fun `const backed static builds an ARM flash image`() {
        val image = firmware(FirmwareProfile.FLASH)
        assertEquals(1, image.elf[4].toInt(), "ELF32")
        assertEquals(40, image.elf[18].toInt(), "EM_ARM")
        assertTrue(image.binary.size > 8)
    }

    @Test fun `const program and static initialization execute in QEMU`() {
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val image = firmware(FirmwareProfile.QEMU)
        val elf = temp.resolve("const.elf")
        val binary = temp.resolve("const.bin")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2", "--error", "0")
        assertEquals(0, result.first, result.second)
    }

    private fun firmware(profile: FirmwareProfile): FirmwareResult.Success {
        val ir = ir()
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("command.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            fail<Unit>("Command timed out: ${args[0]}")
        }
        return process.exitValue() to Files.readString(log)
    }
}
