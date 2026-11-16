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

class LedExampleTest {
    private fun compiledExample(): CompileResult.Success {
        val source = Path.of("examples/led/main.luch")
        val compiled = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        return assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString())
    }

    @Test fun `LED example preserves register order and write-one masks`() {
        val ir = compiledExample().llvmIr
        val pointers = mutableMapOf<String, Long>()
        val events = mutableListOf<String>()
        val pointer = Regex("(%\\w+) = inttoptr i32 ([0-9]+) to ptr")
        val read = Regex("load volatile i32, ptr (%\\w+), align 4")
        val write = Regex("store volatile i32 ([^,]+), ptr (%\\w+), align 4")
        for (line in ir.lineSequence()) {
            pointer.find(line)?.let { pointers[it.groupValues[1]] = it.groupValues[2].toLong() }
            read.find(line)?.let { events.add("R:${pointers.getValue(it.groupValues[1])}") }
            write.find(line)?.let {
                val value = it.groupValues[1]
                val address = pointers.getValue(it.groupValues[2])
                events.add(if (address == 0x40020C18L) "W:$address:$value" else "W:$address")
            }
            if (line.contains("asm sideeffect \"dmb sy\"")) events.add("DMB")
        }
        val rcc = 0x40023830L
        val bsrr = 0x40020C18L
        val otype = 0x40020C04L
        val pupdr = 0x40020C0CL
        val moder = 0x40020C00L
        assertEquals(listOf(
            "R:$rcc", "W:$rcc", "R:$rcc", "DMB", "W:$bsrr:536870912", "DMB",
            "R:$otype", "W:$otype", "R:$pupdr", "W:$pupdr", "DMB",
            "R:$moder", "W:$moder", "DMB", "W:$bsrr:8192", "DMB"
        ), events)
    }

    @Test fun `LED example links as a 32-bit flash firmware`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val result = FirmwareBuilder.build(compiledExample().llvmIr, FirmwareProfile.FLASH,
            Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
        assertEquals(1, image.elf[4].toInt(), "ELF32")
        assertEquals(40, image.elf[18].toInt(), "EM_ARM")
        assertTrue(image.binary.size > 8)
    }
}
