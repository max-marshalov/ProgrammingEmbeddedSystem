package luch.frontend

import luch.grammar.LuchBaseLexer
import luch.grammar.LuchBaseParser
import luch.semantics.SourceSpan
import org.antlr.v4.runtime.BaseErrorListener
import org.antlr.v4.runtime.CharStreams
import org.antlr.v4.runtime.CommonTokenStream
import org.antlr.v4.runtime.RecognitionException
import org.antlr.v4.runtime.Recognizer
import org.antlr.v4.runtime.Token
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

enum class FrontendErrorCode { INVALID_UTF8, LEXICAL_ERROR, SYNTAX_ERROR }

data class FrontendDiagnostic(val code: FrontendErrorCode, val span: SourceSpan, val message: String)

sealed interface ParseResult {
    data class Success(val program: Program) : ParseResult
    data class Failure(val diagnostics: List<FrontendDiagnostic>) : ParseResult
}

/** Границы диапазонов — смещения байтов исходного файла, включая начальный BOM. */
object Frontend {
    fun parse(file: String, bytes: ByteArray): ParseResult = parse(file, bytes, null)

    internal fun parse(file: String, bytes: ByteArray, sourceMaps: MutableMap<String, SourceMap>?): ParseResult {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val input = ByteBuffer.wrap(bytes)
        val output = CharBuffer.allocate(bytes.size + 1)
        val result = decoder.decode(input, output, true)
        if (result.isError) {
            val start = input.position()
            return ParseResult.Failure(listOf(FrontendDiagnostic(
                FrontendErrorCode.INVALID_UTF8, SourceSpan(file, start, start + result.length()), "Invalid UTF-8 encoding"
            )))
        }
        decoder.flush(output)
        output.flip()
        val decoded = output.toString()
        val hasBom = decoded.startsWith('\uFEFF')
        val text = if (hasBom) decoded.substring(1) else decoded
        val source = SourceMap(file, text, if (hasBom) 3 else 0)
        val diagnostics = mutableListOf<FrontendDiagnostic>()
        val lexer = LuchBaseLexer(CharStreams.fromString(text))
        lexer.removeErrorListeners()
        lexer.addErrorListener(ErrorListener(FrontendErrorCode.LEXICAL_ERROR, source, diagnostics))
        val tokens = CommonTokenStream(lexer)
        tokens.fill()
        if (diagnostics.isNotEmpty()) return ParseResult.Failure(diagnostics.toList())

        val parser = LuchBaseParser(tokens)
        parser.removeErrorListeners()
        parser.addErrorListener(ErrorListener(FrontendErrorCode.SYNTAX_ERROR, source, diagnostics))
        val tree = parser.program()
        if (diagnostics.isNotEmpty()) return ParseResult.Failure(diagnostics.toList())
        sourceMaps?.put(file, source)
        return ParseResult.Success(AstBuilder(source).program(tree))
    }
}

/** ANTLR 4 CharStreams индексирует Unicode-кодовые точки, не UTF-16 и не байты. */
internal class SourceMap(private val file: String, text: String, bytePrefix: Int) {
    private val offsets: IntArray
    private val lines: IntArray

    init {
        val count = text.codePointCount(0, text.length)
        offsets = IntArray(count + 1)
        val lineStarts = mutableListOf(0)
        var utf16 = 0
        var byteOffset = bytePrefix
        for (index in 0 until count) {
            offsets[index] = byteOffset
            val cp = text.codePointAt(utf16)
            byteOffset += when {
                cp <= 0x7f -> 1
                cp <= 0x7ff -> 2
                cp <= 0xffff -> 3
                else -> 4
            }
            utf16 += Character.charCount(cp)
            if (cp == '\n'.code) lineStarts.add(index + 1)
        }
        offsets[count] = byteOffset
        lines = lineStarts.toIntArray()
    }

    fun span(start: Int, end: Int): SourceSpan {
        val from = start.coerceIn(0, offsets.lastIndex)
        val to = end.coerceIn(from, offsets.lastIndex)
        return SourceSpan(file, offsets[from], offsets[to])
    }

    fun token(token: Token): SourceSpan = if (token.type == Token.EOF) span(token.startIndex, token.startIndex)
        else span(token.startIndex, token.stopIndex + 1)

    fun position(line: Int, column: Int): SourceSpan {
        val index = (lines.getOrElse((line - 1).coerceAtLeast(0)) { offsets.lastIndex } + column)
            .coerceAtMost(offsets.lastIndex)
        return span(index, (index + 1).coerceAtMost(offsets.lastIndex))
    }

    /** Inverse of span() at a token boundary. Both coordinates are one-based. */
    fun lineColumn(byteOffset: Int): Pair<Int, Int> {
        val codePoint = offsets.binarySearch(byteOffset)
        require(codePoint >= 0) { "Invalid UTF-8 source boundary in $file at $byteOffset" }
        val search = lines.binarySearch(codePoint)
        val line = if (search >= 0) search else -search - 2
        return line + 1 to codePoint - lines[line] + 1
    }
}

private class ErrorListener(
    private val code: FrontendErrorCode,
    private val source: SourceMap,
    private val diagnostics: MutableList<FrontendDiagnostic>,
) : BaseErrorListener() {
    override fun syntaxError(
        recognizer: Recognizer<*, *>?, offendingSymbol: Any?, line: Int, charPositionInLine: Int,
        msg: String?, e: RecognitionException?,
    ) {
        if (diagnostics.size >= 32) return
        val span = (offendingSymbol as? Token)?.let(source::token) ?: source.position(line, charPositionInLine)
        diagnostics.add(FrontendDiagnostic(code, span, msg ?: "Invalid input"))
    }
}
