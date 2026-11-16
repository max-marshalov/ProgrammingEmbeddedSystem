package luch.backend

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class ForLoopTest {
    @TempDir lateinit var temp: Path

    private fun compile(source: String): String = assertInstanceOf(
        CompileResult.Success::class.java, Compiler.compile("test.luch", source.toByteArray()), source,
    ).llvmIr

    @Test fun `all loop locals are allocated once in function entry`() {
        val ir = compile("""
            fn f(n: i32) -> i32 {
                for (let i: i32 = 0; i < n; i = i + 1) {
                    let local: i32 = i;
                    for (let j: i32 = 0; j < local; j = j + 1) { let nested: i32 = j; }
                }
                return n;
            }
        """.trimIndent())
        var label = ""
        var allocations = 0
        for (line in ir.lines()) {
            if (line.endsWith(":")) label = line.dropLast(1)
            if (line.contains(" = alloca ")) {
                allocations++
                assertEquals("entry", label, ir)
            }
        }
        assertEquals(5, allocations, ir)
    }

    @Test fun `critical exits restore masks before step break and return`() {
        val ir = compile("""
            fn continuing() { for (;;) { @critical { @critical { continue; } } } }
            fn breaking() { for (;;) { @critical { break; } } }
            fn inside() { @critical { for (;;) { break; } } }
            fn returning() -> u32 { for (;;) { @critical { @critical { return value(); } } } }
            fn value() -> u32 { return 7u32; }
        """.trimIndent())
        fun body(name: String) = ir.substringAfter("@luch_$name(").substringBefore("\n}")
        val continuing = body("continuing")
        val restores = Regex("msr primask").findAll(continuing).map { it.range.first }.toList()
        assertEquals(2, restores.size, continuing)
        assertTrue(restores.last() < continuing.indexOf("br label %for_step"), continuing)
        val breaking = body("breaking")
        assertTrue(breaking.indexOf("msr primask") < breaking.indexOf("br label %for_end"), breaking)
        val inside = body("inside")
        assertTrue(inside.indexOf("br label %for_end") < inside.indexOf("msr primask"), inside)
        val returning = body("returning")
        assertTrue(returning.indexOf("call i32 @luch_value()") < returning.indexOf("msr primask"), returning)
        assertTrue(returning.lastIndexOf("msr primask") < returning.indexOf("ret i32"), returning)
    }

    @Test fun `for behavior executes on host at O0`() = execute("-O0")
    @Test fun `for behavior executes on host at O2`() = execute("-O2")

    @Test fun `for critical control flow compiles for ARM at O0 and O2`() {
        val ir = compile("""
            fn f(n: i32) -> i32 {
                let sum: i32 = 0;
                @critical {
                    for (let i: i32 = 0; i < n; i = i + 1) {
                        @critical {
                            if i == 1 { continue; }
                            if i == 4 { break; }
                            if i == 3 { return sum; }
                        }
                        sum = sum + i;
                    }
                }
                return sum;
            }
        """.trimIndent())
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val clang = Path.of(checkNotNull(llvm)).resolve(
            "clang" + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else "",
        ).toString()
        val input = temp.resolve("for-arm.ll")
        Files.writeString(input, ir)
        for (level in listOf("-O0", "-O2")) {
            val obj = temp.resolve("for-arm${level.last()}.o")
            val result = command(clang, "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
                level, "-c", "-x", "ir", input.toString(), "-o", obj.toString())
            assertEquals(0, result.first, result.second)
            assertTrue(Files.size(obj) > 0)
        }
    }

    private fun execute(level: String) {
        val source = """
            static steps: i32 = 0;
            static conditions: i32 = 0;
            static starts: i32 = 0;
            fn start() { starts = starts + 1; }
            fn advance() { steps = steps + 1; }
            fn ready() -> bool { conditions = conditions + 1; return steps < 4; }
            fn normal() -> i32 {
                let sum: i32 = 0;
                for (let i: i32 = 0; i < 5; i = i + 1) { sum = sum + i; }
                return sum;
            }
            fn shadow() -> i32 {
                let i: i32 = 8;
                let sum: i32 = 0;
                for (let i: i32 = i - 8; i < 3; i = i + 1) {
                    sum = sum + i;
                    let i: bool = true;
                }
                return i * 10 + sum;
            }
            fn continuing() -> i32 {
                steps = 0; conditions = 0; starts = 0;
                let sum: i32 = 0;
                for (start(); ready(); advance()) {
                    if steps == 1 { continue; }
                    sum = sum + steps;
                }
                return sum * 100 + conditions * 10 + starts;
            }
            fn breaking() -> i32 {
                steps = 0;
                for (;;advance()) { break; }
                return steps;
            }
            fn returning() -> i32 {
                steps = 0;
                for (;;advance()) { return 9; }
            }
            fn after_return() -> i32 { let result: i32 = returning(); return result * 10 + steps; }
            fn false_condition() -> i32 {
                steps = 0; starts = 0;
                for (start(); false; advance()) { steps = 100; }
                return starts * 10 + steps;
            }
            fn assignment_init() -> i32 {
                let i: i32 = 99; let sum: i32 = 0;
                for (i = 0; i < 3; i = i + 1) { sum = sum + i; }
                return sum * 10 + i;
            }
            fn empty_parts() -> i32 {
                let i: i32 = 0;
                for (;;) { i = i + 1; if i < 3 { continue; } break; }
                for (; i < 5;) { i = i + 1; }
                return i;
            }
            fn nested() -> i32 {
                let sum: i32 = 0;
                for (let i: i32 = 0; i < 3; i = i + 1) {
                    for (let j: i32 = 0; j < 4; j = j + 1) {
                        if j == 1 { continue; }
                        if j == 3 { break; }
                        sum = sum + 1;
                    }
                    let k: i32 = 0;
                    while k < 3 { k = k + 1; if k == 1 { continue; } break; }
                    if k != 2 { return -1; }
                }
                let n: i32 = 0;
                while n < 2 { for (;;) { break; } n = n + 1; }
                return sum * 10 + n;
            }
            fn logical_condition() -> i32 {
                let i: i32 = 0; let sum: i32 = 0;
                for (; i < 3 && (i == 0 || 6 / i > 0); i = i + 1) { sum = sum + i; }
                return sum;
            }
            fn dead_step() -> i32 { for (;;) { return 4; } }
        """.trimIndent()
        val llvmIr = compile(source)
        assumeTrue(runCatching { command("clang", "--version").first == 0 }.getOrDefault(false), "clang is unavailable")
        val module = temp.resolve("for.ll")
        val harness = temp.resolve("for.c")
        Files.writeString(module, llvmIr)
        Files.writeString(harness, """
            #include <stdint.h>
            #include <stdlib.h>
            int32_t luch_normal(void), luch_shadow(void), luch_continuing(void), luch_breaking(void);
            int32_t luch_after_return(void), luch_false_condition(void), luch_assignment_init(void);
            int32_t luch_empty_parts(void), luch_nested(void), luch_logical_condition(void), luch_dead_step(void);
            void __luch_runtime_error(int code) { exit(40 + code); }
            int main(void) {
                if (luch_normal() != 10) return 1;
                if (luch_shadow() != 83) return 2;
                if (luch_continuing() != 551) return 3;
                if (luch_breaking() != 0) return 4;
                if (luch_after_return() != 90) return 5;
                if (luch_false_condition() != 10) return 6;
                if (luch_assignment_init() != 33) return 7;
                if (luch_empty_parts() != 5) return 8;
                if (luch_nested() != 62) return 9;
                if (luch_logical_condition() != 3 || luch_dead_step() != 4) return 10;
                return 0;
            }
        """.trimIndent())
        val executable = temp.resolve("for${level.last()}.exe")
        val built = command("clang", level, module.toString(), harness.toString(), "-o", executable.toString())
        assertEquals(0, built.first, built.second)
        val ran = command(executable.toString())
        assertEquals(0, ran.first, ran.second)
    }

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            fail<Unit>("Command timed out: ${args[0]}")
        }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
