package luch.semantics

/** Полуоткрытый диапазон UTF-8 байтов конкретного исходного файла. */
data class SourceSpan(val file: String, val start: Int, val end: Int) {
    init { require(start >= 0 && end >= start) }
}

sealed interface Expression {
    val span: SourceSpan
    data class Literal(val value: ScalarValue, override val span: SourceSpan) : Expression
    data class Name(val name: String, override val span: SourceSpan) : Expression
    data class Unary(val op: UnaryOp, val operand: Expression, override val span: SourceSpan) : Expression
    data class Binary(val op: BinaryOp, val left: Expression, val right: Expression, override val span: SourceSpan) : Expression
    data class Cast(val operand: Expression, val destination: ScalarType, override val span: SourceSpan) : Expression
}

enum class ExpressionError { UNKNOWN_NAME, INVALID_OPERATION, MISSING_VALUE, DIVISION_BY_ZERO, NEGATIVE_SHIFT }
data class Diagnostic(val code: ExpressionError, val span: SourceSpan)
sealed interface ExpressionResult<out T> {
    data class Ok<T>(val value: T) : ExpressionResult<T>
    data class Error(val diagnostic: Diagnostic) : ExpressionResult<Nothing>
}

/** Анализ всегда обходит обе стороны логических выражений до вычисления. */
object Expressions {
    fun typeOf(expression: Expression, variables: Map<String, ScalarType>): ExpressionResult<ScalarType> = when (expression) {
        is Expression.Literal -> ExpressionResult.Ok(expression.value.type)
        is Expression.Name -> variables[expression.name]?.let { ExpressionResult.Ok(it) }
            ?: error(ExpressionError.UNKNOWN_NAME, expression.span)
        is Expression.Unary -> when (val t = typeOf(expression.operand, variables)) {
            is ExpressionResult.Error -> t
            is ExpressionResult.Ok -> operationType(ScalarOperations.unaryType(expression.op, t.value), expression.span)
        }
        is Expression.Binary -> {
            val left = typeOf(expression.left, variables)
            val right = typeOf(expression.right, variables)
            when {
                left is ExpressionResult.Error -> left
                right is ExpressionResult.Error -> right
                else -> operationType(ScalarOperations.binaryType(expression.op,
                    (left as ExpressionResult.Ok).value, (right as ExpressionResult.Ok).value), expression.span)
            }
        }
        is Expression.Cast -> when (val operand = typeOf(expression.operand, variables)) {
            is ExpressionResult.Error -> operand
            is ExpressionResult.Ok -> if (expression.destination.isInteger && operand.value != ScalarType.FLOAT) ExpressionResult.Ok(expression.destination)
                else error(ExpressionError.INVALID_OPERATION, expression.span)
        }
    }

    fun evaluate(expression: Expression, variables: Map<String, ScalarValue>): ExpressionResult<ScalarValue> {
        val type = typeOf(expression, variables.mapValues { it.value.type })
        if (type is ExpressionResult.Error) return type
        return evaluateChecked(expression, variables)
    }

    private fun evaluateChecked(expression: Expression, variables: Map<String, ScalarValue>): ExpressionResult<ScalarValue> = when (expression) {
        is Expression.Literal -> ExpressionResult.Ok(expression.value)
        is Expression.Name -> variables[expression.name]?.let { ExpressionResult.Ok(it) }
            ?: error(ExpressionError.MISSING_VALUE, expression.span)
        is Expression.Unary -> when (val value = evaluateChecked(expression.operand, variables)) {
            is ExpressionResult.Error -> value
            is ExpressionResult.Ok -> operationValue(ScalarOperations.unary(expression.op, value.value), expression.span)
        }
        is Expression.Cast -> when (val value = evaluateChecked(expression.operand, variables)) {
            is ExpressionResult.Error -> value
            is ExpressionResult.Ok -> operationValue(ScalarOperations.cast(value.value, expression.destination), expression.span)
        }
        is Expression.Binary -> {
            when (val left = evaluateChecked(expression.left, variables)) {
                is ExpressionResult.Error -> left
                is ExpressionResult.Ok -> {
                    val short = (expression.op == BinaryOp.AND && left.value == BoolValue(false)) ||
                        (expression.op == BinaryOp.OR && left.value == BoolValue(true))
                    if (short) left else when (val right = evaluateChecked(expression.right, variables)) {
                        is ExpressionResult.Error -> right
                        is ExpressionResult.Ok -> operationValue(ScalarOperations.binary(expression.op, left.value, right.value), expression.span)
                    }
                }
            }
        }
    }

    private fun operationType(result: ScalarResult<ScalarType>, span: SourceSpan): ExpressionResult<ScalarType> = when (result) {
        is ScalarResult.Ok -> ExpressionResult.Ok(result.value)
        is ScalarResult.Error -> error(ExpressionError.INVALID_OPERATION, span)
    }

    private fun operationValue(result: ScalarResult<ScalarValue>, span: SourceSpan): ExpressionResult<ScalarValue> = when (result) {
        is ScalarResult.Ok -> ExpressionResult.Ok(result.value)
        is ScalarResult.Error -> error(when (result.code) {
            ScalarError.DIVISION_BY_ZERO -> ExpressionError.DIVISION_BY_ZERO
            ScalarError.NEGATIVE_SHIFT -> ExpressionError.NEGATIVE_SHIFT
            else -> ExpressionError.INVALID_OPERATION
        }, span)
    }

    private fun error(code: ExpressionError, span: SourceSpan) = ExpressionResult.Error(Diagnostic(code, span))
}
