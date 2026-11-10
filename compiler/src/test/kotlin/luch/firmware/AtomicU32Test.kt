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

class AtomicU32Test {
    @TempDir lateinit var temp: Path

    private fun compile(source: String): CompileResult =
        Compiler.compileProgram(temp.resolve("main.luch").toString(), source.toByteArray())

    private fun success(source: String): String = assertInstanceOf(
        CompileResult.Success::class.java, compile(source), source,
    ).llvmIr

    @Test fun `atomic static requires builtin access and rejects shadowed targets`() {
        val prefix = "static a: atomic_u32 = 0u32; "
        val ir = success(prefix + "fn main() { @atomic_store(a, 1u32); let x: u32 = @atomic_fetch_add(a, 2u32); let y: u32 = @atomic_load(a); }")
        assertTrue(ir.contains("@luch.static.a = internal global i32 0, align 4"), ir)
        assertTrue(ir.contains("store atomic i32 1, ptr @luch.static.a seq_cst, align 4"), ir)
        assertTrue(ir.contains("atomicrmw add ptr @luch.static.a, i32 2 seq_cst"), ir)
        assertTrue(ir.contains("load atomic i32, ptr @luch.static.a seq_cst, align 4"), ir)
        val invalid = listOf(
            prefix + "fn main() { let x: u32 = a; }",
            prefix + "fn main() { a = 1u32; }",
            prefix + "fn main() { let a: u32 = 0; @atomic_load(a); }",
            prefix + "fn main() { @atomic_load((a)); }",
            prefix + "fn main() { @atomic_load(0x20000000u32); }",
            prefix + "fn main() { @atomic_store(a, 1i32); }",
            prefix + "fn main() { let x: u32 = @atomic_store(a, 1u32); }",
            prefix + "fn main() { @atomic_load(); }",
            prefix + "fn main() { @atomic_fetch_add(a); }",
            "static x: u32 = 0; fn main() { @atomic_load(x); }",
            "static x: atomic_u32 = -1i32; fn main() {}",
            "fn main() { let x: atomic_u32 = 0; }",
            "fn f(x: atomic_u32) {} fn main() {}",
        )
        for (source in invalid) assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
    }

    @Test fun `ARM atomics lower to exclusive retry and barriers at each optimization level`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val ir = success("""
            static a: atomic_u32 = 0;
            fn add(n: u32) -> u32 { return @atomic_fetch_add(a, n); }
            fn main() { @atomic_store(a, 3); let v: u32 = add(5); let w: u32 = @atomic_load(a); }
        """.trimIndent())
        val input = temp.resolve("atomics.ll")
        Files.writeString(input, ir)
        for (level in listOf("-O0", "-O2", "-Os")) {
            val assembly = temp.resolve("atomics${level.substring(1)}.s")
            val result = command(executable(checkNotNull(llvm), "clang"), "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
                "-mfpu=fpv4-sp-d16", "-mfloat-abi=hard", level, "-S", "-x", "ir", input.toString(), "-o", assembly.toString())
            assertEquals(0, result.first, result.second)
            val arm = Files.readString(assembly).lowercase()
            assertTrue(Regex("\\bldrex\\b").containsMatchIn(arm), arm)
            assertTrue(Regex("\\bstrex\\b").containsMatchIn(arm), arm)
            assertTrue(Regex("\\bdmb\\b").containsMatchIn(arm), arm)
            assertTrue(Regex("(?s)\\bldrex\\b.*?\\bstrex\\b.*?\\b(?:bne|cbnz)\\b").containsMatchIn(arm), arm)
            assertTrue(!arm.contains("__atomic_") && !arm.contains("__sync_"), arm)
        }
    }

    @Test fun `ISR and thread atomics account for every update in QEMU`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        Files.writeString(temp.resolve("stdlib.luch"), "pub enum Irq { SysTick = 15 };")
        val ir = success("""
            import stdlib;
            static total: atomic_u32 = 0;
            static ticks: atomic_u32 = 0;
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            #[isr(stdlib.Irq::SysTick)] fn tick() {
                @atomic_fetch_add(total, 1);
                @atomic_fetch_add(ticks, 1);
            }
            fn main() {
                @atomic_store(total, 0xFFFFFFFFu32);
                if @atomic_fetch_add(total, 1u32) != 0xFFFFFFFFu32 { fail(); }
                if @atomic_load(total) != 0u32 { fail(); }
                @write_volatile_u32(0xE000E014u32, 4000u32);
                @write_volatile_u32(0xE000E018u32, 0u32);
                @write_volatile_u32(0xE000E010u32, 7u32);
                let foreground: u32 = 0;
                while foreground < 1000000u32 && @atomic_load(ticks) < 30u32 {
                    @atomic_fetch_add(total, 1u32);
                    foreground = foreground + 1u32;
                }
                @critical {
                    @write_volatile_u32(0xE000E010u32, 0u32);
                    let count: u32 = @atomic_load(ticks);
                    if count < 30u32 { fail(); }
                    if @atomic_load(total) != foreground + count { fail(); }
                }
            }
        """.trimIndent())
        for (profile in FirmwareProfile.entries) {
            val built = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
            if (profile == FirmwareProfile.QEMU) {
                val elf = temp.resolve("atomic.elf")
                val binary = temp.resolve("atomic.bin")
                Files.write(elf, image.elf)
                Files.write(binary, image.binary)
                val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
                    "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2")
                assertEquals(0, result.first, result.second)
            }
        }
    }

    private fun executable(path: String, name: String): String = Path.of(path).resolve(
        name + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else ""
    ).toString()

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
