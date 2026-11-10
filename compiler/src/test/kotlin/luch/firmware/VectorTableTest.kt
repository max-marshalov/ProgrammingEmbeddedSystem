package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path

class VectorTableTest {
    @Test fun `vector table covers the selected device including its final interrupt`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val compiled = Compiler.compileProgram("main.luch", "fn main() {}".toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        for (profile in FirmwareProfile.entries) {
            val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
            val flash = profile == FirmwareProfile.FLASH
            val finalIrq = if (flash) 90 else 81
            val reserved = if (flash) setOf(79, 88, 89) else setOf(61, 62, 78, 79)
            val base = if (flash) 0x08000000 else 0x20000000
            val (address, data) = vectorSection(image.elf)
            assertEquals(base, address, "${profile.name} vector base")
            assertEquals((16 + finalIrq + 1) * 4, data.size, "${profile.name} vector table size")
            assertTrue(data.contentEquals(image.binary.copyOfRange(0, data.size)), "ELF and BIN vector tables differ")
            val vector = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val defaultHandler = vector.getInt(2 * 4)
            assertEquals(1, defaultHandler and 1, "handler has Thumb bit")
            assertTrue((defaultHandler and -2) in base until (base + image.binary.size), "handler in image")
            for (slot in listOf(7, 8, 9, 10, 13)) assertEquals(0, vector.getInt(slot * 4), "system slot $slot")
            for (irq in 0..finalIrq) {
                val expected = if (irq in reserved) 0 else defaultHandler
                assertEquals(expected, vector.getInt((16 + irq) * 4), "${profile.name} IRQ $irq")
            }
        }
    }

    private fun vectorSection(bytes: ByteArray): Pair<Int, ByteArray> {
        val elf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val offset = elf.getInt(32)
        val stride = elf.getShort(46).toInt() and 0xffff
        val count = elf.getShort(48).toInt() and 0xffff
        fun section(index: Int) = offset + index * stride
        val names = elf.getInt(section(elf.getShort(50).toInt() and 0xffff) + 16)
        fun name(start: Int): String {
            var end = start
            while (bytes[end].toInt() != 0) end++
            return String(bytes, start, end - start, Charsets.UTF_8)
        }
        val vector = (0 until count).map(::section).single { name(names + elf.getInt(it)) == ".isr_vector" }
        val fileOffset = elf.getInt(vector + 16)
        val size = elf.getInt(vector + 20)
        return elf.getInt(vector + 12) to bytes.copyOfRange(fileOffset, fileOffset + size)
    }
}
