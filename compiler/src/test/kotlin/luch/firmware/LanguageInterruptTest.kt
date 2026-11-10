package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class LanguageInterruptTest {
    @TempDir lateinit var temp: Path
    private val main: Path get() = temp.resolve("main.luch")

    private fun compile(source: String): CompileResult = Compiler.compileProgram(main.toString(), source.toByteArray())
    private fun library(source: String = "pub enum Irq { SysTick = 15, EXTI15_10 = 56, TIM6_DAC = 70 };") {
        Files.writeString(temp.resolve("stdlib.luch"), source)
    }

    @Test fun `valid ISR resolves imported enum and keeps attribute namespace independent`() {
        library()
        val source = """
            import stdlib as hal;
            #[isr(hal.Irq::SysTick)]
            fn tick() {}
            fn isr() {}
            fn main() { isr(); }
        """.trimIndent()
        val result = compile(source)
        val ir = assertInstanceOf(CompileResult.Success::class.java, result, result.toString()).llvmIr
        assertTrue(ir.contains("define void @__luch_irq_15()"), ir)
        assertTrue(ir.contains("define void @luch_isr()"), ir)
    }

    @Test fun `invalid handlers and imports are rejected`() {
        val missing = compile("import stdlib; fn main() {}")
        assertTrue(assertInstanceOf(CompileResult.Failure::class.java, missing).diagnostics.any { it.code == "MISSING_MODULE" })
        library("pub enum Irq { SysTick = 15, EXTI15_10 = 56, DMA2D = 106 };")
        val cases = listOf(
            "#[isr(stdlib.Irq::SysTick)] fn tick() {} fn main() {}" to "UNKNOWN_IRQ_VARIANT",
            "import stdlib; #[isr(stdlib.Irq::Unknown)] fn tick() {} fn main() {}" to "UNKNOWN_IRQ_VARIANT",
            "import stdlib; #[isr(stdlib.Irq::DMA2D)] fn tick() {} fn main() {}" to "INVALID_IRQ_VECTOR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] fn tick(x: u32) {} fn main() {}" to "INVALID_ISR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] fn tick() -> u32 { return 1; } fn main() {}" to "INVALID_ISR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] fn main() {}" to "INVALID_ISR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] #[isr(stdlib.Irq::EXTI15_10)] fn tick() {} fn main() {}" to "DUPLICATE_ISR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] fn a() {} #[isr(stdlib.Irq::SysTick)] fn b() {} fn main() {}" to "DUPLICATE_ISR",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] fn tick() {} fn main() { tick(); }" to "DIRECT_ISR_CALL",
            "import stdlib; fn main() { let stdlib: u32 = 0; }" to "SHADOWED_MODULE",
            "import stdlib; fn stdlib() {} fn main() {}" to "DUPLICATE_MODULE_NAME",
            "import stdlib as hal; fn stdlib() {} fn main() {}" to "DUPLICATE_MODULE_NAME",
            "import other; fn main() {}" to "UNSUPPORTED_IMPORT",
            "import stdlib; #[other(stdlib.Irq::SysTick)] fn tick() {} fn main() {}" to "UNKNOWN_ATTRIBUTE",
        )
        for ((source, code) in cases) {
            val result = assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
            assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
        }
        for (source in listOf("import stdlib; #[isr()] fn tick() {} fn main() {}",
            "import stdlib; #[isr(stdlib.Irq::SysTick)] static x: u32 = 0; fn main() {}")) {
            assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
        }
    }

    @Test fun `imported IRQ enum must be public and have unique valid u8 values`() {
        for (source in listOf("enum Irq { SysTick = 15 };", "pub enum Irq { A = 15, B = 15 };",
            "pub enum Irq { A = 255, B };", "pub enum Irq { SysTick = 15i8 };",
            "pub enum Irq { SysTick = 256 };", "pub enum Irq { A, A };",
            "pub enum Irq { SysTick = 56 };", "pub enum Irq { Fake = 15 };")) {
            library(source)
            assertInstanceOf(CompileResult.Failure::class.java,
                compile("import stdlib; #[isr(stdlib.Irq::SysTick)] fn tick() {} fn main() {}"), source)
        }
    }

    @Test fun `compiled Luch ISR handles SysTick and returns to thread in QEMU`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val exampleDir = Path.of("examples", "isr")
        Files.copy(exampleDir.resolve("stdlib.luch"), temp.resolve("stdlib.luch"))
        val source = Files.readString(exampleDir.resolve("main.luch"))
        val compiled = compile(source)
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        for (profile in FirmwareProfile.entries) {
            val built = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
            val vector = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
            assertNotEquals(vector.getInt(2 * 4), vector.getInt(15 * 4), "SysTick handler linked for $profile")
            if (profile == FirmwareProfile.QEMU) {
                val elf = temp.resolve("isr.elf")
                val bin = temp.resolve("isr.bin")
                val log = temp.resolve("isr.log")
                Files.write(elf, image.elf)
                Files.write(bin, image.binary)
                val process = ProcessBuilder("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
                    "--elf", elf.toString(), "--bin", bin.toString(), "--state", "2")
                    .redirectErrorStream(true).redirectOutput(log.toFile()).start()
                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    throw IllegalStateException("Luch ISR QEMU test timed out")
                }
                assertEquals(0, process.exitValue(), Files.readString(log))
            }
        }
    }
}
