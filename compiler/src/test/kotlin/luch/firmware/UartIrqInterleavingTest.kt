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

class UartIrqInterleavingTest {
    @TempDir lateinit var temp: Path

    @Test fun `compiled UART ISR handles data errors timeouts and finalization interleavings`() {
        val source = Path.of("examples/hardware-tests/uart6-interrupt/main.luch")
        val compiled = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        var ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        ir = Regex("(?m)^(\\s*)(%\\w+) = load volatile i32, ptr ([^,]+), align [0-9]+$")
            .replace(ir) { m -> "${m.groupValues[1]}${m.groupValues[2]} = call i32 @mock_read32(ptr ${m.groupValues[3]})" }
        ir = Regex("(?m)^(\\s*)store volatile i32 ([^,]+), ptr ([^,]+), align [0-9]+$")
            .replace(ir) { m -> "${m.groupValues[1]}call void @mock_write32(i32 ${m.groupValues[2]}, ptr ${m.groupValues[3]})" }
        ir = ir.lineSequence().joinToString("\n") { line ->
            when {
                line.contains("mrs \$0, primask") -> line.substringBefore(" = ") + " = call i32 @mock_irq_save()"
                line.contains("msr primask, \$0") -> "    call void @mock_irq_restore(i32 " + line.substringAfter("(i32 ").substringBefore(")") + ")"
                line.contains("asm sideeffect \"dmb sy\"") -> "    call void @mock_barrier()"
                else -> line
            }
        }
        assertTrue(!ir.contains("volatile") && !ir.contains("asm sideeffect"), ir)
        ir += """

            declare i32 @mock_read32(ptr)
            declare void @mock_write32(i32, ptr)
            declare i32 @mock_irq_save()
            declare void @mock_irq_restore(i32)
            declare void @mock_barrier()
        """.trimIndent()
        val input = temp.resolve("uart.ll")
        val binary = temp.resolve(if (System.getProperty("os.name").startsWith("Windows", true)) "uart.exe" else "uart")
        Files.writeString(input, ir)
        val configuredClang = System.getenv("LUCH_HOST_CLANG")
        val built = try {
            command(configuredClang ?: "clang", "-O2", "-x", "ir", input.toString(), "-x", "c",
                "src/test/resources/uart6-irq-mmio.c", "-o", binary.toString())
        } catch (failure: IOException) {
            if (configuredClang != null) throw failure
            assumeTrue(false, "Install a host clang or set LUCH_HOST_CLANG")
            return
        }
        assertEquals(0, built.first, built.second)
        // Success, wrong byte, unexpected byte, FE, TX/RX timeout, interrupt
        // after snapshot, late expected byte, and late unexpected byte.
        for (scenario in 0..8) {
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
