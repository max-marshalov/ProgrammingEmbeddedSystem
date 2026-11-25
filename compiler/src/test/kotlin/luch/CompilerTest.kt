package luch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class CompilerTest {
    @TempDir lateinit var temp: Path

    @Test fun `firmware runtime uses packaged files and honors explicit override`() {
        val app = temp.resolve("application with spaces")
        val work = temp.resolve("other working directory")
        Files.createDirectories(app.resolve("runtime")); Files.createDirectories(work)
        assertEquals(app.resolve("runtime"), Main.runtimeDirectory(null, app, work))
        assertEquals(Path.of("custom runtime"), Main.runtimeDirectory("custom runtime", app, work))
        assertEquals(work.resolve("runtime"), Main.runtimeDirectory(null, temp.resolve("no-package"), work))
    }

    @Test fun `compiles a checked source and preserves input file`() {
        val source = temp.resolve("main.luch")
        val output = temp.resolve("main.ll")
        val text = "fn main() { let n: i32 = 3; while n > 0 { n = n - 1; } }"
        Files.writeString(source, text)
        assertEquals(0, Main.run(arrayOf(source.toString(), "-o", output.toString())))
        assertTrue(Files.readString(output).contains("define void @luch_main()"))
        assertEquals(text, Files.readString(source))
    }

    @Test fun `reports line and codepoint column and does not replace output on error`() {
        val source = temp.resolve("invalid.luch")
        val output = temp.resolve("output.ll")
        Files.writeString(source, "\uFEFF// ё😀\r\nfn main() {\r\n\tlet b: bool = 1;\r\n}")
        Files.writeString(output, "existing")
        val previous = System.err
        val captured = ByteArrayOutputStream()
        try {
            System.setErr(PrintStream(captured, true, Charsets.UTF_8))
            assertEquals(1, Main.run(arrayOf(source.toString(), "-o", output.toString())))
        } finally {
            System.setErr(previous)
        }
        assertTrue(captured.toString(Charsets.UTF_8).contains(":3:16: TYPE_MISMATCH:"))
        assertEquals("existing", Files.readString(output))
    }

    @Test fun `refuses to overwrite the source`() {
        val source = temp.resolve("source.ll")
        Files.writeString(source, "fn main() {}")
        assertEquals(2, Main.run(arrayOf(source.toString(), "-o", source.toString())))
        assertEquals("fn main() {}", Files.readString(source))
        assertFalse(Files.exists(temp.resolve("other.ll")))
    }

    @Test fun `IR mode refuses to overwrite a binary output`() {
        val source = temp.resolve("main.luch")
        val binary = temp.resolve("firmware.bin")
        Files.writeString(source, "fn main() {}")
        Files.writeString(binary, "existing binary")
        assertEquals(2, Main.run(arrayOf(source.toString(), "-o", binary.toString())))
        assertEquals("existing binary", Files.readString(binary))
    }

    @Test fun `IR publication rejects a directory without changing it`() {
        val source = temp.resolve("main.luch")
        val output = temp.resolve("output.ll")
        Files.writeString(source, "fn main() {}")
        Files.createDirectory(output)
        assertEquals(2, Main.run(arrayOf(source.toString(), "-o", output.toString())))
        assertTrue(Files.isDirectory(output))
    }

    @Test fun `program compilation requires main module and signature`() {
        for ((file, source, code) in listOf(
            Triple("other.luch", "fn main() {}", "INVALID_MAIN_MODULE"),
            Triple("main.luch", "fn other() {}", "MISSING_MAIN"),
            Triple("main.luch", "fn main(x: i32) {}", "INVALID_MAIN"),
            Triple("main.luch", "fn main() -> i32 { return 0; }", "INVALID_MAIN"),
        )) {
            val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compileProgram(file, source.toByteArray()))
            assertEquals(code, result.diagnostics.first().code)
        }
        assertInstanceOf(CompileResult.Success::class.java, Compiler.compileProgram("main.luch", "fn main() {}".toByteArray()))
    }

    @Test fun `unknown attributes on non-functions are not target errors`() {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("test.luch", "#[foo] struct S { x: u8 } fn main() {}".toByteArray()))
        assertTrue(result.diagnostics.any { it.code == "UNKNOWN_ATTRIBUTE" }, result.diagnostics.toString())
        assertTrue(result.diagnostics.none { it.code == "INVALID_ATTRIBUTE_TARGET" }, result.diagnostics.toString())
    }

    @Test fun `failure before publication preserves existing artifacts`() {
        val source = temp.resolve("main.luch")
        val binary = temp.resolve("existing.bin")
        val elf = temp.resolve("existing.elf")
        Files.writeString(source, "fn other() {}")
        Files.writeString(binary, "old binary")
        Files.writeString(elf, "old elf")
        assertEquals(1, Main.run(arrayOf(source.toString(), "--profile", "flash", "-o", binary.toString())))
        assertEquals("old binary", Files.readString(binary))
        assertEquals("old elf", Files.readString(elf))
    }

    @Test fun `publisher does not replace first artifact when second output is invalid`() {
        val elf = temp.resolve("existing.elf")
        val invalidBinary = temp.resolve("directory.bin")
        Files.writeString(elf, "old elf")
        Files.createDirectory(invalidBinary)
        assertThrows(java.io.IOException::class.java) {
            ArtifactPublisher.publish(elf, invalidBinary, byteArrayOf(1), byteArrayOf(2))
        }
        assertEquals("old elf", Files.readString(elf))
        assertTrue(Files.isDirectory(invalidBinary))
    }

    @Test fun `CLI builds matching 32-bit ARM ELF and BIN`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val source = temp.resolve("main.luch")
        val binary = temp.resolve("firmware.bin")
        Files.writeString(source, "fn main() { let n: i32 = 1; while n < 3 { n = n + 1; } }")
        assertEquals(0, Main.run(arrayOf(source.toString(), "--profile", "flash", "--llvm-bin", checkNotNull(llvm),
            "--runtime", Path.of("runtime").toAbsolutePath().toString(), "-o", binary.toString())))
        val elf = Files.readAllBytes(temp.resolve("firmware.elf"))
        assertEquals(1, elf[4].toInt(), "ELF32")
        assertEquals(40, elf[18].toInt(), "EM_ARM")
        assertTrue(Files.size(binary) > 8)
    }
}
