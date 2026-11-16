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

class FloatFirmwareTest {
    @TempDir lateinit var temp: Path

    private fun compile(source: String): CompileResult = Compiler.compileProgram("main.luch", source.toByteArray())
    private fun success(source: String): CompileResult.Success =
        assertInstanceOf(CompileResult.Success::class.java, compile(source))

    @Test fun `float literals and checked type rules`() {
        success("static a: float = 1_2.5e-1; fn f(x: float) -> float { return -x; } fn main() { let y: float = f(a); }")
        for (source in listOf(
            "fn main() { let x: double = 1.0; }",
            "fn main() { let x: float = 1; }",
            "fn main() { let x: float = 1.0 + 1; }",
            "fn main() { let x: float = 1.0 % 2.0; }",
            "fn main() { let x: float = 1.0 & 2.0; }",
            "fn main() { let x: float = 1e999; }",
            "fn main() { let x: float = 1 as float; }",
            "fn main() { let x: i32 = 1.0 as i32; }",
            "fn main() { let x: float = .5; }",
            "fn main() { let x: float = 1.; }"
        )) assertInstanceOf(CompileResult.Failure::class.java, compile(source), source)
    }

    @Test fun `FPU assembly contains hardware arithmetic and comparisons`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val source = """
            fn add(a: float, b: float) -> float { return a + b; }
            fn sub(a: float, b: float) -> float { return a - b; }
            fn mul(a: float, b: float) -> float { return a * b; }
            fn div(a: float, b: float) -> float { return a / b; }
            fn cmp(a: float, b: float) -> bool { return a != b; }
            fn main() {
                let a: float = add(1.0, 2.0);
                let b: float = sub(a, 2.0);
                let c: float = mul(b, 2.0);
                let d: float = div(c, 2.0);
                let result: bool = cmp(d, a);
            }
        """.trimIndent()
        val ir = temp.resolve("ops.ll")
        val assembly = temp.resolve("ops.s")
        Files.writeString(ir, success(source).llvmIr)
        val executable = Path.of(checkNotNull(llvm), if (System.getProperty("os.name").startsWith("Windows")) "clang.exe" else "clang")
        val args = listOf(executable.toString(), "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
            "-mfpu=fpv4-sp-d16", "-mfloat-abi=hard", "-O2", "-S", "-x", "ir", ir.toString(), "-o", assembly.toString())
        val process = ProcessBuilder(args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "clang timed out" }
        assertEquals(0, process.exitValue(), process.inputStream.bufferedReader().readText())
        val text = Files.readString(assembly).lowercase()
        for (instruction in listOf("vadd.f32", "vsub.f32", "vmul.f32", "vdiv.f32", "vcmp.f32"))
            assertTrue(text.contains(instruction), "Missing $instruction in ARM assembly")
        val built = FirmwareBuilder.build(success(source).llvmIr, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(llvm))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        assertEquals(1, image.elf[4].toInt(), "ELF32")
        assertEquals(40, image.elf[18].toInt(), "EM_ARM")
    }

    @Test fun `QEMU executes float values calls statics IEEE edge cases and rounding`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val source = """
            static initial: float = 1.5 + 0.5;
            static minus_zero: float = -0.0;
            static tiny: float = 1.0e-45;
            static nan_equal: bool = (0.0 / 0.0) == (0.0 / 0.0);
            static nan_unequal: bool = (0.0 / 0.0) != (0.0 / 0.0);
            fn fail() { let zero: i32 = 0; let result: i32 = 1 / zero; }
            fn id(x: float) -> float { return x; }
            fn calc(a: float, b: float) -> float { return ((a + b) * b - b) / b; }
            fn main() {
                if initial != 2.0 { fail(); }
                if nan_equal || !nan_unequal { fail(); }
                initial = calc(initial, 2.0);
                if initial != 3.0 { fail(); }
                let z: float = id(0.0);
                let nz: float = id(minus_zero);
                let pos_inf: float = id(1.0) / z;
                let neg_inf: float = id(1.0) / nz;
                let nan: float = z / z;
                if pos_inf <= 1.0e30 { fail(); }
                if neg_inf >= -1.0e30 { fail(); }
                if nan == nan { fail(); }
                if !(nan != nan) { fail(); }
                if nan < z || nan > z || nan <= z || nan >= z { fail(); }
                let smallest: float = id(tiny);
                if smallest <= z || smallest + smallest <= smallest { fail(); }
                let rounded: float = id(16777216.0) + id(1.0);
                if rounded != 16777216.0 { fail(); }
            }
        """.trimIndent()
        val built = FirmwareBuilder.build(success(source).llvmIr, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val elf = temp.resolve("float.elf")
        val binary = temp.resolve("float.bin")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val args = listOf("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2")
        val process = ProcessBuilder(args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "QEMU timed out" }
        assertEquals(0, process.exitValue(), process.inputStream.bufferedReader().readText())
    }
}
