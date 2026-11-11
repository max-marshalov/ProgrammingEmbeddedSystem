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

class ReferenceExecutionTest {
    @TempDir lateinit var temp: Path
    private val source = """
        struct P { x: i32, y: i32 }
        fn fail(z: i32) { let n: i32 = 1 / z; }
        fn inc(p: mref i32) { *p = *p + 1; }
        fn id(p: mref i32) -> mref i32 { return p; }
        fn first(p: ref P) -> ref i32 { return ref p.x; }
        fn first_mut(p: mref P) -> mref i32 { return mref p.x; }
        fn shared(p: mref i32) -> ref i32 { return ref *p; }
        fn thin(a: mref i32[4]) { a[0] = 7; (*a)[1] = 8; }
        fn sum(a: ref [i32]) -> i32 {
            let result: i32 = 0;
            for (let i: u32 = 0; i < @len(a); i = i + 1) { result = result + a[i]; }
            return result;
        }
        fn tail(a: mref [i32]) -> mref [i32] { return mref a[1..]; }
        fn rec(p: ref i32, n: i32) -> ref i32 { if n == 0 { return p; } return rec(p, n - 1); }
        fn advance(p: mref i32) -> bool { *p = *p + 1; return *p < 4; }
        fn sizes(p: ref i32, s: ref [i32]) -> u32 { return @size_of(p) + @size_of(s); }
        fn fault(start: i32, end: u32) { let a: i32[4] = [0; 4]; let s: ref [i32] = ref a[start..end]; }
        fn fault_index(i: i32) { let a: i32[4] = [0; 4]; let s: ref [i32] = ref a[1..3]; let n: i32 = s[i]; }
        fn fault_end(e: i8) { let a: i32[4] = [0; 4]; let s: ref [i32] = ref a[..e]; }
        fn main() {
            let x: i32 = 1;
            let y: i32 = 2;
            {
                let m: mref i32 = mref x;
                inc(mref *m);
                { let r: ref i32 = shared(mref *m); let copy: ref i32 = r; if *copy != 2 { fail(0); } }
                let n: mref i32 = id(m);
                *n = 4;
            }
            if x != 4 { fail(0); }
            {
                let m: mref i32 = mref x;
                let r: ref i32 = ref *m;
                m = mref y;
                *m = 9;
                if *r != 4 || *m != 9 { fail(0); }
            }
            let p: P = P { x: 3, y: 4 };
            { let r: ref i32 = first(ref p); p.y = 8; if *r != 3 { fail(0); } }
            { let r: mref i32 = first_mut(mref p); *r = 11; p.y = 12; }
            if p.x != 11 || p.y != 12 { fail(0); }
            {
                let m: mref P = mref p;
                let r: ref i32 = ref m.x;
                m.y = 15;
                if *r != 11 { fail(0); }
            }
            let a: i32[4] = [1, 2, 3, 4];
            thin(mref a);
            if a[0] != 7 || a[1] != 8 { fail(0); }
            { let r: ref i32[4] = ref a; if @len(*r) != 4u32 || @size_of(*r) != 16u32 { fail(0); } }
            {
                let s: mref [i32] = mref a[..];
                { let t: mref [i32] = tail(mref *s); t[0] = 20; t[2] = 40; }
                s[0] = 10;
                if @len(s) != 4u32 { fail(0); }
            }
            if a[0] != 10 || a[1] != 20 || a[3] != 40 { fail(0); }
            {
                let all: ref [i32] = ref a[..];
                let middle: ref [i32] = ref all[1..3];
                let empty: ref [i32] = ref all[4..4];
                if sum(middle) != 23 || @len(empty) != 0u32 || sizes(ref x, all) != 12u32 { fail(0); }
            }
            let matrix: i32[2][2] = [[1, 2], [3, 4]];
            { let rows: mref [i32[2]] = mref matrix[..]; rows[1][0] = 6; }
            if matrix[1][0] != 6 { fail(0); }
            { let r: ref i32 = rec(ref x, 3); if *r != 4 { fail(0); } }
            let state: i32 = 0;
            while advance(mref state) { state = state + 1; }
            if state != 5 { fail(0); }
            if advance(mref state) { state = 10; } else { state = 20; }
            switch advance(mref state) { _ => { state = 30; } }
            if state != 30 { fail(0); }
        }
    """.trimIndent()
    private fun compile(text: String = source): String = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr

    @Test fun `thin and slice references execute on host O0`() = host("-O0")
    @Test fun `thin and slice references execute on host O2`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val module = temp.resolve("references.ll"); Files.writeString(module, compile())
        val harness = temp.resolve("harness.c")
        Files.writeString(harness, """
            #include <stdint.h>
            #include <stdlib.h>
            void luch_main(void), luch_fault(int32_t, uint32_t), luch_fault_index(int32_t), luch_fault_end(int8_t);
            void __luch_runtime_error(int code) { exit(100+code); }
            int main(int argc, char **argv) {
              int mode = argc > 1 ? atoi(argv[1]) : 0;
              switch (mode) {
                case 0: luch_main(); break;
                case 1: luch_fault(-1, 2); break;
                case 2: luch_fault(3, 2); break;
                case 3: luch_fault(0, 5); break;
                case 4: luch_fault_index(-1); break;
                case 5: luch_fault_index(2); break;
                case 6: luch_fault(0, UINT32_MAX); break;
                case 7: luch_fault_end(-1); break;
              }
              return 0;
            }
        """.trimIndent())
        val executable = temp.resolve("references.exe")
        val built = command("clang", level, module.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        for (mode in 0..7) {
            val ran = command(executable.toString(), mode.toString())
            assertEquals(if (mode == 0) 0 else 110, ran.first, "mode=$mode ${ran.second}")
        }
    }
    @Test fun `reference and slice locals use entry allocations`() {
        val ir = compile()
        assertTrue(ir.contains("{ ptr, i32 }"), ir)
        var label = ""
        for (line in ir.lines()) {
            if (line.endsWith(":")) label = line.dropLast(1)
            if (line.contains(" = alloca ")) assertEquals("entry", label, line)
        }
    }
    @Test fun `reference program builds ARM flash ELF and BIN`() {
        val image = firmware(compile(), FirmwareProfile.FLASH, Path.of("runtime"))
        assertEquals(1, image.elf[4].toInt()); assertEquals(40, image.elf[18].toInt())
    }
    @Test fun `QEMU reference ABI critical returns and scope exits are correct`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn probe() -> u32 { return 0u32; }
            fn abi_sizes() -> u32 { return 0u32; }
            fn returned(p: mref i32) -> mref i32 { @critical { return mref *p; } }
            fn main() {
                basic_main();
                let x: i32 = 0;
                let a: i32[1] = [0; 1];
                if sizes(ref x, ref a[..]) != abi_sizes() { fail(0); }
                {
                    let m: mref i32 = returned(mref x);
                    if probe() != 0u32 { fail(0); }
                    for (let i: i32 = 0; i < 3; i = i + 1) {
                        @critical {
                            let q: mref i32 = mref *m;
                            if i == 0 { continue; }
                            if i == 2 { break; }
                            *q = 7;
                        }
                    }
                    if probe() != 0u32 || *m != 7 { fail(0); }
                }
                x = 8;
            }
        """.trimIndent()
        var ir = compile(text)
        for (name in listOf("probe", "abi_sizes")) {
            val pattern = Regex("(?ms)^define i32 @luch_$name\\(\\) \\{.*?^}\\s*")
            assertEquals(1, pattern.findAll(ir).count())
            ir = pattern.replace(ir, "declare i32 @luch_$name()\n\n")
        }
        val runtime = temp.resolve("runtime"); Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + """

            typedef struct { int32_t *data; uint32_t length; } LuchSlice;
            uint32_t luch_abi_sizes(void) { return sizeof(int32_t *) + sizeof(LuchSlice); }
            uint32_t luch_probe(void) { uint32_t mask; __asm__ volatile ("mrs %0, primask" : "=r" (mask) :: "memory"); return mask; }
        """.trimIndent())
        qemu(ir, runtime, 2, 0)
    }
    @Test fun `QEMU invalid dynamic slice range reports error 10`() {
        qemu(compile(source.replace("fn main()", "fn basic_main()") + "\nfn main() { fault(-1, 2u32); }"), Path.of("runtime"), 4, 10)
    }
    @Test fun `QEMU slice index upper bound reports error 10`() {
        qemu(compile(source.replace("fn main()", "fn basic_main()") + "\nfn main() { fault_index(2); }"), Path.of("runtime"), 4, 10)
    }
    private fun qemu(ir: String, runtime: Path, state: Int, error: Int) {
        val qemu = System.getenv("LUCH_QEMU"); assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val image = firmware(ir, FirmwareProfile.QEMU, runtime)
        val elf = temp.resolve("references.elf"); val binary = temp.resolve("references.bin")
        Files.write(elf, image.elf); Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", state.toString(), "--error", error.toString())
        assertEquals(0, result.first, result.second)
    }
    private fun firmware(ir: String, profile: FirmwareProfile, runtime: Path): FirmwareResult.Success {
        val llvm = System.getenv("LUCH_LLVM_BIN"); assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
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
