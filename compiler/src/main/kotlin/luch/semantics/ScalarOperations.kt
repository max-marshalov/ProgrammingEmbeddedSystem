package luch.semantics

enum class UnaryOp { NEGATE, BIT_NOT, NOT }

enum class BinaryOp {
    ADD, SUB, MUL, DIV, REM, SAT_ADD, SAT_SUB,
    BIT_AND, BIT_OR, BIT_XOR, SHL, SHR,
    EQ, NE, LT, LE, GT, GE, AND, OR
}

/** Проверка типов отделена от вычисления, чтобы проверять и незапускаемые ветви. */
object ScalarOperations {
    fun unaryType(op: UnaryOp, type: ScalarType): ScalarResult<ScalarType> = when (op) {
        UnaryOp.NEGATE -> if ((type.isInteger && type.signed) || type == ScalarType.FLOAT) ok(type) else invalid()
        UnaryOp.BIT_NOT -> if (type.isInteger) ok(type) else invalid()
        UnaryOp.NOT -> if (type == ScalarType.BOOL) ok(type) else invalid()
    }

    fun binaryType(op: BinaryOp, left: ScalarType, right: ScalarType): ScalarResult<ScalarType> {
        if (op == BinaryOp.SHL || op == BinaryOp.SHR) {
            return if (left.isInteger && right.isInteger) ok(left) else invalid()
        }
        if (left is ScalarType.Ref || right is ScalarType.Ref || left is ScalarType.Slice || right is ScalarType.Slice) return invalid()
        if (left is ScalarType.Array || right is ScalarType.Array || left is ScalarType.Struct || right is ScalarType.Struct) return invalid()
        if (left != right) return ScalarResult.Error(ScalarError.TYPE_MISMATCH)
        if (left == ScalarType.FLOAT) return when (op) {
            BinaryOp.ADD, BinaryOp.SUB, BinaryOp.MUL, BinaryOp.DIV -> ok(left)
            BinaryOp.EQ, BinaryOp.NE, BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE -> ok(ScalarType.BOOL)
            else -> invalid()
        }
        return when (op) {
            BinaryOp.EQ, BinaryOp.NE -> ok(ScalarType.BOOL)
            BinaryOp.AND, BinaryOp.OR -> if (left == ScalarType.BOOL) ok(left) else invalid()
            BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE ->
                if (left.isInteger) ok(ScalarType.BOOL) else invalid()
            else -> if (left.isInteger) ok(left) else invalid()
        }
    }

    fun unary(op: UnaryOp, operand: ScalarValue): ScalarResult<ScalarValue> {
        val type = unaryType(op, operand.type)
        if (type is ScalarResult.Error) return type
        if (operand is FloatValue) return ok(FloatValue.of(-operand.value))
        return when (op) {
            UnaryOp.NEGATE -> ok(IntValue.wrap(operand.type, -(operand as IntValue).value))
            UnaryOp.BIT_NOT -> ok(IntValue.wrap(operand.type, (operand as IntValue).value.inv()))
            UnaryOp.NOT -> ok(BoolValue(!(operand as BoolValue).value))
        }
    }

    /** `constantShift` сообщает, что величина сдвига вычислена на этапе компиляции. */
    fun binary(
        op: BinaryOp, left: ScalarValue, right: ScalarValue, constantShift: Boolean = false
    ): ScalarResult<ScalarValue> {
        val type = binaryType(op, left.type, right.type)
        if (type is ScalarResult.Error) return type
        if (left is EnumValue && right is EnumValue) return when (op) {
            BinaryOp.EQ -> ok(BoolValue(left.value == right.value))
            BinaryOp.NE -> ok(BoolValue(left.value != right.value))
            else -> invalid()
        }
        if (left is FloatValue && right is FloatValue) {
            val a = left.value
            val b = right.value
            return when (op) {
                BinaryOp.ADD -> ok(FloatValue.of(a + b))
                BinaryOp.SUB -> ok(FloatValue.of(a - b))
                BinaryOp.MUL -> ok(FloatValue.of(a * b))
                BinaryOp.DIV -> ok(FloatValue.of(a / b))
                BinaryOp.EQ -> ok(BoolValue(a == b))
                BinaryOp.NE -> ok(BoolValue(a != b))
                BinaryOp.LT -> ok(BoolValue(a < b))
                BinaryOp.LE -> ok(BoolValue(a <= b))
                BinaryOp.GT -> ok(BoolValue(a > b))
                BinaryOp.GE -> ok(BoolValue(a >= b))
                else -> invalid()
            }
        }
        if (left is BoolValue && right is BoolValue) return when (op) {
            BinaryOp.EQ -> ok(BoolValue(left.value == right.value))
            BinaryOp.NE -> ok(BoolValue(left.value != right.value))
            BinaryOp.AND -> ok(BoolValue(left.value && right.value))
            BinaryOp.OR -> ok(BoolValue(left.value || right.value))
            else -> invalid()
        }
        left as IntValue
        right as IntValue
        val a = left.value
        val b = right.value
        val t = left.type
        if ((op == BinaryOp.DIV || op == BinaryOp.REM) && b == 0L)
            return ScalarResult.Error(ScalarError.DIVISION_BY_ZERO)
        if (op == BinaryOp.SHL || op == BinaryOp.SHR) {
            if (constantShift && (b < 0 || b >= t.bits)) return ScalarResult.Error(ScalarError.CONSTANT_SHIFT_OUT_OF_RANGE)
            if (b < 0) return ScalarResult.Error(ScalarError.NEGATIVE_SHIFT)
            if (b >= t.bits) return ok(IntValue.wrap(t, if (op == BinaryOp.SHR && t.signed && a < 0) -1 else 0))
        }
        return when (op) {
            BinaryOp.ADD -> integer(t, a + b)
            BinaryOp.SUB -> integer(t, a - b)
            // Переполнение Long сохраняет младшие 32 бита, достаточные для всех типов языка.
            BinaryOp.MUL -> integer(t, a * b)
            BinaryOp.DIV -> integer(t, a / b)
            BinaryOp.REM -> integer(t, a % b)
            BinaryOp.SAT_ADD -> integer(t, (a + b).coerceIn(t.min, t.max))
            BinaryOp.SAT_SUB -> integer(t, (a - b).coerceIn(t.min, t.max))
            BinaryOp.BIT_AND -> integer(t, a and b)
            BinaryOp.BIT_OR -> integer(t, a or b)
            BinaryOp.BIT_XOR -> integer(t, a xor b)
            BinaryOp.SHL -> integer(t, a shl b.toInt())
            BinaryOp.SHR -> integer(t, a shr b.toInt())
            BinaryOp.EQ -> ok(BoolValue(a == b))
            BinaryOp.NE -> ok(BoolValue(a != b))
            BinaryOp.LT -> ok(BoolValue(a < b))
            BinaryOp.LE -> ok(BoolValue(a <= b))
            BinaryOp.GT -> ok(BoolValue(a > b))
            BinaryOp.GE -> ok(BoolValue(a >= b))
            BinaryOp.AND, BinaryOp.OR -> invalid()
        }
    }

    fun cast(value: ScalarValue, destination: ScalarType): ScalarResult<IntValue> {
        if (!destination.isInteger || value is FloatValue) return invalid()
        val n = when (value) {
            is IntValue -> value.value
            is BoolValue -> if (value.value) 1 else 0
            is EnumValue -> value.value.toLong()
            is FloatValue, is ArrayValue, is StructValue -> return invalid()
        }
        return ok(IntValue.wrap(destination, n))
    }

    private fun integer(type: ScalarType, value: Long): ScalarResult<IntValue> = ok(IntValue.wrap(type, value))
    private fun <T> ok(value: T): ScalarResult<T> = ScalarResult.Ok(value)
    private fun invalid(): ScalarResult.Error = ScalarResult.Error(ScalarError.INVALID_OPERATOR)
}
