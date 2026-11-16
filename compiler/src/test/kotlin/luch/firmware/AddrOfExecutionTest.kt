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

class AddrOfExecutionTest {
    @TempDir lateinit var temp: Path
    private val source = """
        struct Pad { tag: u8, value: u32, end: u16 }
        struct Box { head: u8, rows: Pad[2][2], tail: u16 }
        static OBJ: Box = Box { head: 0, rows: [[Pad { tag: 1, value: 2, end: 3 }; 2]; 2], tail: 0 };
        static CALLS: u32 = 0;
        fn base() -> u32 { return @addr_of(OBJ); }
        fn field() -> u32 { return @addr_of(OBJ.rows[1][1].value); }
        fn tail() -> u32 { return @addr_of(OBJ.tail); }
        fn index() -> i32 { CALLS = CALLS + 1; return 1; }
        fn dynamic() -> u32 { return @addr_of(OBJ.rows[index()][1].value); }
        fn bad(i: i32) -> u32 { return @addr_of(OBJ.rows[i][0]); }
        fn fail(zero: i32) { let n: i32 = 1 / zero; }
        fn identity(p: mref Pad) -> mref Pad { return mref *p; }
        fn local_checks() {
            let p: Pad = Pad { tag: 1, value: 2, end: 3 };
            let m: mref Pad = mref p;
            let storage: u32 = @addr_of(m);
            if storage == @addr_of(*m) || @addr_of(*m) != @addr_of(p) { fail(0); }
            if @addr_of(m.value) - @addr_of(*m) != 4u32 { fail(0); }
            m.value = 9;
            let returned: u32 = @addr_of(identity(mref *m).value);
            if returned != @addr_of(m.value) { fail(0); }
            let a: Pad[2] = [Pad { tag: 0, value: 0, end: 0 }; 2];
            let s: mref [Pad] = mref a[..];
            if @addr_of(s[1]) - @addr_of(s[0]) != 12u32 { fail(0); }
            s[0].value = 8;
            let r: ref Pad = ref s[0];
            if @addr_of(r.value) - @addr_of(*r) != 4u32 { fail(0); }
        }
        fn main() {
            local_checks();
            if field() - base() != 44u32 || tail() - base() != 52u32 { fail(0); }
            if dynamic() != field() || CALLS != 1u32 { fail(0); }
        }
    """.trimIndent()
    private val cTypes = """
        typedef struct { uint8_t tag; uint32_t value; uint16_t end; } Pad;
        typedef struct { uint8_t head; Pad rows[2][2]; uint16_t tail; } Box;
    """.trimIndent()
    private fun compile(text: String = source) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr

    @Test fun `native O0 offsets match C and address evaluation preserves effects`() = host("-O0")
    @Test fun `native O2 offsets match C and address evaluation preserves effects`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val ir = temp.resolve("addr.ll"); Files.writeString(ir, compile())
        val harness = temp.resolve("harness.c")
        Files.writeString(harness, """
            #include <stdint.h>
            #include <stddef.h>
            #include <stdlib.h>
            $cTypes
            uint32_t luch_base(void), luch_field(void), luch_tail(void), luch_bad(int32_t);
            void luch_main(void);
            void __luch_runtime_error(int n) { exit(100+n); }
            int main(int argc, char **argv) {
                if (argc > 1) { luch_bad(atoi(argv[1])); return 99; }
                if (luch_field()-luch_base() != offsetof(Box, rows[1][1].value)) return 1;
                if (luch_tail()-luch_base() != offsetof(Box, tail)) return 2;
                luch_main(); return 0;
            }
        """.trimIndent())
        val exe = temp.resolve("addr.exe")
        val built = command("clang", level, ir.toString(), harness.toString(), "-o", exe.toString())
        assertEquals(0, built.first, built.second)
        for (args in listOf(emptyArray(), arrayOf("-1"), arrayOf("2"))) {
            val ran = command(exe.toString(), *args)
            assertEquals(if (args.isEmpty()) 0 else 110, ran.first, ran.second)
        }
    }

    @Test fun `address paths use guarded GEP and entry allocations without object loads`() {
        val ir = compile()
        val body = Regex("(?ms)^define i32 @luch_field\\(\\) \\{.*?^}").find(ir)!!.value
        assertTrue(body.contains("ptrtoint ptr"), body)
        assertTrue(body.contains("getelementptr"), body)
        assertFalse(body.contains(" = load "), body)
        var block = ""
        for (line in ir.lines()) {
            if (line.endsWith(":")) block = line.dropLast(1)
            if (line.contains(" = alloca ")) assertEquals("entry", block, line)
        }
    }

    @Test fun `address program builds ARM flash image`() {
        val image = firmware(compile(), FirmwareProfile.FLASH)
        assertEquals(1, image.elf[4].toInt()); assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU physical addresses volatile roundtrips reference storage and C layout`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn c_offset() -> u32 { return 0u32; }
            fn probe() -> u32 { return 0u32; }
            fn protected_addr() -> u32 { @critical { return @addr_of(OBJ.rows[1][1].value); } }
            fn main() {
                basic_main();
                if field() - base() != c_offset() { fail(0); }
                @write_volatile_u32(field(), 123u32);
                if OBJ.rows[1][1].value != 123u32 || @read_volatile_u32(field()) != 123u32 { fail(0); }
                let byte: u8 = 0; let half: i16 = 0; let word: i32 = 0;
                @write_volatile_u8(@addr_of(byte), 255u8);
                @write_volatile_i16(@addr_of(half), -123i16);
                @write_volatile_i32(@addr_of(word), -456);
                if byte != 255u8 || half != -123i16 || word != -456 { fail(0); }
                let x: i32 = 7;
                let m: mref i32 = mref x;
                if @read_volatile_u32(@addr_of(m)) != @addr_of(*m) { fail(0); }
                let r: ref i32 = ref *m;
                if @read_volatile_u32(@addr_of(r)) != @addr_of(*r) { fail(0); }
                let a: u16[3] = [1, 2, 3]; let s: mref [u16] = mref a[..];
                if @read_volatile_u32(@addr_of(s)) != @addr_of(s[0]) { fail(0); }
                if @read_volatile_u32(@addr_of(s) + 4u32) != 3u32 { fail(0); }
                if protected_addr() != field() || probe() != 0u32 { fail(0); }
            }
        """.trimIndent()
        var ir = compile(text)
        for (name in listOf("c_offset", "probe"))
            ir = Regex("(?ms)^define i32 @luch_$name\\(\\) \\{.*?^}\\s*").replace(ir, "declare i32 @luch_$name()\n\n")
        val runtime = temp.resolve("runtime"); Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + "\n#include <stddef.h>\n$cTypes\n" +
            "uint32_t luch_c_offset(void) { return offsetof(Box, rows[1][1].value); }\n" +
            "uint32_t luch_probe(void) { uint32_t mask; __asm__ volatile (\"mrs %0, primask\" : \"=r\" (mask) :: \"memory\"); return mask; }\n")
        qemu(firmware(ir, FirmwareProfile.QEMU, runtime), 2, 0)
    }

    @Test fun `QEMU address calculation traps on dynamic upper bound`() {
        qemu(firmware(compile(source.replace("fn main()", "fn basic_main()") +
            "\nfn main() { bad(2); }"), FirmwareProfile.QEMU), 4, 10)
    }

    private fun firmware(ir: String, profile: FirmwareProfile, runtime: Path = Path.of("runtime")): FirmwareResult.Success {
        val llvm = System.getenv("LUCH_LLVM_BIN"); assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        val result = FirmwareBuilder.build(ir, profile, runtime, Path.of(checkNotNull(llvm)))
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }
    private fun qemu(image: FirmwareResult.Success, state: Int, error: Int) {
        val tool = System.getenv("LUCH_QEMU"); assumeTrue(!tool.isNullOrBlank(), "Set LUCH_QEMU")
        val elf = temp.resolve("addr.elf"); val bin = temp.resolve("addr.bin")
        Files.write(elf, image.elf); Files.write(bin, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(tool),
            "--elf", elf.toString(), "--bin", bin.toString(), "--state", state.toString(), "--error", error.toString())
        assertEquals(0, result.first, result.second)
    }
    private fun command(vararg args: String): Pair<Int, String> {
        val log = temp.resolve("command.log")
        val process = ProcessBuilder(*args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail<Unit>("Timeout: ${args[0]}") }
        return process.exitValue() to Files.readString(log)
    }
}
