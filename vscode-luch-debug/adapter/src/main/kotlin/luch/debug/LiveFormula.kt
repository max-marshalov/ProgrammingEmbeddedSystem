package luch.debug

import java.math.BigInteger
import luch.semantics.*

internal sealed interface Expr {
    data class Ref(val path: String) : Expr
    data class Literal(val text: String) : Expr
    data class Negate(val operand: Expr) : Expr
    data class Binary(val left: Expr, val op: Char, val right: Expr) : Expr
}

internal class Formula(input: String) {
    private val text = input.trim()
    private var pos = 0
    private val atom = Regex("""(?:[A-Za-z_]\w*(?:\.[A-Za-z_]\w*|\[\d+])*)|(?:(?:0x[\da-fA-F]+|\d+(?:\.\d+)?)(?:[ui](?:8|16|32))?)""")
    private fun peek(): Char? {
        while (text.getOrNull(pos) == ' ') pos++
        return text.getOrNull(pos)
    }
    fun parse(): Expr {
        require(text.length in 1..160) { "Expression length outside limits" }
        return sum().also { require(peek() == null) { "Unsupported expression" } }
    }
    private fun sum(): Expr {
        var node = product()
        while (peek() == '+' || peek() == '-') node = Expr.Binary(node, text[pos++], product())
        return node
    }
    private fun product(): Expr {
        var node = value()
        while (peek() == '*' || peek() == '/') node = Expr.Binary(node, text[pos++], value())
        return node
    }
    private fun value(): Expr {
        when (peek()) {
            '(' -> { pos++; return sum().also { require(peek() == ')'); pos++ } }
            '-' -> { pos++; return Expr.Negate(value()) }
        }
        val token = atom.matchAt(text, pos)?.value ?: error("Expected a static symbol or number")
        pos += token.length
        return if (token.first().isDigit()) Expr.Literal(token) else Expr.Ref(token)
    }
}

private fun <T> ScalarResult<T>.checked(): T = when (this) {
    is ScalarResult.Ok -> value
    is ScalarResult.Error -> error("Luch expression: $code")
}

private val suffix = Regex("[iu](?:8|16|32)$")

/** Bind untyped integer literals to their operand's type. Evaluate using the
 * compiler's modular integer arithmetic, operator checks and binary32 floats. */
internal fun calculate(root: Expr, resolve: (String) -> Location, read: (Location) -> String): Pair<String,String> {
    fun declared(node: Expr): ScalarType? = when (node) {
        is Expr.Ref -> {
            val loc = resolve(node.path)
            require(loc.labels.isEmpty() && loc.children.isEmpty()) { "Select a numeric scalar" }
            ScalarType.entries.singleOrNull { it.spelling == loc.type }
                ?: error("No Luch arithmetic type for ${loc.type}")
        }
        is Expr.Literal -> when {
            '.' in node.text -> ScalarType.FLOAT
            else -> suffix.find(node.text)?.value?.let { name -> ScalarType.entries.single { it.spelling == name } }
        }
        is Expr.Negate -> declared(node.operand)
        is Expr.Binary -> {
            val left = declared(node.left)
            val right = declared(node.right)
            require(left == null || right == null || left == right) { "Operands have different Luch types" }
            left ?: right
        }
    }

    val type = declared(root) ?: ScalarType.I32
    fun scalar(text: String): ScalarValue {
        if (type == ScalarType.FLOAT) return FloatValue.of(text.toFloat())
        require(type.isInteger) { "Arithmetic requires a number" }
        val digits = text.replace(suffix, "")
        val magnitude = if (digits.startsWith("0x")) BigInteger(digits.drop(2),16) else BigInteger(digits)
        return IntValue.of(type, magnitude.longValueExact()).checked()
    }
    fun value(node: Expr): ScalarValue = when (node) {
        is Expr.Ref -> scalar(read(resolve(node.path)))
        is Expr.Literal -> {
            if (type == ScalarType.FLOAT) require('.' in node.text) { "Use a float literal with this operand" }
            scalar(node.text)
        }
        is Expr.Negate -> {
            if (node.operand is Expr.Literal && type.isInteger && type.signed && !node.operand.text.startsWith("0x"))
                scalar("-" + node.operand.text)
            else ScalarOperations.unary(UnaryOp.NEGATE, value(node.operand)).checked()
        }
        is Expr.Binary -> {
            val op = when (node.op) { '+' -> BinaryOp.ADD; '-' -> BinaryOp.SUB; '*' -> BinaryOp.MUL; else -> BinaryOp.DIV }
            ScalarOperations.binary(op, value(node.left), value(node.right)).checked()
        }
    }
    val result = value(root)
    val display = when (result) {
        is FloatValue -> result.value.toString()
        is IntValue -> result.value.toString()
        else -> error("Arithmetic requires a number")
    }
    return result.type.spelling to display
}
