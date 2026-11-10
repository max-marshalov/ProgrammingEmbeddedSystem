package luch.semantics

private fun int(type: ScalarType, value: Long): IntValue = (IntValue.of(type, value) as ScalarResult.Ok).value
private fun value(result: ScalarResult<ScalarValue>): ScalarValue = (result as ScalarResult.Ok).value
private fun checkError(result: ScalarResult<*>, code: ScalarError) { check(result == ScalarResult.Error(code)) }

fun main() {
    val integers = ScalarType.entries.filter { it.isInteger }
    check(ScalarType.BOOL.bits == 8)
    for (type in integers) {
        check(int(type, type.min).value == type.min)
        check(int(type, type.max).value == type.max)
        checkError(IntValue.of(type, type.min - 1), ScalarError.OUT_OF_RANGE)
        checkError(IntValue.of(type, type.max + 1), ScalarError.OUT_OF_RANGE)
        val max = int(type, type.max)
        val min = int(type, type.min)
        val one = int(type, 1)
        check(value(ScalarOperations.binary(BinaryOp.ADD, max, one)) == min)
        check(value(ScalarOperations.binary(BinaryOp.SUB, min, one)) == max)
        check(value(ScalarOperations.binary(BinaryOp.SAT_ADD, max, one)) == max)
        check(value(ScalarOperations.binary(BinaryOp.SAT_SUB, min, one)) == min)
        checkError(ScalarOperations.binary(BinaryOp.DIV, one, int(type, 0)), ScalarError.DIVISION_BY_ZERO)
        checkError(ScalarOperations.binary(BinaryOp.REM, one, int(type, 0)), ScalarError.DIVISION_BY_ZERO)
        check(value(ScalarOperations.binary(BinaryOp.SHL, one, int(ScalarType.I32, type.bits.toLong()))) == int(type, 0))
        checkError(ScalarOperations.binary(BinaryOp.SHL, one, int(ScalarType.I32, type.bits.toLong()), true), ScalarError.CONSTANT_SHIFT_OUT_OF_RANGE)
        if (type.signed) {
            check(value(ScalarOperations.unary(UnaryOp.NEGATE, min)) == min)
            check(value(ScalarOperations.binary(BinaryOp.SHR, min, int(ScalarType.U32, type.bits.toLong()))) == int(type, -1))
        } else checkError(ScalarOperations.unary(UnaryOp.NEGATE, one), ScalarError.INVALID_OPERATOR)
    }
    checkError(IntValue.of(ScalarType.BOOL, 0), ScalarError.EXPECTED_INTEGER)
    checkError(ScalarOperations.binary(BinaryOp.ADD, int(ScalarType.I8, 1), int(ScalarType.I16, 1)), ScalarError.TYPE_MISMATCH)
    checkError(ScalarOperations.binary(BinaryOp.ADD, BoolValue(true), BoolValue(false)), ScalarError.INVALID_OPERATOR)
    checkError(ScalarOperations.binary(BinaryOp.LT, BoolValue(true), BoolValue(false)), ScalarError.INVALID_OPERATOR)
    checkError(ScalarOperations.binary(BinaryOp.SHR, int(ScalarType.I8, 1), int(ScalarType.I32, -1)), ScalarError.NEGATIVE_SHIFT)
    check(value(ScalarOperations.binary(BinaryOp.MUL, int(ScalarType.U32, 4294967295), int(ScalarType.U32, 4294967295))) == int(ScalarType.U32, 1))
    check(value(ScalarOperations.binary(BinaryOp.DIV, int(ScalarType.I8, -7), int(ScalarType.I8, 3))) == int(ScalarType.I8, -2))
    check(value(ScalarOperations.binary(BinaryOp.REM, int(ScalarType.I8, -7), int(ScalarType.I8, 3))) == int(ScalarType.I8, -1))
    check(value(ScalarOperations.binary(BinaryOp.SHR, int(ScalarType.I8, -10), int(ScalarType.I32, 2))) == int(ScalarType.I8, -3))
    check(value(ScalarOperations.binary(BinaryOp.SHR, int(ScalarType.U8, 255), int(ScalarType.I32, 1))) == int(ScalarType.U8, 127))
    check(value(ScalarOperations.binary(BinaryOp.BIT_AND, int(ScalarType.U8, 0xf0), int(ScalarType.U8, 0x3c))) == int(ScalarType.U8, 0x30))
    check(value(ScalarOperations.binary(BinaryOp.BIT_OR, int(ScalarType.U8, 0xf0), int(ScalarType.U8, 0x3c))) == int(ScalarType.U8, 0xfc))
    check(value(ScalarOperations.binary(BinaryOp.BIT_XOR, int(ScalarType.U8, 0xf0), int(ScalarType.U8, 0x3c))) == int(ScalarType.U8, 0xcc))
    check(value(ScalarOperations.unary(UnaryOp.BIT_NOT, int(ScalarType.U8, 0))) == int(ScalarType.U8, 255))
    check(value(ScalarOperations.binary(BinaryOp.LT, int(ScalarType.I8, -1), int(ScalarType.I8, 0))) == BoolValue(true))
    check(value(ScalarOperations.binary(BinaryOp.EQ, BoolValue(true), BoolValue(false))) == BoolValue(false))
    check(ScalarOperations.cast(int(ScalarType.I8, -1), ScalarType.U32) == ScalarResult.Ok(int(ScalarType.U32, 4294967295)))
    check(ScalarOperations.cast(BoolValue(true), ScalarType.I8) == ScalarResult.Ok(int(ScalarType.I8, 1)))
    checkError(ScalarOperations.cast(int(ScalarType.I8, 1), ScalarType.BOOL), ScalarError.INVALID_OPERATOR)

    val span = SourceSpan("test.luch", 0, 1)
    val falseLiteral = Expression.Literal(BoolValue(false), span)
    val trueLiteral = Expression.Literal(BoolValue(true), span)
    val one = Expression.Literal(int(ScalarType.I32, 1), span)
    val zero = Expression.Literal(int(ScalarType.I32, 0), span)
    val divideByZero = Expression.Binary(BinaryOp.DIV, one, Expression.Name("denominator", span), span)
    val badRight = Expression.Binary(BinaryOp.EQ, divideByZero, zero, span)
    val variables = mapOf("denominator" to int(ScalarType.I32, 0))
    check(Expressions.evaluate(Expression.Binary(BinaryOp.AND, falseLiteral, badRight, span), variables) == ExpressionResult.Ok(BoolValue(false)))
    check(Expressions.evaluate(Expression.Binary(BinaryOp.OR, trueLiteral, badRight, span), variables) == ExpressionResult.Ok(BoolValue(true)))
    check(Expressions.evaluate(Expression.Binary(BinaryOp.AND, trueLiteral, badRight, span), variables) == ExpressionResult.Error(Diagnostic(ExpressionError.DIVISION_BY_ZERO, span)))
    check(Expressions.evaluate(Expression.Binary(BinaryOp.AND, falseLiteral, one, span), emptyMap()) == ExpressionResult.Error(Diagnostic(ExpressionError.INVALID_OPERATION, span)))
    check(Expressions.evaluate(Expression.Name("missing", span), emptyMap()) == ExpressionResult.Error(Diagnostic(ExpressionError.UNKNOWN_NAME, span)))
    val x = Expression.Name("x", span)
    check(Expressions.evaluate(Expression.Binary(BinaryOp.ADD, x, one, span), mapOf("x" to int(ScalarType.I32, 4))) == ExpressionResult.Ok(int(ScalarType.I32, 5)))
    println("Scalar semantics: all checks passed")
}
