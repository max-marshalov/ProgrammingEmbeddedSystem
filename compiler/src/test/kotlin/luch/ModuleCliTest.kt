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

    @Test fun `cli rejects invalid and repeated options before compiling`() {
        val main = Files.writeString(temp.resolve("cli.luch"), "fn main() {}")
        val ir = temp.resolve("out.ll")
        val bin = temp.resolve("out.bin")
        assertEquals(2, Main.run(arrayOf(main.toString(), "--profile", "event", "-o", ir.toString())))
        assertEquals(2, Main.run(arrayOf(main.toString(), "--profile", "host", "--profile", "qemu", "-o", ir.toString())))
        assertEquals(2, Main.run(arrayOf(main.toString(), "--llvm-bin", "/tmp", "-o", ir.toString())))
        assertEquals(2, Main.run(arrayOf(main.toString(), "--profile", "host", "-o", bin.toString())))
        assertFalse(Files.exists(ir))
        assertFalse(Files.exists(bin))
    }

    @Test fun `parser diagnostics use imported source instead of entry bytes`() {
        val result = run("// луч 😀\r\n\r\npub fn bad() {\r\n  let x: u8 = ;\r\n}")
        assertTrue(result.contains("${temp.resolve("bad.luch")}:4:15:"), result)
    }

    @Test fun `debug flag composes with profiles and features and release stays opt in`() {
        val main = Files.writeString(temp.resolve("main.luch"), """
            #[cfg(feature = "screen")] fn visible() {}
            #[cfg(profile = "flash")] fn omitted() {}
            fn main() { visible(); }
        """.trimIndent())
        val out = temp.resolve("debug.ll")
        val command = arrayOf(main.toString(), "--feature", "screen", "-o", out.toString(), "--profile", "qemu")
        assertEquals(0, Main.run(command + "-g"))
        val ir = Files.readString(out)
        assertTrue(ir.contains("!DICompileUnit"))
        assertTrue(ir.contains("name: \"visible\""))
        assertFalse(ir.contains("omitted"))
        assertEquals(2, Main.run(command + arrayOf("-g", "-g")))
        assertEquals(ir, Files.readString(out))
        assertEquals(0, Main.run(command))
        assertFalse(Files.readString(out).contains("!DICompileUnit"))
    }

    @Test fun `debug compiler resolves an imported module when root exists only in memory`() {
        val root = temp.resolve("never-written.luch")
        Files.writeString(temp.resolve("calc.luch"), "pub fn answer() -> u32 { return 7; }")
        val source = "import calc; fn result() -> u32 { return calc.answer(); }"
        val result = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compile(root.toString(), source.toByteArray(), CfgConfig.HOST, debug = true))
        assertTrue(result.llvmIr.contains("never-written.luch"))
        assertTrue(result.llvmIr.contains("calc.luch"))
        assertTrue(result.llvmIr.contains("name: \"answer\""))
        assertFalse(Files.exists(root))
    }
}
