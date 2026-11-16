package luch.frontend

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SwitchFrontendTest {
    private fun parse(source: String) = assertInstanceOf(ParseResult.Success::class.java,
        Frontend.parse("test.luch", source.toByteArray()), source).program

    @Test fun `preserves switch labels branches enum values and byte spans`() {
        val source = "\uFEFF// луч 😀\r\nfn f(x: i32) { switch x { 1 | 2 + 3 | (4 | 8) => { x; } _ => {} }; }"
        val node = parse(source).functions.single().body.statements.single() as Statement.Switch
        val bytes = source.toByteArray()
        fun text(span: luch.semantics.SourceSpan) = String(bytes.copyOfRange(span.start, span.end), Charsets.UTF_8)
        assertEquals("switch x { 1 | 2 + 3 | (4 | 8) => { x; } _ => {} };", text(node.span))
        assertEquals("x", text(node.operand.span))
        assertEquals(3, node.arms.first().labels.size)
        assertEquals(listOf("1", "2 + 3", "(4 | 8)"), node.arms.first().labels.map { text(it.span) })
        assertEquals("1 | 2 + 3 | (4 | 8) => { x; }", text(node.arms.first().span))
        assertEquals("{ x; }", text(node.arms.first().body.span))
        assertTrue(node.arms.last().labels.isEmpty())
        val enumSwitch = parse("fn f(x: E) { switch x { E::A | a.Irq::SysTick => {} _ => {} } }")
            .functions.single().body.statements.single() as Statement.Switch
        val variants = enumSwitch.arms.first().labels.map { it as Expression.EnumVariant }
        assertEquals(listOf("E", "a.Irq"), variants.map { it.qualifier })
        assertEquals(listOf("A", "SysTick"), variants.map { it.variant })
    }

    @Test fun `parses nested switches and logical constant labels without ambiguity`() {
        parse("fn f(x: bool) { switch x { !false && true | false => { switch x { _ => {} } } }; }")
        parse("enum E { A, B }; pub enum F { A = 255u8 } fn f(x: E) -> F { return F::A; }")
    }

    @Test fun `rejects malformed arms C syntax and switch expressions`() {
        for (source in listOf(
            "fn f(x: i32) { switch x { 1: {} } }", "fn f(x: i32) { switch x { case 1 => {} } }",
            "fn f(x: i32) { switch x { 1 => return; } }", "fn f(x: i32) { switch x { | 1 => {} } }",
            "fn f(x: i32) { switch x { 1 | => {} } }", "fn f(x: i32) { switch x { _ | 1 => {} } }",
            "fn f(x: i32) { switch x { 1 => {} , _ => {} } }", "fn f(x: i32) { switch x 1 => {} }",
            "fn f() { let x: i32 = switch true { _ => {} }; }", "enum E {}",
        )) assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("test.luch", source.toByteArray()), source)
    }
}
