package luch.backend

import luch.checker.CheckResult
import luch.checker.Checker
import luch.frontend.Frontend
import luch.frontend.ParseResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class LlvmEmitterTest {
    @TempDir lateinit var temp: Path

    private fun ir(source: String): String {
        val parsed = Frontend.parse("test.luch", source.toByteArray())
        check(parsed is ParseResult.Success) { parsed.toString() }
        val checked = Checker.check(parsed.program)
        check(checked is CheckResult.Success) { checked.toString() }
        return LlvmEmitter.emit(checked.checked)
    }

    @Test fun `scalar programs produce executable LLVM with expected control and arithmetic`() {
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang is unavailable")
        val source = """
            fn fact(n: i32) -> i32 {
                if n <= 1 { return 1; }
                return n * fact(n - 1);
            }
            fn sum(n: i32) -> i32 {
                let i: i32 = 0;
                let result: i32 = 0;
                while i < n {
                    i = i + 1;
                    if i == 3 { continue; }
                    if i == 6 { break; }
                    let result: i32 = result + i;
                    result;
                }
                return i;
            }
            fn shadow(n: i32) -> i32 {
                let x: i32 = n;
                { let x: i32 = x + 1; x = x + 1; }
                return x;
            }
            fn div8(a: i8, b: i8) -> i8 { return a / b; }
            fn rem8(a: i8, b: i8) -> i8 { return a % b; }
            fn div16(a: i16, b: i16) -> i16 { return a / b; }
            fn rem16(a: i16, b: i16) -> i16 { return a % b; }
            fn div32(a: i32, b: i32) -> i32 { return a / b; }
            fn rem32(a: i32, b: i32) -> i32 { return a % b; }
            fn udiv32(a: u32, b: u32) -> u32 { return a / b; }
            fn urem32(a: u32, b: u32) -> u32 { return a % b; }
            fn right(a: i8, b: i32) -> i8 { return a >> b; }
            fn left(a: u8, b: u32) -> u8 { return a << b; }
            fn saturate(a: i8, b: i8) -> i8 { return a +| b; }
            fn lower(a: u8, b: u8) -> u8 { return a -| b; }
            fn sc(a: bool, b: i32) -> bool { return a && 1 / b > 0; }
            fn wide(a: i8) -> u32 { return a as u32; }
            fn minimum() -> i8 { return -128i8; }
            fn runtime_error() {}
        """.trimIndent()
        val c = """
            #include <stdint.h>
            #include <stdlib.h>
            int32_t luch_fact(int32_t); int32_t luch_sum(int32_t); int32_t luch_shadow(int32_t);
            int8_t luch_div8(int8_t,int8_t); int8_t luch_rem8(int8_t,int8_t);
            int16_t luch_div16(int16_t,int16_t); int16_t luch_rem16(int16_t,int16_t);
            int32_t luch_div32(int32_t,int32_t); int32_t luch_rem32(int32_t,int32_t);
            uint32_t luch_udiv32(uint32_t,uint32_t); uint32_t luch_urem32(uint32_t,uint32_t);
            int8_t luch_right(int8_t,int32_t); uint8_t luch_left(uint8_t,uint32_t);
            int8_t luch_saturate(int8_t,int8_t); uint8_t luch_lower(uint8_t,uint8_t);
            uint8_t luch_sc(uint8_t,int32_t); uint32_t luch_wide(int8_t); int8_t luch_minimum(void);
            void __luch_runtime_error(int code) { exit(code + 40); }
            int main(int argc, char **argv) {
                if (argc > 1 && argv[1][0] == 'd') { luch_div8(1, 0); return 99; }
                if (argc > 1 && argv[1][0] == 's') { luch_right(1, -1); return 99; }
                if (luch_fact(5) != 120 || luch_sum(10) != 6 || luch_shadow(7) != 7) return 1;
                if (luch_div8(-128,-1) != -128 || luch_div8(-7,3) != -2 || luch_rem8(-7,3) != -1) return 2;
                if (luch_div16(INT16_MIN,-1) != INT16_MIN || luch_rem16(INT16_MIN,-1) != 0) return 7;
                if (luch_div32(INT32_MIN,-1) != INT32_MIN || luch_rem32(INT32_MIN,-1) != 0) return 8;
                if (luch_div32(-7,3) != -2 || luch_rem32(-7,3) != -1) return 9;
                if (luch_udiv32(UINT32_MAX,2) != UINT32_C(2147483647) || luch_urem32(UINT32_MAX,2) != 1) return 10;
                if (luch_right(-10,2) != -3 || luch_right(-1,100) != -1 || luch_left(1,100) != 0) return 3;
                if (luch_saturate(127,1) != 127 || luch_lower(0,1) != 0) return 4;
                if (luch_sc(0,0) != 0 || luch_sc(1,1) != 1) return 5;
                if (luch_wide(-1) != UINT32_MAX || luch_minimum() != -128) return 6;
                return 0;
            }
        """.trimIndent()
        val module = temp.resolve("test.ll")
        val harness = temp.resolve("harness.c")
        Files.writeString(module, ir(source))
        Files.writeString(harness, c)
        for (opt in listOf("-O0", "-O2")) {
            val executable = temp.resolve("program${opt.last()}.exe")
            val compile = command("clang", opt, module.toString(), harness.toString(), "-o", executable.toString())
            assertEquals(0, compile.first, compile.second)
            assertEquals(0, command(executable.toString()).first, "Program output: ${compile.second}")
            assertEquals(41, command(executable.toString(), "d").first)
            assertEquals(42, command(executable.toString(), "s").first)
        }
    }

    @Test fun `generated boolean operations preserve short circuit control flow`() {
        val ir = ir("fn f(a: bool, b: bool) -> bool { return a || b && a; }")
        assertTrue(ir.contains("phi i8"))
        assertTrue(ir.contains("br i1"))
    }

    @Test fun `constant conditions select one branch at compile time`() {
        val ir = ir("""
            const FLAG: bool = false;
            fn f() -> i32 {
                if FLAG { return 1; } else { return 2; }
            }
        """)
        assertTrue(ir.contains("ret i32 2"))
        assertTrue(!ir.contains("ret i32 1"))
        assertTrue(!ir.contains("br i1"))
    }

    @Test fun `constant operations are folded using language overflow rules`() {
        val ir = ir("fn f() -> u8 { return 255u8 + 1u8; }")
        assertTrue(ir.contains("ret i8 0"))
        assertTrue(!ir.contains(" = add "))
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
