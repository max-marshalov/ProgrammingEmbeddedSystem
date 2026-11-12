package luch.frontend

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ModuleFrontendTest {
    private fun parse(source: String) = assertInstanceOf(ParseResult.Success::class.java,
        Frontend.parse("main.luch", source.toByteArray()), source).program

    @Test fun `dotted imports default and explicit aliases retain exact source spans`() {
        val source = "\uFEFF// луч 😀\r\nimport math.utils; import math.utils as calc; pub fn f() {}"
        val program = parse(source)
        assertEquals(listOf("math.utils", "math.utils"), program.imports.map { it.module })
        assertEquals(listOf("utils", "calc"), program.imports.map { it.alias })
        val span = program.imports.first().span
        assertEquals("import math.utils;", String(source.toByteArray().copyOfRange(span.start, span.end)))
        assertTrue(program.functions.single().public)
    }

    @Test fun `all supported module members accept pub and private defaults`() {
        val program = parse("""
            pub fn f() {} fn g() {}
            pub const C: u8 = 1; const D: u8 = 2;
            pub static X: u32 = 0; static Y: u32 = 0;
            pub struct S { x: u8 } pub enum E { A }
        """.trimIndent())
        assertEquals(listOf(true, false), program.functions.map { it.public })
        assertEquals(listOf(true, false), program.constants.map { it.public })
        assertEquals(listOf(true, false), program.statics.map { it.public })
        assertTrue(program.structs.single().public); assertTrue(program.enums.single().public)
    }

    @Test fun `qualified constructors types and enum variants retain original spelling`() {
        val source = "import data as d; fn f(x: ref d.S) -> d.E { let s: d.S = d.S { x: 1 }; return d.E::A; }"
        val fn = parse(source).functions.single()
        val value = (fn.body.statements.first() as Statement.Let).initializer as Expression.StructLiteral
        assertEquals("d.S", value.name)
        assertEquals("d.S", String(source.toByteArray().copyOfRange(value.nameSpan.start, value.nameSpan.end)))
        assertEquals("d.E", ((fn.body.statements.last() as Statement.Return).value as Expression.EnumVariant).qualifier)
    }

    @Test fun `imports remain top level before members and no alternate syntax is accepted`() {
        for (source in listOf("fn f() {} import math.utils;", "fn f() { import math.utils; }",
            "import math..utils;", "import math.utils.*;", "import math.utils as;", "import math.utils",
            "pub import math;", "pub let x: i32 = 0;", "pub pub fn f() {}"))
            assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("main.luch", source.toByteArray()), source)
    }
}
