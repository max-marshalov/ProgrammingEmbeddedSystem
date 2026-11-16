package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class HardwareExamplesTest {
    private val fixtures = listOf("blinky", "button", "i2c-identity", "uart6-loopback")

    private fun compile(name: String): CompileResult.Success {
        val source = Path.of("examples", "hardware-tests", name, "main.luch")
        val result = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        return assertInstanceOf(CompileResult.Success::class.java, result, "$name: $result")
    }

    @Test fun `hardware fixtures compile through the language frontend`() {
        for (fixture in fixtures) compile(fixture)
    }

    @Test fun `hardware fixtures link to small ARM32 flash images`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        for (fixture in fixtures) {
            val result = FirmwareBuilder.build(compile(fixture).llvmIr, FirmwareProfile.FLASH,
                Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, result, "$fixture: $result")
            assertEquals(1, image.elf[4].toInt(), "$fixture must be ELF32")
            assertEquals(40, image.elf[18].toInt(), "$fixture must target ARM")
            assertTrue(image.binary.size in 8..8192, "$fixture exceeded its 8 KiB regression budget")
        }
    }
}
