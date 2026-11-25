package luch.checker

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ConstCheckerTest {
    @TempDir lateinit var temp: Path
    private fun accepts(source: String): String = assertInstanceOf(
        CompileResult.Success::class.java, Compiler.compile("test.luch", source.toByteArray()), source,
    ).llvmIr

    private fun rejects(source: String, code: String, token: String? = null) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("test.luch", source.toByteArray()), source)
        val diagnostic = result.diagnostics.firstOrNull { it.code == code }
        assertNotNull(diagnostic, "$source: $result")
        if (token != null) {
            val span = diagnostic!!.span
            assertEquals(token, String(source.toByteArray().copyOfRange(span.start, span.end), Charsets.UTF_8))
        }
    }

    @Test fun `folds all available scalar types with range and operator rules`() {
        val ir = accepts("""
            const A: i8 = -128i8;
            const B: i16 = -32768i16;
            const C: i32 = -2147483648i32;
            const D: u8 = 255u8 + 1u8;
            const E: u16 = 65535u16;
            const F: u32 = 4294967295u32;
            const G: bool = true && !false;
            const H: float = 1.5 * 2.0;
            const SAT: i8 = 127i8 +| 1i8;
            const LOW: u8 = 0u8 -| 1u8;
            const REM: i32 = -7 % 3;
            const CAST: u32 = A as u32;
            const BOOL_CAST: u16 = G as u16;
            const SHIFT: u8 = (1u8 << 3u32) | 2u8;
            const BITS: u8 = ~0u8 ^ 1u8;
            const EQ: bool = D == 0u8 || false;
            fn a() -> i8 { return A; } fn b() -> i16 { return B; }
            fn c() -> i32 { return C; } fn d() -> u8 { return D; }
            fn e() -> u16 { return E; } fn f() -> u32 { return F; }
            fn g() -> bool { return G; } fn h() -> float { return H; }
            fn sat() -> i8 { return SAT; } fn low() -> u8 { return LOW; }
            fn rem() -> i32 { return REM; } fn cast() -> u32 { return CAST; }
            fn boolcast() -> u16 { return BOOL_CAST; }
            fn shift() -> u8 { return SHIFT; } fn bits() -> u8 { return BITS; }
            fn eq() -> bool { return EQ; }
        """.trimIndent())
        for (expected in listOf("ret i8 -128", "ret i16 -32768", "ret i32 -2147483648",
            "ret i8 0", "ret i16 65535", "ret i32 4294967295", "ret i8 1",
            "ret float bitcast", "ret i8 127", "ret i32 -1", "ret i32 4294967168",
            "ret i16 1", "ret i8 10", "ret i8 254")) assertTrue(ir.contains(expected), "$expected\n$ir")
        assertFalse(ir.contains(" = internal global"), ir)
        assertFalse(ir.contains(" = load "), ir)
    }

    @Test fun `resolves forward references shared dependencies and static initializers`() {
        val ir = accepts("""
            static VALUE: u32 = TOP;
            const TOP: u32 = LEFT + RIGHT;
            const LEFT: u32 = BASE + 1u32;
            const RIGHT: u32 = BASE + 2u32;
            const BASE: u32 = 10u32;
            fn f() -> u32 { return TOP; }
        """.trimIndent())
        assertTrue(ir.contains("@luch.static.VALUE = internal global i32 23"), ir)
        assertTrue(ir.contains("ret i32 23"), ir)
        val declarations = (0 until 1200).joinToString("\n") { i ->
            "const C$i: u32 = ${if (i == 1199) "7u32" else "C${i + 1}"};"
        }
        assertTrue(accepts("$declarations\nfn f() -> u32 { return C0; }").contains("ret i32 7"))
    }

    @Test fun `rejects cycles even in unused declarations and reports reference span`() {
        rejects("const A: u8 = A;", "CYCLIC_CONSTANT", "A")
        rejects("const A: u8 = B; const B: u8 = C; const C: u8 = A;", "CYCLIC_CONSTANT", "A")
        rejects("const OK: u8 = 1; const A: u8 = B; const B: u8 = A; fn f() -> u8 { return OK; }",
            "CYCLIC_CONSTANT")
    }

    @Test fun `rejects invalid ranges types casts and constant arithmetic`() {
        for ((source, code) in listOf(
            "const A: i8 = 128i8;" to "LITERAL_OUT_OF_RANGE",
            "const A: u8 = 256;" to "LITERAL_OUT_OF_RANGE",
            "const A: bool = 1;" to "TYPE_MISMATCH",
            "const A: i32 = 1u8;" to "TYPE_MISMATCH",
            "const A: u8 = 1u8 + 1u16;" to "TYPE_MISMATCH",
            "const A: i32 = B; const B: i32 = true;" to "TYPE_MISMATCH",
            "const A: bool = false && 1;" to "TYPE_MISMATCH",
            "const A: i8 = -1u8;" to "INVALID_OPERATOR",
            "const A: bool = 1 as bool;" to "INVALID_OPERATOR",
            "const A: float = 1.0 + 1;" to "TYPE_MISMATCH",
            "const A: float = 1.0 as i32;" to "INVALID_OPERATOR",
            "const ZERO: i32 = 0; const A: i32 = 1 / ZERO;" to "DIVISION_BY_ZERO",
            "const ZERO: i32 = 0; fn f(x: i32) -> i32 { return x % ZERO; }" to "DIVISION_BY_ZERO",
            "const N: i32 = 8; const A: u8 = 1u8 << N;" to "INVALID_CONSTANT_SHIFT",
            "const N: i32 = -1; fn f(x: u8) -> u8 { return x >> N; }" to "INVALID_CONSTANT_SHIFT",
        )) rejects(source, code)
    }

    @Test fun `rejects all forbidden initializer forms and checks names`() {
        for ((source, code) in listOf(
            "static S: u32 = 1u32; const A: u32 = S;" to "NON_CONSTANT_INITIALIZER",
            "const A: u32 = f(); fn f() -> u32 { return 1u32; }" to "NON_CONSTANT_INITIALIZER",
            "const A: u32 = @read_volatile_u32(0x20000000);" to "NON_CONSTANT_INITIALIZER",
            "const A: bool = false && f(); fn f() -> bool { return true; }" to "NON_CONSTANT_INITIALIZER",
            "static S: bool = true; const A: bool = true || S;" to "NON_CONSTANT_INITIALIZER",
            "const A: i32 = missing;" to "UNKNOWN_NAME",
            "const A: u8 = 1; const A: u8 = 2;" to "DUPLICATE_CONSTANT",
            "fn A() {} const A: u8 = 1;" to "DUPLICATE_MODULE_NAME",
            "const A: u8 = 1; static A: u8 = 2;" to "DUPLICATE_MODULE_NAME",
            "static A: u8 = 2; const A: u8 = 1;" to "DUPLICATE_MODULE_NAME",
        )) rejects(source, code)
        Files.writeString(temp.resolve("data.luch"), "pub const C: u8 = 1;")
        val imported = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile(
            temp.resolve("test.luch").toString(),
            "import data as A; const A: u8 = 1;".toByteArray(),
        ))
        assertTrue(imported.diagnostics.any { it.code == "DUPLICATE_MODULE_NAME" }, imported.toString())
    }

    @Test fun `constants are immutable rvalues but local bindings can shadow them`() {
        rejects("const A: i32 = 1; fn f() { A = 2; }", "ASSIGN_TO_CONSTANT", "A")
        rejects("const A: i32 = 1; fn f() { for (;;A = 2) { break; } }", "ASSIGN_TO_CONSTANT", "A")
        rejects("const A: i32 = 1; fn f() { A(); }", "UNKNOWN_FUNCTION", "A")
        accepts("const A: i32 = 1; fn f(A: bool) { A = false; }")
        accepts("const A: i32 = 1; fn f() { let A: i32 = A + 1; A = 3; { let A: bool = true; A = false; } }")
        accepts("const A: i32 = 1; fn f() { for (let A: i32 = A; A < 3; A = A + 1) {} }")
        rejects("const A: i32 = 1; fn f() { { let A: i32 = 2; A = 3; } A = 4; }", "ASSIGN_TO_CONSTANT")
        accepts("const FOREVER: bool = true; fn f() -> u32 { for (;FOREVER;) {} }")
        rejects("const STOP: bool = false; fn f() -> u32 { while STOP { return 1u32; } }", "MISSING_RETURN")
        rejects("const ADDRESS: u32 = 3; fn f() { @read_volatile_u32(ADDRESS); }", "UNALIGNED_ADDRESS", "ADDRESS")
    }

    @Test fun `general stdlib import checks additional constants instead of ignoring them`() {
        Files.writeString(temp.resolve("stdlib.luch"), "pub enum Irq { SysTick = 15u8 } const EXTRA: u8 = 256;")
        val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile(
            temp.resolve("main.luch").toString(), "import stdlib; fn main() {}".toByteArray()))
        assertTrue(result.diagnostics.any { it.code == "LITERAL_OUT_OF_RANGE" }, result.toString())
    }
}
