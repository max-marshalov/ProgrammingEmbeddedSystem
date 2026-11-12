package luch.frontend

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AddrOfFrontendTest {
    @Test fun `builtin retains exact UTF8 call and operand spans`() {
        val source = "\uFEFF// луч 😀\r\nfn f(a: i32[2], i: u8) -> u32 { return @addr_of((a[i])); }"
        val program = assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("a.luch", source.toByteArray())).program
        val node = (program.functions.single().body.statements.single() as Statement.Return).value as Expression.BuiltinCall
        val bytes = source.toByteArray()
        assertEquals("@addr_of", node.name)
        assertEquals("@addr_of", String(bytes.copyOfRange(node.nameSpan.start, node.nameSpan.end)))
        assertEquals("@addr_of((a[i]))", String(bytes.copyOfRange(node.span.start, node.span.end)))
        assertInstanceOf(Expression.Group::class.java, node.arguments.single())
    }

    @Test fun `malformed calls and type arguments are rejected`() {
        for (source in listOf("fn f() { @addr_of(i32); }", "fn f() { @addr_of x; }",
            "fn f(x: u8) { @addr_of(x,); }", "fn f() { @addr_of; }"))
            assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("a.luch", source.toByteArray()), source)
    }
}
