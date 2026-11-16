package luch.checker

import luch.Compiler
import luch.CompileResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ArrayCheckerTest {
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("a.luch", source.toByteArray()), source)
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("a.luch", source.toByteArray()), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
        assertTrue(result.diagnostics.all { it.span.start >= 0 && it.span.end <= source.toByteArray().size })
    }

    @Test fun `accepts const sizes forward references nested arrays and available elements`() {
        ok("const A: u8[N][M] = [[7; M]; N]; const N: u32 = 2u32; const M: i32 = 3; static B: u8[N][M] = A; fn f() { let a: u8[2][3] = B; a[0] = [1, 2, 3]; a[1][2] = 255; B = a; }")
        ok("enum E { A, B } const X: E[2] = [E::A, E::B]; fn f(a: bool[1], b: float[2]) -> E[2] { a[0] = false; b[1] = 2.5; return X; }")
        ok("fn f() -> u8 { return [1u8, 2u8][1]; }")
        ok("const N: u32 = @len(A); const A: u8[2] = [0; 2]; fn f() { let a: i32[N] = [1; N]; }")
        ok("const N: u32 = @len(A); static A: u8[M] = [0; M]; const M: u32 = 2u32; fn f(a: i32[N]) {}")
        ok("const N: u8 = 1u8; fn f() { let a: i32[N + 1] = [0; 2]; }")
    }

    @Test fun `rejects zero negative noninteger nonconstant and oversized dimensions`() {
        for (length in listOf("0", "-1", "true", "1.0", "n", "g()"))
            bad("fn g() -> i32 { return 2; } fn f(n: i32) { let a: i32[$length] = [0; 2]; }", "INVALID_ARRAY_SIZE")
        bad("const N: u8 = 255u8; fn f() { let a: i32[N + 1] = [0; 1]; }", "INVALID_ARRAY_SIZE")
        bad("fn f(a: i32[4294967295u32]) {}", "INVALID_ARRAY_SIZE")
        bad("static N: i32 = 2; fn f(a: i32[N]) {}", "INVALID_ARRAY_SIZE")
        bad("const N: i32 = 2; fn f() { let N: i32 = 3; let a: i32[N] = [0; 2]; }", "INVALID_ARRAY_SIZE")
    }

    @Test fun `checks exact constructor shape element types and contextual inference`() {
        for (value in listOf("[]", "[1]", "[1, 2, 3]", "[1; 3]"))
            bad("fn f() { let a: i32[2] = $value; }", "INVALID_ARRAY_SHAPE")
        bad("fn f() { let a: u8[2] = [256, 0]; }", "LITERAL_OUT_OF_RANGE")
        bad("fn f() { let a: u8[2] = [1i32, 2u8]; }", "TYPE_MISMATCH")
        bad("fn f() { let a: i32[2][3] = [[1, 2], [3, 4]]; }", "INVALID_ARRAY_SHAPE")
        bad("fn f(n: i32) { let a: i32[2] = [1; n]; }", "INVALID_ARRAY_SIZE")
        bad("fn f() { let a: bool[2] = [true, 1]; }", "TYPE_MISMATCH")
        bad("fn g(a: u8[2]) {} fn f() { let a: i32[2] = [0; 2]; g(a); }", "TYPE_MISMATCH")
        ok("fn g(a: u8[2]) -> u8[2] { return [3, 4]; } fn f() { let a: u8[2] = g([1, 2]); a = [5; 2]; }")
    }

    @Test fun `checks all integer index types and constant bounds without propagating locals`() {
        for (type in listOf("i8", "i16", "i32", "u8", "u16", "u32"))
            ok("fn f(i: $type) -> i32 { let a: i32[2] = [1, 2]; a[i] = 3; return a[i]; }")
        for (index in listOf("-1", "2", "4294967295u32", "1 + 1"))
            bad("fn f(a: i32[2]) { a[$index]; }", "INDEX_OUT_OF_BOUNDS")
        for (index in listOf("true", "0.0", "E::A", "[0]"))
            bad("enum E { A } fn f(a: i32[2]) { a[$index]; }", "INVALID_INDEX_TYPE")
        bad("fn f(a: i32[2][3]) { a[0][3] = 1; }", "INDEX_OUT_OF_BOUNDS")
        bad("fn f() { let a: i32 = 1; a[0]; }", "TYPE_MISMATCH")
        ok("fn f() { let i: i32 = 2; let a: i32[2] = [0; 2]; a[i]; }")
    }

    @Test fun `arrays are copy values with immutable const and mutable local roots`() {
        bad("const A: i32[2] = [0; 2]; fn f() { A[0] = 1; }", "INVALID_LVALUE")
        bad("const A: i32[2] = [0; 2]; fn f() { (A)[0] = 1; }", "INVALID_LVALUE")
        bad("fn g() -> i32[2] { return [0; 2]; } fn f() { g()[0] = 1; }", "INVALID_LVALUE")
        bad("fn f() { [0, 1][0] = 1; }", "INVALID_LVALUE")
        ok("const A: i32[2] = [0; 2]; fn f() { let A: i32[2] = A; (A)[0] = 1; A = [2; 2]; }")
        bad("fn f(a: i32[2], b: i32[2]) { a == b; }", "INVALID_OPERATOR")
        bad("fn f(a: i32[2]) { a as i32; }", "INVALID_OPERATOR")
        bad("fn f() { 1 as i32[2]; }", "INVALID_OPERATOR")
        bad("fn f(a: i32[2]) { switch a { _ => {} } }", "INVALID_SWITCH_TYPE")
    }

    @Test fun `constant arrays resolve index dependencies cycles and nonconstant initializers`() {
        ok("const X: i32 = A[1]; const A: i32[2] = [3, 7]; fn f() -> i32 { switch X { 7 => { return A[0]; } _ => {} } }")
        bad("const A: i32[N] = [0; N]; const N: i32 = @len(A) as i32;", "CYCLIC_CONSTANT")
        bad("const A: i32[1] = [B[0]]; const B: i32[1] = [A[0]];", "CYCLIC_CONSTANT")
        bad("static X: i32 = 1; const A: i32[1] = [X];", "NON_CONSTANT_INITIALIZER")
        bad("fn g() -> i32 { return 1; } static A: i32[1] = [g()];", "NON_CONSTANT_INITIALIZER")
        bad("const A: i32[1] = [1]; const X: i32 = A[1];", "INDEX_OUT_OF_BOUNDS")
        bad("fn g() -> i32[1] { return [1]; } const N: u32 = @len(g());", "NON_CONSTANT_INITIALIZER")
        ok("fn f(a: i32[2]) -> u32 { return @len(a); }")
        ok("fn f(a: i32[2][3]) { let b: u8[@len(a[0])] = [0; 3]; }")
        bad("fn f() { @len(1); }", "TYPE_MISMATCH")
        bad("fn f(a: i32[1]) { @len(a, a); }", "WRONG_ARGUMENT_COUNT")
    }
}
