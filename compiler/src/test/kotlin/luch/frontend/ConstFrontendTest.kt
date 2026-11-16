package luch.frontend

import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConstFrontendTest {
    private fun parse(source: String) = assertInstanceOf(
        ParseResult.Success::class.java, Frontend.parse("test.luch", source.toByteArray()), source,
    ).program

    @Test fun `lowers interleaved declarations with exact UTF8 spans`() {
        val source = "\uFEFF// луч 😀\r\nconst LIMIT: u32 = NEXT + 1;\r\nfn f() {}\r\nconst NEXT: u32 = 4; static S: u32 = LIMIT;"
        val program = parse(source)
        assertEquals(2, program.constants.size)
        assertEquals(1, program.statics.size)
        assertEquals(1, program.functions.size)
        val decl = program.constants.first()
        val bytes = source.toByteArray()
        fun text(span: SourceSpan) = String(bytes.copyOfRange(span.start, span.end), Charsets.UTF_8)
        assertEquals("LIMIT", decl.name)
        assertEquals("LIMIT", text(decl.nameSpan))
        assertEquals(ScalarType.U32, decl.type)
        assertEquals("const LIMIT: u32 = NEXT + 1;", text(decl.span))
        assertEquals("NEXT + 1", text(decl.initializer.span))
        assertInstanceOf(Expression.Binary::class.java, decl.initializer)
        assertEquals("NEXT", program.constants.last().name)
    }

    @Test fun `accepts available scalar declarations and keeps const reserved`() {
        for ((type, value) in listOf("i8" to "-128i8", "i16" to "-32768i16", "i32" to "0",
            "u8" to "255u8", "u16" to "65535u16", "u32" to "4294967295u32",
            "bool" to "true", "float" to "1.25")) {
            assertEquals(type, parse("const C: $type = $value;").constants.single().type.spelling)
        }
        parse("const constant: u8 = 1; fn constructor() {}")
        val array = parse("const C: u8[2] = [1, 2];").constants.single()
        assertInstanceOf(ScalarType.ArraySyntax::class.java, array.type)
        assertEquals(2, (array.initializer as Expression.ArrayLiteral).elements.size)
    }

    @Test fun `rejects missing parts local declarations and unsupported const types`() {
        for (source in listOf(
            "const C = 1;", "const C: u8;", "const C: u8 = 1", "const : u8 = 1;",
            "const C: void = 0;", "const C: atomic_u32 = 0u32;", "const C: str = \"x\";",
            "const C: u8[] = [1, 2];", "pub pub const C: u8 = 1;",
            "fn f() { const C: u8 = 1; }", "fn f() { for (const C: u8 = 1;;) {} }",
            "fn f() { let const: u8 = 1; }", "const const: u8 = 1;",
        )) assertInstanceOf(ParseResult.Failure::class.java,
            Frontend.parse("test.luch", source.toByteArray()), source)
    }
}
