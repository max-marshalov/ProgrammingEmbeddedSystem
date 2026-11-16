package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class ControlExecutionTest {
    @TempDir lateinit var temp: Path
    private fun compile(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile(temp.resolve("main.luch").toString(), source.toByteArray()), source).llvmIr
    private fun llvm(): Path {
        val path = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!path.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        return Path.of(checkNotNull(path))
    }
    private fun tool(bin: Path, name: String) = bin.resolve(name + if (System.getProperty("os.name").startsWith("Windows")) ".exe" else "").toString()
    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("command.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("Timeout: ${args.first()}") }
        return process.exitValue() to Files.readString(log)
    }

    @Test fun `host executes trap codes and terminal for headers at O0 and O2`() {
        val clang = tool(llvm(), "clang")
        val ir = temp.resolve("traps.ll")
        Files.writeString(ir, compile("""
            fn trap() { @trap(); }
            fn unreachable() -> i32 { (@unreachable()); }
            fn init() -> i32 { for (@trap(); false; ) { break; } }
            fn step() { for (;; @unreachable()) { continue; } }
            fn branch(b: bool) -> i32 { if b { return 9; } else { @trap(); } }
        """.trimIndent()))
        val harness = temp.resolve("traps.c")
        Files.writeString(harness, """
            #include <stdlib.h>
            void luch_trap(void), luch_step(void);
            int luch_unreachable(void), luch_init(void), luch_branch(unsigned char);
            void __luch_runtime_error(int n) { exit(100+n); }
            int main(int argc, char **argv) {
                switch (atoi(argv[1])) {
                    case 0: luch_trap(); break;
                    case 1: luch_unreachable(); break;
                    case 2: luch_init(); break;
                    case 3: luch_step(); break;
                    case 4: return luch_branch(1) == 9 ? 0 : 1;
                    case 5: luch_branch(0); break;
                }
                return 99;
            }
        """.trimIndent())
        for (level in listOf("-O0", "-O2")) {
            val exe = temp.resolve("traps$level.exe")
            val build = command(clang, level, ir.toString(), harness.toString(), "-o", exe.toString())
            assertEquals(0, build.first, build.second)
            for ((mode, expected) in listOf(120, 121, 120, 121, 0, 120).withIndex()) {
                val ran = command(exe.toString(), mode.toString())
                assertEquals(expected, ran.first, "$level mode=$mode ${ran.second}")
            }
        }
    }

    @Test fun `ARM O0 O2 retain interrupt instructions barriers and ordinary loads`() {
        val clang = tool(llvm(), "clang")
        val ir = temp.resolve("barriers.ll")
        Files.writeString(ir, compile("""
            fn masks() -> u32 { let s: u32 = @irq_save(); @irq_restore(s); return s; }
            fn order(p: mref u32) -> u32 {
                let a: u32 = *p; @dsb(); let b: u32 = *p; @isb(); let c: u32 = *p;
                return a + b + c;
            }
        """.trimIndent()))
        val target = arrayOf("--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb", "-mfpu=fpv4-sp-d16", "-mfloat-abi=hard")
        for (level in listOf("-O0", "-O2")) {
            val asm = temp.resolve("barriers$level.s")
            val built = command(clang, *target, level, "-S", "-x", "ir", ir.toString(), "-o", asm.toString())
            assertEquals(0, built.first, built.second)
            val text = Files.readString(asm).lowercase()
            for (instruction in listOf("mrs", "primask", "cpsid", "msr", "dsb", "isb")) assertTrue(instruction in text, text)
        }
        val optimized = temp.resolve("optimized.ll")
        val built = command(clang, *target, "-O2", "-S", "-emit-llvm", ir.toString(), "-o", optimized.toString())
        assertEquals(0, built.first, built.second)
        val text = Files.readString(optimized)
        assertEquals(3, Regex("load i32, ptr").findAll(text).count(), text)
        assertTrue(text.contains("dsb sy\", \"~{memory}"), text)
        assertTrue(text.contains("isb sy\", \"~{memory}"), text)
    }

    @Test fun `QEMU manual masks nest restore and deliver a pending language ISR`() {
        Files.writeString(temp.resolve("stdlib.luch"), "pub enum Irq { SysTick = 15 }")
        var ir = compile("""
            import stdlib;
            static TICKS: u32 = 0;
            #[isr(stdlib.Irq::SysTick)] fn tick() { @critical { TICKS = TICKS + 1; } }
            fn mask() -> u32 { return 0; }
            fn returned() -> u32 { @critical { return mask(); } }
            fn check(ok: bool) { if !ok { @trap(); } }
            fn main() {
                check(mask() == 0u32);
                let outer: u32 = @irq_save();
                check(outer == 0u32 && mask() == 1u32);
                let inner: u32 = @irq_save();
                check(inner == 1u32);
                @dsb(); @isb(); @irq_restore(inner);
                check(mask() == 1u32);
                @irq_restore(outer);
                check(mask() == 0u32);
                @irq_save(); check(mask() == 1u32); @irq_restore(0);
                check(returned() == 1u32 && mask() == 0u32);
                let saved: u32 = @irq_save();
                @write_volatile_u32(0xE000ED04u32, 0x04000000u32);
                @dsb(); @isb(); check(TICKS == 0u32);
                @irq_restore(saved);
                for (let i: u32 = 0; i < 1000000u32; i = i + 1) {
                    @critical { if TICKS == 1u32 { return; } }
                }
                @unreachable();
            }
        """.trimIndent())
        ir = Regex("(?s)define i32 @luch_mask\\(\\) \\{.*?\\n}\\n").replace(ir, "declare i32 @luch_mask()\n")
        val runtime = runtime("""
            uint32_t luch_mask(void) { uint32_t s; __asm__ volatile ("mrs %0, primask" : "=r" (s) :: "memory"); return s; }
        """.trimIndent())
        qemu(build(ir, FirmwareProfile.QEMU, runtime), 0)
        val flash = build(ir, FirmwareProfile.FLASH, runtime)
        assertEquals(1, flash.elf[4].toInt()); assertEquals(40, flash.elf[18].toInt())
    }

    @Test fun `QEMU trap and unreachable preserve mask and report distinct error codes`() {
        for ((call, code) in listOf("@trap()" to 20, "@unreachable()" to 21)) for (critical in listOf(false, true)) {
            val runtime = runtime("")
            val startup = runtime.resolve("startup.c")
            // Независимый контроль маски непосредственно перед BKPT, без изменения production runtime.
            Files.writeString(startup, Files.readString(startup).replace("luch_error_code = code;", """
                uint32_t mask; __asm__ volatile ("mrs %0, primask" : "=r" (mask) :: "memory");
                if (mask != ${if (critical) 1 else 0}u) code = 99;
                luch_error_code = code;
            """.trimIndent()))
            val body = if (critical) "@critical { $call; }" else "$call;"
            qemu(build(compile("fn main() { $body }"), FirmwareProfile.QEMU, runtime), code)
        }
    }

    private fun runtime(extra: String): Path {
        val directory = Files.createTempDirectory(temp, "runtime")
        for (name in listOf("vectors.S", "qemu.ld", "flash.ld")) Files.copy(Path.of("runtime", name), directory.resolve(name))
        Files.writeString(directory.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + "\n" + extra)
        return directory
    }
    private fun build(ir: String, profile: FirmwareProfile, runtime: Path): FirmwareResult.Success =
        assertInstanceOf(FirmwareResult.Success::class.java, FirmwareBuilder.build(ir, profile, runtime, llvm()))
    private fun qemu(image: FirmwareResult.Success, error: Int) {
        val qemu = System.getenv("LUCH_QEMU"); assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val elf = temp.resolve("control.elf"); val binary = temp.resolve("control.bin")
        Files.write(elf, image.elf); Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", if (error == 0) "2" else "4", "--error", error.toString())
        assertEquals(0, result.first, result.second)
    }
}
