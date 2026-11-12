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

class SizeOfExecutionTest {
    @TempDir lateinit var temp: Path
    private val source = """
        struct S { a: i32, b: u8 }
        struct Mixed { head: bool, row: S[2], tail: u16 }
        struct Deep { matrix: Mixed[2][3], guard: u8 }
        struct FloatRecord { head: bool, value: float, tail: u8 }
        enum E { A, B }
        static OBJECT: Deep = Deep { matrix: [[Mixed { head: false, row: [S { a: 0, b: 0 }; 2], tail: 0 }; 3]; 2], guard: 0 };
        static I8: i8 = 0; static U8: u8 = 0; static I16: i16 = 0; static U16: u16 = 0;
        static I32: i32 = 0; static U32: u32 = 0; static BOOL: bool = false; static FLOAT: float = 0.0;
        static ENUM: E = E::A;
        static F: FloatRecord = FloatRecord { head: false, value: 0.0, tail: 0 };
        static WORD: atomic_u32 = 0u32;
        static CALLS: u32 = 0u32;
        const TOTAL: u32 = @size_of(OBJECT);
        static FROM_CONST: u32 = TOTAL;
        fn i8_size() -> u32 { return @size_of(I8); }
        fn u8_size() -> u32 { return @size_of(U8); }
        fn i16_size() -> u32 { return @size_of(I16); }
        fn u16_size() -> u32 { return @size_of(U16); }
        fn i32_size() -> u32 { return @size_of(I32); }
        fn u32_size() -> u32 { return @size_of(U32); }
        fn bool_size() -> u32 { return @size_of(BOOL); }
        fn float_size() -> u32 { return @size_of(FLOAT); }
        fn enum_size() -> u32 { return @size_of(ENUM); }
        fn word_size() -> u32 { return @size_of(WORD); }
        fn s_size() -> u32 { return @size_of(OBJECT.matrix[0][0].row[0]); }
        fn mixed_size() -> u32 { return @size_of(OBJECT.matrix[0][0]); }
        fn row_size() -> u32 { return @size_of(OBJECT.matrix[0]); }
        fn matrix_size() -> u32 { return @size_of(OBJECT.matrix); }
        fn deep_size() -> u32 { return @size_of(OBJECT); }
        fn float_record_size() -> u32 { return @size_of(F); }
        fn next() -> i32 { CALLS = CALLS + 1u32; return -1; }
        fn dynamic_size(i: i32) -> u32 { return @size_of(OBJECT.matrix[i][next()].tail); }
        fn volatile_size() -> u32 { return @size_of(OBJECT.matrix[@read_volatile_i32(0xDEAD0000u32)]); }
        fn llvm_deep_size() -> u32 { return 0u32; }
        fn fail(zero: i32) { let n: i32 = 1 / zero; }
        fn main() {
            if i8_size() != 1u32 || u8_size() != 1u32 || bool_size() != 1u32 || enum_size() != 1u32 { fail(0); }
            if i16_size() != 2u32 || u16_size() != 2u32 { fail(0); }
            if i32_size() != 4u32 || u32_size() != 4u32 || float_size() != 4u32 || word_size() != 4u32 { fail(0); }
            if s_size() != 8u32 || mixed_size() != 24u32 || row_size() != 72u32 || matrix_size() != 144u32 { fail(0); }
            if deep_size() != 148u32 || float_record_size() != 12u32 || llvm_deep_size() != TOTAL || FROM_CONST != TOTAL { fail(0); }
            if dynamic_size(-1) != 2u32 || volatile_size() != 72u32 || CALLS != 0u32 { fail(0); }
            let bytes: u8[@size_of(OBJECT.matrix)] = [0; 144];
            if @size_of(bytes) != 144 { fail(0); }
        }
    """.trimIndent()

    // Luch enum is explicitly one byte; C's native enum ABI is intentionally not used.
    private val cTypes = """
        typedef struct { int32_t a; uint8_t b; } S;
        typedef struct { _Bool head; S row[2]; uint16_t tail; } Mixed;
        typedef struct { Mixed matrix[2][3]; uint8_t guard; } Deep;
        typedef struct { _Bool head; float value; uint8_t tail; } FloatRecord;
    """.trimIndent()
    private fun compile(text: String = source): String {
        val ir = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compileProgram("main.luch", text.toByteArray()), text).llvmIr
        val pattern = Regex("(?ms)^define i32 @luch_llvm_deep_size\\(\\) \\{.*?^}\\s*")
        assertEquals(1, pattern.findAll(ir).count())
        return pattern.replace(ir, "define i32 @luch_llvm_deep_size() {\nentry:\n  %end = getelementptr %luch.struct.Deep, ptr null, i32 1\n  %size = ptrtoint ptr %end to i32\n  ret i32 %size\n}\n\n")
    }

    @Test fun `size queries match C and LLVM on host O0`() = host("-O0")
    @Test fun `size queries match C and LLVM on host O2`() = host("-O2")
    private fun host(level: String) {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang unavailable")
        val ir = temp.resolve("size.ll"); Files.writeString(ir, compile())
        val harness = temp.resolve("harness.c")
        val queries = linkedMapOf("i8" to "int8_t", "u8" to "uint8_t", "i16" to "int16_t", "u16" to "uint16_t",
            "i32" to "int32_t", "u32" to "uint32_t", "bool" to "_Bool", "float" to "float", "enum" to "uint8_t",
            "word" to "uint32_t", "s" to "S", "mixed" to "Mixed", "row" to "Mixed[3]", "matrix" to "Mixed[2][3]",
            "deep" to "Deep", "float_record" to "FloatRecord")
        val declarations = queries.keys.joinToString("\n") { "uint32_t luch_${it}_size(void);" }
        val checks = queries.entries.mapIndexed { index, entry ->
            "if (luch_${entry.key}_size() != sizeof(${entry.value})) return ${index + 1};"
        }.joinToString("\n")
        Files.writeString(harness, "#include <stdint.h>\n#include <stdlib.h>\n$cTypes\n$declarations\n" +
            "void luch_main(void); void __luch_runtime_error(int n) { exit(100+n); }\nint main(void) {\n$checks\nluch_main(); return 0; }\n")
        val executable = temp.resolve("size.exe")
        val built = command("clang", level, ir.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        val result = command(executable.toString()); assertEquals(0, result.first, result.second)
    }

    @Test fun `folding emits immediate sizes without operand accesses or index calls`() {
        val ir = compile()
        for (name in listOf("dynamic_size", "volatile_size", "deep_size", "word_size", "matrix_size")) {
            val body = Regex("(?ms)^define i32 @luch_$name\\([^)]*\\) \\{.*?^}").find(ir)!!.value
            assertFalse(body.contains("getelementptr"), body)
            assertFalse(body.contains(" = load "), body)
            assertFalse(body.contains("call "), body)
        }
        assertTrue(ir.contains("@luch.static.FROM_CONST = internal global i32 148"), ir)
    }

    @Test fun `size queries build as ARM flash ELF and BIN`() {
        val image = firmware(compile(), FirmwareProfile.FLASH, Path.of("runtime"))
        assertEquals(1, image.elf[4].toInt()); assertEquals(40, image.elf[18].toInt())
        assertTrue(image.binary.size > 8)
    }

    @Test fun `QEMU sizes match ARM C and LLVM and do not execute operand paths`() {
        val text = source.replace("fn main()", "fn basic_main()") + "\n" + """
            fn c_deep_size() -> u32 { return 0u32; }
            fn c_float_record_size() -> u32 { return 0u32; }
            fn probe() -> u32 { return 0u32; }
            fn critical_size() -> u32 { @critical { return @size_of(OBJECT.matrix[next()]); } }
            fn main() {
                basic_main();
                if c_deep_size() != deep_size() || c_float_record_size() != float_record_size() { fail(0); }
                if critical_size() != 72u32 || CALLS != 0u32 || probe() != 0u32 { fail(0); }
            }
        """.trimIndent()
        var ir = compile(text)
        for (name in listOf("c_deep_size", "c_float_record_size", "probe")) {
            val pattern = Regex("(?ms)^define i32 @luch_$name\\(\\) \\{.*?^}\\s*")
            assertEquals(1, pattern.findAll(ir).count())
            ir = pattern.replace(ir, "declare i32 @luch_$name()\n\n")
        }
        val qemu = System.getenv("LUCH_QEMU"); assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU")
        val runtime = temp.resolve("runtime"); Files.createDirectory(runtime)
        for (file in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", file), runtime.resolve(file))
        Files.writeString(runtime.resolve("startup.c"), Files.readString(Path.of("runtime/startup.c")) + "\n$cTypes\n" +
            "uint32_t luch_c_deep_size(void) { return sizeof(Deep); }\nuint32_t luch_c_float_record_size(void) { return sizeof(FloatRecord); }\n" +
            "uint32_t luch_probe(void) { uint32_t mask; __asm__ volatile (\"mrs %0, primask\" : \"=r\" (mask) :: \"memory\"); return mask; }\n")
        val image = firmware(ir, FirmwareProfile.QEMU, runtime)
        val elf = temp.resolve("size.elf"); val binary = temp.resolve("size.bin")
        Files.write(elf, image.elf); Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2", "--error", "0")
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
