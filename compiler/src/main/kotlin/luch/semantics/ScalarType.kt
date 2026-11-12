package luch.semantics

/** Скалярные типы языка. `void` не является типом значения. */
sealed class ScalarType(val spelling: String, val bits: Int, val signed: Boolean) {
    /** ArraySyntax occurs only in the AST; Array is a canonical checked value type. */
    class ArraySyntax(val element: ScalarType, val count: luch.frontend.Expression, val span: SourceSpan) : ScalarType("array", 0, false)
    data class Array(val element: ScalarType, val length: Long) : ScalarType(arraySpelling(element, length), 0, false)

    /** A source name is resolved by the checker, not guessed to be an enum. */
    class Named(val name: String, val sourceAlias: String? = null) : ScalarType(name, 0, false)
    class Struct(val name: String, val fields: List<StructField>, val size: Long, val alignment: Int) : ScalarType(name, 0, false) {
        override fun equals(other: Any?): Boolean = other is Struct && name == other.name
        override fun hashCode(): Int = name.hashCode()
    }

    data class Ref(val target: ScalarType, val mutable: Boolean) : ScalarType("${if (mutable) "mref" else "ref"} ${target.spelling}", 0, false)
    data class Slice(val element: ScalarType) : ScalarType("[${element.spelling}]", 0, false)

    private class Primitive(spelling: String, bits: Int, signed: Boolean) : ScalarType(spelling, bits, signed)
    /** Номинальное имя: локальное E или каноническое stdlib.Irq. */
    class Enum(val name: String, val sourceAlias: String? = null) : ScalarType(name, 8, false) {
        override fun equals(other: Any?): Boolean = other is Enum && name == other.name
        override fun hashCode(): Int = name.hashCode()
    }

    companion object {
        val I8: ScalarType = Primitive("i8", 8, true)
        val I16: ScalarType = Primitive("i16", 16, true)
        val I32: ScalarType = Primitive("i32", 32, true)
        val U8: ScalarType = Primitive("u8", 8, false)
        val U16: ScalarType = Primitive("u16", 16, false)
        val U32: ScalarType = Primitive("u32", 32, false)
        val BOOL: ScalarType = Primitive("bool", 8, false)
        val FLOAT: ScalarType = Primitive("float", 32, true)
        val entries: List<ScalarType> = listOf(I8, I16, I32, U8, U16, U32, BOOL, FLOAT)
    }

    val isInteger: Boolean get() = this !is Ref && this !is Slice && this !is Enum && this !is Named && this !is Struct && this !is Array && this !is ArraySyntax && this != BOOL && this != FLOAT
    override fun toString(): String = spelling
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

data class EnumValue(override val type: ScalarType.Enum, val value: Int) : ScalarValue {
    init { require(value in 0..255) }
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


private fun arraySpelling(element: ScalarType, length: Long): String {
    val text = element.spelling
    val bracket = text.indexOf('[')
    return if (bracket < 0) "$text[$length]" else "${text.substring(0, bracket)}[$length]${text.substring(bracket)}"
}

/** A repeat retains one value, even for a large dimension. */
data class ArrayValue(override val type: ScalarType.Array, val elements: List<ScalarValue>, val repeated: Boolean = false) : ScalarValue {
    fun element(index: Long): ScalarValue = elements[if (repeated) 0 else index.toInt()]
}

fun ScalarType.byteSize(): Long = when (this) {
    is ScalarType.Array -> element.byteSize().let { size ->
        if (size > 0xffff_ffffL / length) 0x1_0000_0000L else length * size
    }
    is ScalarType.Struct -> size
    is ScalarType.Ref -> if (target is ScalarType.Slice) 8 else 4
    is ScalarType.Slice -> error("A slice lvalue has no standalone size")
    is ScalarType.Named -> error("Unresolved named type")
    is ScalarType.ArraySyntax -> error("Unresolved array type")
    else -> (bits / 8).toLong()
}


data class StructField(val name: String, val type: ScalarType, val offset: Long)
data class StructValue(override val type: ScalarType.Struct, val fields: List<ScalarValue>) : ScalarValue

fun ScalarType.byteAlignment(): Int = when (this) {
    is ScalarType.Array -> element.byteAlignment()
    is ScalarType.Struct -> alignment
    is ScalarType.Ref -> 4
    is ScalarType.Slice -> error("A slice lvalue has no standalone alignment")
    is ScalarType.Named, is ScalarType.ArraySyntax -> error("Unresolved type")
    else -> bits / 8
}
