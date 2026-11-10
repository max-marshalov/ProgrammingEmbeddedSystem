package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class Uart6DmaFirmwareTest {
    @TempDir lateinit var temp: Path

    @Test fun `DMA flash image reserves disjoint SRAM and has bounded static call stack`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val dir = Path.of("examples", "hardware-tests", "uart6-dma")
        val source = dir.resolve("main.luch")
        val compiled = Compiler.compileProgram(source.toString(), Files.readAllBytes(source))
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        val built = FirmwareBuilder.build(ir, FirmwareProfile.FLASH, dir.resolve("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val sections = sections(image.elf)
        val dma = sections.getValue(".dma")
        assertEquals(0x2001FF00, dma.address)
        assertEquals(32, dma.size)
        assertEquals(8, dma.type, "DMA reservation must be SHT_NOBITS")
        for (name in listOf(".data", ".bss")) {
            val section = sections.getValue(name)
            assertTrue(section.address >= 0x20000000 && section.address.toLong() + section.size <= 0x2001FF00L,
                "$name overlaps reserved DMA memory")
        }
        for ((name, section) in sections) {
            if (name != ".dma" && (section.flags and 2) != 0 && section.address in 0x20000000 until 0x20030000) {
                assertTrue(section.address.toLong() + section.size <= 0x2001FF00L,
                    "Allocated SRAM section $name overlaps DMA or stack")
            }
        }
        val symbols = symbols(image.elf, sections)
        assertEquals(0x2001FF00, symbols.getValue("__dma_rx"))
        assertEquals(0x2001FF10, symbols.getValue("__dma_tx"))
        assertEquals(0x2001FF20, symbols.getValue("__dma_end"))
        assertEquals(0x20020000, symbols.getValue("_stack_bottom"))
        assertEquals(0x20030000, symbols.getValue("_estack"))
        assertEquals(0x20030000, ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN).getInt(0))

        // A fixed source with no recursion permits a conservative sum of all
        // compiled frames; this is not a general runtime stack overflow guard.
        val definitions = Regex("(?m)^define\\s+[^@\\n]+@([A-Za-z0-9_.]+)\\([^\\n]*\\)\\s*\\{")
            .findAll(ir).toList()
        val functions = definitions.associate { match ->
            val end = ir.indexOf("\n}", match.range.last)
            check(end >= 0)
            match.groupValues[1] to ir.substring(match.range.last, end)
        }
        assertEquals(setOf("luch_main", "luch_wait_transfer", "luch_stop_streams", "luch_show"), functions.keys)
        val directCalls = Regex("\\bcall\\s+\\w+\\s+@([A-Za-z0-9_.]+)\\(")
        val calls = functions.mapValues { (_, body) -> directCalls.findAll(body).map { it.groupValues[1] }.toList() }
        val external = setOf("__luch_runtime_error", "llvm.trap")
        assertTrue(calls.values.flatten().all { it in functions || it in external }, "Unexpected external call: $calls")
        fun visit(name: String, path: Set<String>) {
            check(name !in path) { "Recursive DMA test call graph: $path -> $name" }
            calls.getValue(name).filter { it in functions }.forEach { visit(it, path + name) }
        }
        visit("luch_main", emptySet())

        val clang = Path.of(checkNotNull(llvm)).resolve(
            "clang" + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else ""
        ).toString()
        val irFile = temp.resolve("dma.ll")
        Files.writeString(irFile, ir)
        val flags = listOf("--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb", "-mfpu=fpv4-sp-d16",
            "-mfloat-abi=hard", "-ffreestanding", "-fno-builtin", "-fno-stack-protector", "-fstack-usage")
        command(listOf(clang) + flags + listOf("-O0", "-x", "ir", "-c", irFile.toString(), "-o", temp.resolve("dma.o").toString()))
        command(listOf(clang) + flags + listOf("-Os", "-std=c11", "-c", dir.resolve("runtime/startup.c").toAbsolutePath().toString(),
            "-o", temp.resolve("startup.o").toString()))
        val usage = (Files.readAllLines(temp.resolve("dma.su")) + Files.readAllLines(temp.resolve("startup.su")))
        assertTrue(usage.isNotEmpty(), "LLVM must emit stack usage records")
        val sizes = usage.map { line ->
            val fields = line.split('\t')
            check(fields.size >= 3 && fields[2] == "static") { "Unbounded stack frame: $line" }
            fields[1].toInt()
        }
        assertTrue(sizes.sum() + 4096 < 65536, "All frames plus exception reserve must fit SRAM3: $usage")
    }

    private data class Section(val address: Int, val offset: Int, val size: Int, val type: Int, val flags: Int,
                               val link: Int, val entrySize: Int)

    private fun sections(bytes: ByteArray): Map<String, Section> {
        val elf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val table = elf.getInt(32)
        val stride = elf.getShort(46).toInt() and 0xffff
        val count = elf.getShort(48).toInt() and 0xffff
        fun section(i: Int) = table + i * stride
        val strings = elf.getInt(section(elf.getShort(50).toInt() and 0xffff) + 16)
        return (0 until count).associate { index ->
            val pos = section(index)
            string(bytes, strings + elf.getInt(pos)) to Section(elf.getInt(pos + 12), elf.getInt(pos + 16),
                elf.getInt(pos + 20), elf.getInt(pos + 4), elf.getInt(pos + 8), elf.getInt(pos + 24), elf.getInt(pos + 36))
        }
    }

    private fun symbols(bytes: ByteArray, sections: Map<String, Section>): Map<String, Int> {
        val elf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val table = elf.getInt(32)
        val stride = elf.getShort(46).toInt() and 0xffff
        val symtab = sections.getValue(".symtab")
        val strings = elf.getInt(table + symtab.link * stride + 16)
        return (1 until symtab.size / symtab.entrySize).associate { index ->
            val pos = symtab.offset + index * symtab.entrySize
            string(bytes, strings + elf.getInt(pos)) to elf.getInt(pos + 4)
        }
    }

    private fun string(bytes: ByteArray, start: Int): String {
        var end = start
        while (bytes[end].toInt() != 0) end++
        return String(bytes, start, end - start, Charsets.UTF_8)
    }

    private fun command(args: List<String>) {
        val log = Files.createTempFile(temp, "tool", ".log")
        val process = ProcessBuilder(args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("Stack-usage command timed out")
        }
        assertEquals(0, process.exitValue(), Files.readString(log))
    }
}
