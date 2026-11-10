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

class TimerHardwareExamplesTest {
    private val fixtures = listOf("tim2-pwm", "tim2-input-capture")

    private fun compile(fixture: String): CompileResult.Success {
        val path = Path.of("examples", "hardware-tests", fixture, "main.luch")
        val result = Compiler.compileProgram(path.toString(), Files.readAllBytes(path))
        return assertInstanceOf(CompileResult.Success::class.java, result, "$fixture: $result")
    }

    @Test fun `timer examples pass frontend type checking`() {
        for (fixture in fixtures) compile(fixture)
    }

    @Test fun `timer examples link as ARM32 flash firmware within budget`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        for (fixture in fixtures) {
            val result = FirmwareBuilder.build(compile(fixture).llvmIr, FirmwareProfile.FLASH,
                Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, result, "$fixture: $result")
            assertEquals(1, image.elf[4].toInt())
            assertEquals(40, image.elf[18].toInt())
            assertTrue(image.binary.size in 8..8192, "$fixture exceeded 8 KiB")
        }
    }
}
