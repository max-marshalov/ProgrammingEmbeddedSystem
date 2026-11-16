package luch.firmware

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class ModuleExecutionTest {
    @TempDir lateinit var temp: Path
    private fun file(name: String, text: String) {
        val path = temp.resolve(name); Files.createDirectories(path.parent); Files.writeString(path, text)
    }
    private fun modules() {
        file("model/types.luch", """
            pub const N: u32 = 2;
            pub struct Cell { tag: u8, value: i32, flags: u16[N] }
            pub enum Mode { A, B }
            pub fn copy(v: Cell) -> Cell { return v; }
        """.trimIndent())
        file("state.luch", """
            import model.types as t;
            pub static DATA: t.Cell[t.N] = [t.Cell { tag: 0, value: 0, flags: [0; t.N] }; t.N];
            static COUNT: i32 = 0;
            fn private_value() -> i32 { return 3; }
            pub fn bump(v: i32) { COUNT = COUNT + v; }
            pub fn count() -> i32 { return COUNT; }
            pub fn initial() -> i32 { return private_value(); }
        """.trimIndent())
        file("algo/ops.luch", """
            import state; import model.types as t;
            pub const N: u32 = t.N;
            fn private_value() -> i32 { return 7; }
            pub fn update(p: mref t.Cell, mode: t.Mode) -> mref i32 {
                for (let i: i32 = 0; i < 5; i = i + 1) {
                    if i == 1 { continue; }
                    if i == 4 { break; }
                    p.value = p.value + i;
                }
                switch mode { t.Mode::A => { p.value = p.value + private_value(); }
                              t.Mode::B => { p.value = p.value + state.initial(); } }
                return mref p.value;
            }
            pub fn tail(p: mref [t.Cell]) -> mref [t.Cell] { return mref p[1..]; }
        """.trimIndent())
    }
    private val source = """
        import model.types; import algo.ops as op; import state; import state as s;
        const COUNT: u32 = op.N;
        fn private_value() -> i32 { return 99; }
        fn fail(zero: i32) { let n: i32 = 1 / zero; }
        fn bad(i: i32) -> u32 { return @addr_of(state.DATA[i].flags[0]); }
        fn main() {
            let a: types.Cell[COUNT] = [types.Cell { tag: 1, value: 0, flags: [2; COUNT] }; COUNT];
            {
                let r: mref i32 = op.update(mref a[0], types.Mode::B);
                if *r != 8 { fail(0); }
                *r = 9;
            }
            {
                let tail: mref [types.Cell] = op.tail(mref a[..]);
                tail[0].value = 50;
                if @len(tail) != 1u32 { fail(0); }
            }
            s.DATA[0] = types.copy(a[0]); state.DATA[1] = a[1];
            s.DATA[1].value = s.DATA[1].value + 1;
            if state.DATA[0].value != 9 || state.DATA[1].value != 51 { fail(0); }
            if @size_of(state.DATA) != 24u32 || @addr_of(s.DATA[1]) - @addr_of(state.DATA[0]) != 12u32 { fail(0); }
            state.bump(state.initial()); s.bump(2);
            if state.count() != 5 || private_value() != 99 { fail(0); }
        }
    """.trimIndent()
    private fun compile(text: String = source): String {
        modules()
        return assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compileProgram(temp.resolve("main.luch").toString(), text.toByteArray()), text).llvmIr
    }

    @Test fun `multiple modules execute at host O0 with shared state and reference returns`() = host("-O0")
    @Test fun `multiple modules execute at host O2 with shared state and reference returns`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val ir = temp.resolve("modules.ll"); Files.writeString(ir, compile())
        val harness = temp.resolve("harness.c")
        Files.writeString(harness, "#include <stdint.h>\n#include <stdlib.h>\nvoid luch_main(void); uint32_t luch_bad(int32_t);\n" +
            "void __luch_runtime_error(int n) { exit(100+n); }\n" +
            "int main(int argc, char **argv) { if (argc > 1) { luch_bad(atoi(argv[1])); return 99; } luch_main(); return 0; }\n")
        val executable = temp.resolve("modules.exe")
        val built = command("clang", level, ir.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        for (args in listOf(emptyArray(), arrayOf("-1"), arrayOf("2"))) {
            val ran = command(executable.toString(), *args)
            assertEquals(if (args.isEmpty()) 0 else 110, ran.first, ran.second)
        }
    }

    @Test fun `shared module globals and nominal aggregate types emit only once with entry allocas`() {
        val ir = compile()
        assertEquals(1, Regex("(?m)^@luch.static.*DATA =").findAll(ir).count(), ir)
        assertEquals(1, Regex("(?m)^%luch.struct.*Cell = type").findAll(ir).count(), ir)
        assertEquals(3, Regex("(?m)^define i32 @luch_.*private_value\\(").findAll(ir).count(), ir)
        var block = ""
        for (line in ir.lines()) {
            if (line.endsWith(":")) block = line.dropLast(1)
            if (line.contains(" = alloca ")) assertEquals("entry", block, line)
        }
    }

    @Test fun `multi-file aggregate and reference program builds ARM flash ELF and BIN`() {
        val image = firmware(compile(), FirmwareProfile.FLASH)
        assertEquals(1, image.elf[4].toInt()); assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU executes multi-module program and private imported ISR returns from critical`() {
        file("stdlib.luch", "pub enum Irq { SysTick = 15 } pub const EXTRA: u32 = 7;")
        file("hal/events.luch", "import stdlib; import state; #[isr(stdlib.Irq::SysTick)] fn tick() { @critical { state.bump(1); } }")
        val text = "import hal.events;\n" + source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn main() {
                basic_main();
                @write_volatile_i32(@addr_of(state.DATA[1].value), -123);
                if state.DATA[1].value != -123 { fail(0); }
                let before: i32 = state.count();
                @write_volatile_u32(0xE000ED04u32, 0x04000000u32);
                for (let i: u32 = 0; i < 1000000u32; i = i + 1) {
                    @critical { if state.count() == before + 1 { return; } }
                }
                fail(0);
            }
        """.trimIndent()
        val image = firmware(compile(text), FirmwareProfile.QEMU)
        val vectors = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
        assertNotEquals(vectors.getInt(2 * 4), vectors.getInt(15 * 4))
        qemu(image, 2, 0)
    }

    @Test fun `QEMU imported static index retains bounds error10`() {
        qemu(firmware(compile(source.replace("fn main()", "fn basic_main()") +
            "\nfn main() { bad(2); }"), FirmwareProfile.QEMU), 4, 10)
    }

    private fun firmware(ir: String, profile: FirmwareProfile): FirmwareResult.Success {
        val llvm = System.getenv("LUCH_LLVM_BIN"); assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN")
        val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }
    private fun qemu(image: FirmwareResult.Success, state: Int, error: Int) {
        val qemu = System.getenv("LUCH_QEMU"); assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val elf = temp.resolve("modules.elf"); val bin = temp.resolve("modules.bin")
        Files.write(elf, image.elf); Files.write(bin, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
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
