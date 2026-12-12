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

class ScalarStaticTest {
    @TempDir lateinit var temp: Path

    private val source = """
        fn update() { INIT = INIT + 1u32; ZERO = ZERO + 2u32; }
        fn fail(zero: i32) { let x: i32 = 1 / zero; }
        fn main() {
            if INIT != 42u32 || ZERO != 0u32 || !FLAG { fail(0); }
            if @read_volatile_u8(@addr_of(FLAG)) != 1u8 { fail(0); }
            @write_volatile_u8(@addr_of(FLAG), 0u8);
            if FLAG { fail(0); }
            update(); update();
            if INIT != 44u32 || ZERO != 4u32 { fail(0); }
            let INIT: u32 = INIT + 10u32;
            if INIT != 54u32 { fail(0); }
            { let INIT: bool = false; if INIT { fail(0); } }
            if INIT != 54u32 { fail(0); }
            update();
            if INIT != 54u32 || ZERO != 6u32 { fail(0); }
        }
        static INIT: u32 = 40u32 + 2u32;
        static ZERO: u32 = 0u32;
        static FLAG: bool = true;
    """.trimIndent()

    @Test fun `static rejects invalid scope names initializers and types`() {
        val cases = listOf(
            "static x: u8 = 1; static x: u8 = 2;" to "DUPLICATE_STATIC",
            "fn x() {} static x: u8 = 1;" to "DUPLICATE_MODULE_NAME",
            "static x: u8 = true;" to "TYPE_MISMATCH",
            "fn f() -> u8 { return 1; } static x: u8 = f();" to "NON_CONSTANT_INITIALIZER",
            "static x: u8 = 1; static y: u8 = x;" to "NON_CONSTANT_INITIALIZER",
            "static x: i8 = 1i8 / 0i8;" to "DIVISION_BY_ZERO",
        )
        for ((input, code) in cases) {
            val result = Compiler.compile("test.luch", input.toByteArray())
            val failure = assertInstanceOf(CompileResult.Failure::class.java, result, input)
            assertTrue(failure.diagnostics.any { it.code == code }, "$input: $failure")
        }
        for (input in listOf("fn f() { static x: u8 = 1; }", "static x: u8;", "fn f() { const x: u8 = 1; }")) {
            assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("test.luch", input.toByteArray()), input)
        }
    }

    @Test fun `static covers supported scalar types and cannot collide with function symbols`() {
        val program = """
            static a: i8 = -128i8;
            static b: i16 = -32768i16;
            static c: i32 = -2147483648i32;
            static d: u8 = 255u8;
            static e: u16 = 65535u16;
            static f: u32 = 4294967295u32;
            static g: bool = true && !false;
            static x: u32 = 1;
            fn static_x() -> u32 { return x; }
            fn main() { let v: u32 = static_x(); }
        """.trimIndent()
        val result = Compiler.compileProgram("main.luch", program.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, result, result.toString()).llvmIr
        assertTrue(ir.contains("@luch.static.x = internal global i32 1"))
        assertTrue(ir.contains("@luch_static_x("))
    }

    @Test fun `static storage occupies data and bss and is initialized by QEMU startup`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val llvmPath = Path.of(checkNotNull(llvm))
        val compiled = Compiler.compileProgram("main.luch", source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        for (profile in FirmwareProfile.entries) {
            val built = FirmwareBuilder.build(ir, profile, Path.of("runtime"), llvmPath)
            val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
            val symbols = elfSymbols(image.elf)
            assertEquals(".data", symbols.getValue("luch.static.INIT").first, profile.name)
            assertEquals(42, symbols.getValue("luch.static.INIT").second, profile.name)
            assertEquals(".bss", symbols.getValue("luch.static.ZERO").first, profile.name)
            assertEquals(".data", symbols.getValue("luch.static.FLAG").first, profile.name)
            if (profile == FirmwareProfile.QEMU) {
                val elf = temp.resolve("static.elf")
                val binary = temp.resolve("static.bin")
                val log = temp.resolve("qemu.log")
                Files.write(elf, image.elf)
                Files.write(binary, image.binary)
                val process = ProcessBuilder("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
                    "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2")
                    .redirectErrorStream(true).redirectOutput(log.toFile()).start()
                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    throw IllegalStateException("QEMU static test timed out")
                }
                assertEquals(0, process.exitValue(), Files.readString(log))
            }
        }
    }

    /** Return symbol section and its first byte (null for NOBITS). */
    private fun elfSymbols(bytes: ByteArray): Map<String, Pair<String, Int?>> {
        val elf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sections = elf.getInt(32)
        val sectionSize = elf.getShort(46).toInt() and 0xffff
        val sectionCount = elf.getShort(48).toInt() and 0xffff
        fun section(index: Int) = sections + index * sectionSize
        fun string(offset: Int): String {
            var end = offset
            while (bytes[end].toInt() != 0) end++
            return String(bytes, offset, end - offset, Charsets.UTF_8)
        }
        val sectionNames = elf.getInt(section(elf.getShort(50).toInt() and 0xffff) + 16)
        val symtab = (0 until sectionCount).map(::section).single { elf.getInt(it + 4) == 2 }
        val symbolNames = elf.getInt(section(elf.getInt(symtab + 24)) + 16)
        val start = elf.getInt(symtab + 16)
        val stride = elf.getInt(symtab + 36)
        val count = elf.getInt(symtab + 20) / stride
        return (1 until count).mapNotNull { index ->
            val symbol = start + index * stride
            val name = string(symbolNames + elf.getInt(symbol))
            val secIndex = elf.getShort(symbol + 14).toInt() and 0xffff
            if (secIndex == 0 || secIndex >= sectionCount) null else {
                val sec = section(secIndex)
                val nameOfSection = string(sectionNames + elf.getInt(sec))
                val value = if (elf.getInt(sec + 4) == 8) null else {
                    val fileOffset = elf.getInt(sec + 16) + elf.getInt(symbol + 4) - elf.getInt(sec + 12)
                    bytes[fileOffset].toInt() and 0xff
                }
                name to (nameOfSection to value)
            }
        }.toMap()
    }
}
