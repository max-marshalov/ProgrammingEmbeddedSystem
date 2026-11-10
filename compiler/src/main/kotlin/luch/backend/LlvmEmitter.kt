package luch.backend

import luch.checker.CheckedProgram
import luch.checker.BuiltinKind
import luch.checker.BuiltinSignatures
import luch.frontend.Expression
import luch.frontend.FunctionDecl
import luch.frontend.Statement
import luch.semantics.BinaryOp
import luch.semantics.BoolValue
import luch.semantics.FloatValue
import luch.semantics.IntValue
import luch.semantics.ScalarType
import luch.semantics.ScalarValue
import luch.semantics.UnaryOp
import java.util.IdentityHashMap

/** Генерация выполняется только после успешной семантической проверки. */
object LlvmEmitter {
    fun emit(program: CheckedProgram): String = Emitter(program).emit()
}

private data class Value(val type: ScalarType, val operand: String)
private data class Slot(val type: ScalarType, val pointer: String)
private data class LoopTargets(val continueAt: String, val breakAt: String, val criticalDepth: Int)

private class Emitter(private val checked: CheckedProgram) {
    private val output = StringBuilder()
    private val functions = checked.program.functions.associateBy { it.name }
    private val globals = checked.program.statics.associate { it.name to Slot(it.type, "@luch.static.${it.name}") }
    private val slots = IdentityHashMap<Statement.Let, Slot>()
    private val scopes = ArrayDeque<MutableMap<String, Slot>>()
    private val loops = ArrayDeque<LoopTargets>()
    private val criticalMasks = ArrayDeque<String>()
    private var nextRegister = 0
    private var nextLabel = 0
    private var currentLabel = ""
    private var terminated = false

    fun emit(): String {
        output.append("; LLVM IR для проверенного скалярного подмножества Луча\n")
        // Конкретная реализация этого обработчика принадлежит профилю рантайма.
        output.append("declare void @__luch_runtime_error(i32) noreturn\n\n")
        output.append("declare void @llvm.trap()\n\n")
        for (declaration in checked.program.statics) {
            val value = constant(checked.constants.getValue(declaration.initializer))
            val alignment = if (declaration.atomic) ", align 4" else ""
            output.append("@luch.static.${declaration.name} = internal global ${irType(declaration.type)} ${value.operand}$alignment\n")
        }
        if (checked.program.statics.isNotEmpty()) output.append('\n')
        for (function in checked.program.functions) emitFunction(function)
        return output.toString()
    }

    private fun emitFunction(function: FunctionDecl) {
        nextRegister = 0
        nextLabel = 0
        slots.clear()
        scopes.clear()
        loops.clear()
        criticalMasks.clear()
        val args = function.parameters.mapIndexed { i, p -> "${irType(p.type)} %arg$i" }.joinToString(", ")
        val symbol = checked.interruptVectors[function.name]?.let { "__luch_irq_$it" } ?: "luch_${function.name}"
        output.append("define ${returnType(function.returnType)} @$symbol($args) {\n")
        label("entry")
        scopes.addLast(mutableMapOf())
        function.parameters.forEachIndexed { i, param ->
            val pointer = register()
            line("$pointer = alloca ${irType(param.type)}")
            line("store ${irType(param.type)} %arg$i, ptr $pointer")
            scopes.last()[param.name] = Slot(param.type, pointer)
        }
        collectSlots(function.body)
        emitBlock(function.body, newScope = false)
        if (!terminated) {
            if (function.returnType == null) terminate("ret void") else terminate("unreachable")
        }
        scopes.removeLast()
        output.append("}\n\n")
    }

    // Alloca размещается во входном блоке: объявление внутри цикла не растит стек на каждой итерации.
    private fun collectSlots(statement: Statement) {
        when (statement) {
            is Statement.Block -> statement.statements.forEach(::collectSlots)
            is Statement.Let -> {
                val pointer = register()
                line("$pointer = alloca ${irType(statement.type)}")
                slots[statement] = Slot(statement.type, pointer)
            }
            is Statement.If -> {
                collectSlots(statement.thenBranch)
                statement.elseBranch?.let(::collectSlots)
            }
            is Statement.While -> collectSlots(statement.body)
            is Statement.Critical -> collectSlots(statement.body)
            else -> Unit
        }
    }

    private fun emitBlock(block: Statement.Block, newScope: Boolean = true) {
        if (newScope) scopes.addLast(mutableMapOf())
        for (statement in block.statements) {
            if (terminated) break
            emitStatement(statement)
        }
        if (newScope) scopes.removeLast()
    }

    private fun emitStatement(statement: Statement) {
        when (statement) {
            is Statement.Block -> emitBlock(statement)
            is Statement.Let -> {
                // Инициализатор видит прежнее связывание при затенении.
                val value = expression(statement.initializer)!!
                val slot = slots.getValue(statement)
                line("store ${irType(slot.type)} ${value.operand}, ptr ${slot.pointer}")
                scopes.last()[statement.name] = slot
            }
            is Statement.Assign -> {
                val slot = lookup(statement.name)
                val value = expression(statement.value)!!
                line("store ${irType(slot.type)} ${value.operand}, ptr ${slot.pointer}")
            }
            is Statement.ExpressionStatement -> { expression(statement.expression) }
            is Statement.Return -> {
                val result = statement.value?.let { expression(it)!! }
                restoreCriticalSections(0)
                if (result == null) terminate("ret void")
                else terminate("ret ${irType(result.type)} ${result.operand}")
            }
            is Statement.If -> emitIf(statement)
            is Statement.While -> emitWhile(statement)
            is Statement.Critical -> emitCritical(statement)
            is Statement.Break -> {
                restoreCriticalSections(loops.last().criticalDepth)
                terminate("br label %${loops.last().breakAt}")
            }
            is Statement.Continue -> {
                restoreCriticalSections(loops.last().criticalDepth)
                terminate("br label %${loops.last().continueAt}")
            }
        }
    }

    private fun emitCritical(statement: Statement.Critical) {
        val saved = register()
        // One side-effecting asm makes saving and masking indivisible to the optimizer.
        line("$saved = call i32 asm sideeffect \"mrs \$0, primask\\0Acpsid i\", \"=r,~{memory}\"()")
        criticalMasks.addLast(saved)
        emitBlock(statement.body)
        if (!terminated) restoreCriticalSections(criticalMasks.size - 1)
        criticalMasks.removeLast()
    }

    private fun restoreCriticalSections(depth: Int) {
        for (index in criticalMasks.lastIndex downTo depth) {
            line("call void asm sideeffect \"msr primask, \$0\", \"r,~{memory}\"(i32 ${criticalMasks[index]})")
        }
    }

    private fun emitIf(statement: Statement.If) {
        val condition = condition(expression(statement.condition)!!)
        val thenLabel = freshLabel("if_then")
        val elseLabel = freshLabel("if_else")
        val mergeLabel = freshLabel("if_end")
        terminate("br i1 $condition, label %$thenLabel, label %$elseLabel")
        label(thenLabel)
        emitBlock(statement.thenBranch)
        val thenFalls = !terminated
        if (thenFalls) terminate("br label %$mergeLabel")
        label(elseLabel)
        statement.elseBranch?.let(::emitStatement)
        val elseFalls = !terminated
        if (elseFalls) terminate("br label %$mergeLabel")
        if (thenFalls || elseFalls) label(mergeLabel)
    }

    private fun emitWhile(statement: Statement.While) {
        val condLabel = freshLabel("while_cond")
        val bodyLabel = freshLabel("while_body")
        val endLabel = freshLabel("while_end")
        terminate("br label %$condLabel")
        label(condLabel)
        val cond = condition(expression(statement.condition)!!)
        terminate("br i1 $cond, label %$bodyLabel, label %$endLabel")
        label(bodyLabel)
        loops.addLast(LoopTargets(condLabel, endLabel, criticalMasks.size))
        emitBlock(statement.body)
        loops.removeLast()
        if (!terminated) terminate("br label %$condLabel")
        label(endLabel)
    }

    private fun expression(expr: Expression): Value? {
        // Семантическая фаза помечает только выражения, вычислимые без вызовов и чтения переменных.
        checked.constants[expr]?.let { return constant(it) }
        return when (expr) {
        is Expression.IntLiteral -> constant(checked.constants.getValue(expr))
        is Expression.FloatLiteral -> constant(checked.constants.getValue(expr))
        is Expression.BoolLiteral -> constant(BoolValue(expr.value))
        is Expression.Group -> expression(expr.expression)
        is Expression.Name -> {
            val slot = lookup(expr.name)
            val dest = register()
            line("$dest = load ${irType(slot.type)}, ptr ${slot.pointer}")
            Value(slot.type, dest)
        }
        is Expression.Unary -> unary(expr.op, expression(expr.operand)!!)
        is Expression.Binary -> {
            if (expr.op == BinaryOp.AND || expr.op == BinaryOp.OR) shortCircuit(expr)
            else binary(expr.op, expression(expr.left)!!, expression(expr.right)!!)
        }
        is Expression.Cast -> cast(expression(expr.operand)!!, expr.destination)
        is Expression.Call -> call(expr)
        is Expression.BuiltinCall -> builtin(expr)
        }
    }

    private fun builtin(expr: Expression.BuiltinCall): Value? {
        val signature = checkNotNull(BuiltinSignatures.find(expr.name))
        if (signature.kind in setOf(BuiltinKind.ATOMIC_LOAD, BuiltinKind.ATOMIC_STORE, BuiltinKind.ATOMIC_FETCH_ADD)) {
            val target = expr.arguments[0] as Expression.Name
            val pointer = globals.getValue(target.name).pointer
            if (signature.kind == BuiltinKind.ATOMIC_STORE) {
                val value = expression(expr.arguments[1])!!
                line("store atomic i32 ${value.operand}, ptr $pointer seq_cst, align 4")
                return null
            }
            val value = if (signature.kind == BuiltinKind.ATOMIC_FETCH_ADD) expression(expr.arguments[1])!! else null
            val dest = register()
            if (value == null) line("$dest = load atomic i32, ptr $pointer seq_cst, align 4")
            else line("$dest = atomicrmw add ptr $pointer, i32 ${value.operand} seq_cst")
            return Value(ScalarType.U32, dest)
        }
        if (signature.kind == BuiltinKind.DMB) {
            // memory clobber запрещает перенос через аппаратный барьер и обычных обращений.
            line("call void asm sideeffect \"dmb sy\", \"~{memory}\"()")
            return null
        }
        val type = checkNotNull(signature.type)
        val address = expression(expr.arguments[0])!!
        // Аргументы вычисляются до доступа; порядок между ними языком не определён.
        val value = if (signature.kind == BuiltinKind.WRITE_VOLATILE) expression(expr.arguments[1])!! else null
        val alignment = type.bits / 8
        if (alignment > 1 && checked.constants[expr.arguments[0]] == null) {
            val lowBits = register()
            line("$lowBits = and i32 ${address.operand}, ${alignment - 1}")
            val invalid = register()
            line("$invalid = icmp ne i32 $lowBits, 0")
            faultIf(invalid)
        }
        val pointer = register()
        line("$pointer = inttoptr i32 ${address.operand} to ptr")
        if (value != null) {
            line("store volatile ${irType(type)} ${value.operand}, ptr $pointer, align $alignment")
            return null
        }
        val result = register()
        line("$result = load volatile ${irType(type)}, ptr $pointer, align $alignment")
        return Value(type, result)
    }

    /** Невыровненное динамическое обращение — аппаратная ошибка, без BKPT и языкового кода. */
    private fun faultIf(test: String) {
        val bad = freshLabel("unaligned")
        val good = freshLabel("aligned")
        terminate("br i1 $test, label %$bad, label %$good")
        label(bad)
        line("call void @llvm.trap()")
        terminate("unreachable")
        label(good)
    }

    private fun call(expr: Expression.Call): Value? {
        val name = (expr.callee as Expression.Name).name
        val function = functions.getValue(name)
        val args = expr.arguments.map { expression(it)!! }
            .joinToString(", ") { "${irType(it.type)} ${it.operand}" }
        val call = "call ${returnType(function.returnType)} @luch_$name($args)"
        if (function.returnType == null) {
            line(call)
            return null
        }
        val dest = register()
        line("$dest = $call")
        return Value(function.returnType, dest)
    }

    private fun unary(op: UnaryOp, value: Value): Value {
        val type = irType(value.type)
        val dest = register()
        val instruction = when (op) {
            UnaryOp.NEGATE -> if (value.type == ScalarType.FLOAT) "fneg float ${value.operand}" else "sub $type 0, ${value.operand}"
            UnaryOp.BIT_NOT -> "xor $type ${value.operand}, -1"
            UnaryOp.NOT -> "xor i8 ${value.operand}, 1"
        }
        line("$dest = $instruction")
        return Value(value.type, dest)
    }

    private fun binary(op: BinaryOp, left: Value, right: Value): Value {
        if (left.type == ScalarType.FLOAT) return floatBinary(op, left, right)
        if (op == BinaryOp.DIV || op == BinaryOp.REM) return divide(op, left, right)
        if (op == BinaryOp.SHL || op == BinaryOp.SHR) return shift(op, left, right)
        if (op == BinaryOp.SAT_ADD || op == BinaryOp.SAT_SUB) return saturate(op, left, right)
        val type = irType(left.type)
        val arithmetic = when (op) {
            BinaryOp.ADD -> "add"
            BinaryOp.SUB -> "sub"
            BinaryOp.MUL -> "mul"
            BinaryOp.BIT_AND -> "and"
            BinaryOp.BIT_OR -> "or"
            BinaryOp.BIT_XOR -> "xor"
            else -> null
        }
        if (arithmetic != null) {
            val dest = register()
            line("$dest = $arithmetic $type ${left.operand}, ${right.operand}")
            return Value(left.type, dest)
        }
        val predicate = when (op) {
            BinaryOp.EQ -> "eq"
            BinaryOp.NE -> "ne"
            BinaryOp.LT -> if (left.type.signed) "slt" else "ult"
            BinaryOp.LE -> if (left.type.signed) "sle" else "ule"
            BinaryOp.GT -> if (left.type.signed) "sgt" else "ugt"
            BinaryOp.GE -> if (left.type.signed) "sge" else "uge"
            else -> error("Unsupported binary operation: $op")
        }
        val test = register()
        line("$test = icmp $predicate $type ${left.operand}, ${right.operand}")
        return boolFromI1(test)
    }

    private fun floatBinary(op: BinaryOp, left: Value, right: Value): Value {
        val instruction = when (op) {
            BinaryOp.ADD -> "fadd"
            BinaryOp.SUB -> "fsub"
            BinaryOp.MUL -> "fmul"
            BinaryOp.DIV -> "fdiv"
            else -> null
        }
        if (instruction != null) {
            val dest = register()
            line("$dest = $instruction float ${left.operand}, ${right.operand}")
            return Value(ScalarType.FLOAT, dest)
        }
        val predicate = when (op) {
            BinaryOp.EQ -> "oeq"; BinaryOp.NE -> "une"
            BinaryOp.LT -> "olt"; BinaryOp.LE -> "ole"
            BinaryOp.GT -> "ogt"; BinaryOp.GE -> "oge"
            else -> error("Unsupported float operation: $op")
        }
        val test = register()
        line("$test = fcmp $predicate float ${left.operand}, ${right.operand}")
        return boolFromI1(test)
    }

    private fun shortCircuit(expr: Expression.Binary): Value {
        val left = expression(expr.left)!!
        val predicate = condition(left)
        val leftBlock = currentLabel
        val rightBlock = freshLabel("logic_rhs")
        val endBlock = freshLabel("logic_end")
        val isAnd = expr.op == BinaryOp.AND
        if (isAnd) terminate("br i1 $predicate, label %$rightBlock, label %$endBlock")
        else terminate("br i1 $predicate, label %$endBlock, label %$rightBlock")
        label(rightBlock)
        val right = expression(expr.right)!!
        val rightEnd = currentLabel
        terminate("br label %$endBlock")
        label(endBlock)
        val dest = register()
        line("$dest = phi i8 [ ${if (isAnd) 0 else 1}, %$leftBlock ], [ ${right.operand}, %$rightEnd ]")
        return Value(ScalarType.BOOL, dest)
    }

    private fun divide(op: BinaryOp, left: Value, right: Value): Value {
        val isZero = register()
        line("$isZero = icmp eq ${irType(right.type)} ${right.operand}, 0")
        trapIf(isZero, 1)
        // Cortex-M4 поддерживает деление i32, но не i64: расширяем только узкие типы.
        val a = extend32(left)
        val b = extend32(right)
        val instruction = if (op == BinaryOp.DIV) {
            if (left.type.signed) "sdiv" else "udiv"
        } else if (left.type.signed) "srem" else "urem"

        if (left.type == ScalarType.I32) {
            // sdiv/srem для MIN / -1 дают poison: операция допустима только в другой ветви.
            val min = register()
            val minusOne = register()
            val overflow = register()
            line("$min = icmp eq i32 $a, -2147483648")
            line("$minusOne = icmp eq i32 $b, -1")
            line("$overflow = and i1 $min, $minusOne")
            val specialBlock = freshLabel("div_overflow")
            val normalBlock = freshLabel("div_normal")
            val endBlock = freshLabel("div_end")
            terminate("br i1 $overflow, label %$specialBlock, label %$normalBlock")
            label(specialBlock)
            terminate("br label %$endBlock")
            label(normalBlock)
            val normal = register()
            line("$normal = $instruction i32 $a, $b")
            terminate("br label %$endBlock")
            label(endBlock)
            val result = register()
            val special = if (op == BinaryOp.DIV) "-2147483648" else "0"
            line("$result = phi i32 [ $special, %$specialBlock ], [ $normal, %$normalBlock ]")
            return Value(left.type, result)
        }

        val result = register()
        line("$result = $instruction i32 $a, $b")
        if (left.type.bits == 32) return Value(left.type, result)
        val narrowed = register()
        line("$narrowed = trunc i32 $result to ${irType(left.type)}")
        return Value(left.type, narrowed)
    }

    private fun shift(op: BinaryOp, left: Value, right: Value): Value {
        val shift = extend64(right)
        if (right.type.signed) {
            val negative = register()
            line("$negative = icmp slt i64 $shift, 0")
            trapIf(negative, 2)
        }
        val large = register()
        line("$large = icmp uge i64 $shift, ${left.type.bits}")
        val largeBlock = freshLabel("shift_large")
        val normalBlock = freshLabel("shift_normal")
        val endBlock = freshLabel("shift_end")
        terminate("br i1 $large, label %$largeBlock, label %$normalBlock")
        label(largeBlock)
        val largeValue = if (op == BinaryOp.SHR && left.type.signed) {
            val sign = register()
            line("$sign = ashr ${irType(left.type)} ${left.operand}, ${left.type.bits - 1}")
            sign
        } else "0"
        terminate("br label %$endBlock")
        label(normalBlock)
        val amount = register()
        line("$amount = trunc i64 $shift to ${irType(left.type)}")
        val shifted = register()
        val instruction = if (op == BinaryOp.SHL) "shl" else if (left.type.signed) "ashr" else "lshr"
        line("$shifted = $instruction ${irType(left.type)} ${left.operand}, $amount")
        terminate("br label %$endBlock")
        label(endBlock)
        val dest = register()
        line("$dest = phi ${irType(left.type)} [ $largeValue, %$largeBlock ], [ $shifted, %$normalBlock ]")
        return Value(left.type, dest)
    }

    private fun saturate(op: BinaryOp, left: Value, right: Value): Value {
        val a = extend64(left)
        val b = extend64(right)
        val result = register()
        line("$result = ${if (op == BinaryOp.SAT_ADD) "add" else "sub"} i64 $a, $b")
        val under = register()
        line("$under = icmp slt i64 $result, ${left.type.min}")
        val lower = register()
        line("$lower = select i1 $under, i64 ${left.type.min}, i64 $result")
        val over = register()
        line("$over = icmp sgt i64 $lower, ${left.type.max}")
        val bounded = register()
        line("$bounded = select i1 $over, i64 ${left.type.max}, i64 $lower")
        return truncate64(left.type, bounded)
    }

    private fun cast(value: Value, destination: ScalarType): Value {
        if (value.type.bits == destination.bits) return Value(destination, value.operand)
        val dest = register()
        val instruction = if (value.type.bits > destination.bits) "trunc" else if (value.type.signed) "sext" else "zext"
        line("$dest = $instruction ${irType(value.type)} ${value.operand} to ${irType(destination)}")
        return Value(destination, dest)
    }

    private fun extend64(value: Value): String {
        val dest = register()
        line("$dest = ${if (value.type.signed) "sext" else "zext"} ${irType(value.type)} ${value.operand} to i64")
        return dest
    }

    private fun extend32(value: Value): String {
        if (value.type.bits == 32) return value.operand
        val dest = register()
        line("$dest = ${if (value.type.signed) "sext" else "zext"} ${irType(value.type)} ${value.operand} to i32")
        return dest
    }

    private fun truncate64(type: ScalarType, operand: String): Value {
        val dest = register()
        line("$dest = trunc i64 $operand to ${irType(type)}")
        return Value(type, dest)
    }

    private fun trapIf(test: String, code: Int) {
        val bad = freshLabel("trap")
        val good = freshLabel("ok")
        terminate("br i1 $test, label %$bad, label %$good")
        label(bad)
        line("call void @__luch_runtime_error(i32 $code)")
        terminate("unreachable")
        label(good)
    }

    private fun condition(value: Value): String {
        val dest = register()
        line("$dest = icmp ne i8 ${value.operand}, 0")
        return dest
    }

    private fun boolFromI1(test: String): Value {
        val dest = register()
        line("$dest = zext i1 $test to i8")
        return Value(ScalarType.BOOL, dest)
    }

    private fun constant(value: ScalarValue): Value = when (value) {
        is IntValue -> Value(value.type, value.value.toString())
        is BoolValue -> Value(ScalarType.BOOL, if (value.value) "1" else "0")
        is FloatValue -> Value(ScalarType.FLOAT, "bitcast (i32 ${value.bits} to float)")
    }
    private fun lookup(name: String): Slot = scopes.reversed().firstNotNullOfOrNull { it[name] } ?: globals.getValue(name)
    private fun irType(type: ScalarType): String = if (type == ScalarType.FLOAT) "float" else "i${type.bits}"
    private fun returnType(type: ScalarType?): String = type?.let(::irType) ?: "void"
    private fun register(): String = "%v${nextRegister++}"
    private fun freshLabel(prefix: String): String = "${prefix}_${nextLabel++}"
    private fun line(text: String) { check(!terminated); output.append("  ").append(text).append('\n') }
    private fun terminate(text: String) { line(text); terminated = true }
    private fun label(name: String) { currentLabel = name; terminated = false; output.append(name).append(":\n") }
}
