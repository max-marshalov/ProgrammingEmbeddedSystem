package luch.checker

import luch.frontend.*
import luch.frontend.Expression
import luch.semantics.*

private val loc = SourceSpan("test.luch", 0, 1)
private fun literal(text: String) = Expression.IntLiteral(text, loc)
private fun bool(value: Boolean) = Expression.BoolLiteral(value, loc)
private fun name(text: String) = Expression.Name(text, loc)
private fun binary(op: BinaryOp, left: Expression, right: Expression) = Expression.Binary(op, left, right, loc)
private fun block(vararg stmts: Statement) = Statement.Block(stmts.toList(), loc)
private fun fn(name: String, result: ScalarType? = null, vararg stmts: Statement) =
    FunctionDecl(name, loc, emptyList(), result, block(*stmts), loc)
private fun let(name: String, type: ScalarType, value: Expression) = Statement.Let(name, loc, type, value, loc)
private fun ret(value: Expression? = null) = Statement.Return(value, loc)
private fun call(name: String, vararg args: Expression) = Expression.Call(name(name), args.toList(), loc)
private fun checkOk(vararg functions: FunctionDecl): CheckedProgram =
    (Checker.check(Program(functions.toList())) as CheckResult.Success).checked
private fun checkError(code: CheckCode, vararg functions: FunctionDecl) {
    val result = Checker.check(Program(functions.toList())) as CheckResult.Failure
    check(result.diagnostics.any { it.code == code }) { "Expected $code, got ${result.diagnostics}" }
    check(result.diagnostics.all { it.span == loc })
}

object CheckerTests {
    @JvmStatic fun main(args: Array<String>) {
        val two = literal("2")
        val three = literal("3")
        val arithmetic = binary(BinaryOp.ADD, two, three)
        val known = literal("5u8")
        val comparison = binary(BinaryOp.EQ, literal("5"), known)
        val checked = checkOk(fn("main", null,
            let("x", ScalarType.U8, arithmetic), let("b", ScalarType.BOOL, comparison)))
        check(checked.expressionTypes[two] == ScalarType.U8)
        check(checked.expressionTypes[three] == ScalarType.U8)
        check(checked.expressionTypes[comparison.left] == ScalarType.U8)
        check((checked.constants[arithmetic] as IntValue).value == 5L)

        val min = Expression.Unary(UnaryOp.NEGATE, Expression.Group(Expression.Group(literal("128i8"), loc), loc), loc)
        val minChecked = checkOk(fn("f", ScalarType.I8, ret(min)))
        check((minChecked.constants[min] as IntValue).value == -128L)
        check(minChecked.expressionTypes[min] == ScalarType.I8)
        checkError(CheckCode.LITERAL_OUT_OF_RANGE, fn("f", ScalarType.I8, ret(literal("128i8"))))
        checkError(CheckCode.INVALID_OPERATOR, fn("f", ScalarType.U8, ret(Expression.Unary(UnaryOp.NEGATE, literal("1u8"), loc))))
        checkError(CheckCode.TYPE_MISMATCH, fn("f", ScalarType.I32, ret(literal("1u8"))))
        checkError(CheckCode.TYPE_MISMATCH, fn("f", ScalarType.BOOL, ret(literal("1"))))
        checkError(CheckCode.TYPE_MISMATCH, fn("f", ScalarType.I32,
            ret(binary(BinaryOp.ADD, literal("1u8"), literal("2u8")))))

        val shadowInitializer = binary(BinaryOp.ADD, name("x"), literal("1"))
        checkOk(fn("f", ScalarType.I32, let("x", ScalarType.I32, literal("1")),
            let("x", ScalarType.I32, shadowInitializer),
            block(let("x", ScalarType.BOOL, bool(true))), ret(name("x"))))
        checkError(CheckCode.UNKNOWN_NAME, fn("f", null, let("x", ScalarType.I32, name("x"))))
        checkError(CheckCode.UNKNOWN_NAME, fn("f", null, block(let("x", ScalarType.I32, literal("1"))), Statement.Assign("x", loc, literal("1"), loc)))

        val parameter = Parameter("n", loc, ScalarType.U8, loc)
        val later = FunctionDecl("later", loc, listOf(parameter), ScalarType.U8, block(ret(name("n"))), loc)
        checkOk(fn("first", ScalarType.U8, ret(call("later", literal("1")))), later)
        checkError(CheckCode.WRONG_ARGUMENT_COUNT, fn("first", null, Statement.ExpressionStatement(call("later"), loc)), later)
        checkError(CheckCode.UNKNOWN_FUNCTION, fn("first", null, Statement.ExpressionStatement(call("missing"), loc)))
        checkError(CheckCode.DUPLICATE_FUNCTION, fn("f"), fn("f"))
        checkError(CheckCode.DUPLICATE_PARAMETER, FunctionDecl("f", loc, listOf(parameter, parameter), null, block(), loc))
        checkError(CheckCode.VOID_VALUE, fn("f", ScalarType.I32, ret(call("g"))), fn("g"))
        checkOk(fn("f", null, Statement.ExpressionStatement(call("g"), loc)), fn("g"))

        checkError(CheckCode.BREAK_OUTSIDE_LOOP, fn("f", null, Statement.Break(loc)))
        checkError(CheckCode.CONTINUE_OUTSIDE_LOOP, fn("f", null, Statement.Continue(loc)))
        checkError(CheckCode.MISSING_RETURN, fn("f", ScalarType.I32, Statement.If(bool(false), block(ret(literal("1"))), null, loc)))
        checkOk(fn("f", ScalarType.I32, Statement.If(bool(true), block(ret(literal("1"))), null, loc)))
        checkOk(fn("f", ScalarType.I32, Statement.While(bool(true), block(Statement.Continue(loc)), loc)))
        checkError(CheckCode.MISSING_RETURN, fn("f", ScalarType.I32, Statement.While(bool(true), block(Statement.Break(loc)), loc)))
        checkOk(fn("f", ScalarType.I32, Statement.While(bool(true), block(
            Statement.While(bool(true), block(Statement.Break(loc)), loc)), loc)))
        checkError(CheckCode.MISSING_RETURN, fn("f", ScalarType.I32, Statement.While(bool(true), block(
            Statement.While(bool(true), block(Statement.Break(loc)), loc), Statement.Break(loc)), loc)))
        checkOk(fn("f", ScalarType.I32, Statement.While(bool(true), block(
            Statement.If(bool(false), block(Statement.Break(loc)), null, loc)), loc)))
        checkError(CheckCode.INVALID_RETURN, fn("f", null, ret(literal("1"))))
        checkError(CheckCode.INVALID_RETURN, fn("f", ScalarType.I32, ret()))

        checkError(CheckCode.DIVISION_BY_ZERO, fn("f", ScalarType.I32, let("x", ScalarType.I32, literal("1")),
            ret(binary(BinaryOp.DIV, name("x"), literal("0")))))
        checkError(CheckCode.INVALID_CONSTANT_SHIFT, fn("f", ScalarType.U8, ret(binary(BinaryOp.SHL, literal("1"), literal("8")))))
        checkError(CheckCode.INVALID_CONSTANT_SHIFT, fn("f", ScalarType.U8, ret(binary(BinaryOp.SHR, literal("1"),
            Expression.Unary(UnaryOp.NEGATE, literal("1"), loc)))))
        println("Checker: all checks passed")
    }
}
