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

/** Exercises the actual game module, independently of the unsupported QEMU OLED/keypad. */
class TetrisExampleTest {
    @TempDir lateinit var temp: Path
    private val examples = Path.of("examples", "tetris")

    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("process.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("Timeout: ${args.first()}") }
        return process.exitValue() to Files.readString(log)
    }

    private fun compile(path: Path, firmware: Boolean): CompileResult.Success {
        val source = Files.readAllBytes(path)
        val result = if (firmware) Compiler.compileProgram(path.toString(), source) else Compiler.compile(path.toString(), source)
        return assertInstanceOf(CompileResult.Success::class.java, result, result.toString())
    }

    @Test fun `engine passes behavior checks with host optimizations`() {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        Files.copy(examples.resolve("game.luch"), temp.resolve("game.luch"))
        Files.copy(examples.resolve("input.luch"), temp.resolve("input.luch"))
        val source = temp.resolve("host.luch")
        Files.writeString(source, """
            import game; import input;
            fn result() -> u32 { let g: u32 = game.self_test(); if g != 0 { return g; }
                let k: u32 = input.self_test(); if k != 0 { return 100 + k; } return 0; }
        """.trimIndent())
        val ir = temp.resolve("game.ll"); Files.writeString(ir, compile(source, false).llvmIr)
        val c = temp.resolve("test.c")
        Files.writeString(c, "#include <stdint.h>\n#include <stdlib.h>\nuint32_t luch_result(void);\nvoid __luch_runtime_error(int n) { exit(100+n); }\nint main(void) { return (int)luch_result(); }\n")
        for (level in listOf("-O0", "-O2")) {
            val exe = temp.resolve("tetris${level}.exe")
            val build = command("clang", level, ir.toString(), c.toString(), "-o", exe.toString())
            assertEquals(0, build.first, build.second)
            val result = command(exe.toString())
            assertEquals(0, result.first, "$level: failed engine case ${result.first}; ${result.second}")
        }
    }

    @Test fun `engine executes on ARM in QEMU and game builds for flash`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        Files.copy(examples.resolve("game.luch"), temp.resolve("game.luch"))
        Files.copy(examples.resolve("input.luch"), temp.resolve("input.luch"))
        Files.copy(examples.resolve("engine-check.luch"), temp.resolve("main.luch"))
        val engine = compile(temp.resolve("main.luch"), true)
        val runtime = Path.of("runtime"); val tools = Path.of(checkNotNull(llvm))
        val built = FirmwareBuilder.build(engine.llvmIr, FirmwareProfile.QEMU, runtime, tools)
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val bin = temp.resolve("engine.bin"); val elf = temp.resolve("engine.elf")
        Files.write(bin, image.binary); Files.write(elf, image.elf)
        val execution = command("python3", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--bin", bin.toString(), "--elf", elf.toString(), "--state", "2")
        assertEquals(0, execution.first, execution.second)
        val firmware = compile(examples.resolve("main.luch"), true)
        val flash = FirmwareBuilder.build(firmware.llvmIr, FirmwareProfile.FLASH, runtime, tools)
        assertInstanceOf(FirmwareResult.Success::class.java, flash, flash.toString())
    }
}
