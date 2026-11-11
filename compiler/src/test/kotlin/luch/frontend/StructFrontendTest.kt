package luch.frontend

import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StructFrontendTest {
    private fun parse(source: String) = assertInstanceOf(ParseResult.Success::class.java,
        Frontend.parse("s.luch", source.toByteArray()), source).program

    @Test fun `preserves struct declaration initializer field and byte spans`() {
        val source = "\uFEFF// луч 😀\r\npub struct S { a: u8, b: i32[2] }; fn f() { let s: S = S { b: [2, 3], a: 1 }; s.b[1] = s.a as i32; }"
        val program = parse(source)
        val bytes = source.toByteArray()
        fun text(span: SourceSpan) = String(bytes.copyOfRange(span.start, span.end), Charsets.UTF_8)
        val decl = program.structs.single()
        assertTrue(decl.public)
        assertEquals("S", text(decl.nameSpan))
        assertEquals(listOf("a", "b"), decl.fields.map { it.name })
        assertEquals("b: i32[2]", text(decl.fields[1].span))
        assertEquals("pub struct S { a: u8, b: i32[2] };", text(decl.span))
        val statements = program.functions.single().body.statements
        val let = statements[0] as Statement.Let
        assertInstanceOf(ScalarType.Named::class.java, let.type)
        val value = let.initializer as Expression.StructLiteral
        assertEquals(listOf("b", "a"), value.fields.map { it.name })
        assertEquals("b: [2, 3]", text(value.fields[0].span))
        assertEquals("S { b: [2, 3], a: 1 }", text(value.span))
        val assignment = statements[1] as Statement.IndexedAssign
        val access = (assignment.target as Expression.Index).base as Expression.Field
        assertEquals("s.b", text(access.span))
        assertEquals("b", text(access.nameSpan))
    }

    @Test fun `accepts documented declaration separators and postfix chains`() {
        parse("struct P { x: i32; y: i32; } struct S { p: P, a: P[2] }; fn f() -> i32 { return S { a: [P { x: 1, y: 2 }; 2], p: P { x: 3, y: 4 } }.a[1].y; }")
        parse("struct Empty {} fn f() { Empty {}; }") // semantic rejection, not parser recovery
    }

    @Test fun `constructors do not consume control flow braces`() {
        parse("fn f(a: bool, b: bool) { if a {} else {} while b {} for (; a;) {} switch a { true => {} false => {} } if a == b {} }")
        parse("struct S { n: i32 } fn f(s: S) { if s.n == 1 {} while s.n > 1 { s.n = s.n - 1; } switch s.n { _ => {} } }")
    }

    @Test fun `rejects malformed fields constructors and unsupported reference fields`() {
        for (source in listOf(
            "struct S { x i32 }", "struct S { x: i32 y: i32 }", "struct S { x: i32, y: i32; }",
            "struct S { x: ref i32 }", "struct S { x: mref i32 }", "struct S { x: void }",
            "fn f() { let s: S = S { x = 1 }; }", "fn f(s: S) { s.; }",
            "fn f() { struct S { x: i32 } }",
        )) assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("s.luch", source.toByteArray()), source)
    }
}
