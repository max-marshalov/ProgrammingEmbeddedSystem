package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

class InterruptUartExampleTest {
    private fun compile(): CompileResult.Success {
        val source = Path.of("examples", "hardware-tests", "uart6-interrupt", "main.luch")
        val result = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        return assertInstanceOf(CompileResult.Success::class.java, result, result.toString())
    }

    @Test fun `interrupt UART example compiles with actual imported IRQ enum`() {
        assertTrue(compile().llvmIr.contains("define void @__luch_irq_87()"))
    }

    @Test fun `every UART ISR exit restores its own saved interrupt mask`() {
        val body = compile().llvmIr.substringAfter("define void @__luch_irq_87() {", "")
            .substringBefore("\n}")
        val lines = body.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        val saves = lines.filter { it.contains("mrs ") && it.contains("primask") && it.contains("cpsid i") }
        assertEquals(1, saves.size, "ISR must save the incoming mask exactly once")
        val saved = saves.single().substringBefore(" =")
        val returns = lines.indices.filter { lines[it] == "ret void" }
        assertTrue(returns.size >= 3, "test must cover early and normal ISR returns")
        for (index in returns) {
            assertTrue(index > 0 && lines[index - 1].contains("msr primask") &&
                lines[index - 1].contains("(i32 $saved)"), "ISR return without restoring $saved")
        }
    }

    @Test fun `both target profiles link UART IRQ into vector 87`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val ir = compile().llvmIr
        for (profile in FirmwareProfile.entries) {
            val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
            assertEquals(1, image.elf[4].toInt())
            assertEquals(40, image.elf[18].toInt())
            assertTrue(image.binary.size in 8..8192)
            val vector = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
            val uart = vector.getInt(87 * 4)
            assertEquals(1, uart and 1, "USART6 vector must select Thumb")
            assertNotEquals(vector.getInt(2 * 4), uart, "USART6 must not select default handler")
        }
    }
}
