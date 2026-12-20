package luch.backend

import luch.CfgConfig
import luch.CompileResult
import luch.Compiler
import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class DebugMetadataTest {
    @TempDir lateinit var temp: Path

    @Test fun `ARM GDB reads aggregate layouts and selects the live shadow binding`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank() && !System.getenv("LUCH_GDB").isNullOrBlank() &&
            !System.getenv("LUCH_QEMU").isNullOrBlank(), "Set LUCH_LLVM_BIN, LUCH_GDB and LUCH_QEMU")
        val source = Files.readString(Path.of("src/test/resources/debug-types/main.luch"))
        val file = Files.writeString(temp.resolve("main.luch"), source)
        val checked = Compiler.compileProgram(file.toString(), source.toByteArray(), CfgConfig.forProfile("qemu"), true)
        val ir = assertInstanceOf(CompileResult.Success::class.java, checked, checked.toString()).llvmIr
        val built = FirmwareBuilder.build(ir, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)), true)
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val elf = Files.write(temp.resolve("program.elf"), image.elf)
        Files.write(temp.resolve("program.bin"), image.binary)

        // Derive breakpoints from the source markers so fixture edits do not silently move a test.
        val commands = Regex("@([A-Z_]+)@").replace(
            Files.readString(Path.of("src/test/resources/debug-types/values.gdb"))
        ) { match ->
            (source.lines().withIndex().single { it.value.endsWith("// ${match.groupValues[1]}") }.index + 1).toString()
        }
        val script = Files.writeString(temp.resolve("values.gdb"), commands)
        val log = temp.resolve("debug.log")
        val process = ProcessBuilder("python3", "tools/luch_debug.py", elf.toString(), "--batch", script.toString(),
            "--timeout", "25").redirectErrorStream(true).redirectOutput(log.toFile()).start()
        try {
            check(process.waitFor(40, TimeUnit.SECONDS)) { "Debugger timed out" }
            assertEquals(0, process.exitValue(), Files.readString(log))
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
