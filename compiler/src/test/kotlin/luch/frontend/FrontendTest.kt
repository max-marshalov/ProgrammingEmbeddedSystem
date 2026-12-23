package luch.frontend

import luch.grammar.LuchBaseLexer
import luch.grammar.LuchBaseParser
import luch.semantics.BinaryOp
import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import luch.semantics.UnaryOp
import org.antlr.v4.runtime.BaseErrorListener
import org.antlr.v4.runtime.CharStreams
import org.antlr.v4.runtime.CommonTokenStream
import org.antlr.v4.runtime.Parser
import org.antlr.v4.runtime.atn.ATNConfigSet
import org.antlr.v4.runtime.atn.PredictionMode
import org.antlr.v4.runtime.dfa.DFA
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.util.BitSet

class FrontendTest {
    private fun parse(source: String): Program =
        (Frontend.parse("test.luch", source.toByteArray(Charsets.UTF_8)) as ParseResult.Success).program

    @Test fun `lowers function control flow and expression precedence`() {
        val program = parse("fn f(x: i8) -> i8 { let a: i8 = -((128i8)); while x < 3 { if x == 1 { break; } else if false { continue; } else { x = x + 1; } } return f(a); }")
        val fn = program.functions.single()
        assertEquals("f", fn.name)
        assertEquals(ScalarType.I8, fn.returnType)
        assertEquals(ScalarType.I8, fn.parameters.single().type)
        val decl = fn.body.statements[0] as Statement.Let
        val unary = decl.initializer as Expression.Unary
        assertEquals(UnaryOp.NEGATE, unary.op)
        val grouped = unary.operand as Expression.Group
        assertEquals("128i8", ((grouped.expression as Expression.Group).expression as Expression.IntLiteral).text)
        val loop = fn.body.statements[1] as Statement.While
        val branch = loop.body.statements.single() as Statement.If
        assertInstanceOf(Statement.Break::class.java, branch.thenBranch.statements.single())
        assertInstanceOf(Statement.If::class.java, branch.elseBranch)
        val call = (fn.body.statements[2] as Statement.Return).value as Expression.Call
        assertEquals("f", (call.callee as Expression.Name).name)
        assertEquals("a", (call.arguments.single() as Expression.Name).name)

        val sum = (parse("fn f() { 1 + 2 * 3 - 4; }").functions.single().body.statements.single() as Statement.ExpressionStatement).expression as Expression.Binary
        assertEquals(BinaryOp.SUB, sum.op)
        val addition = sum.left as Expression.Binary
        assertEquals(BinaryOp.ADD, addition.op)
        assertEquals(BinaryOp.MUL, (addition.right as Expression.Binary).op)
    }

    @Test fun `preserves byte positions across BOM supplementary Unicode and CRLF`() {
        val source = "\uFEFF// 😀кириллица\r\nfn main() { let x: i32 = 42; }"
        val bytes = source.toByteArray(Charsets.UTF_8)
        val decl = parse(source).functions.single().body.statements.single() as Statement.Let
        val expectedStart = source.substring(0, source.indexOf("42")).toByteArray(Charsets.UTF_8).size
        assertEquals(SourceSpan("test.luch", expectedStart, expectedStart + 2), decl.initializer.span)
        assertTrue(decl.span.end <= bytes.size)
        assertEquals(SourceSpan("test.luch", expectedStart - 9, expectedStart - 8), decl.nameSpan)
    }

    @Test fun `maps debug positions to one based code points from parsed bytes`() {
        val firstLine = "/*😀ё*/ fn f() {"
        val secondLine = "  /*😀*/ let value: u8 = 7;"
        val source = "\uFEFF$firstLine\r\n$secondLine\r\n}"
        val maps = mutableMapOf<String, SourceMap>()
        val parsed = Frontend.parse("in-memory.luch", source.toByteArray(), maps) as ParseResult.Success
        val positions = DebugSources("in-memory.luch", maps, emptyMap(), 32)
        val function = parsed.program.functions.single()
        val local = function.body.statements.single() as Statement.Let
        assertEquals(1 to 11, positions.position(function.nameSpan))
        assertEquals(2 to 13, positions.position(local.nameSpan))
        assertEquals(2 to 25, positions.position(local.initializer.span))
    }

    @Test fun `debug source paths are stable beneath a remapped root`() {
        val relative = Path.of("src", "module", "main.luch")
        for (checkout in listOf("first-checkout", "other checkout")) {
            val root = Path.of(checkout).toAbsolutePath().normalize()
            val rootFile = root.resolve(relative).toString()
            val sources = DebugSources(rootFile, emptyMap(), emptyMap(), 32, root)
            assertEquals(relative, sources.debugPath(rootFile))
            assertEquals(Path.of("main.luch"), sources.debugPath(root.resolve("main.luch").toString()))
        }
    }

    @Test fun `all precedence boundaries and equal priority operators associate left`() {
        val source = "fn f() { 1 || 2 && 3 == 4 + 5 * 6 as i32; 1 - 2 | 3 ^ 4; }"
        val stmts = parse(source).functions.single().body.statements
        val or = (stmts[0] as Statement.ExpressionStatement).expression as Expression.Binary
        assertEquals(BinaryOp.OR, or.op)
        val and = or.right as Expression.Binary
        assertEquals(BinaryOp.AND, and.op)
        val comparison = and.right as Expression.Binary
        assertEquals(BinaryOp.EQ, comparison.op)
        val add = comparison.right as Expression.Binary
        assertEquals(BinaryOp.ADD, add.op)
        val multiply = add.right as Expression.Binary
        assertEquals(BinaryOp.MUL, multiply.op)
        assertInstanceOf(Expression.Cast::class.java, multiply.right)
        val xor = (stmts[1] as Statement.ExpressionStatement).expression as Expression.Binary
        assertEquals(BinaryOp.BIT_XOR, xor.op)
        val bitOr = xor.left as Expression.Binary
        assertEquals(BinaryOp.BIT_OR, bitOr.op)
        assertEquals(BinaryOp.SUB, (bitOr.left as Expression.Binary).op)
    }

    @Test fun `rejects malformed UTF8 and lexical or syntactic errors without AST`() {
        val malformed = Frontend.parse("bad", byteArrayOf(0x66, 0x6e, 0x20, 0xc3.toByte(), 0x28)) as ParseResult.Failure
        assertEquals(FrontendErrorCode.INVALID_UTF8, malformed.diagnostics.single().code)
        assertEquals(SourceSpan("bad", 3, 4), malformed.diagnostics.single().span)
        val lexical = Frontend.parse("test.luch", "// 😀\nfn main() { § }".toByteArray()) as ParseResult.Failure
        val error = lexical.diagnostics.single()
        assertEquals(FrontendErrorCode.LEXICAL_ERROR, error.code)
        val expectedStart = "// 😀\nfn main() { ".toByteArray().size
        assertEquals(SourceSpan("test.luch", expectedStart, expectedStart + 2), error.span)
        val syntax = Frontend.parse("bad", "fn f() { return".toByteArray()) as ParseResult.Failure
        assertEquals(FrontendErrorCode.SYNTAX_ERROR, syntax.diagnostics.first().code)
        assertEquals(SourceSpan("bad", 15, 15), syntax.diagnostics.first().span)
        assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("bad", "fn f() {}\uFEFF".toByteArray()))
    }

    @Test fun `lowers builtin calls independently with UTF8 source spans`() {
        val source = "\uFEFF// 😀\r\nfn main() { let x: u32 = @read_volatile_u32 (0x40023830); " +
            "@write_volatile_u32(0x40023830, x | 1); @dmb(); }"
        val statements = parse(source).functions.single().body.statements
        val read = (statements[0] as Statement.Let).initializer as Expression.BuiltinCall
        assertEquals("@read_volatile_u32", read.name)
        assertEquals(1, read.arguments.size)
        val start = source.substring(0, source.indexOf(read.name)).toByteArray(Charsets.UTF_8).size
        assertEquals(SourceSpan("test.luch", start, start + read.name.toByteArray().size), read.nameSpan)
        assertEquals(start, read.span.start)
        assertEquals(')'.code.toByte(), source.toByteArray(Charsets.UTF_8)[read.span.end - 1])
        val write = (statements[1] as Statement.ExpressionStatement).expression as Expression.BuiltinCall
        assertEquals("@write_volatile_u32", write.name)
        assertEquals(2, write.arguments.size)
        assertInstanceOf(Expression.Binary::class.java, write.arguments[1])
        val barrier = (statements[2] as Statement.ExpressionStatement).expression as Expression.BuiltinCall
        assertEquals("@dmb", barrier.name)
        assertTrue(barrier.arguments.isEmpty())

        val nested = parse("fn f() { @write_volatile_u8(1, @read_volatile_u8(2)); }")
        val call = (nested.functions.single().body.statements.single() as Statement.ExpressionStatement).expression as Expression.BuiltinCall
        assertInstanceOf(Expression.BuiltinCall::class.java, call.arguments[1])
        assertEquals("@unknown", ((parse("fn f() { @unknown(); }").functions.single().body.statements.single()
            as Statement.ExpressionStatement).expression as Expression.BuiltinCall).name)
    }

    @Test fun `rejects malformed builtin syntax without returning an AST`() {
        val invalid = listOf(
            "fn f() { @read_volatile_u8; }",
            "fn f() { @ read_volatile_u8(0); }",
            "fn f() { @read_volatile_u8(0; }",
            "fn f() { @1(); }",
            "fn f() { let @name: u8 = 0; }",
        )
        for (source in invalid)
            assertInstanceOf(ParseResult.Failure::class.java, Frontend.parse("bad", source.toByteArray()), source)
    }

    @Test fun `representative programs have no grammar ambiguities`() {
        val programs = listOf(
            "fn f(x: i32) -> i32 { if (x < 0) { return 0; } else if x == 0 { return 1; } else { return x * f(x - 1); } }",
            "fn main() { let x: u8 = 1 +| 2; while x < 5 { x = x + 1; }; f()(x); }",
            "fn f() { let x: u8 = @read_volatile_u8(0); @write_volatile_u8(0, x); @dmb(); }",
            "fn f() { for (;;) { break; } for (let i: i32 = 0; i < 3; i = i + 1) { if i == 1 { continue; } }; }",
            "fn f() { for (start(); ready(); next()) { for (i = 0;;) { break; } } }",
            "const N: u32 = M + 1u32; fn f() { for (let i: u32 = 0; i < N; i = i + 1) {} } const M: u32 = 3;",
            "enum E { A, B } fn f(x: E) { switch x { E::A => {} E::B => {} _ => {} }; }",
            "fn f(x: i32) { switch x { 1 | 2 + 3 | (4 | 8) => {} _ => { switch x { _ => {} } } } }",
            "fn f(x: bool) { switch x { !false && true | false => {} } }",
        )
        for (program in programs) {
            var ambiguityCount = 0
            val lexer = LuchBaseLexer(CharStreams.fromString(program))
            val parser = LuchBaseParser(CommonTokenStream(lexer))
            parser.interpreter.predictionMode = PredictionMode.LL_EXACT_AMBIG_DETECTION
            parser.addErrorListener(object : BaseErrorListener() {
                override fun reportAmbiguity(
                    recognizer: Parser, dfa: DFA, startIndex: Int, stopIndex: Int,
                    exact: Boolean, ambigAlts: BitSet?, configs: ATNConfigSet,
                ) { ambiguityCount++ }
            })
            parser.program()
            assertEquals(0, parser.numberOfSyntaxErrors)
            assertEquals(0, ambiguityCount)
        }
    }
}
