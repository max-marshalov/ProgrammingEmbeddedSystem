package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class ControlExamplesTest {
    @TempDir lateinit var temp: Path

    @ParameterizedTest
    @ValueSource(strings = ["masks", "critical-exits", "pending", "barriers", "trap", "unreachable", "trap-critical", "unreachable-critical"])
    fun `standalone control program runs in QEMU`(name: String) {
        val llvm = System.getenv("LUCH_LLVM_BIN"); val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val source = Path.of("examples", "control-builtins", name, "main.luch")
        val result = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        val compiled = assertInstanceOf(CompileResult.Success::class.java, result, "$name: $result")
        val build = FirmwareBuilder.build(compiled.llvmIr, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, build, "$name: $build")
        val binary = temp.resolve("example.bin"); val elf = temp.resolve("example.elf")
        Files.write(binary, image.binary); Files.write(elf, image.elf)
        val expected = when (name) { "trap", "trap-critical" -> 20; "unreachable", "unreachable-critical" -> 21; else -> 0 }
        val log = temp.resolve("qemu.log")
        val process = ProcessBuilder("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--bin", binary.toString(), "--elf", elf.toString(), "--state", if (expected == 0) "2" else "4",
            "--error", expected.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("QEMU timed out: $name") }
        assertEquals(0, process.exitValue(), "$name: ${Files.readString(log)}")
    }
}
