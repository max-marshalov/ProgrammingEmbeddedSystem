package luch

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class ModuleCliTest {
    @TempDir lateinit var temp: Path
    private fun run(imported: String): String {
        val main = temp.resolve("main.luch")
        Files.writeString(main, "import bad; fn main() {}")
        Files.writeString(temp.resolve("bad.luch"), imported)
        val output = ByteArrayOutputStream()
        val previous = System.err
        val result = try {
            System.setErr(PrintStream(output, true, Charsets.UTF_8))
            Main.run(arrayOf(main.toString(), "-o", temp.resolve("out.ll").toString()))
        } finally { System.setErr(previous) }
        assertEquals(1, result)
        assertFalse(Files.exists(temp.resolve("out.ll")))
        return output.toString(Charsets.UTF_8)
    }

    @Test fun `semantic diagnostics use imported BOM UTF8 CRLF source for line and column`() {
        val result = run("\uFEFF// луч 😀\r\n\r\npub fn bad() -> u8 {\r\n  return 256u8;\r\n}")
        assertTrue(result.contains("${temp.resolve("bad.luch")}:4:10: LITERAL_OUT_OF_RANGE"), result)
    }

    @Test fun `parser diagnostics use imported source instead of entry bytes`() {
        val result = run("// луч 😀\r\n\r\npub fn bad() {\r\n  let x: u8 = ;\r\n}")
        assertTrue(result.contains("${temp.resolve("bad.luch")}:4:15:"), result)
    }
}
