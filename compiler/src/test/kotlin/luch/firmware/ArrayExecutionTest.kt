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

class ArrayExecutionTest {
    @TempDir lateinit var temp: Path
    private val source = """
        const N: u32 = 2u32;
        const TABLE: i32[N] = [3, 5];
        static MATRIX: i32[2][3] = [[1, 2, 3], [4, 5, 6]];
        static CALLS: i32 = 0;
        static TRACE: i32 = 0;
        enum E { A, B }
        fn fail(zero: i32) { let n: i32 = 1 / zero; }
        fn next() -> i32 { CALLS = CALLS + 1; return CALLS; }
        fn row() -> i32 { TRACE = 1; return 1; }
        fn column() -> i32 { if TRACE != 1 { fail(0); } TRACE = 2; return 2; }
        fn produced() -> i32[2] { CALLS = CALLS + 1; return [7, 8]; }
        fn changed(a: u16[2]) -> u16[2] { a[0] = 9; return a; }
        fn read(i: i32) -> i32 { return TABLE[i]; }
        fn unsigned(i: u32) -> i32 { return TABLE[i]; }
        fn write(i: i16) { MATRIX[0][i] = 42; }
        fn nested(i: i8, j: u8) -> i32 { return MATRIX[i][j]; }
        fn row_len(i: i32) -> u32 { return @len(MATRIX[i]); }
        fn computed_len() -> u32 { return @len(produced()); }
        fn main() {
            let a: u16[2] = [1, 2];
            let b: u16[2] = changed(a);
            if a[0] != 1u16 || b[0] != 9u16 { fail(0); }
            b = a; b[1] = 17;
            if a[1] != 2u16 { fail(0); }
            let m: i32[2][3] = MATRIX;
            let r: i32[3] = m[1]; r[0] = 99;
            if m[1][0] != 4 { fail(0); }
            m[0] = r; r[1] = 88;
            if m[0][0] != 99 || m[0][1] != 5 { fail(0); }
            MATRIX[row()][column()] = 10;
            if TRACE != 2 || MATRIX[1][2] != 10 { fail(0); }
            CALLS = 0;
            let fill: i32[4] = [next(); 4];
            if CALLS != 1 || fill[0] != 1 || fill[3] != 1 { fail(0); }
            let nested_fill: i32[2][2] = [[next(); 2]; 2];
            nested_fill[0][0] = 88;
            if CALLS != 2 || nested_fill[1][0] != 2 { fail(0); }
            let i: u8 = 1;
            if produced()[i] != 8 || CALLS != 3 { fail(0); }
            if computed_len() != 2u32 || CALLS != 4 { fail(0); }
            if read(0) != 3 || unsigned(1u32) != 5 || row_len(1) != 3u32 { fail(0); }
            if [11, 12][i] != 12 || (TABLE)[i] != 5 { fail(0); }
            for (let j: u32 = 0; j < @len(fill); j = j + 1) {
                let local: i32[2] = [next(); 2];
                fill[j] = local[0];
                if j == 1u32 { continue; }
                if j == 2u32 { break; }
            }
            if CALLS != 7 || fill[0] != 5 || fill[2] != 7 || fill[3] != 1 { fail(0); }
            let bools: bool[2] = [true, false]; bools[1] = bools[0];
            let enums: E[2] = [E::A, E::B]; enums[0] = enums[1];
            let floats: float[2] = [1.5, 2.5]; floats[0] = floats[1];
            if !bools[1] || enums[0] != E::B || floats[0] != 2.5 { fail(0); }
            let large: u8[128] = [0; 128];
            large[127] = 255;
            let copied: u8[128] = large;
            large[127] = 1;
            if copied[127] != 255u8 { fail(0); }
        }
    """.trimIndent()

    private fun compile(text: String = source): String = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr

    @Test fun `arrays execute with copies side effects and bounds at O0`() = host("-O0")
    @Test fun `arrays execute with copies side effects and bounds at O2`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val ir = temp.resolve("arrays.ll"); Files.writeString(ir, compile())
        val harness = temp.resolve("harness.c")
        Files.writeString(harness, """
            #include <stdint.h>
            #include <stdlib.h>
            void luch_main(void); int32_t luch_read(int32_t); int32_t luch_unsigned(uint32_t);
            void luch_write(int16_t); int32_t luch_nested(int8_t, uint8_t); uint32_t luch_row_len(int32_t);
            void __luch_runtime_error(int n) { exit(100+n); }
            int main(int argc, char **argv) {
              int mode = argc > 1 ? atoi(argv[1]) : 0;
              switch (mode) {
                case 0: luch_main(); break;
                case 1: luch_read(-1); break;
                case 2: luch_read(2); break;
                case 3: luch_unsigned(UINT32_MAX); break;
                case 4: luch_write(-1); break;
                case 5: luch_nested(2, 0); break;
                case 6: luch_nested(0, 3); break;
                case 7: luch_row_len(-1); break;
              }
              return 0;
            }
        """.trimIndent())
        val executable = temp.resolve("arrays.exe")
        val built = command("clang", level, ir.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        for (mode in 0..7) {
            val ran = command(executable.toString(), mode.toString())
            assertEquals(if (mode == 0) 0 else 110, ran.first, "mode=$mode ${ran.second}")
        }
    }

    @Test fun `array temporaries and declarations allocate only in function entry`() {
        val ir = compile()
        var label = ""
        var count = 0
        for (line in ir.lines()) {
            if (line.endsWith(":")) label = line.dropLast(1)
            if (line.contains(" = alloca ")) { count++; assertEquals("entry", label, line) }
        }
        assertTrue(count > 15)
        assertTrue(ir.contains("[2 x [3 x i32]]"))
        assertTrue(ir.contains("@__luch_runtime_error(i32 10)"))
        assertFalse(ir.contains("@luch.static.TABLE"))
    }

    @Test fun `array aggregates build as ARM flash ELF and BIN`() {
        val image = firmware(compile(), FirmwareProfile.FLASH, Path.of("runtime"))
        assertEquals(1, image.elf[4].toInt())
        assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU arrays retain copies and critical mask through array return and loop exits`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn probe() -> u32 { return 0u32; }
            fn returned() -> u32[2] { @critical { return [probe(); 2]; } }
            fn main() {
                basic_main();
                let masks: u32[2] = returned();
                if masks[0] != 1u32 || masks[1] != 1u32 || probe() != 0u32 { fail(0); }
                let a: i32[2] = [0; 2];
                for (let i: i32 = 0; i < 3; i = i + 1) {
                    @critical {
                        if i == 2 { break; }
                        a[i] = i + 3;
                        continue;
                    }
                }
                if probe() != 0u32 || a[0] != 3 || a[1] != 4 { fail(0); }
            }
        """.trimIndent()
        val ir = compile(text)
        val definition = Regex("(?ms)^define i32 @luch_probe\\(\\) \\{.*?^}\\s*")
        assertEquals(1, definition.findAll(ir).count())
        val runtime = temp.resolve("runtime"); Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + "\nuint32_t luch_probe(void) { uint32_t mask; __asm__ volatile (\"mrs %0, primask\" : \"=r\" (mask) :: \"memory\"); return mask; }\n")
        qemu(definition.replace(ir, "declare i32 @luch_probe()\n\n"), 2, 0, runtime)
    }

    @Test fun `QEMU signed negative index reports array error 10`() {
        qemu(compile("fn f(i: i32) -> i32 { let a: i32[2] = [1, 2]; return a[i]; } fn main() { f(-1); }"), 4, 10)
    }

    @Test fun `QEMU unsigned upper bound write reports array error 10`() {
        qemu(compile("static A: u8[2] = [0; 2]; fn f(i: u32) { A[i] = 1; } fn main() { f(4294967295u32); }"), 4, 10)
    }

    private fun qemu(ir: String, state: Int, error: Int, runtime: Path = Path.of("runtime")) {
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val image = firmware(ir, FirmwareProfile.QEMU, runtime)
        val elf = temp.resolve("arrays.elf"); val binary = temp.resolve("arrays.bin")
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
