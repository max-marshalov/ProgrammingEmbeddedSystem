package luch.frontend

import luch.grammar.LuchBaseParser as P
import luch.semantics.BinaryOp
import luch.semantics.ScalarType
import luch.semantics.SourceSpan
import luch.semantics.UnaryOp
import org.antlr.v4.runtime.ParserRuleContext
import org.antlr.v4.runtime.tree.TerminalNode

/** Преобразует только дерево после успешного разбора; ANTLR-контексты не покидают адаптер. */
internal class AstBuilder(private val source: SourceMap) {
    private var imports: Map<String, String> = emptyMap()
    fun program(ctx: P.ProgramContext): Program {
        imports = ctx.importDecl().associate { (it.IDENT()?.text ?: it.modulePath().IDENT().last().text) to it.modulePath().text }
        return Program(
            ctx.functionDecl().map(::function), ctx.staticDecl().map(::static),
            ctx.importDecl().map {
                ImportDecl(
                    it.modulePath().text,
                    it.IDENT()?.text ?: it.modulePath().IDENT().last().text,
                    span(it),
                    attributes(it.attribute()),
                )
            },
            ctx.enumDecl().map { decl ->
                EnumDecl(decl.IDENT().text, decl.PUB() != null,
                    decl.enumVariant().map { EnumVariant(it.IDENT().text, it.INTEGER()?.text, span(it)) },
                    span(decl), attributes(decl.attribute()))
            },
            ctx.constDecl().map { decl ->
                val name = decl.IDENT()
                ConstDecl(name.text, token(name), scalarType(decl.scalarType()), expr(decl.expression()), span(decl),
                    decl.PUB() != null, attributes(decl.attribute()))
            },
            ctx.structDecl().map { decl ->
                StructDecl(decl.IDENT().text, token(decl.IDENT()), decl.PUB() != null,
                    decl.structFields()?.structField()?.map { field ->
                        FieldDecl(field.IDENT().text, token(field.IDENT()), scalarType(field.scalarType()), span(field))
                    } ?: emptyList(), span(decl), attributes(decl.attribute()))
            },
        )
    }

    private fun static(ctx: P.StaticDeclContext): StaticDecl {
        val name = ctx.IDENT()
        val atomic = ctx.ATOMIC_U32() != null
        return StaticDecl(name.text, token(name), if (atomic) ScalarType.U32 else scalarType(ctx.scalarType()),
            expr(ctx.expression()), span(ctx), atomic, ctx.PUB() != null, attributes(ctx.attribute()))
    }

    private fun function(ctx: P.FunctionDeclContext): FunctionDecl {
        val name = ctx.IDENT()
        val params = ctx.parameters()?.parameter()?.map { parameter ->
            val paramName = parameter.IDENT()
            Parameter(paramName.text, token(paramName), scalarType(parameter.scalarType()), span(parameter))
        } ?: emptyList()
        return FunctionDecl(name.text, token(name), params, ctx.resultType()?.scalarType()?.let(::scalarType),
            block(ctx.block()), span(ctx), attributes(ctx.attribute()), ctx.PUB() != null)
    }

    private fun attributes(ctx: List<P.AttributeContext>): List<Attribute> = ctx.map(::attribute)

    private fun attribute(ctx: P.AttributeContext): Attribute {
        val args = ctx.attributeArgs()?.attributeArg()?.map(::attributeArgument) ?: emptyList()
        return Attribute(ctx.IDENT().text, args, span(ctx))
    }

    private fun attributeArgument(ctx: P.AttributeArgContext): AttributeArgument = when {
        ctx.ASSIGN() != null -> AttributeArgument.KeyValue(
            ctx.IDENT(0).text, unquote(ctx.STRING().text), span(ctx),
        )
        ctx.LPAREN() != null -> AttributeArgument.Call(
            ctx.IDENT(0).text, ctx.attributeArgs()?.attributeArg()?.map(::attributeArgument) ?: emptyList(), span(ctx),
        )
        ctx.DOUBLE_COLON() != null -> AttributeArgument.Path(
            ctx.IDENT(0).text, ctx.IDENT(1).text, ctx.IDENT(2).text, span(ctx),
        )
        ctx.STRING() != null -> AttributeArgument.Text(unquote(ctx.STRING().text), span(ctx))
        else -> AttributeArgument.Identifier(ctx.IDENT(0).text, span(ctx))
    }

    private fun unquote(raw: String): String {
        val body = raw.substring(1, raw.length - 1)
        val result = StringBuilder(body.length)
        var index = 0
        while (index < body.length) {
            val ch = body[index]
            if (ch == '\\' && index + 1 < body.length) {
                result.append(body[index + 1])
                index += 2
            } else {
                result.append(ch)
                index++
            }
        }
        return result.toString()
    }

    private fun block(ctx: P.BlockContext): Statement.Block = Statement.Block(ctx.statement().map(::statement), span(ctx))

    private fun statement(ctx: P.StatementContext): Statement = when {
        ctx.LET() != null -> {
            val name = ctx.IDENT()
            Statement.Let(name.text, token(name), scalarType(ctx.scalarType()), expr(ctx.expression()), span(ctx))
        }
        ctx.ASSIGN() != null -> {
            assignment(unary(ctx.unary()), expr(ctx.expression()), span(ctx))
        }
        ctx.RETURN() != null -> Statement.Return(ctx.expression()?.let(::expr), span(ctx))
        ctx.BREAK() != null -> Statement.Break(span(ctx))
        ctx.CONTINUE() != null -> Statement.Continue(span(ctx))
        ctx.IF() != null -> makeIf(ctx.expression(), ctx.block(), ctx.ifStatement(), ctx.ELSE() != null, span(ctx))
        ctx.WHILE() != null -> Statement.While(expr(ctx.expression()), block(ctx.block(0)), span(ctx))
        ctx.FOR() != null -> Statement.For(ctx.forInit()?.let(::forInit), ctx.expression()?.let(::expr),
            ctx.forStep()?.let(::forStep), block(ctx.block(0)), span(ctx))
        ctx.SWITCH() != null -> Statement.Switch(expr(ctx.expression()), ctx.switchArm().map { arm ->
            SwitchArm(arm.switchLabel().map { labelLogicalOr(it.labelLogicalOr()) }, block(arm.block()), span(arm))
        }, span(ctx))
        ctx.CRITICAL() != null -> Statement.Critical(block(ctx.block(0)), span(ctx))
        ctx.block().isNotEmpty() -> block(ctx.block(0))
        else -> Statement.ExpressionStatement(expr(ctx.expression()), span(ctx))
    }

    private fun ifStatement(ctx: P.IfStatementContext): Statement.If =
        makeIf(ctx.expression(), ctx.block(), ctx.ifStatement(), ctx.ELSE() != null, span(ctx))

    private fun forInit(ctx: P.ForInitContext): Statement {
        ctx.forStep()?.let { return forStep(it) }
        val name = ctx.IDENT()
        return Statement.Let(name.text, token(name), scalarType(ctx.scalarType()), expr(ctx.expression()), span(ctx))
    }

    private fun forStep(ctx: P.ForStepContext): Statement = if (ctx.ASSIGN() != null) {
        assignment(unary(ctx.unary()), expr(ctx.expression()), span(ctx))
    } else Statement.ExpressionStatement(expr(ctx.expression()), span(ctx))

    private fun assignment(target: Expression, value: Expression, span: SourceSpan): Statement =
        if (target is Expression.Name) Statement.Assign(target.name, target.span, value, span)
        else Statement.IndexedAssign(target, value, span)

    private fun makeIf(
        condition: P.ExpressionContext, blocks: List<P.BlockContext>, nested: P.IfStatementContext?,
        hasElse: Boolean, span: SourceSpan,
    ): Statement.If {
        val otherwise = if (nested != null) ifStatement(nested) else if (hasElse) block(blocks[1]) else null
        return Statement.If(expr(condition), block(blocks[0]), otherwise, span)
    }

    private fun expr(ctx: P.ExpressionContext): Expression = logicalOr(ctx.logicalOr())
    private fun logicalOr(ctx: P.LogicalOrContext): Expression = fold(ctx, ctx.logicalAnd().map(::logicalAnd))
    private fun logicalAnd(ctx: P.LogicalAndContext): Expression = fold(ctx, ctx.comparison().map(::comparison))
    private fun comparison(ctx: P.ComparisonContext): Expression = fold(ctx, ctx.additive().map(::additive))
    private fun additive(ctx: P.AdditiveContext): Expression = fold(ctx, ctx.multiplicative().map(::multiplicative))
    private fun multiplicative(ctx: P.MultiplicativeContext): Expression = fold(ctx, ctx.castExpr().map(::cast))
    private fun labelLogicalOr(ctx: P.LabelLogicalOrContext): Expression = fold(ctx, ctx.labelLogicalAnd().map(::labelLogicalAnd))
    private fun labelLogicalAnd(ctx: P.LabelLogicalAndContext): Expression = fold(ctx, ctx.labelComparison().map(::labelComparison))
    private fun labelComparison(ctx: P.LabelComparisonContext): Expression = fold(ctx, ctx.labelAdditive().map(::labelAdditive))
    private fun labelAdditive(ctx: P.LabelAdditiveContext): Expression = fold(ctx, ctx.multiplicative().map(::multiplicative))

    private fun fold(ctx: ParserRuleContext, operands: List<Expression>): Expression {
        var result = operands[0]
        for (i in 1 until operands.size) {
            val right = operands[i]
            result = Expression.Binary(binaryOp(ctx.getChild(2 * i - 1).text), result, right, union(result.span, right.span))
        }
        return result
    }

    private fun cast(ctx: P.CastExprContext): Expression {
        var result = unary(ctx.unary())
        for (type in ctx.scalarType()) {
            result = Expression.Cast(result, scalarType(type), union(result.span, span(type)))
        }
        return result
    }

    private fun unary(ctx: P.UnaryContext): Expression {
        ctx.postfix()?.let { return postfix(it) }
        if (ctx.REF() != null || ctx.MREF() != null)
            return Expression.Borrow(ctx.MREF() != null, unary(ctx.unary()), span(ctx))
        if (ctx.STAR() != null) return Expression.Deref(unary(ctx.unary()), span(ctx))
        val op = when (ctx.start.text) {
            "-" -> UnaryOp.NEGATE
            "!" -> UnaryOp.NOT
            "~" -> UnaryOp.BIT_NOT
            else -> error("Unexpected unary operator")
        }
        return Expression.Unary(op, unary(ctx.unary()), span(ctx))
    }

    private fun postfix(ctx: P.PostfixContext): Expression {
        var result = primary(ctx.primary())
        for (suffix in ctx.postfixSuffix()) {
            result = if (suffix.DOT() != null)
                Expression.Field(result, suffix.IDENT().text, token(suffix.IDENT()), union(result.span, span(suffix)))
            else if (suffix.LBRACKET() != null) {
                val sub = suffix.subscript()
                val values = sub.expression()
                if (sub.DOT_DOT() == null) Expression.Index(result, expr(values.single()), union(result.span, span(suffix)))
                else {
                    val before = values.firstOrNull { it.start.startIndex < sub.DOT_DOT().symbol.startIndex }
                    val after = values.firstOrNull { it.start.startIndex > sub.DOT_DOT().symbol.startIndex }
                    Expression.Range(result, before?.let(::expr), after?.let(::expr), union(result.span, span(suffix)))
                }
            }
            else Expression.Call(result, suffix.arguments()?.expression()?.map(::expr) ?: emptyList(), union(result.span, span(suffix)))
        }
        return result
    }

    private fun primary(ctx: P.PrimaryContext): Expression = when {
        ctx.structLiteral() != null -> {
            val value = ctx.structLiteral()
            Expression.StructLiteral(value.IDENT().joinToString(".") { it.text }, union(token(value.IDENT().first()), token(value.IDENT().last())), value.fieldInitializer().map {
                FieldInitializer(it.IDENT().text, token(it.IDENT()), expr(it.expression()), span(it))
            }, span(value))
        }
        ctx.arrayLiteral() != null -> {
            val array = ctx.arrayLiteral()
            val values = array.expression().map(::expr)
            Expression.ArrayLiteral(if (array.SEMI() != null) values.take(1) else values,
                if (array.SEMI() != null) values[1] else null, span(array))
        }
        ctx.FLOAT_LITERAL() != null -> Expression.FloatLiteral(ctx.FLOAT_LITERAL().text, span(ctx))
        ctx.INTEGER() != null -> Expression.IntLiteral(ctx.INTEGER().text, span(ctx))
        ctx.TRUE() != null -> Expression.BoolLiteral(true, span(ctx))
        ctx.FALSE() != null -> Expression.BoolLiteral(false, span(ctx))
        ctx.enumValue() != null -> {
            val names = ctx.enumValue().IDENT().map { it.text }
            Expression.EnumVariant(names.dropLast(1).joinToString("."), names.last(), span(ctx))
        }
        ctx.IDENT() != null -> Expression.Name(ctx.IDENT().text, span(ctx))
        ctx.builtinCall() != null -> {
            val builtin = ctx.builtinCall()
            val name = builtin.BUILTIN_NAME()
            val args = builtin.arguments()?.expression()?.map(::expr) ?: emptyList()
            Expression.BuiltinCall(name.text, token(name), args, span(builtin))
        }
        else -> Expression.Group(expr(ctx.expression()), span(ctx))
    }

    private fun scalarType(ctx: P.ScalarTypeContext): ScalarType {
        ctx.referenceType()?.let { ref ->
            val target = scalarType(ref.scalarType())
            return ScalarType.Ref(if (ref.LBRACKET() != null) ScalarType.Slice(target) else target, ref.MREF() != null)
        }
        val base = ctx.baseType()
        var result = ScalarType.entries.firstOrNull { it.spelling == base.text }
            ?: ScalarType.Named(if (base.DOT() != null) {
                "${imports[base.IDENT(0).text] ?: base.IDENT(0).text}.${base.IDENT(1).text}"
            } else base.text, if (base.DOT() != null) base.IDENT(0).text else null)
        for (count in ctx.expression().asReversed())
            result = ScalarType.ArraySyntax(result, expr(count), span(count))
        return result
    }
    private fun span(ctx: ParserRuleContext): SourceSpan = source.span(ctx.start.startIndex, ctx.stop.stopIndex + 1)
    private fun token(node: TerminalNode): SourceSpan = source.token(node.symbol)
    private fun union(left: SourceSpan, right: SourceSpan): SourceSpan = SourceSpan(left.file, left.start, right.end)

    private fun binaryOp(text: String): BinaryOp = when (text) {
        "+" -> BinaryOp.ADD; "-" -> BinaryOp.SUB; "*" -> BinaryOp.MUL
        "/" -> BinaryOp.DIV; "%" -> BinaryOp.REM; "+|" -> BinaryOp.SAT_ADD; "-|" -> BinaryOp.SAT_SUB
        "&" -> BinaryOp.BIT_AND; "|" -> BinaryOp.BIT_OR; "^" -> BinaryOp.BIT_XOR
        "<<" -> BinaryOp.SHL; ">>" -> BinaryOp.SHR
        "==" -> BinaryOp.EQ; "!=" -> BinaryOp.NE; "<" -> BinaryOp.LT
        "<=" -> BinaryOp.LE; ">" -> BinaryOp.GT; ">=" -> BinaryOp.GE
        "&&" -> BinaryOp.AND; "||" -> BinaryOp.OR
        else -> error("Unexpected binary operator")
    }
}
