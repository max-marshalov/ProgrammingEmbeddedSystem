package luch.frontend

import luch.semantics.SourceSpan
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ForFrontendTest {
    private fun parse(source: String): Program = assertInstanceOf(
        ParseResult.Success::class.java, Frontend.parse("test.luch", source.toByteArray()), source,
    ).program

    @Test fun `accepts all header forms and optional trailing semicolon`() {
        for (header in listOf(
            ";;", "let i: i32 = 0; i < 3; i = i + 1", "i = 0; true; tick()",
            "tick(); false;", ";;tick()", ";true;", ";;i = 1",
        )) {
            for (suffix in listOf("", ";")) parse("fn f() { for ($header) {}$suffix }")
        }
    }

    @Test fun `rejects malformed headers and forbidden header statements`() {
        for (loop in listOf(
            "for ;; {}", "for (;) {}", "for (;;) tick();", "for (;;) {} ; ;",
            "for (let i = 0;;) {}", "for (let i: i32 = 0 true;) {}",
            "for (;;let i: i32 = 0) {}", "for (break;;) {}", "for (;;continue) {}",
            "for (return;;) {}", "for (@critical {};;) {}", "for (;;@critical {}) {}",
            "for ({};;) {}", "for (i = j = 1;;) {}", "for (;;i += 1) {}",
        )) assertInstanceOf(ParseResult.Failure::class.java,
            Frontend.parse("test.luch", "fn f() { $loop }".toByteArray()), loop)
    }

    @Test fun `preserves for and header byte spans with BOM Unicode and CRLF`() {
        val source = "\uFEFF// 😀луч\r\nfn f() { for (let i: i32 = 0; i < 3; i = i + 1) { i; }; }"
        val loop = parse(source).functions.single().body.statements.single() as Statement.For
        val bytes = source.toByteArray()
        fun text(span: SourceSpan) = String(bytes.copyOfRange(span.start, span.end), Charsets.UTF_8)
        assertEquals("for (let i: i32 = 0; i < 3; i = i + 1) { i; };", text(loop.span))
        val init = assertInstanceOf(Statement.Let::class.java, loop.initializer)
        assertEquals("let i: i32 = 0", text(init.span))
        assertEquals("i", text(init.nameSpan))
        assertEquals("0", text(init.initializer.span))
        assertEquals("i < 3", text(loop.condition!!.span))
        val step = assertInstanceOf(Statement.Assign::class.java, loop.step)
        assertEquals("i = i + 1", text(step.span))
        assertEquals("i", text(step.nameSpan))
        assertEquals("{ i; }", text(loop.body.span))
        val empty = parse("fn f() { for (;;) {} }").functions.single().body.statements.single() as Statement.For
        assertNull(empty.initializer)
        assertNull(empty.condition)
        assertNull(empty.step)
    }

    @Test fun `keeps expression headers separate from condition`() {
        val loop = parse("fn f() { for (start(); ready(); next()) {} }")
            .functions.single().body.statements.single() as Statement.For
        assertInstanceOf(Statement.ExpressionStatement::class.java, loop.initializer)
        assertInstanceOf(Expression.Call::class.java, loop.condition)
        assertInstanceOf(Statement.ExpressionStatement::class.java, loop.step)
    }
}
