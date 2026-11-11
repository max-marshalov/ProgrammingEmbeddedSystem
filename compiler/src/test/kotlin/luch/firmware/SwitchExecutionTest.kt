package luch.firmware

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class SwitchExecutionTest {
    @TempDir lateinit var temp: Path

    private val source = """
        enum Mode { Zero, Low = 5u8, High = 255u8 }
        const MID: i32 = 2;
        const FAVORITE: Mode = Mode::Low;
        static CALLS: i32 = 0;
        static CURRENT: Mode = FAVORITE;
        fn selector() -> i32 { CALLS = CALLS + 1; return MID; }
        fn dispatch() -> i32 {
            let result: i32 = 0;
            switch selector() {
                0 => { result = 3; }
                1 | MID => { result = 7; }
                _ => { result = 99; }
            }
            return result;
        }
        fn boolean(x: bool) -> i32 {
            switch x { false | false => { return 0; } true => { return 1; } _ => {} }
        }
        fn unsigned(x: u32) -> i32 {
            switch x { 0u32 => { return 10; } 4294967295u32 => { return 11; } _ => { return 12; } }
        }
        fn signed(x: i32) -> i32 {
            switch x { -2147483648 => { return 20; } 2147483647 => { return 21; } _ => { return 22; } }
        }
        fn mode(x: Mode) -> i32 {
            switch x { Mode::Zero => { return 0; } FAVORITE | Mode::High => { return 1; } }
        }
        fn next(x: Mode) -> Mode {
            switch x { Mode::Zero => { return Mode::Low; } Mode::Low | Mode::High => { return Mode::High; } }
        }
        fn cast(x: Mode) -> i32 { return x as i32; }
        fn narrow(x: Mode) -> i8 { return x as i8; }
        fn scoped(x: i32) -> i32 {
            let value: i32 = 4;
            switch x { 0 => { let value: i32 = 8; value = value + 1; } _ => { value = 5; } }
            return value;
        }
        fn loops() -> i32 {
            let sum: i32 = 0;
            for (let i: i32 = 0; i < 5; i = i + 1) {
                switch i {
                    0 => { continue; }
                    1 => {
                        for (let j: i32 = 0; j < 3; j = j + 1) {
                            switch j { 0 => { continue; } _ => { break; } }
                        }
                        sum = sum + 10;
                    }
                    2 => { switch true { true => { continue; } false => {} } }
                    _ => { break; }
                }
                sum = sum + 1;
            }
            return sum;
        }
        fn while_loop() -> i32 {
            let i: i32 = 0; let sum: i32 = 0;
            while i < 5 {
                i = i + 1;
                switch i { 1 => { continue; } 2 => {} _ => { break; } }
                sum = sum + i;
            }
            return sum;
        }
        fn fail(zero: i32) { let x: i32 = 1 / zero; }
        fn main() {
            if dispatch() != 7 || CALLS != 1 { fail(0); }
            if boolean(false) != 0 || boolean(true) != 1 { fail(0); }
            if unsigned(0u32) != 10 || unsigned(4294967295u32) != 11 || unsigned(3u32) != 12 { fail(0); }
            if signed(-2147483648) != 20 || signed(2147483647) != 21 { fail(0); }
            if mode(Mode::Zero) != 0 || mode(Mode::Low) != 1 || mode(Mode::High) != 1 { fail(0); }
            if next(CURRENT) != Mode::High || cast(Mode::High) != 255 || narrow(Mode::High) != -1i8 { fail(0); }
            CURRENT = Mode::High;
            if cast(CURRENT) != 255 { fail(0); }
            if scoped(0) != 4 || scoped(1) != 5 || loops() != 11 || while_loop() != 2 { fail(0); }
            if all_bytes(0u8) != 1 || all_bytes(255u8) != 1 { fail(0); }
        }
    """.trimIndent() + "\nfn all_bytes(x: u8) -> i32 { switch x { " +
        (0..255).joinToString(" | ") { "${it}u8" } + " => { return 1; } } }"

    private fun compile(text: String): String = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr

    @Test fun `switch LLVM uses unique cases and all arm locals stay in entry`() {
        val ir = compile("""
            fn main() {
                let x: bool = true;
                switch x {
                    true | true => { let a: i32 = 1; for (let i: i32 = 0; i < a; i = i + 1) { let z: i32 = i; } }
                    false => { let b: i32 = 2; }
                }
            }
        """.trimIndent())
        var label = ""
        var allocations = 0
        for (line in ir.lines()) {
            if (line.endsWith(":")) label = line.dropLast(1)
            if (line.contains(" = alloca ")) { allocations++; assertEquals("entry", label, ir) }
        }
        assertEquals(5, allocations, ir)
        assertEquals(1, Regex("(?m)^    i8 1, label").findAll(ir).count(), ir)
        assertTrue(ir.contains("switch i8"), ir)
    }

    @Test fun `switch executes on host at O0`() = host("-O0")
    @Test fun `switch executes on host at O2`() = host("-O2")
    private fun host(level: String) {
        val ir = compile(source)
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val module = temp.resolve("switch.ll")
        val harness = temp.resolve("harness.c")
        val exe = temp.resolve("switch.exe")
        Files.writeString(module, ir)
        Files.writeString(harness, "#include <stdlib.h>\nvoid luch_main(void); void __luch_runtime_error(int n) { exit(n+100); } int main(void) { luch_main(); return 0; }")
        val built = command("clang", level, module.toString(), harness.toString(), "-o", exe.toString())
        assertEquals(0, built.first, built.second)
        val result = command(exe.toString())
        assertEquals(0, result.first, result.second)
    }

    @Test fun `switch and enum compile into ARM flash ELF and BIN`() {
        val image = firmware(compile(source), FirmwareProfile.FLASH, Path.of("runtime"))
        assertEquals(1, image.elf[4].toInt())
        assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU switch preserves critical masks for loop exits normal completion and return`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn probe() -> u32 { return 0u32; }
            fn disable() {}
            static STEPS: i32 = 0;
            static EXPECTED: u32 = 0u32;
            fn step() { if probe() != EXPECTED { fail(0); } STEPS = STEPS + 1; }
            fn returned(x: Mode) -> u32 {
                @critical { @critical {
                    switch x { Mode::Zero => { return probe(); } Mode::Low | Mode::High => { return probe(); } }
                } }
            }
            fn main() {
                basic_main();
                for (STEPS = 0; STEPS < 4; step()) {
                    @critical { @critical {
                        switch STEPS { 0 | 1 => { continue; } 2 => { break; } _ => { fail(0); } }
                    } }
                }
                if STEPS != 2 || probe() != 0u32 { fail(0); }
                EXPECTED = 1u32;
                @critical {
                    for (STEPS = 0; STEPS < 3; step()) {
                        switch STEPS { 0 => { @critical { continue; } } _ => { @critical { break; } } }
                    }
                    if STEPS != 1 || probe() != 1u32 { fail(0); }
                    switch true { true => { if probe() != 1u32 { fail(0); } } false => {} }
                }
                if probe() != 0u32 || returned(Mode::Low) != 1u32 || probe() != 0u32 { fail(0); }
                disable();
                @critical { switch false { true => {} false => {} } }
                if probe() != 1u32 { fail(0); }
            }
        """.trimIndent()
        var ir = compile(text)
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        for ((name, result) in listOf("probe" to "i32", "disable" to "void")) {
            val definition = Regex("(?ms)^define $result @luch_$name\\(\\) \\{.*?^}\\s*")
            assertEquals(1, definition.findAll(ir).count())
            ir = definition.replace(ir, "declare $result @luch_$name()\n\n")
        }
        val runtime = temp.resolve("runtime")
        Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + """

            uint32_t luch_probe(void) { uint32_t mask; __asm__ volatile ("mrs %0, primask" : "=r" (mask) :: "memory"); return mask; }
            void luch_disable(void) { __asm__ volatile ("cpsid i" ::: "memory"); }
        """.trimIndent())
        val image = firmware(ir, FirmwareProfile.QEMU, runtime)
        val elf = temp.resolve("switch.elf"); val binary = temp.resolve("switch.bin")
        Files.write(elf, image.elf); Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2", "--error", "0")
        assertEquals(0, result.first, result.second)
    }

    private fun firmware(ir: String, profile: FirmwareProfile, runtime: Path): FirmwareResult.Success {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        val result = FirmwareBuilder.build(ir, profile, runtime, Path.of(checkNotNull(llvm)))
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }
    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("command.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("Timeout: ${args[0]}") }
        return process.exitValue() to Files.readString(log)
    }
}
