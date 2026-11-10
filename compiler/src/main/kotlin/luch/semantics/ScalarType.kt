package luch.semantics

/** Скалярные типы языка. `void` не является типом значения. */
enum class ScalarType(val spelling: String, val bits: Int, val signed: Boolean) {
    I8("i8", 8, true), I16("i16", 16, true), I32("i32", 32, true),
    U8("u8", 8, false), U16("u16", 16, false), U32("u32", 32, false),
    BOOL("bool", 8, false), FLOAT("float", 32, true);

    val isInteger: Boolean get() = this != BOOL && this != FLOAT
    val min: Long get() {
        require(isInteger)
        return if (signed) -(1L shl (bits - 1)) else 0
    }
    val max: Long get() {
        require(isInteger)
        return if (signed) (1L shl (bits - 1)) - 1 else (1L shl bits) - 1
    }
}

sealed interface ScalarValue {
    val type: ScalarType
}

/** Создание целого значения проверяет диапазон, нормализация есть только у операций. */
class IntValue private constructor(override val type: ScalarType, val value: Long) : ScalarValue {
    override fun equals(other: Any?): Boolean = other is IntValue && type == other.type && value == other.value
    override fun hashCode(): Int = 31 * type.hashCode() + value.hashCode()
    override fun toString(): String = "$value${type.spelling}"

    companion object {
        fun of(type: ScalarType, value: Long): ScalarResult<IntValue> =
            if (!type.isInteger) ScalarResult.Error(ScalarError.EXPECTED_INTEGER)
            else if (value !in type.min..type.max) ScalarResult.Error(ScalarError.OUT_OF_RANGE)
            else ScalarResult.Ok(IntValue(type, value))

        internal fun wrap(type: ScalarType, value: Long): IntValue {
            val modulus = 1L shl type.bits
            val bits = value and (modulus - 1)
            val normalized = if (type.signed && bits >= modulus / 2) bits - modulus else bits
            return IntValue(type, normalized)
        }
    }
}

data class BoolValue(val value: Boolean) : ScalarValue {
    override val type: ScalarType get() = ScalarType.BOOL
}

/** Raw bits keep signed zero and preserve all binary32 constants exactly. */
data class FloatValue(val bits: Int) : ScalarValue {
    override val type: ScalarType get() = ScalarType.FLOAT
    val value: Float get() = Float.fromBits(bits)
    companion object {
        fun of(value: Float): FloatValue = FloatValue(value.toRawBits())
    }
}

enum class ScalarError {
    EXPECTED_INTEGER, TYPE_MISMATCH, INVALID_OPERATOR, OUT_OF_RANGE, DIVISION_BY_ZERO,
    NEGATIVE_SHIFT, CONSTANT_SHIFT_OUT_OF_RANGE
}

sealed interface ScalarResult<out T> {
    data class Ok<T>(val value: T) : ScalarResult<T>
    data class Error(val code: ScalarError) : ScalarResult<Nothing>
}
