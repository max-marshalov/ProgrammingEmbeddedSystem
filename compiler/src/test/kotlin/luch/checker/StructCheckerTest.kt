package luch.checker

import luch.Compiler
import luch.CompileResult
import luch.frontend.Frontend
import luch.frontend.ParseResult
import luch.semantics.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StructCheckerTest {
    private fun ok(source: String) = assertInstanceOf(CompileResult.Success::class.java,
        Compiler.compile("s.luch", source.toByteArray()), source)
    private fun bad(source: String, code: String) {
        val result = assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("s.luch", source.toByteArray()), source)
        assertTrue(result.diagnostics.any { it.code == code }, "$source: $result")
    }

    @Test fun `accepts nominal structs nested arrays constants and forward declarations`() {
        ok("const INITIAL: S = S { items: [P { x: 1, y: 2 }; N], active: true }; const N: u32 = 2u32; struct S { active: bool, items: P[N] } struct P { x: i32, y: u8 } static STATE: S = INITIAL; fn f(s: S) -> S { s.items[0].x = 7; s.items[1] = P { y: 3, x: 8 }; return s; }")
        ok("struct S { x: u8 } fn f() -> u8 { return S { x: 255 }.x; }")
        ok("struct S { x: u8[2] } fn f(a: S) { let b: i32[@len(a.x)] = [0; 2]; }")
        ok("const N: u32 = @len(A.items); static A: S = S { items: [0; M] }; struct S { items: u8[M] } const M: u32 = 2u32; fn f(a: u8[N]) {}")
        ok("enum E { A } struct S { e: E, b: bool, f: float } const A: S = S { f: 1.5, b: true, e: E::A }; fn f() -> bool { return A.b; }")
    }

    @Test fun `rejects invalid declarations collisions and inline recursive graphs`() {
        bad("struct S {}", "EMPTY_STRUCT")
        bad("struct S { x: i32, x: u8 }", "DUPLICATE_FIELD")
        bad("struct S { x: Missing }", "UNKNOWN_TYPE")
        bad("struct S { x: i32 } struct S { y: i32 }", "DUPLICATE_MODULE_NAME")
        for (declaration in listOf("enum S { A }", "fn S() {}", "const S: i32 = 1;", "static S: i32 = 1;"))
            bad("struct S { x: i32 } $declaration", "DUPLICATE_MODULE_NAME")
        for (source in listOf("struct S { x: S }", "struct S { x: S[2] }",
            "struct A { b: B } struct B { a: A[1][2] }")) bad(source, "RECURSIVE_STRUCT")
        bad("struct S { x: u32[4294967295u32] }", "INVALID_ARRAY_SIZE")
        bad("struct S { x: u8[4294967295u32], y: u8 }", "INVALID_STRUCT_SIZE")
        ok("struct Leaf { x: u8 } struct Branch { a: Leaf, b: Leaf[2] }")
    }

    @Test fun `requires exact unique field initialization and contextual types`() {
        bad("struct S { x: u8, y: bool } fn f() { S { x: 1 }; }", "MISSING_FIELD")
        bad("struct S { x: u8 } fn f() { S { x: 1, x: 2 }; }", "DUPLICATE_FIELD")
        bad("struct S { x: u8 } fn f() { S { x: 1, y: 2 }; }", "UNKNOWN_FIELD")
        bad("struct S { x: u8 } fn f() { S { x: 256 }; }", "LITERAL_OUT_OF_RANGE")
        bad("struct S { x: u8 } fn f() { S { x: 1i32 }; }", "TYPE_MISMATCH")
        bad("struct S { x: i32 } fn f() { S {}; }", "MISSING_FIELD")
        bad("enum E { A } fn f() { E { x: 1 }; }", "UNKNOWN_TYPE")
        bad("fn f() { Missing { x: 1 }; }", "UNKNOWN_TYPE")
        bad("struct P { x: i32 } struct Q { x: i32 } fn f(p: P) -> Q { return p; }", "TYPE_MISMATCH")
        bad("struct S { x: i32[2][3] } fn f() { S { x: [[1, 2]; 2] }; }", "INVALID_ARRAY_SHAPE")
    }

    @Test fun `field paths require correct base types and mutable roots`() {
        val prefix = "struct P { x: i32 } struct S { p: P, a: P[2] } const C: S = S { p: P { x: 1 }, a: [P { x: 2 }; 2] }; "
        bad(prefix + "fn f() { C.p.x = 7; }", "INVALID_LVALUE")
        bad(prefix + "fn f() { C.a[0].x = 7; }", "INVALID_LVALUE")
        bad(prefix + "fn g() -> S { return C; } fn f() { g().p.x = 7; }", "INVALID_LVALUE")
        bad(prefix + "fn f() { P { x: 1 }.x = 7; }", "INVALID_LVALUE")
        bad(prefix + "fn f(s: S) { s.missing; }", "UNKNOWN_FIELD")
        bad("fn f(x: i32) { x.a; }", "TYPE_MISMATCH")
        ok(prefix + "fn f(s: S) { let C: S = C; (C).p.x = 4; s.a[0].x = C.p.x; }")
        bad(prefix + "fn f(s: S) { s.a[2].x = 1; }", "INDEX_OUT_OF_BOUNDS")
    }

    @Test fun `rejects comparisons arithmetic casts and invalid selectors`() {
        val prefix = "struct S { x: i32 } "
        for (operator in listOf("==", "!=", "<", "+", "&"))
            bad(prefix + "fn f(a: S, b: S) { a $operator b; }", "INVALID_OPERATOR")
        bad(prefix + "fn f(a: S) { a as i32; }", "INVALID_OPERATOR")
        bad(prefix + "fn f(a: i32) { a as S; }", "INVALID_OPERATOR")
        bad(prefix + "fn f(a: S) { switch a { _ => {} } }", "INVALID_SWITCH_TYPE")
    }

    @Test fun `constant projection dependencies and cycles are checked`() {
        ok("const N: i32 = A.n; const A: S = S { n: 3 }; struct S { n: i32 } fn f(a: u8[N]) {}")
        bad("struct S { n: i32 } const A: S = S { n: B.n }; const B: S = S { n: A.n };", "CYCLIC_CONSTANT")
        bad("struct S { a: u8[N] } const A: S = S { a: [0; N] }; const N: u32 = @len(A.a);", "CYCLIC_CONSTANT")
        bad("struct S { n: i32 } static X: i32 = 1; const A: S = S { n: X };", "NON_CONSTANT_INITIALIZER")
        bad("struct S { n: i32 } fn g() -> i32 { return 1; } static A: S = S { n: g() };", "NON_CONSTANT_INITIALIZER")
    }

    @Test fun `public structs do not expose private named types through arrays`() {
        bad("struct Inner { x: u8 } pub struct Outer { x: Inner }", "PRIVATE_FIELD_TYPE")
        bad("enum E { A } pub struct Outer { x: E[2] }", "PRIVATE_FIELD_TYPE")
        ok("pub struct Inner { x: u8 } pub enum E { A } pub struct Outer { x: Inner[2], y: E }")
    }

    @Test fun `layout has declaration order field alignment tail padding and array stride`() {
        val source = "struct S { a: i32, b: u8 } struct Mixed { head: u8, s: S[2], tail: u16 }"
        val program = assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("s.luch", source.toByteArray())).program
        val checked = assertInstanceOf(CheckResult.Success::class.java, Checker.check(program)).checked
        val small = checked.structs.getValue("S")
        assertEquals(listOf(0L, 4L), small.fields.map { it.offset })
        assertEquals(4, small.byteAlignment()); assertEquals(8L, small.byteSize())
        assertEquals(16L, ScalarType.Array(small, 2).byteSize())
        val mixed = checked.structs.getValue("Mixed")
        assertEquals(listOf(0L, 4L, 20L), mixed.fields.map { it.offset })
        assertEquals(4, mixed.byteAlignment()); assertEquals(24L, mixed.byteSize())
    }
}
