package luch.firmware

import luch.CompileResult
import luch.CfgConfig
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** Two-level QEMU walkthrough and flash-size smoke for the Doom example. */
class DoomExampleTest {
    @TempDir lateinit var temp: Path
    private val example = Path.of("examples", "doom")

    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("process.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(60, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("Timeout: ${args.first()}") }
        return process.exitValue() to Files.readString(log)
    }

    private fun compile(path: Path, config: CfgConfig): CompileResult.Success {
        val source = Files.readAllBytes(path)
        return assertInstanceOf(CompileResult.Success::class.java, Compiler.compileProgram(path.toString(), source, config))
    }

    @Test fun `autopilot completes E1M1 and E1M2 in QEMU`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val program = compile(example.resolve("src/main.luch"),
            CfgConfig.forProfile("qemu", setOf("probe", "probe_walk")))
        val built = FirmwareBuilder.build(program.llvmIr, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val bin = temp.resolve("walk.bin"); val elf = temp.resolve("walk.elf"); val dump = temp.resolve("walk.out")
        Files.write(bin, image.binary); Files.write(elf, image.elf)
        val execution = command("python3", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--timeout", "40", "--bin", bin.toString(), "--elf", elf.toString(), "--state", "2",
            "--load", "0x08040000:${example.resolve("assets/doom_assets.bin")}",
            "--dump", "0x10008460:32:${dump}")
        assertEquals(0, execution.first, execution.second)
        val values = ByteBuffer.wrap(Files.readAllBytes(dump)).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        assertEquals(2, values.get(0), "completed levels")
        assertTrue(values.get(1) in 1..1400, "ticks ${values.get(1)}")
        assertEquals(188, values.get(6), "E1M2 route index")
        assertEquals(1, values.get(7), "autopilot done")
    }

    @Test fun `flash image fits and builds`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        val program = compile(example.resolve("src/main.luch"), CfgConfig.forProfile("flash"))
        val built = FirmwareBuilder.build(program.llvmIr, FirmwareProfile.FLASH, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        assertTrue(image.binary.size < 512 * 1024, "firmware ${image.binary.size} bytes")
    }
}
