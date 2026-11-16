package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

class IrqHardwareExamplesTest {
    @Test fun `TIM6 and EXTI programs compile and occupy the right vector for both profiles`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        for ((directory, vectorIndex) in listOf("tim6-irq" to 70, "exti15-irq" to 56)) {
            val file = Path.of("examples", "hardware-tests", directory, "main.luch")
            val result = Compiler.compileProgram(file.toString(), Files.readAllBytes(file))
            val ir = assertInstanceOf(CompileResult.Success::class.java, result, result.toString()).llvmIr
            for (profile in FirmwareProfile.entries) {
                val built = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
                val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
                val vectors = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
                val handler = vectors.getInt(vectorIndex * 4)
                assertNotEquals(vectors.getInt(2 * 4), handler, "$directory handler linked for $profile")
                assertEquals(1, handler and 1, "$directory Thumb handler")
            }
        }
    }
}
