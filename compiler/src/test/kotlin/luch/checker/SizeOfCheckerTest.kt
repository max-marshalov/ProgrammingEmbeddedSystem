package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SizeOfCheckerTest {
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("size.luch", source.toByteArray()), source).llvmIr
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java,
            Compiler.compile("size.luch", source.toByteArray()), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
    }

    @Test fun `sizes existing scalar and enum representations and result is u32`() {
        for ((type, size) in listOf("i8" to 1, "u8" to 1, "bool" to 1, "i16" to 2,
            "u16" to 2, "i32" to 4, "u32" to 4, "float" to 4, "E" to 1)) {
            val ir = ok("enum E { A } fn f(value: $type) -> u32 { return @size_of(value); }")
            assertTrue(ir.contains("ret i32 $size"), ir)
            assertFalse(ir.contains(" = load "), ir)
        }
        ok("fn f(v: u8) -> bool { return @size_of(v) == 1; }")
        bad("fn f(v: u32) -> i32 { return @size_of(v); }", "TYPE_MISMATCH")
        bad("fn f(v: u32) { let size: u8 = @size_of(v); }", "TYPE_MISMATCH")
    }

    @Test fun `sizes nested arrays structs fields and padded array stride`() {
        val ir = ok("""
            struct S { a: i32, b: u8 }
            struct Mixed { head: u8, entries: S[2], tail: u16 }
            fn s(v: S) -> u32 { return @size_of(v); }
            fn mixed(v: Mixed) -> u32 { return @size_of(v); }
            fn array(v: Mixed[2][3]) -> u32 { return @size_of(v); }
            fn row(v: Mixed[2][3], i: u8) -> u32 { return @size_of(v[i]); }
            fn field(v: Mixed, i: i16) -> u32 { return @size_of((v.entries[i]).b); }
        """.trimIndent())
        for (size in listOf(8, 24, 144, 72, 1)) assertTrue(ir.contains("ret i32 $size"), ir)
        assertFalse(ir.contains(" = load "), ir)
        assertFalse(ir.contains("getelementptr"), ir)
        assertFalse(ir.contains("call void @__luch_runtime_error"), ir)
    }

    @Test fun `requires exactly one real lvalue including root category`() {
        val prefix = "struct S { a: i32, items: u8[2] } const C: S = S { a: 1, items: [0; 2] }; fn make() -> S { return C; } "
        for (operand in listOf("1", "true", "1.5", "[1, 2]", "S { a: 1, items: [0; 2] }",
            "make()", "make().a", "make().items[0]", "C", "C.a", "(C).items[0]", "S::A"))
            bad(prefix + "fn f() { @size_of($operand); }", "INVALID_LVALUE")
        bad("fn f() { @size_of(); }", "WRONG_ARGUMENT_COUNT")
        bad("fn f(a: i32) { @size_of(a, a); }", "WRONG_ARGUMENT_COUNT")
        bad("fn f() { @size_of(unknown); }", "UNKNOWN_NAME")
        bad(prefix + "fn f(s: S) { @size_of(s.missing); }", "UNKNOWN_FIELD")
    }

    @Test fun `static layout queries are constant expressions with forward references`() {
        val ir = ok("""
            const SIZE: u32 = @size_of(OBJECT);
            static COPY: u32 = SIZE;
            static OBJECT: S = S { x: [0; N], y: 1 };
            const N: u32 = 2u32;
            struct S { x: u8[N], y: u32 }
            static SELF: u32 = @size_of(SELF);
            fn f() -> u32 {
                let data: u8[SIZE] = [0; SIZE];
                switch @size_of(data) { SIZE => { return COPY; } _ => {} }
            }
        """.trimIndent())
        assertTrue(ir.contains("@luch.static.COPY = internal global i32 8"), ir)
        assertTrue(ir.contains("@luch.static.SELF = internal global i32 4"), ir)
        bad("const N: u32 = @size_of(A); static A: u8[N] = [0; N];", "CYCLIC_CONSTANT")
        bad("struct S { a: u8[N] } const N: u32 = @size_of(A); static A: S = S { a: [0; N] };", "CYCLIC_CONSTANT")
        bad("static A: u8[4294967295u32][2] = [[0; 2]; 4294967295u32]; const N: u32 = @size_of(A);", "LITERAL_OUT_OF_RANGE")
    }

    @Test fun `local shadowing changes the queried type without making const an lvalue`() {
        val ir = ok("""
            const A: i32 = 3;
            fn f(v: i32) -> u32 {
                let v: u8[3] = [0; 3];
                let A: u16 = 0;
                let data: u8[@size_of(v)] = [0; 3];
                return @size_of(A) + @size_of(data);
            }
        """.trimIndent())
        assertTrue(ir.contains("ret i32 5"), ir)
        bad("const A: i32 = 3; fn f() { @size_of(A); }", "INVALID_LVALUE")
    }

    @Test fun `unevaluated indices remain statically checked but need no runtime access`() {
        val ir = ok("""
            static A: i32[2] = [0; 2];
            fn next() -> i32 { return -1; }
            const N: u32 = @size_of(A[next()]);
            fn f(i: i32) -> u32 { return @size_of(A[i]); }
            fn g() -> u32 { return @size_of(A[@read_volatile_i32(0x40000000u32)]); }
        """.trimIndent())
        assertFalse(ir.contains("call i32 @luch_next"), ir)
        assertFalse(ir.contains("load volatile"), ir)
        assertFalse(ir.contains("getelementptr"), ir)
        bad("fn f(a: i32[2]) { @size_of(a[-1]); }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f(a: i32[2]) { @size_of(a[true]); }", "INVALID_INDEX_TYPE")
        bad("fn f(a: i32[2]) { @size_of(a[1 / 0]); }", "DIVISION_BY_ZERO")
    }

    @Test fun `atomic storage layout does not permit an ordinary atomic value read`() {
        val ir = ok("static A: atomic_u32 = 0u32; const N: u32 = @size_of(A); fn f() -> u32 { return @size_of((A)) + N; }")
        assertTrue(ir.contains("ret i32 8"), ir)
        assertFalse(ir.contains("load atomic"), ir)
        bad("static A: atomic_u32 = 0u32; fn f() { @size_of(A); let v: u32 = A; }", "ATOMIC_ACCESS")
    }
}
