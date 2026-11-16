package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class SpiJedecTest {
    @TempDir lateinit var temp: Path

    private fun ir(): String {
        val source = Path.of("examples/hardware-tests/spi-jedec/main.luch")
        val result = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        return assertInstanceOf(CompileResult.Success::class.java, result, result.toString()).llvmIr
    }

    @Test fun `SPI fixture builds a bounded ARM32 flash image`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val built = FirmwareBuilder.build(ir(), FirmwareProfile.FLASH, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        assertEquals(1, image.elf[4].toInt())
        assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size in 8..8192)
    }

    @Test fun `SPI protocol and failure paths execute against deterministic MMIO model`() {
        // Calls through mocked volatile accesses execute the emitted program itself.
        // This model does not validate physical SPI timing or actual register behavior.
        var module = ir()
        module = Regex("(?m)^(\\s*)(%\\w+) = load volatile i(8|32), ptr ([^,]+), align [0-9]+$")
            .replace(module) { m -> "${m.groupValues[1]}${m.groupValues[2]} = call i${m.groupValues[3]} @mock_read${m.groupValues[3]}(ptr ${m.groupValues[4]})" }
        module = Regex("(?m)^(\\s*)store volatile i(8|32) ([^,]+), ptr ([^,]+), align [0-9]+$")
            .replace(module) { m -> "${m.groupValues[1]}call void @mock_write${m.groupValues[2]}(i${m.groupValues[2]} ${m.groupValues[3]}, ptr ${m.groupValues[4]})" }
        module = module.replace("call void asm sideeffect \"dmb sy\", \"~{memory}\"()", "call void @mock_barrier()")
        assertTrue(!module.contains("load volatile") && !module.contains("store volatile") && !module.contains("dmb sy"))
        module += """

            declare i8 @mock_read8(ptr)
            declare i32 @mock_read32(ptr)
            declare void @mock_write8(i8, ptr)
            declare void @mock_write32(i32, ptr)
            declare void @mock_barrier()
        """.trimIndent()
        val input = temp.resolve("spi.ll")
        val binary = temp.resolve(if (System.getProperty("os.name").startsWith("Windows", true)) "spi.exe" else "spi")
        Files.writeString(input, module)
        val clang = System.getenv("LUCH_HOST_CLANG") ?: "clang"
        val built = try {
            command(clang, "-O2", "-x", "ir", input.toString(), "-x", "c",
                Path.of("src/test/resources/spi-jedec-mmio.c").toString(), "-o", binary.toString())
        } catch (failure: IOException) {
            if (System.getenv("LUCH_HOST_CLANG") != null) throw failure
            assumeTrue(false, "Install a host clang or set LUCH_HOST_CLANG")
            return
        }
        assertEquals(0, built.first, built.second)
        for (scenario in 0..6) {
            val result = command(binary.toString(), scenario.toString())
            assertEquals(0, result.first, "MMIO scenario $scenario failed: ${result.second}")
        }
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
