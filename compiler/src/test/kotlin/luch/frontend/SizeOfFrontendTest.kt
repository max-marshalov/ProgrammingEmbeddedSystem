package luch.frontend

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SizeOfFrontendTest {
    @Test fun `uses existing builtin call syntax and exact UTF8 spans`() {
        val source = "\uFEFF// луч 😀\r\nfn f(a: i32[2], i: u8) -> u32 { return @size_of((a[i])); }"
        val program = assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("s.luch", source.toByteArray())).program
        val node = (program.functions.single().body.statements.single() as Statement.Return).value as Expression.BuiltinCall
        val bytes = source.toByteArray()
        assertEquals("@size_of", node.name)
        assertEquals("@size_of", String(bytes.copyOfRange(node.nameSpan.start, node.nameSpan.end)))
        assertEquals("@size_of((a[i]))", String(bytes.copyOfRange(node.span.start, node.span.end)))
        assertInstanceOf(Expression.Group::class.java, node.arguments.single())
    }

    @Test fun `rejects C type syntax and malformed builtin calls`() {
        for (source in listOf("fn f() { @size_of(i32); }", "fn f() { @size_of i32; }",
            "fn f(a: u8) { @size_of(a,); }", "fn f(a: u8) { @size_of; }"))
            assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("s.luch", source.toByteArray()), source)
    }
}
