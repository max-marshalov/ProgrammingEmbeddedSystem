package luch.frontend

import luch.semantics.ScalarType
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ReferenceFrontendTest {
    private fun parse(s: String) = assertInstanceOf(ParseResult.Success::class.java, Frontend.parse("r.luch", s.toByteArray()), s).program
    @Test fun `reference precedence thin arrays slice types and byte spans`() {
        val source = "\uFEFF// луч 😀\r\nfn f(a: mref i32[2], s: ref [i32[2]]) -> ref i32 { let r: ref i32 = ref a[1]; *a = [3, 4]; return ref s[0][1]; }"
        val fn = parse(source).functions.single()
        val a = fn.parameters[0].type as ScalarType.Ref
        assertTrue(a.mutable); assertInstanceOf(ScalarType.ArraySyntax::class.java, a.target)
        assertInstanceOf(ScalarType.Slice::class.java, (fn.parameters[1].type as ScalarType.Ref).target)
        val expr = (fn.body.statements[0] as Statement.Let).initializer as Expression.Borrow
        val bytes = source.toByteArray()
        assertEquals("ref a[1]", String(bytes.copyOfRange(expr.span.start, expr.span.end)))
        assertInstanceOf(Expression.Index::class.java, expr.operand)
        assertInstanceOf(Expression.Deref::class.java, (fn.body.statements[1] as Statement.IndexedAssign).target)
    }
    @Test fun `parses open ranges reborrows and compound dereference assignments`() {
        for (range in listOf("..", "1..", "..2", "1..2")) {
            val fn = parse("fn f(a: i32[3]) { let s: mref [i32] = mref a[$range]; let r: ref [i32] = ref *s; (*s)[0] = 2; }").functions.single()
            val node = ((fn.body.statements[0] as Statement.Let).initializer as Expression.Borrow).operand as Expression.Range
            assertEquals(range.startsWith(".."), node.start == null)
            assertEquals(range.endsWith(".."), node.end == null)
        }
    }
    @Test fun `rejects unsupported inclusive ranges and malformed reference syntax`() {
        for (s in listOf("fn f(a: i32[2]) { ref a[0..=1]; }", "fn f() { let r: ref = ref; }",
            "fn f(a: ref []) {}", "fn f(a: [i32]) {}"))
            assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("r.luch", s.toByteArray()), s)
    }
}
