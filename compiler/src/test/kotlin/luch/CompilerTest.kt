package luch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class CompilerTest {
    @TempDir lateinit var temp: Path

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
        val source = temp.resolve("main.luch")
        Files.writeString(source, "fn main() {}")
        assertEquals(2, Main.run(arrayOf(source.toString(), "-o", source.toString())))
        assertEquals("fn main() {}", Files.readString(source))
        assertFalse(Files.exists(temp.resolve("other.ll")))
    }
}
