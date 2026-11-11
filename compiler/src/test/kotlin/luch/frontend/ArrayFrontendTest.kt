package luch.frontend

import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ArrayFrontendTest {
    @Test fun `array syntax retains dimensions nesting and UTF8 spans`() {
        val source = "\uFEFF// луч 😀\r\nfn f() { let m: i32[2][3] = [[1; 3]; 2]; m[1][2] = 7; }"
        val program = assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("a.luch", source.toByteArray())).program
        val statements = program.functions.single().body.statements
        val declaration = statements[0] as Statement.Let
        val bytes = source.toByteArray()
        fun text(span: SourceSpan) = String(bytes.copyOfRange(span.start, span.end), Charsets.UTF_8)
        val outer = declaration.type as ScalarType.ArraySyntax
        assertEquals("2", text(outer.span))
        assertEquals("3", text((outer.element as ScalarType.ArraySyntax).span))
        assertEquals("[[1; 3]; 2]", text(declaration.initializer.span))
        val assignment = statements[1] as Statement.IndexedAssign
        val target = assignment.target as Expression.Index
        assertEquals("m[1][2]", text(target.span))
        assertEquals("m[1]", text(target.base.span))
        assertEquals("2", text(target.index.span))
        assertEquals("m[1][2] = 7;", text(assignment.span))
    }

    @Test fun `parses indices on calls groups and constructors and in for step`() {
        val source = "const N: u32 = 2u32; static A: bool[N] = [true, false]; fn f(a: i32[2]) -> i32[2] { for (; false; a[0] = 1) {} a[0] = (a)[1]; return [g()[0], [3; N][1]]; } fn g() -> i32[2] { return [0; 2]; }"
        assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("a.luch", source.toByteArray()))
    }

    @Test fun `rejects malformed constructors dimensions and indexing`() {
        for (source in listOf(
            "fn f() { let a: i32[] = [1]; }", "fn f() { let a: i32[2] = [1,]; }",
            "fn f() { let a: i32[2] = [1;]; }", "fn f() { let a: i32[2] = [1, 2; 3]; }",
            "fn f(a: i32[2]) { a[]; }", "fn f(a: i32[2]) { a[0..=1]; }",
            "fn f() { let a: i32[2] = [1 2]; }",
        )) assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("a.luch", source.toByteArray()), source)
    }
}
