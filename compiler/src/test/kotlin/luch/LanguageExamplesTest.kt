package luch

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class LanguageExamplesTest {
    @TempDir lateinit var temp: Path
    private val examples = Path.of("examples", "language")

    private fun compile(path: Path): CompileResult = Compiler.compile(path.toString(), Files.readAllBytes(path))

    @Test fun `examples compile and invalid programs are rejected`() {
        for (name in listOf("control", "aggregates", "modules")) {
            assertInstanceOf(CompileResult.Success::class.java, compile(examples.resolve("$name/main.luch")), name)
        }
        for ((name, code) in listOf("borrow" to "BORROW_CONFLICT", "bounds" to "INDEX_OUT_OF_BOUNDS",
                "dangling" to "DANGLING_REFERENCE", "moved" to "USE_AFTER_MOVE")) {
            val result = assertInstanceOf(CompileResult.Failure::class.java, compile(examples.resolve("invalid/$name.luch")))
            assertTrue(result.diagnostics.any { it.code == code }, result.toString())
        }
    }

    @Test fun `examples return expected results with and without optimization`() {
        assumeTrue(runCatching { run("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        for ((name, expected) in listOf("control" to 8, "aggregates" to 30, "modules" to 12)) {
            val result = assertInstanceOf(CompileResult.Success::class.java, compile(examples.resolve("$name/main.luch")))
            val ir = temp.resolve("$name.ll"); Files.writeString(ir, result.llvmIr)
            val harness = temp.resolve("$name.c")
            Files.writeString(harness, "#include <stdlib.h>\nint luch_result(void);\nvoid __luch_runtime_error(int n) { exit(100+n); }\nint main(void) { return luch_result() == $expected ? 0 : 1; }\n")
            for (level in listOf("-O0", "-O2")) {
                val exe = temp.resolve("$name${level}.exe")
                val build = run("clang", level, ir.toString(), harness.toString(), "-o", exe.toString())
                assertEquals(0, build.first, build.second)
                val execution = run(exe.toString())
                assertEquals(0, execution.first, "$name $level: ${execution.second}")
            }
        }
    }

    private fun run(vararg command: String): Pair<Int, String> {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        assertTrue(process.waitFor(30, TimeUnit.SECONDS), "Command timed out: ${command.first()}")
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
