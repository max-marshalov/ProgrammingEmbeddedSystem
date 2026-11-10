package luch.checker

import java.math.BigInteger
import java.util.IdentityHashMap
import luch.frontend.Expression
import luch.frontend.FunctionDecl
import luch.frontend.Program
import luch.frontend.StaticDecl
import luch.frontend.Statement
import luch.semantics.*

/** Таблицы индексируются идентичностью AST-узлов, а не их структурным равенством. */
data class CheckedProgram(
    val program: Program,
    val expressionTypes: Map<Expression, ScalarType>,
    val constants: Map<Expression, ScalarValue>,
    val interruptVectors: Map<String, Int> = emptyMap(),
)

enum class CheckCode {
    DUPLICATE_FUNCTION, DUPLICATE_PARAMETER, UNKNOWN_NAME, UNKNOWN_FUNCTION,
    INVALID_CALLEE, WRONG_ARGUMENT_COUNT, TYPE_MISMATCH, INVALID_OPERATOR,
    INVALID_LITERAL, LITERAL_OUT_OF_RANGE, VOID_VALUE, INVALID_RETURN,
    MISSING_RETURN, BREAK_OUTSIDE_LOOP, CONTINUE_OUTSIDE_LOOP,
    DIVISION_BY_ZERO, INVALID_CONSTANT_SHIFT, UNKNOWN_BUILTIN, UNALIGNED_ADDRESS,
    DUPLICATE_STATIC, DUPLICATE_MODULE_NAME, NON_CONSTANT_INITIALIZER,
    UNKNOWN_ATTRIBUTE, INVALID_ISR, DUPLICATE_ISR, UNKNOWN_IRQ_VARIANT, INVALID_IRQ_VECTOR,
    DIRECT_ISR_CALL, SHADOWED_MODULE, INVALID_ATOMIC_TARGET, ATOMIC_ACCESS
}

data class CheckDiagnostic(val code: CheckCode, val span: SourceSpan, val message: String)

sealed interface CheckResult {
    data class Success(val checked: CheckedProgram) : CheckResult
    data class Failure(val diagnostics: List<CheckDiagnostic>) : CheckResult
}

/** Проверка одного модуля: функции предварительно собираются для взаимной рекурсии. */
object Checker {
    fun check(program: Program, irqAliases: Map<String, Map<String, Int>> = emptyMap()): CheckResult =
        Analysis(program, irqAliases).run()
}

private class Analysis(private val program: Program, private val irqAliases: Map<String, Map<String, Int>>) {
    private val functions = linkedMapOf<String, FunctionDecl>()
    private val statics = linkedMapOf<String, StaticDecl>()
    private val scopes = mutableListOf<MutableMap<String, ScalarType>>()
    private val types = IdentityHashMap<Expression, ScalarType>()
    private val constants = IdentityHashMap<Expression, ScalarValue>()
    private val diagnostics = mutableListOf<CheckDiagnostic>()
    private val interrupts = linkedMapOf<String, Int>()
    private var currentReturnType: ScalarType? = null
    private var loopDepth = 0

    fun run(): CheckResult {
        for (function in program.functions) {
            if (functions.putIfAbsent(function.name, function) != null)
                report(CheckCode.DUPLICATE_FUNCTION, function.nameSpan, "Duplicate function '${function.name}'")
        }
        for (declaration in program.statics) {
            if (statics.putIfAbsent(declaration.name, declaration) != null)
                report(CheckCode.DUPLICATE_STATIC, declaration.nameSpan, "Duplicate static '${declaration.name}'")
            if (functions.containsKey(declaration.name))
                report(CheckCode.DUPLICATE_MODULE_NAME, declaration.nameSpan, "Duplicate module name '${declaration.name}'")
        }
        for (declaration in program.statics) {
            val before = diagnostics.size
            expression(declaration.initializer, declaration.type)
            if (diagnostics.size == before && constants[declaration.initializer] == null)
                report(CheckCode.NON_CONSTANT_INITIALIZER, declaration.initializer.span, "Static initializer must be constant")
        }
        val usedVectors = mutableSetOf<Int>()
        for (function in program.functions) {
            var isrCount = 0
            for (attribute in function.attributes) {
                if (attribute.name != "isr") {
                    report(CheckCode.UNKNOWN_ATTRIBUTE, attribute.span, "Unknown attribute '${attribute.name}'")
                    continue
                }
                isrCount++
                if (isrCount > 1) {
                    report(CheckCode.DUPLICATE_ISR, attribute.span, "A function may have only one ISR attribute")
                    continue
                }
                if (function.name == "main" || function.parameters.isNotEmpty() || function.returnType != null)
                    report(CheckCode.INVALID_ISR, attribute.span, "ISR must not be main and must have no parameters or return value")
                val variants = irqAliases[attribute.alias]
                val vector = if (attribute.enumName == "Irq") variants?.get(attribute.variant) else null
                if (vector == null) {
                    report(CheckCode.UNKNOWN_IRQ_VARIANT, attribute.span, "ISR requires a variant of imported stdlib.Irq")
                    continue
                }
                if (vector != 15 && (vector !in 16..97 || vector in setOf(77, 78, 94, 95))) {
                    report(CheckCode.INVALID_IRQ_VECTOR, attribute.span, "IRQ vector is reserved or unavailable on both profiles")
                    continue
                }
                if (!usedVectors.add(vector)) report(CheckCode.DUPLICATE_ISR, attribute.span, "IRQ vector $vector has multiple handlers")
                interrupts[function.name] = vector
            }
        }
        for (function in program.functions) checkFunction(function)
        return if (diagnostics.isEmpty()) CheckResult.Success(CheckedProgram(program, types, constants, interrupts))
        else CheckResult.Failure(diagnostics.toList())
    }

    private fun checkFunction(function: FunctionDecl) {
        scopes.clear()
        scopes.add(mutableMapOf())
        currentReturnType = function.returnType
        loopDepth = 0
        for (parameter in function.parameters) {
            if (parameter.name in irqAliases)
                report(CheckCode.SHADOWED_MODULE, parameter.nameSpan, "A module alias cannot be shadowed")
            if (scopes.last().putIfAbsent(parameter.name, parameter.type) != null)
                report(CheckCode.DUPLICATE_PARAMETER, parameter.nameSpan, "Duplicate parameter '${parameter.name}'")
        }
        val flow = block(function.body)
        if (function.returnType != null && flow.normal)
            report(CheckCode.MISSING_RETURN, function.body.span, "Function may reach its end without returning a value")
    }

    // breaks относится к ближайшему окружающему циклу и не проходит через вложенный while.
    private data class Flow(val normal: Boolean, val breaks: Boolean = false)

    private fun block(block: Statement.Block): Flow {
        scopes.add(mutableMapOf())
        var normal = true
        var breaks = false
        for (statement in block.statements) {
            val next = statement(statement)
            if (normal) {
                breaks = breaks || next.breaks
                normal = next.normal
            }
        }
        scopes.removeAt(scopes.lastIndex)
        return Flow(normal, breaks)
    }

    private fun statement(node: Statement): Flow = when (node) {
        is Statement.Block -> block(node)
        is Statement.Let -> {
            expression(node.initializer, node.type)
            if (node.name in irqAliases)
                report(CheckCode.SHADOWED_MODULE, node.nameSpan, "A module alias cannot be shadowed")
            // Инициализатор видит прежнее объявление с тем же именем.
            scopes.last()[node.name] = node.type
            Flow(true)
        }
        is Statement.Assign -> {
            val type = lookup(node.name)
            if (type == null) {
                report(CheckCode.UNKNOWN_NAME, node.nameSpan, "Unknown variable '${node.name}'")
                expression(node.value)
            } else {
                if (atomicStatic(node.name) != null)
                    report(CheckCode.ATOMIC_ACCESS, node.nameSpan, "Atomic static requires an atomic builtin")
                expression(node.value, type)
            }
            Flow(true)
        }
        is Statement.ExpressionStatement -> { expression(node.expression, allowVoid = true); Flow(true) }
        is Statement.If -> {
            expression(node.condition, ScalarType.BOOL)
            val thenFlow = block(node.thenBranch)
            val elseFlow = node.elseBranch?.let { statement(it) } ?: Flow(true)
            when (constants[node.condition]) {
                BoolValue(true) -> thenFlow
                BoolValue(false) -> elseFlow
                else -> Flow(thenFlow.normal || elseFlow.normal, thenFlow.breaks || elseFlow.breaks)
            }
        }
        is Statement.While -> {
            expression(node.condition, ScalarType.BOOL)
            loopDepth++
            val body = block(node.body)
            loopDepth--
            val infinite = constants[node.condition] == BoolValue(true) && !body.breaks
            Flow(!infinite)
        }
        is Statement.Critical -> block(node.body)
        is Statement.Return -> {
            val value = node.value
            if (currentReturnType == null) {
                if (value != null) {
                    report(CheckCode.INVALID_RETURN, node.span, "A void function cannot return a value")
                    expression(value)
                }
            } else if (value == null) {
                report(CheckCode.INVALID_RETURN, node.span, "A value-returning function must return a value")
            } else expression(value, currentReturnType)
            Flow(false)
        }
        is Statement.Break -> {
            if (loopDepth == 0) report(CheckCode.BREAK_OUTSIDE_LOOP, node.span, "'break' is only valid inside a loop")
            Flow(false, loopDepth > 0)
        }
        is Statement.Continue -> {
            if (loopDepth == 0) report(CheckCode.CONTINUE_OUTSIDE_LOOP, node.span, "'continue' is only valid inside a loop")
            Flow(false)
        }
    }

    private fun lookup(name: String): ScalarType? =
        scopes.asReversed().firstNotNullOfOrNull { it[name] } ?: statics[name]?.type

    private fun atomicStatic(name: String): StaticDecl? =
        if (scopes.any { name in it }) null else statics[name]?.takeIf { it.atomic }

    /** Оценка явных ограничений типа без выбора i32 для свободных литералов. */
    private fun hint(node: Expression): ScalarType? = when (node) {
        is Expression.IntLiteral -> literalParts(node.text)?.second
        is Expression.FloatLiteral -> ScalarType.FLOAT
        is Expression.BoolLiteral -> ScalarType.BOOL
        is Expression.Name -> lookup(node.name)
        is Expression.Group -> hint(node.expression)
        is Expression.Cast -> node.destination
        is Expression.Call -> (node.callee as? Expression.Name)?.let { functions[it.name]?.returnType }
        is Expression.BuiltinCall -> BuiltinSignatures.find(node.name)?.let {
            if (it.kind in setOf(BuiltinKind.READ_VOLATILE, BuiltinKind.ATOMIC_LOAD, BuiltinKind.ATOMIC_FETCH_ADD)) it.type else null
        }
        is Expression.Unary -> if (node.op == UnaryOp.NOT) ScalarType.BOOL else hint(node.operand)
        is Expression.Binary -> when (node.op) {
            BinaryOp.EQ, BinaryOp.NE, BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE,
            BinaryOp.AND, BinaryOp.OR -> ScalarType.BOOL
            BinaryOp.SHL, BinaryOp.SHR -> hint(node.left)
            else -> hint(node.left) ?: hint(node.right)
        }
    }

    private fun expression(node: Expression, expected: ScalarType? = null, allowVoid: Boolean = false): ScalarType? {
        val type = when (node) {
            is Expression.IntLiteral -> integerLiteral(node, expected)
            is Expression.FloatLiteral -> floatLiteral(node)
            is Expression.BoolLiteral -> { constants[node] = BoolValue(node.value); ScalarType.BOOL }
            is Expression.Name -> {
                if (atomicStatic(node.name) != null) {
                    report(CheckCode.ATOMIC_ACCESS, node.span, "Atomic static requires an atomic builtin")
                    null
                } else lookup(node.name) ?: run {
                    report(CheckCode.UNKNOWN_NAME, node.span, "Unknown variable '${node.name}'"); null
                }
            }
            is Expression.Group -> {
                val result = expression(node.expression, expected, allowVoid)
                constants[node.expression]?.let { constants[node] = it }
                result
            }
            is Expression.Unary -> unary(node, expected)
            is Expression.Binary -> binary(node, expected)
            is Expression.Cast -> {
                val operand = expression(node.operand)
                if (operand == null) null
                else if (!node.destination.isInteger || operand == ScalarType.FLOAT) {
                    report(CheckCode.INVALID_OPERATOR, node.span, "Invalid cast to '${node.destination.spelling}'"); null
                } else {
                    constants[node.operand]?.let {
                        val folded = ScalarOperations.cast(it, node.destination)
                        if (folded is ScalarResult.Ok) constants[node] = folded.value
                    }
                    node.destination
                }
            }
            is Expression.Call -> call(node, allowVoid)
            is Expression.BuiltinCall -> builtin(node, allowVoid)
        }
        if (type != null) {
            types[node] = type
            if (expected != null && type != expected)
                report(CheckCode.TYPE_MISMATCH, node.span, "Expected '${expected.spelling}', found '${type.spelling}'")
        }
        return type
    }

    private fun literalParts(text: String): Pair<BigInteger, ScalarType?>? {
        val suffix = listOf(ScalarType.I8, ScalarType.I16, ScalarType.I32, ScalarType.U8, ScalarType.U16, ScalarType.U32)
            .firstOrNull { text.endsWith(it.spelling) }
        val raw = (if (suffix == null) text else text.dropLast(suffix.spelling.length)).replace("_", "")
        val radix = when {
            raw.startsWith("0x") -> 16
            raw.startsWith("0b") -> 2
            raw.startsWith("0o") -> 8
            else -> 10
        }
        val digits = if (radix == 10) raw else raw.drop(2)
        val magnitude = digits.toBigIntegerOrNull(radix) ?: return null
        return magnitude to suffix
    }

    private fun integerLiteral(node: Expression.IntLiteral, expected: ScalarType?): ScalarType? {
        val (magnitude, suffix) = literalParts(node.text) ?: run {
            report(CheckCode.INVALID_LITERAL, node.span, "Invalid integer literal"); return null
        }
        val type = suffix ?: expected ?: ScalarType.I32
        if (!type.isInteger) {
            report(CheckCode.TYPE_MISMATCH, node.span, "An integer literal cannot have type '${type.spelling}'"); return null
        }
        if (magnitude > BigInteger.valueOf(type.max)) {
            report(CheckCode.LITERAL_OUT_OF_RANGE, node.span, "Integer literal does not fit '${type.spelling}'"); return null
        }
        constants[node] = (IntValue.of(type, magnitude.toLong()) as ScalarResult.Ok).value
        return type
    }

    private fun floatLiteral(node: Expression.FloatLiteral): ScalarType? {
        val value = node.text.replace("_", "").toFloatOrNull()
        if (value == null) {
            report(CheckCode.INVALID_LITERAL, node.span, "Invalid float literal"); return null
        }
        if (value.isInfinite()) {
            report(CheckCode.LITERAL_OUT_OF_RANGE, node.span, "Float literal exceeds binary32 range"); return null
        }
        constants[node] = FloatValue.of(value)
        return ScalarType.FLOAT
    }

    private fun directLiteral(node: Expression): Expression.IntLiteral? = when (node) {
        is Expression.IntLiteral -> node
        is Expression.Group -> directLiteral(node.expression)
        else -> null
    }

    private fun annotateGroups(node: Expression, type: ScalarType) {
        types[node] = type
        if (node is Expression.Group) annotateGroups(node.expression, type)
    }

    private fun unary(node: Expression.Unary, expected: ScalarType?): ScalarType? {
        val literal = if (node.op == UnaryOp.NEGATE) directLiteral(node.operand) else null
        if (literal != null) {
            val (magnitude, suffix) = literalParts(literal.text) ?: run {
                report(CheckCode.INVALID_LITERAL, literal.span, "Invalid integer literal"); return null
            }
            val type = suffix ?: expected ?: ScalarType.I32
            if (!type.isInteger || !type.signed) {
                report(CheckCode.INVALID_OPERATOR, node.span, "Unary minus requires a signed integer"); return null
            }
            val signed = magnitude.negate()
            if (signed < BigInteger.valueOf(type.min) || signed > BigInteger.valueOf(type.max)) {
                report(CheckCode.LITERAL_OUT_OF_RANGE, literal.span, "Integer literal does not fit '${type.spelling}'"); return null
            }
            annotateGroups(node.operand, type)
            constants[node] = (IntValue.of(type, signed.toLong()) as ScalarResult.Ok).value
            return type
        }
        val operandExpected = if (node.op == UnaryOp.NOT) ScalarType.BOOL else expected
        val operand = expression(node.operand, operandExpected) ?: return null
        val result = ScalarOperations.unaryType(node.op, operand)
        if (result is ScalarResult.Error) {
            report(CheckCode.INVALID_OPERATOR, node.span, "Unary operator cannot be applied to '${operand.spelling}'"); return null
        }
        constants[node.operand]?.let {
            val folded = ScalarOperations.unary(node.op, it)
            if (folded is ScalarResult.Ok) constants[node] = folded.value
        }
        return (result as ScalarResult.Ok).value
    }

    private fun binary(node: Expression.Binary, expected: ScalarType?): ScalarType? {
        val comparison = node.op in setOf(BinaryOp.EQ, BinaryOp.NE, BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE)
        val logical = node.op == BinaryOp.AND || node.op == BinaryOp.OR
        val shift = node.op == BinaryOp.SHL || node.op == BinaryOp.SHR
        val inferred = when {
            logical -> ScalarType.BOOL
            comparison -> hint(node.left) ?: hint(node.right)
            else -> expected ?: hint(node.left) ?: if (shift) null else hint(node.right)
        }
        val left = expression(node.left, inferred)
        val right = expression(node.right, if (shift) null else inferred)
        if (left == null || right == null) return null
        val result = ScalarOperations.binaryType(node.op, left, right)
        if (result is ScalarResult.Error) {
            report(if (result.code == ScalarError.TYPE_MISMATCH) CheckCode.TYPE_MISMATCH else CheckCode.INVALID_OPERATOR,
                node.span, "Invalid operand types '${left.spelling}' and '${right.spelling}'")
            return null
        }
        val leftValue = constants[node.left]
        val rightValue = constants[node.right]
        if ((node.op == BinaryOp.DIV || node.op == BinaryOp.REM) && rightValue is IntValue && rightValue.value == 0L) {
            report(CheckCode.DIVISION_BY_ZERO, node.right.span, "Constant divisor is zero")
        } else if (shift && rightValue is IntValue && (rightValue.value < 0 || rightValue.value >= left.bits)) {
            report(CheckCode.INVALID_CONSTANT_SHIFT, node.right.span, "Constant shift is outside the operand width")
        } else if (leftValue != null && rightValue != null) {
            val folded = ScalarOperations.binary(node.op, leftValue, rightValue, constantShift = shift)
            if (folded is ScalarResult.Ok) constants[node] = folded.value
        }
        return (result as ScalarResult.Ok).value
    }

    private fun call(node: Expression.Call, allowVoid: Boolean): ScalarType? {
        val name = node.callee as? Expression.Name
        if (name == null) {
            report(CheckCode.INVALID_CALLEE, node.callee.span, "Only named functions can be called")
            node.arguments.forEach { expression(it) }
            return null
        }
        val function = functions[name.name]
        if (function == null) {
            report(CheckCode.UNKNOWN_FUNCTION, name.span, "Unknown function '${name.name}'")
            node.arguments.forEach { expression(it) }
            return null
        }
        if (name.name in interrupts)
            report(CheckCode.DIRECT_ISR_CALL, name.span, "Interrupt handlers cannot be called directly")
        if (node.arguments.size != function.parameters.size)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "Function '${name.name}' expects ${function.parameters.size} arguments")
        node.arguments.forEachIndexed { index, argument -> expression(argument, function.parameters.getOrNull(index)?.type) }
        if (function.returnType == null && !allowVoid)
            report(CheckCode.VOID_VALUE, node.span, "A void function call has no value")
        return function.returnType
    }

    private fun builtin(node: Expression.BuiltinCall, allowVoid: Boolean): ScalarType? {
        val signature = BuiltinSignatures.find(node.name)
        if (signature == null) {
            report(CheckCode.UNKNOWN_BUILTIN, node.nameSpan, "Unknown builtin '${node.name}'")
            node.arguments.forEach { expression(it) }
            return null
        }
        if (signature.kind in setOf(BuiltinKind.ATOMIC_LOAD, BuiltinKind.ATOMIC_STORE, BuiltinKind.ATOMIC_FETCH_ADD))
            return atomicBuiltin(node, signature.kind, allowVoid)
        val count = when (signature.kind) {
            BuiltinKind.READ_VOLATILE -> 1
            BuiltinKind.WRITE_VOLATILE -> 2
            BuiltinKind.DMB -> 0
            else -> error("Atomic builtin handled above")
        }
        if (node.arguments.size != count)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "Builtin '${node.name}' expects $count arguments")
        node.arguments.forEachIndexed { index, argument ->
            val expected = when {
                signature.kind == BuiltinKind.DMB -> null
                index == 0 -> ScalarType.U32
                index == 1 && signature.kind == BuiltinKind.WRITE_VOLATILE -> signature.type
                else -> null
            }
            val actual = expression(argument, expected)
            if (index == 0 && actual == ScalarType.U32 && signature.type != null) {
                val constantAddress = constants[argument] as? IntValue
                val alignment = signature.type.bits / 8
                if (constantAddress != null && constantAddress.value % alignment != 0L)
                    report(CheckCode.UNALIGNED_ADDRESS, argument.span,
                        "Constant address must be aligned to $alignment bytes")
            }
        }
        if (signature.kind != BuiltinKind.READ_VOLATILE && !allowVoid)
            report(CheckCode.VOID_VALUE, node.span, "Builtin '${node.name}' has no value")
        // Чтение и запись volatile нельзя вычислять во время проверки.
        return if (signature.kind == BuiltinKind.READ_VOLATILE) signature.type else null
    }

    private fun atomicBuiltin(node: Expression.BuiltinCall, kind: BuiltinKind, allowVoid: Boolean): ScalarType? {
        val count = if (kind == BuiltinKind.ATOMIC_LOAD) 1 else 2
        if (node.arguments.size != count)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "Builtin '${node.name}' expects $count arguments")
        node.arguments.forEachIndexed { index, argument ->
            if (index == 0) {
                val target = argument as? Expression.Name
                if (target == null || atomicStatic(target.name) == null) {
                    report(CheckCode.INVALID_ATOMIC_TARGET, argument.span, "Expected an unshadowed atomic_u32 static")
                    if (target == null) expression(argument)
                }
            } else expression(argument, if (index == 1) ScalarType.U32 else null)
        }
        if (kind == BuiltinKind.ATOMIC_STORE && !allowVoid)
            report(CheckCode.VOID_VALUE, node.span, "Atomic store has no value")
        return if (kind == BuiltinKind.ATOMIC_STORE) null else ScalarType.U32
    }

    private fun report(code: CheckCode, span: SourceSpan, message: String) {
        diagnostics.add(CheckDiagnostic(code, span, message))
    }
}
