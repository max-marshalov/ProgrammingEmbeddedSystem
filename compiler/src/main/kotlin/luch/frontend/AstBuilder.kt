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
    fun program(ctx: P.ProgramContext): Program = Program(
        ctx.functionDecl().map(::function), ctx.staticDecl().map(::static),
        ctx.importDecl().map { ImportDecl(it.IDENT(0).text, it.IDENT().last().text, span(it)) },
        ctx.enumDecl().map { decl ->
            EnumDecl(decl.IDENT().text, decl.PUB() != null,
                decl.enumVariant().map { EnumVariant(it.IDENT().text, it.INTEGER()?.text, span(it)) }, span(decl))
        },
    )

    private fun static(ctx: P.StaticDeclContext): StaticDecl {
        val name = ctx.IDENT()
        val atomic = ctx.ATOMIC_U32() != null
        return StaticDecl(name.text, token(name), if (atomic) ScalarType.U32 else scalarType(ctx.scalarType()),
            expr(ctx.expression()), span(ctx), atomic)
    }

    private fun function(ctx: P.FunctionDeclContext): FunctionDecl {
        val name = ctx.IDENT()
        val params = ctx.parameters()?.parameter()?.map { parameter ->
            val paramName = parameter.IDENT()
            Parameter(paramName.text, token(paramName), scalarType(parameter.scalarType()), span(parameter))
        } ?: emptyList()
        val attributes = ctx.attribute().map {
            Attribute(it.IDENT(0).text, it.IDENT(1).text, it.IDENT(2).text, it.IDENT(3).text, span(it))
        }
        return FunctionDecl(name.text, token(name), params, ctx.resultType()?.scalarType()?.let(::scalarType), block(ctx.block()), span(ctx), attributes)
    }

    private fun block(ctx: P.BlockContext): Statement.Block = Statement.Block(ctx.statement().map(::statement), span(ctx))

    private fun statement(ctx: P.StatementContext): Statement = when {
        ctx.LET() != null -> {
            val name = ctx.IDENT()
            Statement.Let(name.text, token(name), scalarType(ctx.scalarType()), expr(ctx.expression()), span(ctx))
        }
        ctx.ASSIGN() != null -> {
            val name = ctx.IDENT()
            Statement.Assign(name.text, token(name), expr(ctx.expression()), span(ctx))
        }
        ctx.RETURN() != null -> Statement.Return(ctx.expression()?.let(::expr), span(ctx))
        ctx.BREAK() != null -> Statement.Break(span(ctx))
        ctx.CONTINUE() != null -> Statement.Continue(span(ctx))
        ctx.IF() != null -> makeIf(ctx.expression(), ctx.block(), ctx.ifStatement(), ctx.ELSE() != null, span(ctx))
        ctx.WHILE() != null -> Statement.While(expr(ctx.expression()), block(ctx.block(0)), span(ctx))
        ctx.CRITICAL() != null -> Statement.Critical(block(ctx.block(0)), span(ctx))
        ctx.block().isNotEmpty() -> block(ctx.block(0))
        else -> Statement.ExpressionStatement(expr(ctx.expression()), span(ctx))
    }

    private fun ifStatement(ctx: P.IfStatementContext): Statement.If =
        makeIf(ctx.expression(), ctx.block(), ctx.ifStatement(), ctx.ELSE() != null, span(ctx))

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
        var i = 1
        while (i < ctx.childCount) {
            i++ // открывающая скобка
            val argContext = ctx.getChild(i) as? P.ArgumentsContext
            val args = argContext?.expression()?.map(::expr) ?: emptyList()
            if (argContext != null) i++
            val closing = ctx.getChild(i) as TerminalNode
            result = Expression.Call(result, args, union(result.span, token(closing)))
            i++
        }
        return result
    }

    private fun primary(ctx: P.PrimaryContext): Expression = when {
        ctx.FLOAT_LITERAL() != null -> Expression.FloatLiteral(ctx.FLOAT_LITERAL().text, span(ctx))
        ctx.INTEGER() != null -> Expression.IntLiteral(ctx.INTEGER().text, span(ctx))
        ctx.TRUE() != null -> Expression.BoolLiteral(true, span(ctx))
        ctx.FALSE() != null -> Expression.BoolLiteral(false, span(ctx))
        ctx.IDENT() != null -> Expression.Name(ctx.IDENT().text, span(ctx))
        ctx.builtinCall() != null -> {
            val builtin = ctx.builtinCall()
            val name = builtin.BUILTIN_NAME()
            val args = builtin.arguments()?.expression()?.map(::expr) ?: emptyList()
            Expression.BuiltinCall(name.text, token(name), args, span(builtin))
        }
        else -> Expression.Group(expr(ctx.expression()), span(ctx))
    }

    private fun scalarType(ctx: P.ScalarTypeContext): ScalarType = ScalarType.entries.first { it.spelling == ctx.text }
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
