package luch.semantics

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FloatConstantTest {
    private fun unary(op: UnaryOp, a: FloatValue): FloatValue =
        (ScalarOperations.unary(op, a) as ScalarResult.Ok).value as FloatValue

    private fun binary(op: BinaryOp, a: FloatValue, b: FloatValue): ScalarValue =
        (ScalarOperations.binary(op, a, b) as ScalarResult.Ok).value

    @Test fun `constant folding follows binary32 nan signed zero and ties to even`() {
        val zero = FloatValue.of(0.0f)
        val negativeZero = unary(UnaryOp.NEGATE, zero)
        assertEquals(Int.MIN_VALUE, negativeZero.bits)
        val nan = binary(BinaryOp.DIV, zero, zero) as FloatValue
        assertTrue(nan.value.isNaN())
        assertFalse((binary(BinaryOp.EQ, nan, nan) as BoolValue).value)
        assertTrue((binary(BinaryOp.NE, nan, nan) as BoolValue).value)
        assertFalse((binary(BinaryOp.LT, nan, zero) as BoolValue).value)
        val rounded = binary(BinaryOp.ADD, FloatValue.of(16777216.0f), FloatValue.of(1.0f)) as FloatValue
        assertEquals(0x4b800000, rounded.bits)
        val infinity = binary(BinaryOp.DIV, FloatValue.of(1.0f), negativeZero) as FloatValue
        assertEquals(0xff800000.toInt(), infinity.bits)
    }

    @Test fun `static float initializers retain binary32 encodings`() {
        val source = """
            static plus: float = 0.0;
            static minus: float = -0.0;
            static tiny: float = 1.0e-45;
            static rounded: float = 16777216.0 + 1.0;
            static not_a_number: float = 0.0 / 0.0;
            fn main() {}
        """.trimIndent()
        val result = assertInstanceOf(CompileResult.Success::class.java, Compiler.compileProgram("main.luch", source.toByteArray()))
        fun bits(name: String): Int {
            val match = Regex("@luch\\.static\\.$name = internal global float bitcast \\(i32 (-?\\d+) to float\\)")
                .find(result.llvmIr) ?: error("Missing static $name in ${result.llvmIr}")
            return match.groupValues[1].toInt()
        }
        assertEquals(0, bits("plus"))
        assertEquals(Int.MIN_VALUE, bits("minus"))
        assertEquals(1, bits("tiny"))
        assertEquals(0x4b800000, bits("rounded"))
        val nanBits = bits("not_a_number")
        assertEquals(0x7f800000, nanBits and 0x7f800000)
        assertTrue((nanBits and 0x007fffff) != 0)
    }
}
