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

class UartDmaModelTest {
    @TempDir lateinit var temp: Path

    @Test fun `generated DMA firmware handles completion and modeled failures`() {
        val source = Path.of("examples/hardware-tests/uart6-dma/main.luch")
        val compiled = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        var ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        // The target's 32-bit address space is modeled explicitly; no host pointer
        // is used as a pretend DMA buffer. The C model checks descriptors/order.
        ir = Regex("(?m)^(\\s*)(%\\w+) = load volatile i32, ptr ([^,]+), align [0-9]+$")
            .replace(ir) { m -> "${m.groupValues[1]}${m.groupValues[2]} = call i32 @mock_read32(ptr ${m.groupValues[3]})" }
        ir = Regex("(?m)^(\\s*)store volatile i32 ([^,]+), ptr ([^,]+), align [0-9]+$")
            .replace(ir) { m -> "${m.groupValues[1]}call void @mock_write32(i32 ${m.groupValues[2]}, ptr ${m.groupValues[3]})" }
        ir = ir.replace("call void asm sideeffect \"dmb sy\", \"~{memory}\"()", "call void @mock_barrier()")
        assertTrue(!ir.contains("load volatile") && !ir.contains("store volatile") && !ir.contains("asm sideeffect"), ir)
        ir += """

            declare i32 @mock_read32(ptr)
            declare void @mock_write32(i32, ptr)
            declare void @mock_barrier()
        """.trimIndent()
        val input = temp.resolve("dma.ll")
        val binary = temp.resolve(if (System.getProperty("os.name").startsWith("Windows", true)) "dma.exe" else "dma")
        Files.writeString(input, ir)
        val configured = System.getenv("LUCH_HOST_CLANG")
        val built = try {
            command(configured ?: "clang", "-O2", "-x", "ir", input.toString(), "-x", "c",
                "src/test/resources/uart6-dma-mmio.c", "-o", binary.toString())
        } catch (failure: IOException) {
            if (configured != null) throw failure
            assumeTrue(false, "Install a host clang or set LUCH_HOST_CLANG")
            return
        }
        assertEquals(0, built.first, built.second)
        // Completion, timeout, DMA/UART errors, extra RX, late DMA/UART errors,
        // corrupt data/canary, stop timeout, NDTR mismatch, clocks, stale RX,
        // TX stream error and precedence of an earlier failure.
        for (scenario in 0..15) {
            val result = command(binary.toString(), scenario.toString())
            assertEquals(0, result.first, "DMA model scenario $scenario failed (exit ${result.first}): ${result.second}")
        }
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
