package luch.frontend

import luch.semantics.BinaryOp
import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import luch.semantics.UnaryOp

/** Исходные синтаксические деревья не содержат объектов ANTLR. */
data class Program(
    val functions: List<FunctionDecl>, val statics: List<StaticDecl> = emptyList(),
    val imports: List<ImportDecl> = emptyList(), val enums: List<EnumDecl> = emptyList(),
)

data class ImportDecl(val module: String, val alias: String, val span: SourceSpan)
data class EnumVariant(val name: String, val literal: String?, val span: SourceSpan)
data class EnumDecl(val name: String, val public: Boolean, val variants: List<EnumVariant>, val span: SourceSpan)
data class Attribute(val name: String, val alias: String, val enumName: String, val variant: String, val span: SourceSpan)

data class StaticDecl(
    val name: String,
    val nameSpan: SourceSpan,
    val type: ScalarType,
    val initializer: Expression,
    val span: SourceSpan,
    val atomic: Boolean = false,
)

/** Отсутствующий возвращаемый тип обозначает void. */
data class FunctionDecl(
    val name: String,
    val nameSpan: SourceSpan,
    val parameters: List<Parameter>,
    val returnType: ScalarType?,
    val body: Statement.Block,
    val span: SourceSpan,
    val attributes: List<Attribute> = emptyList(),
)

data class Parameter(val name: String, val nameSpan: SourceSpan, val type: ScalarType, val span: SourceSpan)

sealed interface Statement {
    val span: SourceSpan

    data class Block(val statements: List<Statement>, override val span: SourceSpan) : Statement
    data class Let(val name: String, val nameSpan: SourceSpan, val type: ScalarType, val initializer: Expression, override val span: SourceSpan) : Statement
    data class Assign(val name: String, val nameSpan: SourceSpan, val value: Expression, override val span: SourceSpan) : Statement
    data class ExpressionStatement(val expression: Expression, override val span: SourceSpan) : Statement
    data class If(val condition: Expression, val thenBranch: Block, val elseBranch: Statement?, override val span: SourceSpan) : Statement
    data class While(val condition: Expression, val body: Block, override val span: SourceSpan) : Statement
    data class Critical(val body: Block, override val span: SourceSpan) : Statement
    data class Return(val value: Expression?, override val span: SourceSpan) : Statement
    data class Break(override val span: SourceSpan) : Statement
    data class Continue(override val span: SourceSpan) : Statement
}

sealed interface Expression {
    val span: SourceSpan

    /** Значение и тип литерала определяются в семантической фазе. */
    data class IntLiteral(val text: String, override val span: SourceSpan) : Expression
    data class FloatLiteral(val text: String, override val span: SourceSpan) : Expression
    data class BoolLiteral(val value: Boolean, override val span: SourceSpan) : Expression
    data class Name(val name: String, override val span: SourceSpan) : Expression
    data class Unary(val op: UnaryOp, val operand: Expression, override val span: SourceSpan) : Expression
    data class Binary(val op: BinaryOp, val left: Expression, val right: Expression, override val span: SourceSpan) : Expression
    data class Cast(val operand: Expression, val destination: ScalarType, override val span: SourceSpan) : Expression
    data class Call(val callee: Expression, val arguments: List<Expression>, override val span: SourceSpan) : Expression
    /** Встроенная функция не является значением и не сводится к обычному вызову. */
    data class BuiltinCall(val name: String, val nameSpan: SourceSpan, val arguments: List<Expression>, override val span: SourceSpan) : Expression
    data class Group(val expression: Expression, override val span: SourceSpan) : Expression
}
