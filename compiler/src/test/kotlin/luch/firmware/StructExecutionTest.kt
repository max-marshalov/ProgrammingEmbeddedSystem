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

class StructExecutionTest {
    @TempDir lateinit var temp: Path
    private val source = """
        struct S { a: i32, b: u8 }
        struct Mixed { head: u8, s: S[2], tail: u16 }
        enum E { A, B }
        struct Device { nested: Mixed, data: i16[3], active: bool, mode: E, value: float }
        const BASE: S = S { b: 2, a: 1 };
        const SECOND: i32 = INITIAL.s[1].a;
        const INITIAL: Mixed = Mixed { tail: 7, head: 3, s: [BASE, S { b: 5, a: 4 }] };
        static STATE: Mixed = INITIAL;
        static CALLS: i32 = 0;
        fn fail(zero: i32) { let n: i32 = 1 / zero; }
        fn make(a: i32) -> S { CALLS = CALLS + 1; return S { b: a as u8, a: a + 1 }; }
        fn change(s: S) -> S { s.a = 99; return s; }
        fn change_device(d: Device) -> Device { d.nested.s[0].a = 50; d.data[2] = 17; return d; }
        fn pair() -> S[2] { return [make(7); 2]; }
        fn read(i: i32) -> i32 { return STATE.s[i].a; }
        fn len() -> u32 { return @len(STATE.s); }
        fn size_s() -> u32 { return 0u32; }
        fn offset_b() -> u32 { return 0u32; }
        fn size_pair() -> u32 { return 0u32; }
        fn offset_s() -> u32 { return 0u32; }
        fn offset_tail() -> u32 { return 0u32; }
        fn size_mixed() -> u32 { return 0u32; }
        fn main() {
            if size_s() != 8u32 || offset_b() != 4u32 || size_pair() != 16u32 { fail(0); }
            if offset_s() != 4u32 || offset_tail() != 20u32 || size_mixed() != 24u32 { fail(0); }
            let a: S = BASE;
            let b: S = a; b.a = 8;
            if a.a != 1 || b.a != 8 { fail(0); }
            let c: S = change(a);
            if a.a != 1 || c.a != 99 { fail(0); }
            b = a; b.b = 10;
            if a.b != 2u8 || b.a != 1 { fail(0); }
            let outer: Mixed = STATE;
            outer.s[0].a = 9;
            if STATE.s[0].a != 1 || SECOND != 4 { fail(0); }
            CALLS = 0;
            outer.s = [make(3); 2];
            outer.s[0].a = 10;
            if CALLS != 1 || outer.s[1].a != 4 { fail(0); }
            STATE = outer; outer.s[0].b = 100;
            if STATE.s[0].b != 3u8 || len() != 2u32 { fail(0); }
            let i: u8 = 1;
            if make(5).a != 6 || pair()[i].b != 7u8 || CALLS != 3 { fail(0); }
            if (S { b: 8, a: 9 }).a != 9 { fail(0); }
            let d: Device = Device { value: 1.5, mode: E::A, active: true, data: [1, 2, 3], nested: INITIAL };
            let e: Device = change_device(d);
            if d.nested.s[0].a != 1 || d.data[2] != 3i16 || e.nested.s[0].a != 50 || e.data[2] != 17i16 { fail(0); }
            e.active = false; e.mode = E::B; e.value = 2.5;
            if !d.active || d.mode != E::A || d.value != 1.5 { fail(0); }
            let steps: i32 = 0;
            for (let counter: S = BASE; counter.a < 4; counter.a = counter.a + 1) {
                let local: S = make(counter.a);
                steps = steps + local.a;
                if counter.a == 2 { continue; }
            }
            if steps != 9 { fail(0); }
        }
    """.trimIndent()

    private fun compile(text: String = source): String {
        var ir = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr
        // LLVM computes offsets with the actual target DataLayout. No language builtins added.
        val probes = mapOf(
            "size_s" to "%luch.struct.S, ptr null, i32 1",
            "offset_b" to "%luch.struct.S, ptr null, i32 0, i32 1",
            "size_pair" to "[2 x %luch.struct.S], ptr null, i32 1",
            "offset_s" to "%luch.struct.Mixed, ptr null, i32 0, i32 1",
            "offset_tail" to "%luch.struct.Mixed, ptr null, i32 0, i32 2",
            "size_mixed" to "%luch.struct.Mixed, ptr null, i32 1",
        )
        for ((name, gep) in probes) {
            val pattern = Regex("(?ms)^define i32 @luch_$name\\(\\) \\{.*?^}\\s*")
            if (!ir.contains("@luch_$name(")) continue
            assertEquals(1, pattern.findAll(ir).count())
            ir = pattern.replace(ir, "define i32 @luch_$name() {\nentry:\n  %end = getelementptr $gep\n  %size = ptrtoint ptr %end to i32\n  ret i32 %size\n}\n\n")
        }
        return ir
    }

    @Test fun `struct copies calls projections layout and bounds execute at O0`() = host("-O0")
    @Test fun `struct copies calls projections layout and bounds execute at O2`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val module = temp.resolve("struct.ll"); Files.writeString(module, compile())
        val harness = temp.resolve("harness.c")
        Files.writeString(harness, """
            #include <stdint.h>
            #include <stddef.h>
            #include <stdlib.h>
            typedef struct { int32_t a; uint8_t b; } S;
            typedef struct { uint8_t head; S s[2]; uint16_t tail; } Mixed;
            void luch_main(void); int32_t luch_read(int32_t);
            uint32_t luch_size_s(void), luch_offset_b(void), luch_size_pair(void);
            uint32_t luch_offset_s(void), luch_offset_tail(void), luch_size_mixed(void);
            void __luch_runtime_error(int n) { exit(100+n); }
            int main(int argc, char **argv) {
              if (luch_size_s() != sizeof(S) || luch_offset_b() != offsetof(S,b) || luch_size_pair() != sizeof(S[2])) return 1;
              if (luch_offset_s() != offsetof(Mixed,s) || luch_offset_tail() != offsetof(Mixed,tail) || luch_size_mixed() != sizeof(Mixed)) return 2;
              int mode = argc > 1 ? atoi(argv[1]) : 0;
              if (mode == 0) luch_main(); else luch_read(mode == 1 ? -1 : 2);
              return 0;
            }
        """.trimIndent())
        val executable = temp.resolve("struct.exe")
        val built = command("clang", level, module.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        for (mode in 0..2) {
            val result = command(executable.toString(), mode.toString())
            assertEquals(if (mode == 0) 0 else 110, result.first, "mode=$mode ${result.second}")
        }
    }

    @Test fun `struct LLVM uses declaration order and entry only allocations`() {
        val ir = compile()
        assertTrue(ir.contains("%luch.struct.S = type { i32, i8 }"), ir)
        assertTrue(ir.contains("%luch.struct.Mixed = type { i8, [2 x %luch.struct.S], i16 }"), ir)
        assertFalse(ir.contains("@luch.static.BASE"))
        var label = ""
        var allocations = 0
        for (line in ir.lines()) {
            if (line.endsWith(":")) label = line.dropLast(1)
            if (line.contains(" = alloca ")) { allocations++; assertEquals("entry", label, line) }
        }
        assertTrue(allocations > 15)
    }

    @Test fun `struct aggregates and layout build as ARM flash ELF and BIN`() {
        val image = firmware(compile(), FirmwareProfile.FLASH, Path.of("runtime"))
        assertEquals(1, image.elf[4].toInt()); assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU struct layout values and critical return loop exits are correct`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn probe() -> u32 { return 0u32; }
            fn returned() -> S { @critical { @critical { return S { b: 7, a: probe() as i32 }; } } }
            fn main() {
                basic_main();
                let value: S = returned();
                if value.a != 1 || value.b != 7u8 || probe() != 0u32 { fail(0); }
                let s: S = BASE;
                for (; s.a < 4; s.a = s.a + 1) {
                    @critical { if s.a == 1 { continue; } if s.a == 2 { break; } }
                }
                if s.a != 2 || probe() != 0u32 { fail(0); }
            }
        """.trimIndent()
        val pattern = Regex("(?ms)^define i32 @luch_probe\\(\\) \\{.*?^}\\s*")
        val ir = compile(text)
        assertEquals(1, pattern.findAll(ir).count())
        val runtime = temp.resolve("runtime"); Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + "\nuint32_t luch_probe(void) { uint32_t mask; __asm__ volatile (\"mrs %0, primask\" : \"=r\" (mask) :: \"memory\"); return mask; }\n")
        qemu(pattern.replace(ir, "declare i32 @luch_probe()\n\n"), 2, 0, runtime)
    }

    @Test fun `QEMU array field bounds retains error 10 before final field access`() {
        qemu(compile("struct S { x: i32 } struct Outer { data: S[2] } static A: Outer = Outer { data: [S { x: 1 }; 2] }; fn f(i: i32) { A.data[i].x = 4; } fn main() { f(-1); }"), 4, 10)
    }

    private fun qemu(ir: String, state: Int, error: Int, runtime: Path = Path.of("runtime")) {
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val image = firmware(ir, FirmwareProfile.QEMU, runtime)
        val elf = temp.resolve("struct.elf"); val binary = temp.resolve("struct.bin")
        Files.write(elf, image.elf); Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", state.toString(), "--error", error.toString())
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
