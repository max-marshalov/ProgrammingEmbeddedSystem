package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class FirmwareSizeTest {
    @TempDir lateinit var temp: Path

    @Test fun `unused functions do not increase binary size and reachable functions remain`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val llvmPath = Path.of(checkNotNull(llvm))
        val suffix = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) ".exe" else ""
        val readobj = llvmPath.resolve("llvm-readobj$suffix")
        assumeTrue(Files.isRegularFile(readobj), "llvm-readobj is unavailable")

        val reachable = """
            fn used(x: u32) -> u32 {
                if x < 2 { return x; }
                return used(x - 1) + used(x - 2);
            }
            fn main() {
                let input: u32 = @read_volatile_u32(0x20001000) & 7;
                @write_volatile_u32(0x20001004, used(input));
            }
        """.trimIndent()
        val withUnused = reachable + "\nfn unused(x: i32) -> i32 { return x * x + 17; }\n"
        for (profile in FirmwareProfile.entries) {
            val base = build(reachable, profile, llvmPath)
            val extended = build(withUnused, profile, llvmPath)
            assertEquals(base.binary.size, extended.binary.size,
                "Unused function must not increase the loadable ${profile.name} BIN")
            val elf = temp.resolve("${profile.name}.elf")
            val log = temp.resolve("${profile.name}.symbols")
            Files.write(elf, extended.elf)
            val process = ProcessBuilder(readobj.toString(), "--symbols", elf.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start()
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("llvm-readobj timed out")
            }
            val symbols = Files.readString(log)
            assertEquals(0, process.exitValue(), symbols)
            assertTrue(Regex("(?m)^\\s*Name: luch_used(?:\\s|$)").containsMatchIn(symbols), symbols)
            assertTrue(!Regex("(?m)^\\s*Name: luch_unused(?:\\s|$)").containsMatchIn(symbols), symbols)
        }
    }

    private fun build(source: String, profile: FirmwareProfile, llvm: Path): FirmwareResult.Success {
        val compiled = Compiler.compileProgram("main.luch", source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), llvm)
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }
}
