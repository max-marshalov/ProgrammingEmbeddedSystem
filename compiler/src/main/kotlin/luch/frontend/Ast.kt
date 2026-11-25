package luch.frontend

import luch.semantics.BinaryOp
import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import luch.semantics.UnaryOp

/** Исходные синтаксические деревья не содержат объектов ANTLR. */
data class Program(
    val functions: List<FunctionDecl>, val statics: List<StaticDecl> = emptyList(),
    val imports: List<ImportDecl> = emptyList(), val enums: List<EnumDecl> = emptyList(),
    val constants: List<ConstDecl> = emptyList(),
    val structs: List<StructDecl> = emptyList(),
)

data class StructDecl(
    val name: String, val nameSpan: SourceSpan, val public: Boolean, val fields: List<FieldDecl>,
    val span: SourceSpan, val attributes: List<Attribute> = emptyList(),
)
data class FieldDecl(val name: String, val nameSpan: SourceSpan, val type: ScalarType, val span: SourceSpan)
data class FieldInitializer(val name: String, val nameSpan: SourceSpan, val value: Expression, val span: SourceSpan)

data class ImportDecl(
    val module: String, val alias: String, val span: SourceSpan,
    val attributes: List<Attribute> = emptyList(),
)
data class EnumVariant(val name: String, val literal: String?, val span: SourceSpan)
data class EnumDecl(
    val name: String, val public: Boolean, val variants: List<EnumVariant>,
    val span: SourceSpan, val attributes: List<Attribute> = emptyList(),
)

/** Attribute arguments are deliberately a small tree; only cfg and isr are understood. */
data class Attribute(val name: String, val arguments: List<AttributeArgument>, val span: SourceSpan)

sealed interface AttributeArgument {
    val span: SourceSpan

    /** `alias.Enum::Variant`, used by isr. */
    data class Path(val alias: String, val enumName: String, val variant: String, override val span: SourceSpan) : AttributeArgument
    /** `key = "value"`, used by cfg. */
    data class KeyValue(val key: String, val value: String, override val span: SourceSpan) : AttributeArgument
    /** `any(...)`, `all(...)`, `not(...)` inside cfg. */
    data class Call(val name: String, val arguments: List<AttributeArgument>, override val span: SourceSpan) : AttributeArgument
    /** Bare identifier. */
    data class Identifier(val value: String, override val span: SourceSpan) : AttributeArgument
    /** Double-quoted compile-time text. */
    data class Text(val value: String, override val span: SourceSpan) : AttributeArgument
}

/** Const обозначает значение, а не объект хранения. */
data class ConstDecl(
    val name: String,
    val nameSpan: SourceSpan,
    val type: ScalarType,
    val initializer: Expression,
    val span: SourceSpan,
    val public: Boolean = false,
    val attributes: List<Attribute> = emptyList(),
)

data class StaticDecl(
    val name: String,
    val nameSpan: SourceSpan,
    val type: ScalarType,
    val initializer: Expression,
    val span: SourceSpan,
    val atomic: Boolean = false,
    val public: Boolean = false,
    val attributes: List<Attribute> = emptyList(),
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
    val public: Boolean = false,
)

data class Parameter(val name: String, val nameSpan: SourceSpan, val type: ScalarType, val span: SourceSpan)

/** Пустой список labels обозначает единственный wildcard, а не пустую case-ветку. */
data class SwitchArm(val labels: List<Expression>, val body: Statement.Block, val span: SourceSpan)

sealed interface Statement {
    val span: SourceSpan

    data class Block(val statements: List<Statement>, override val span: SourceSpan) : Statement
    data class Let(val name: String, val nameSpan: SourceSpan, val type: ScalarType, val initializer: Expression, override val span: SourceSpan) : Statement
    data class Assign(val name: String, val nameSpan: SourceSpan, val value: Expression, override val span: SourceSpan) : Statement
    data class IndexedAssign(val target: Expression, val value: Expression, override val span: SourceSpan) : Statement
    data class ExpressionStatement(val expression: Expression, override val span: SourceSpan) : Statement
    data class If(val condition: Expression, val thenBranch: Block, val elseBranch: Statement?, override val span: SourceSpan) : Statement
    data class While(val condition: Expression, val body: Block, override val span: SourceSpan) : Statement
    data class Switch(val operand: Expression, val arms: List<SwitchArm>, override val span: SourceSpan) : Statement
    /** Части заголовка не включают разделяющие ';'; null-условие означает true. */
    data class For(val initializer: Statement?, val condition: Expression?, val step: Statement?, val body: Block, override val span: SourceSpan) : Statement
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
    data class Borrow(val mutable: Boolean, val operand: Expression, override val span: SourceSpan) : Expression
    data class Deref(val operand: Expression, override val span: SourceSpan) : Expression
    data class Range(val base: Expression, val start: Expression?, val end: Expression?, override val span: SourceSpan) : Expression
    data class StructLiteral(val name: String, val nameSpan: SourceSpan, val fields: List<FieldInitializer>, override val span: SourceSpan) : Expression
    data class Field(val base: Expression, val name: String, val nameSpan: SourceSpan, override val span: SourceSpan) : Expression
    data class ArrayLiteral(val elements: List<Expression>, val count: Expression?, override val span: SourceSpan) : Expression
    data class Index(val base: Expression, val index: Expression, override val span: SourceSpan) : Expression
    data class Name(val name: String, override val span: SourceSpan) : Expression
    data class EnumVariant(val qualifier: String, val variant: String, override val span: SourceSpan) : Expression
    data class Unary(val op: UnaryOp, val operand: Expression, override val span: SourceSpan) : Expression
    data class Binary(val op: BinaryOp, val left: Expression, val right: Expression, override val span: SourceSpan) : Expression
    data class Cast(val operand: Expression, val destination: ScalarType, override val span: SourceSpan) : Expression
    data class Call(val callee: Expression, val arguments: List<Expression>, override val span: SourceSpan) : Expression
    /** Встроенная функция не является значением и не сводится к обычному вызову. */
    data class BuiltinCall(val name: String, val nameSpan: SourceSpan, val arguments: List<Expression>, override val span: SourceSpan) : Expression
    data class Group(val expression: Expression, override val span: SourceSpan) : Expression
}
