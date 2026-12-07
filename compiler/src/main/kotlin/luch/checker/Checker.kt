package luch.checker

import java.math.BigInteger
import java.util.IdentityHashMap
import luch.frontend.Attribute
import luch.frontend.AttributeArgument
import luch.frontend.Expression
import luch.frontend.FunctionDecl
import luch.frontend.ConstDecl
import luch.frontend.Program
import luch.frontend.StaticDecl
import luch.frontend.Statement
import luch.frontend.StructDecl
import luch.semantics.*

/** Таблицы индексируются идентичностью AST-узлов, а не их структурным равенством. */
data class CheckedProgram(
    val program: Program,
    val expressionTypes: Map<Expression, ScalarType>,
    val constants: Map<Expression, ScalarValue>,
    val interruptVectors: Map<String, Int> = emptyMap(),
    val resolvedTypes: Map<ScalarType, ScalarType> = emptyMap(),
    val structs: Map<String, ScalarType.Struct> = emptyMap(),
    val reachableSwitchArms: Map<Statement.Switch, List<Int>> = emptyMap(),
    val enumVariants: Map<String, Map<String, Int>> = emptyMap(),
)

enum class CheckCode {
    DUPLICATE_FUNCTION, DUPLICATE_PARAMETER, UNKNOWN_NAME, UNKNOWN_FUNCTION,
    INVALID_CALLEE, WRONG_ARGUMENT_COUNT, TYPE_MISMATCH, INVALID_OPERATOR,
    INVALID_LITERAL, LITERAL_OUT_OF_RANGE, VOID_VALUE, INVALID_RETURN,
    MISSING_RETURN, BREAK_OUTSIDE_LOOP, CONTINUE_OUTSIDE_LOOP,
    DIVISION_BY_ZERO, INVALID_CONSTANT_SHIFT, UNKNOWN_BUILTIN, UNALIGNED_ADDRESS,
    DUPLICATE_STATIC, DUPLICATE_MODULE_NAME, NON_CONSTANT_INITIALIZER,
    UNKNOWN_ATTRIBUTE, INVALID_ATTRIBUTE_TARGET, INVALID_ISR, DUPLICATE_ISR, UNKNOWN_IRQ_VARIANT, INVALID_IRQ_VECTOR,
    DIRECT_ISR_CALL, SHADOWED_MODULE, INVALID_ATOMIC_TARGET, ATOMIC_ACCESS,
    DUPLICATE_CONSTANT, CYCLIC_CONSTANT, ASSIGN_TO_CONSTANT,
    UNKNOWN_TYPE, INVALID_ENUM_VALUE, DUPLICATE_ENUM_VARIANT, UNKNOWN_ENUM_VARIANT,
    INVALID_SWITCH_TYPE, NON_CONSTANT_CASE, DUPLICATE_CASE, INVALID_DEFAULT, DUPLICATE_DEFAULT,
    INVALID_ARRAY_SIZE, INVALID_ARRAY_SHAPE, INVALID_INDEX_TYPE, INDEX_OUT_OF_BOUNDS, INVALID_LVALUE,
    EMPTY_STRUCT, DUPLICATE_FIELD, UNKNOWN_FIELD, MISSING_FIELD, RECURSIVE_STRUCT, INVALID_STRUCT_SIZE, PRIVATE_FIELD_TYPE,
    INVALID_REFERENCE_TYPE, INVALID_REFERENCE_RETURN, BORROW_STATIC, BORROW_CONFLICT, BORROW_BLOCKED,
    USE_AFTER_MOVE, DANGLING_REFERENCE, SELF_REBORROW, RANGE_OUTSIDE_BORROW,
    NON_EXHAUSTIVE_SWITCH, IRQ_CONTROL_IN_CRITICAL, IRQ_ENABLE_IN_CRITICAL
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
    private val resolvedTypes = IdentityHashMap<ScalarType, ScalarType>()
    private val resolvingTypes = java.util.Collections.newSetFromMap(IdentityHashMap<ScalarType.ArraySyntax, Boolean>())
    private val functions = linkedMapOf<String, FunctionDecl>()
    private val statics = linkedMapOf<String, StaticDecl>()
    private val constantDecls = linkedMapOf<String, ConstDecl>()
    private val constantValues = mutableMapOf<String, ScalarValue>()
    private val structDecls = linkedMapOf<String, StructDecl>()
    private val structTypes = linkedMapOf<String, ScalarType.Struct>()
    private val resolvingStructs = mutableSetOf<String>()
    private val enums = linkedMapOf<String, Map<String, Int>>()
    private val scopes = mutableListOf<MutableMap<String, ScalarType>>()
    private val types = IdentityHashMap<Expression, ScalarType>()
    private val reachableSwitchArms = IdentityHashMap<Statement.Switch, List<Int>>()
    private val constants = IdentityHashMap<Expression, ScalarValue>()
    private val diagnostics = mutableListOf<CheckDiagnostic>()
    private val interrupts = linkedMapOf<String, Int>()
    private var currentReturnType: ScalarType? = null
    private var layoutOnlyDepth = 0
    private val addressOnlyNames = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Expression.Name, Boolean>())
    private var borrowOperandDepth = 0
    private var loopDepth = 0
    private var criticalDepth = 0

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
        for (declaration in program.constants) {
            if (constantDecls.putIfAbsent(declaration.name, declaration) != null)
                report(CheckCode.DUPLICATE_CONSTANT, declaration.nameSpan, "Duplicate constant '${declaration.name}'")
            if (declaration.name in functions || declaration.name in statics || declaration.name in irqAliases)
                report(CheckCode.DUPLICATE_MODULE_NAME, declaration.nameSpan, "Duplicate module name '${declaration.name}'")
        }
        collectEnums()
        collectStructs()
        // Invalid recursive inline types cannot be sized or evaluated safely.
        if (diagnostics.any { it.code in setOf(CheckCode.RECURSIVE_STRUCT, CheckCode.EMPTY_STRUCT, CheckCode.DUPLICATE_FIELD, CheckCode.INVALID_REFERENCE_TYPE) })
            return CheckResult.Failure(diagnostics.toList())
        program.constants.forEach { validateType(it.type, it.nameSpan, allowReference = false) }
        program.statics.forEach { validateType(it.type, it.nameSpan, allowReference = false) }
        program.functions.forEach { fn ->
            fn.parameters.forEach { validateType(it.type, it.nameSpan) }
            fn.returnType?.let { validateType(it, fn.nameSpan) }
        }
        if (diagnostics.any { it.code == CheckCode.INVALID_REFERENCE_TYPE }) return CheckResult.Failure(diagnostics.toList())
        resolveConstants()
        structDecls.keys.forEach(::resolveStruct)
        // Global signature dimensions are resolved in module scope, before local shadowing.
        program.statics.forEach { resolveType(it.type) }
        program.functions.forEach { fn ->
            fn.parameters.forEach { resolveType(it.type) }
            fn.returnType?.let(::resolveType)
        }
        for (declaration in program.statics) {
            val before = diagnostics.size
            expression(declaration.initializer, declaration.type)
            if (diagnostics.size == before && constants[declaration.initializer] == null)
                report(CheckCode.NON_CONSTANT_INITIALIZER, declaration.initializer.span, "Static initializer must be constant")
        }
        // Only functions understand isr; cfg is removed before the checker runs.
        for (declaration in program.imports) rejectAttributes(declaration.attributes, "import")
        for (declaration in program.statics) rejectAttributes(declaration.attributes, "static")
        for (declaration in program.constants) rejectAttributes(declaration.attributes, "const")
        for (declaration in program.structs) rejectAttributes(declaration.attributes, "struct")
        for (declaration in program.enums) rejectAttributes(declaration.attributes, "enum")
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
                val path = attribute.arguments.singleOrNull() as? AttributeArgument.Path
                val variants = path?.let { irqAliases[it.alias] }
                val vector = if (path?.enumName == "Irq") variants?.get(path.variant) else null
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
        if (diagnostics.isNotEmpty()) return CheckResult.Failure(diagnostics.toList())
        val checked = CheckedProgram(program, types, constants, interrupts, resolvedTypes, structTypes, reachableSwitchArms, enums)
        val effects = InterruptEffects.check(checked)
        if (effects.isNotEmpty()) return CheckResult.Failure(effects)
        val borrowing = BorrowChecker.check(checked)
        return if (borrowing.isEmpty()) CheckResult.Success(checked) else CheckResult.Failure(borrowing)
    }

    private fun collectEnums() {
        for (decl in program.enums) {
            if (decl.name in enums || decl.name in functions || decl.name in statics || decl.name in constantDecls || decl.name in irqAliases)
                report(CheckCode.DUPLICATE_MODULE_NAME, decl.span, "Duplicate module name '${decl.name}'")
            val variants = linkedMapOf<String, Int>()
            val used = mutableSetOf<Int>()
            var previous = -1
            for (variant in decl.variants) {
                val literal = variant.literal?.let(::literalParts)
                val number = if (variant.literal == null) previous.toLong() + 1 else
                    literal?.first?.takeIf { it <= BigInteger.valueOf(255) }?.toLong() ?: -1
                if (variant.name in variants)
                    report(CheckCode.DUPLICATE_ENUM_VARIANT, variant.span, "Duplicate enum variant '${variant.name}'")
                if (number !in 0..255 || (literal?.second != null && literal.second != ScalarType.U8) || !used.add(number.toInt())) {
                    report(CheckCode.INVALID_ENUM_VALUE, variant.span, "Enum value must be a unique u8 literal or implicit successor in 0..255")
                } else variants.putIfAbsent(variant.name, number.toInt())
                previous = number.toInt()
            }
            if (decl.variants.isEmpty()) report(CheckCode.INVALID_ENUM_VALUE, decl.span, "Enum must not be empty")
            enums.putIfAbsent(decl.name, variants)
        }
        irqAliases.values.firstOrNull()?.let { enums["stdlib.Irq"] = it }
    }

    private fun collectStructs() {
        for (decl in program.structs) {
            if (structDecls.putIfAbsent(decl.name, decl) != null || decl.name in enums ||
                decl.name in functions || decl.name in statics || decl.name in constantDecls || decl.name in irqAliases)
                report(CheckCode.DUPLICATE_MODULE_NAME, decl.nameSpan, "Duplicate module name '${decl.name}'")
        }
        fun privateType(type: ScalarType): Boolean = when (type) {
            is ScalarType.ArraySyntax -> privateType(type.element)
            is ScalarType.Named -> type.sourceAlias == null &&
                (structDecls[type.name]?.public == false || program.enums.any { it.name == type.name && !it.public })
            else -> false
        }
        for (decl in program.structs) {
            if (decl.fields.isEmpty()) report(CheckCode.EMPTY_STRUCT, decl.span, "Struct must contain at least one field")
            val names = mutableSetOf<String>()
            for (field in decl.fields) {
                if (!names.add(field.name)) report(CheckCode.DUPLICATE_FIELD, field.nameSpan, "Duplicate field '${field.name}'")
                validateType(field.type, field.span, allowReference = false)
                if (decl.public && privateType(field.type))
                    report(CheckCode.PRIVATE_FIELD_TYPE, field.span, "Public struct cannot expose a private field type")
            }
        }
        // The graph ignores dimensions: every positive-size inline array retains its type edge.
        fun named(type: ScalarType): String? = when (type) {
            is ScalarType.ArraySyntax -> named(type.element)
            is ScalarType.Named -> type.name.takeIf { it in structDecls }
            else -> null
        }
        val state = mutableMapOf<String, Int>()
        for (start in structDecls.keys) {
            if (state[start] == 2) continue
            val stack = ArrayDeque<Pair<String, Iterator<Pair<String, SourceSpan>>>>()
            fun push(name: String) {
                state[name] = 1
                stack.addLast(name to structDecls.getValue(name).fields.mapNotNull { field ->
                    named(field.type)?.let { it to field.span }
                }.iterator())
            }
            push(start)
            while (stack.isNotEmpty()) {
                val (name, edges) = stack.last()
                if (!edges.hasNext()) { state[name] = 2; stack.removeLast(); continue }
                val (target, span) = edges.next()
                when (state[target]) {
                    1 -> report(CheckCode.RECURSIVE_STRUCT, span, "Recursive inline struct dependency '$name' -> '$target'")
                    2 -> Unit
                    else -> push(target)
                }
            }
        }
    }

    private fun resolveStruct(name: String): ScalarType.Struct {
        structTypes[name]?.let { return it }
        val decl = structDecls.getValue(name)
        if (!resolvingStructs.add(name)) {
            report(CheckCode.CYCLIC_CONSTANT, decl.span, "Cyclic dependency between struct layout and constants")
            return ScalarType.Struct(name, emptyList(), 1, 1)
        }
        var end = 0L
        var alignment = 1
        val fields = decl.fields.map { field ->
            val type = resolveType(field.type)
            val align = type.byteAlignment()
            alignment = maxOf(alignment, align)
            val offset = alignUp(end, align)
            end = (offset + type.byteSize()).coerceAtMost(0x1_0000_0000L)
            StructField(field.name, type, offset)
        }
        val size = alignUp(end, alignment)
        if (size > 0xffff_ffffL) report(CheckCode.INVALID_STRUCT_SIZE, decl.span, "Struct size exceeds the 32-bit address space")
        val result = ScalarType.Struct(name, fields, size, alignment)
        resolvingStructs.remove(name)
        structTypes[name] = result
        return result
    }

    private fun alignUp(value: Long, alignment: Int): Long =
        (value + alignment - 1) / alignment * alignment

    private fun resolveType(type: ScalarType): ScalarType {
        resolvedTypes[type]?.let { return it }
        if (type is ScalarType.Ref) return ScalarType.Ref(resolveType(type.target), type.mutable).also { resolvedTypes[type] = it }
        if (type is ScalarType.Slice) return ScalarType.Slice(resolveType(type.element)).also { resolvedTypes[type] = it }
        if (type is ScalarType.Named) {
            val resolved = if (type.sourceAlias == null && type.name in structDecls) resolveStruct(type.name)
                else ScalarType.Enum(type.name, type.sourceAlias)
            resolvedTypes[type] = resolved
            return resolved
        }
        if (type !is ScalarType.ArraySyntax) return type
        if (!resolvingTypes.add(type)) {
            report(CheckCode.CYCLIC_CONSTANT, type.span, "Cyclic array type dependency")
            return ScalarType.Array(ScalarType.U8, 1)
        }
        val element = resolveType(type.element)
        val length = arrayLength(type.count) ?: 1
        val result = ScalarType.Array(element, length)
        if (element.byteSize() > 0xffff_ffffL / length)
            report(CheckCode.INVALID_ARRAY_SIZE, type.span, "Array size exceeds the 32-bit address space")
        resolvingTypes.remove(type)
        resolvedTypes[type] = result
        return result
    }

    private fun arrayLength(node: Expression): Long? {
        val type = expression(node)
        val value = constants[node] as? IntValue
        if (type == null || !type.isInteger || value == null || value.value <= 0) {
            report(CheckCode.INVALID_ARRAY_SIZE, node.span, "Array length must be a positive integer constant expression")
            return null
        }
        return value.value
    }

    private fun validateType(type: ScalarType, span: SourceSpan, allowReference: Boolean = true) {
        if (type is ScalarType.Ref) {
            if (!allowReference || type.target is ScalarType.Ref)
                report(CheckCode.INVALID_REFERENCE_TYPE, span, "References cannot be nested or stored in aggregates/const/static")
            val target = type.target
            if (target is ScalarType.Slice) validateType(target.element, span, allowReference = false)
            else validateType(target, span, allowReference = false)
        }
        if (type is ScalarType.ArraySyntax) validateType(type.element, type.span, allowReference = false)
        if (type is ScalarType.Named && ((type.name !in enums && type.name !in structDecls) ||
                (type.sourceAlias != null && type.sourceAlias !in irqAliases)))
            report(CheckCode.UNKNOWN_TYPE, span, "Unknown named type '${type.name}'")
        if (type is ScalarType.Enum && (type.name !in enums || (type.sourceAlias != null && type.sourceAlias !in irqAliases)))
            report(CheckCode.UNKNOWN_TYPE, span, "Unknown enum type '${type.name}'")
    }

    private fun enumName(qualifier: String): String? = if (qualifier.contains('.')) {
        val alias = qualifier.substringBefore('.')
        if (alias in irqAliases && qualifier.substringAfter('.') == "Irq") "stdlib.Irq" else null
    } else qualifier

    private data class ConstantFrame(
        val declaration: ConstDecl,
        val references: List<Expression.Name>,
        var nextReference: Int = 0,
    )

    /** Итеративный DFS: длинная цепочка const не расходует стек JVM на зависимости. */
    private fun resolveConstants() {
        val resolved = mutableSetOf<String>()
        val active = linkedSetOf<String>()
        fun frame(declaration: ConstDecl): ConstantFrame {
            val references = mutableListOf<Expression.Name>()
            val visitedStructs = mutableSetOf<String>()
            val visitedTypes = java.util.Collections.newSetFromMap(IdentityHashMap<ScalarType, Boolean>())
            lateinit var visitType: (ScalarType) -> Unit
            fun visit(node: Expression) {
                when (node) {
                    is Expression.Name -> {
                        if (node.name in constantDecls) references.add(node)
                        else statics[node.name]?.let { visitType(it.type) }
                    }
                    is Expression.Borrow -> visit(node.operand)
                    is Expression.Deref -> visit(node.operand)
                    is Expression.Range -> { visit(node.base); node.start?.let(::visit); node.end?.let(::visit) }
                    is Expression.StructLiteral -> {
                        visitType(ScalarType.Named(node.name))
                        node.fields.forEach { visit(it.value) }
                    }
                    is Expression.Field -> visit(node.base)
                    is Expression.ArrayLiteral -> { node.elements.forEach(::visit); node.count?.let(::visit) }
                    is Expression.Index -> { visit(node.base); visit(node.index) }
                    is Expression.Unary -> visit(node.operand)
                    is Expression.Binary -> { visit(node.left); visit(node.right) }
                    is Expression.Group -> visit(node.expression)
                    is Expression.Cast -> visit(node.operand)
                    is Expression.Call -> node.arguments.forEach(::visit)
                    is Expression.BuiltinCall -> node.arguments.forEach(::visit)
                    is Expression.IntLiteral, is Expression.FloatLiteral, is Expression.BoolLiteral, is Expression.EnumVariant -> Unit
                }
            }
            visitType = { type ->
                if (type is ScalarType.ArraySyntax && visitedTypes.add(type)) {
                    visit(type.count); visitType(type.element)
                } else if (type is ScalarType.Ref) visitType(type.target)
                else if (type is ScalarType.Slice) visitType(type.element)
                else if (type is ScalarType.Named && visitedStructs.add(type.name)) {
                    structDecls[type.name]?.fields?.forEach { visitType(it.type) }
                }
            }
            visitType(declaration.type)
            visit(declaration.initializer)
            return ConstantFrame(declaration, references)
        }
        for (declaration in constantDecls.values) {
            if (declaration.name in resolved) continue
            val stack = ArrayDeque<ConstantFrame>()
            active.add(declaration.name)
            stack.addLast(frame(declaration))
            while (stack.isNotEmpty()) {
                val current = stack.last()
                if (current.nextReference < current.references.size) {
                    val reference = current.references[current.nextReference++]
                    if (reference.name in active) {
                        report(CheckCode.CYCLIC_CONSTANT, reference.span,
                            "Cyclic constant dependency: ${active.joinToString(" -> ")} -> ${reference.name}")
                    } else if (reference.name !in resolved) {
                        active.add(reference.name)
                        stack.addLast(frame(constantDecls.getValue(reference.name)))
                    }
                    continue
                }
                val decl = current.declaration
                val before = diagnostics.size
                expression(decl.initializer, decl.type)
                val value = constants[decl.initializer]
                if (diagnostics.size == before) {
                    if (value != null) constantValues[decl.name] = value
                    else if (current.references.all { it.name in constantValues })
                        report(CheckCode.NON_CONSTANT_INITIALIZER, decl.initializer.span, "Constant initializer must be constant")
                }
                resolved.add(decl.name)
                active.remove(decl.name)
                stack.removeLast()
            }
        }
    }

    private fun rejectAttributes(attributes: List<Attribute>, target: String) {
        for (attribute in attributes) {
            if (attribute.name == "isr")
                report(CheckCode.INVALID_ATTRIBUTE_TARGET, attribute.span, "Attribute 'isr' is not allowed on $target")
            else report(CheckCode.UNKNOWN_ATTRIBUTE, attribute.span, "Unknown attribute '${attribute.name}'")
        }
    }

    private fun checkFunction(function: FunctionDecl) {
        scopes.clear()
        scopes.add(mutableMapOf())
        currentReturnType = function.returnType
        val result = function.returnType?.let(::resolveType) as? ScalarType.Ref
        val referenceParameters = function.parameters.map { resolveType(it.type) }.filterIsInstance<ScalarType.Ref>()
        if (result != null && (referenceParameters.size != 1 || (result.mutable && !referenceParameters.single().mutable)))
            report(CheckCode.INVALID_REFERENCE_RETURN, function.nameSpan, "Reference result requires exactly one compatible reference parameter")
        loopDepth = 0
        criticalDepth = 0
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

    // breaks относится к ближайшему окружающему циклу и не проходит через вложенный цикл.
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
            validateType(node.type, node.nameSpan)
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
                if (node.name in constantDecls && scopes.none { node.name in it })
                    report(CheckCode.ASSIGN_TO_CONSTANT, node.nameSpan, "Cannot assign to constant '${node.name}'")
                if (atomicStatic(node.name) != null)
                    report(CheckCode.ATOMIC_ACCESS, node.nameSpan, "Atomic static requires an atomic builtin")
                expression(node.value, type)
            }
            Flow(true)
        }
        is Statement.IndexedAssign -> {
            val type = expression(node.target)
            if (!writable(node.target))
                report(CheckCode.INVALID_LVALUE, node.target.span, "Assignment requires a mutable lvalue; const and temporaries are values")
            expression(node.value, type)
            Flow(true)
        }
        is Statement.ExpressionStatement -> {
            expression(node.expression, allowVoid = true)
            Flow(!BuiltinSignatures.terminates(node.expression))
        }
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
        is Statement.Switch -> switch(node)
        is Statement.While -> {
            expression(node.condition, ScalarType.BOOL)
            loopDepth++
            val body = block(node.body)
            loopDepth--
            val infinite = constants[node.condition] == BoolValue(true) && !body.breaks
            Flow(!infinite)
        }
        is Statement.For -> {
            scopes.add(mutableMapOf())
            val initialized = node.initializer?.let { statement(it) } ?: Flow(true)
            node.condition?.let { expression(it, ScalarType.BOOL) }
            loopDepth++
            val body = block(node.body)
            loopDepth--
            // Тело имеет собственную область: его let не видны в step.
            node.step?.let { statement(it) }
            val alwaysTrue = node.condition == null || constants[node.condition] == BoolValue(true)
            scopes.removeAt(scopes.lastIndex)
            Flow(initialized.normal && !(alwaysTrue && !body.breaks))
        }
        is Statement.Critical -> {
            criticalDepth++
            try { block(node.body) } finally { criticalDepth-- }
        }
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

    private fun switch(node: Statement.Switch): Flow {
        val type = expression(node.operand)
        val allowed = type != null && (type.isInteger || type == ScalarType.BOOL || type is ScalarType.Enum)
        if (type != null && !allowed)
            report(CheckCode.INVALID_SWITCH_TYPE, node.operand.span, "Switch operand must be bool, integer or enum")
        val owners = linkedMapOf<ScalarValue, Int>()
        val flows = mutableListOf<Flow>()
        var default: Int? = null
        for ((index, arm) in node.arms.withIndex()) {
            if (arm.labels.isEmpty()) {
                if (default != null) report(CheckCode.DUPLICATE_DEFAULT, arm.span, "Switch may have only one wildcard")
                else default = index
                if (index != node.arms.lastIndex)
                    report(CheckCode.INVALID_DEFAULT, arm.span, "Wildcard must be the last switch arm")
            }
            for (label in arm.labels) {
                val before = diagnostics.size
                // Метки не получают expected type; свободный integer literal остаётся i32.
                val labelType = expression(label)
                if (labelType != null && type != null && labelType != type)
                    report(CheckCode.TYPE_MISMATCH, label.span, "Case type '${labelType.spelling}' must match '${type.spelling}'")
                val value = constants[label]
                if (diagnostics.size == before && value == null)
                    report(CheckCode.NON_CONSTANT_CASE, label.span, "Switch label must be a constant expression")
                if (allowed && labelType == type && value != null) {
                    val previous = owners.putIfAbsent(value, index)
                    if (previous != null && previous != index)
                        report(CheckCode.DUPLICATE_CASE, label.span, "Case value is already used by another arm")
                }
            }
            // Switch не создаёт loop target; break/continue сохраняют внешнюю цель.
            flows.add(block(arm.body))
        }
        if (!allowed) return Flow(true)
        val complete = when {
            type == ScalarType.BOOL -> owners.containsKey(BoolValue(false)) && owners.containsKey(BoolValue(true))
            type is ScalarType.Enum -> enums[type.name]?.takeIf { it.isNotEmpty() }
                ?.values?.all { EnumValue(type, it) in owners } == true
            else -> owners.size.toLong() == (1L shl type.bits)
        }
        if (!complete && default == null) {
            val missing = when {
                type == ScalarType.BOOL -> if (BoolValue(false) !in owners) "false" else "true"
                type is ScalarType.Enum -> enums[type.name]?.entries?.firstOrNull { EnumValue(type, it.value) !in owners }?.key ?: "variant"
                else -> {
                    var candidate = type.min
                    for (value in owners.keys.filterIsInstance<IntValue>().map { it.value }.sorted()) {
                        if (value != candidate) break
                        candidate++
                    }
                    candidate.toString()
                }
            }
            report(CheckCode.NON_EXHAUSTIVE_SWITCH, node.span, "Switch does not cover '$missing' of type '${type.spelling}'")
        }
        val known = constants[node.operand]
        val reachable = if (known != null) listOfNotNull(owners[known] ?: default) else
            (owners.values + if (!complete) listOfNotNull(default) else emptyList()).distinct()
        reachableSwitchArms[node] = reachable
        return Flow((!complete && default == null) || reachable.any { flows[it].normal }, reachable.any { flows[it].breaks })
    }

    private fun lookup(name: String): ScalarType? =
        (scopes.asReversed().firstNotNullOfOrNull { it[name] } ?: statics[name]?.type ?: constantDecls[name]?.type)?.let(::resolveType)

    private fun atomicStatic(name: String): StaticDecl? =
        if (scopes.any { name in it }) null else statics[name]?.takeIf { it.atomic }

    private fun isPlace(node: Expression): Boolean = when (node) {
        is Expression.Name -> lookup(node.name) != null && (scopes.any { node.name in it } || node.name in statics)
        is Expression.Deref -> types[node.operand] is ScalarType.Ref
        is Expression.Index -> types[node.base] is ScalarType.Ref || isPlace(node.base)
        is Expression.Field -> types[node.base] is ScalarType.Ref || isPlace(node.base)
        is Expression.Range -> types[node.base] is ScalarType.Ref || isPlace(node.base)
        is Expression.Group -> isPlace(node.expression)
        else -> false
    }

    private fun writable(node: Expression): Boolean = when (node) {
        is Expression.Name -> isPlace(node)
        is Expression.Deref -> (types[node.operand] as? ScalarType.Ref)?.mutable == true
        is Expression.Index -> (types[node.base] as? ScalarType.Ref)?.mutable ?: writable(node.base)
        is Expression.Field -> (types[node.base] as? ScalarType.Ref)?.mutable ?: writable(node.base)
        is Expression.Range -> (types[node.base] as? ScalarType.Ref)?.mutable ?: writable(node.base)
        is Expression.Group -> writable(node.expression)
        else -> false
    }

    private fun staticRoot(node: Expression): Boolean = when (node) {
        is Expression.Name -> node.name in statics && scopes.none { node.name in it }
        is Expression.Field -> staticRoot(node.base)
        is Expression.Index -> staticRoot(node.base)
        is Expression.Range -> staticRoot(node.base)
        is Expression.Group -> staticRoot(node.expression)
        else -> false
    }
    private fun referred(type: ScalarType?): ScalarType? = (type as? ScalarType.Ref)?.target ?: type

    /** Оценка явных ограничений типа без выбора i32 для свободных литералов. */
    private fun hint(node: Expression): ScalarType? = when (node) {
        is Expression.Borrow -> hint(node.operand)?.let { ScalarType.Ref(it, node.mutable) }
        is Expression.Deref -> (hint(node.operand) as? ScalarType.Ref)?.target
        is Expression.Range -> when (val base = referred(hint(node.base))) {
            is ScalarType.Array -> ScalarType.Slice(base.element)
            is ScalarType.Slice -> base
            else -> null
        }
        is Expression.StructLiteral -> if (node.name in structDecls) resolveStruct(node.name) else null
        is Expression.Field -> (referred(hint(node.base)) as? ScalarType.Struct)?.fields?.firstOrNull { it.name == node.name }?.type
        is Expression.ArrayLiteral -> null
        is Expression.Index -> when (val base = referred(hint(node.base))) {
            is ScalarType.Array -> base.element
            is ScalarType.Slice -> base.element
            else -> null
        }
        is Expression.IntLiteral -> literalParts(node.text)?.second
        is Expression.FloatLiteral -> ScalarType.FLOAT
        is Expression.BoolLiteral -> ScalarType.BOOL
        is Expression.Name -> lookup(node.name)
        is Expression.EnumVariant -> enumName(node.qualifier)?.let { ScalarType.Enum(it) }
        is Expression.Group -> hint(node.expression)
        is Expression.Cast -> resolveType(node.destination)
        is Expression.Call -> (node.callee as? Expression.Name)?.let { functions[it.name]?.returnType?.let(::resolveType) }
        is Expression.BuiltinCall -> if (node.name == "@len") ScalarType.U32 else BuiltinSignatures.find(node.name)?.resultType
        is Expression.Unary -> if (node.op == UnaryOp.NOT) ScalarType.BOOL else hint(node.operand)
        is Expression.Binary -> when (node.op) {
            BinaryOp.EQ, BinaryOp.NE, BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE,
            BinaryOp.AND, BinaryOp.OR -> ScalarType.BOOL
            BinaryOp.SHL, BinaryOp.SHR -> hint(node.left)
            else -> hint(node.left) ?: hint(node.right)
        }
    }

    private fun expression(node: Expression, expectedType: ScalarType? = null, allowVoid: Boolean = false, allowSlice: Boolean = false): ScalarType? {
        val expected = expectedType?.let(::resolveType)
        val type = when (node) {
            is Expression.Borrow -> {
                borrowOperandDepth++
                val target = try { expression(node.operand, allowSlice = true) } finally { borrowOperandDepth-- }
                if (!isPlace(node.operand) || (node.mutable && !writable(node.operand)))
                    report(CheckCode.INVALID_LVALUE, node.operand.span, "Borrow requires an lvalue with compatible mutability")
                if (target is ScalarType.Ref)
                    report(CheckCode.INVALID_REFERENCE_TYPE, node.span, "Reference-to-reference is forbidden; use explicit dereference for reborrow")
                if (staticRoot(node.operand)) report(CheckCode.BORROW_STATIC, node.span, "Borrowing static storage or its parts is forbidden")
                target?.let { ScalarType.Ref(it, node.mutable) }
            }
            is Expression.Deref -> {
                val reference = expression(node.operand)
                if (reference !is ScalarType.Ref) {
                    if (reference != null) report(CheckCode.TYPE_MISMATCH, node.span, "Dereference requires a reference")
                    null
                } else reference.target
            }
            is Expression.Range -> range(node)
            is Expression.StructLiteral -> structLiteral(node)
            is Expression.Field -> field(node)
            is Expression.ArrayLiteral -> arrayLiteral(node, expected)
            is Expression.Index -> index(node)
            is Expression.IntLiteral -> integerLiteral(node, expected)
            is Expression.FloatLiteral -> floatLiteral(node)
            is Expression.BoolLiteral -> { constants[node] = BoolValue(node.value); ScalarType.BOOL }
            is Expression.EnumVariant -> {
                val name = enumName(node.qualifier)
                val variants = enums[name]
                val number = variants?.get(node.variant)
                when {
                    variants == null -> { report(CheckCode.UNKNOWN_TYPE, node.span, "Unknown enum type '${node.qualifier}'"); null }
                    number == null -> { report(CheckCode.UNKNOWN_ENUM_VARIANT, node.span, "Unknown variant '${node.variant}' of '$name'"); null }
                    else -> ScalarType.Enum(checkNotNull(name)).also { constants[node] = EnumValue(it, number) }
                }
            }
            is Expression.Name -> {
                if (layoutOnlyDepth == 0 && node !in addressOnlyNames && atomicStatic(node.name) != null) {
                    report(CheckCode.ATOMIC_ACCESS, node.span, "Atomic static requires an atomic builtin")
                    null
                } else {
                    val type = lookup(node.name)
                    if (type == null) report(CheckCode.UNKNOWN_NAME, node.span, "Unknown variable '${node.name}'")
                    else if (scopes.none { node.name in it })
                        constantValues[node.name]?.let { constants[node] = it }
                    type
                }
            }
            is Expression.Group -> {
                val result = expression(node.expression, expected, allowVoid, allowSlice)
                constants[node.expression]?.let { constants[node] = it }
                result
            }
            is Expression.Unary -> unary(node, expected)
            is Expression.Binary -> binary(node, expected)
            is Expression.Cast -> {
                validateType(node.destination, node.span)
                val operand = expression(node.operand)
                if (operand == null) null
                else if (!node.destination.isInteger || operand == ScalarType.FLOAT || operand is ScalarType.Array || operand is ScalarType.Struct || operand is ScalarType.Ref || operand is ScalarType.Slice) {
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
            if (type is ScalarType.Slice && !allowSlice)
                report(CheckCode.TYPE_MISMATCH, node.span, "A slice lvalue has no standalone value")
            if (expected != null && type != expected)
                report(CheckCode.TYPE_MISMATCH, node.span, "Expected '${expected.spelling}', found '${type.spelling}'")
        }
        return type
    }

    private fun structLiteral(node: Expression.StructLiteral): ScalarType? {
        val type = if (node.name in structDecls) resolveStruct(node.name) else null
        if (type == null) {
            report(CheckCode.UNKNOWN_TYPE, node.nameSpan, "Unknown struct type '${node.name}'")
            node.fields.forEach { expression(it.value) }
            return null
        }
        val seen = mutableSetOf<String>()
        for (field in node.fields) {
            if (!seen.add(field.name)) report(CheckCode.DUPLICATE_FIELD, field.nameSpan, "Duplicate field initializer '${field.name}'")
            val declared = type.fields.firstOrNull { it.name == field.name }
            if (declared == null) report(CheckCode.UNKNOWN_FIELD, field.nameSpan, "Unknown field '${field.name}' of '${type.name}'")
            expression(field.value, declared?.type)
        }
        for (field in type.fields) {
            if (field.name !in seen) report(CheckCode.MISSING_FIELD, node.span, "Missing field '${field.name}' of '${type.name}'")
        }
        val values = type.fields.map { declared -> node.fields.firstOrNull { it.name == declared.name }?.value?.let { constants[it] } }
        if (node.fields.size == type.fields.size && values.all { it != null })
            constants[node] = StructValue(type, values.filterNotNull())
        return type
    }

    private fun field(node: Expression.Field): ScalarType? {
        val base = referred(expression(node.base))
        if (base !is ScalarType.Struct) {
            if (base != null) report(CheckCode.TYPE_MISMATCH, node.base.span, "Field access requires a struct")
            return null
        }
        val index = base.fields.indexOfFirst { it.name == node.name }
        if (index < 0) {
            report(CheckCode.UNKNOWN_FIELD, node.nameSpan, "Unknown field '${node.name}' of '${base.name}'")
            return null
        }
        (constants[node.base] as? StructValue)?.let { constants[node] = it.fields[index] }
        return base.fields[index].type
    }

    private fun arrayLiteral(node: Expression.ArrayLiteral, expected: ScalarType?): ScalarType? {
        val target = expected as? ScalarType.Array
        val length = node.count?.let(::arrayLength) ?: node.elements.size.toLong()
        val elementTypes = node.elements.map { expression(it, target?.element) }
        if (length <= 0 || (target != null && length != target.length))
            report(CheckCode.INVALID_ARRAY_SHAPE, node.span, "Array constructor must have the exact positive length of its type")
        val element = target?.element ?: elementTypes.firstOrNull() ?: return null
        if (element is ScalarType.Ref || element is ScalarType.Slice) {
            report(CheckCode.INVALID_REFERENCE_TYPE, node.span, "References cannot be array elements")
            return null
        }
        if (elementTypes.any { it != null && it != element })
            report(CheckCode.TYPE_MISMATCH, node.span, "Array elements must have the same type")
        val result = ScalarType.Array(element, length.coerceAtLeast(1))
        if (element.byteSize() > 0xffff_ffffL / result.length)
            report(CheckCode.INVALID_ARRAY_SIZE, node.span, "Array size exceeds the 32-bit address space")
        val values = node.elements.map { constants[it] }
        if (values.isNotEmpty() && values.all { it != null } && length > 0)
            constants[node] = ArrayValue(result, values.filterNotNull(), node.count != null)
        return result
    }

    private fun index(node: Expression.Index): ScalarType? {
        val base = referred(expression(node.base, allowSlice = true))
        val index = expression(node.index)
        if (index != null && !index.isInteger)
            report(CheckCode.INVALID_INDEX_TYPE, node.index.span, "Index must be an integer")
        val element = when (base) {
            is ScalarType.Array -> base.element
            is ScalarType.Slice -> base.element
            else -> {
                if (base != null) report(CheckCode.TYPE_MISMATCH, node.base.span, "Only arrays or slices may be indexed")
                return null
            }
        }
        val known = constants[node.index] as? IntValue
        if (known != null) {
            if (known.value < 0 || (base is ScalarType.Array && known.value >= base.length))
                report(CheckCode.INDEX_OUT_OF_BOUNDS, node.index.span, "Constant index is outside the object")
            else (constants[node.base] as? ArrayValue)?.let { constants[node] = it.element(known.value) }
        }
        return element
    }

    private fun range(node: Expression.Range): ScalarType? {
        if (borrowOperandDepth == 0)
            report(CheckCode.RANGE_OUTSIDE_BORROW, node.span, "A range is only valid inside ref/mref")
        val base = referred(expression(node.base, allowSlice = true))
        val element = when (base) {
            is ScalarType.Array -> base.element
            is ScalarType.Slice -> base.element
            else -> null
        }
        if (element == null && base != null) report(CheckCode.TYPE_MISMATCH, node.base.span, "Range requires an array or slice")
        for (bound in listOfNotNull(node.start, node.end)) {
            val type = expression(bound)
            if (type != null && !type.isInteger) report(CheckCode.INVALID_INDEX_TYPE, bound.span, "Range bound must be an integer")
        }
        val start = if (node.start == null) 0L else (constants[node.start] as? IntValue)?.value
        val end = if (node.end == null) (base as? ScalarType.Array)?.length else (constants[node.end] as? IntValue)?.value
        if ((start != null && start < 0) || (end != null && end < 0) ||
            (start != null && end != null && start > end) ||
            (base is ScalarType.Array && ((start != null && start > base.length) || (end != null && end > base.length))))
            report(CheckCode.INDEX_OUT_OF_BOUNDS, node.span, "Constant range bounds are invalid")
        return element?.let { ScalarType.Slice(it) }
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
        return function.returnType?.let(::resolveType)
    }

    private fun builtin(node: Expression.BuiltinCall, allowVoid: Boolean): ScalarType? {
        if (node.name == "@len") {
            if (node.arguments.size != 1)
                report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "@len expects one array")
            val args = node.arguments.map { expression(it) }
            val type = args.firstOrNull()
            if (type !is ScalarType.Array && (type !is ScalarType.Ref || type.target !is ScalarType.Slice))
                report(CheckCode.TYPE_MISMATCH, node.span, "@len requires an array value or a slice reference")
            else if (type is ScalarType.Array && node.arguments.size == 1 && lengthIsConstant(node.arguments[0]))
                constants[node] = (IntValue.of(ScalarType.U32, type.length) as ScalarResult.Ok).value
            return ScalarType.U32
        }
        val signature = BuiltinSignatures.find(node.name)
        if (signature == null) {
            report(CheckCode.UNKNOWN_BUILTIN, node.nameSpan, "Unknown builtin '${node.name}'")
            node.arguments.forEach { expression(it) }
            return null
        }
        if (signature.kind == BuiltinKind.SIZE_OF) return sizeOf(node)
        if (signature.kind == BuiltinKind.ADDR_OF) return addressOf(node)
        if (signature.kind in setOf(BuiltinKind.ATOMIC_LOAD, BuiltinKind.ATOMIC_STORE, BuiltinKind.ATOMIC_FETCH_ADD))
            return atomicBuiltin(node, signature.kind, allowVoid)
        if (criticalDepth > 0 && signature.kind in setOf(BuiltinKind.IRQ_SAVE, BuiltinKind.IRQ_RESTORE))
            report(CheckCode.IRQ_CONTROL_IN_CRITICAL, node.span, "Manual interrupt control is forbidden inside @critical")
        val count = signature.argumentCount
        if (node.arguments.size != count)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "Builtin '${node.name}' expects $count arguments")
        node.arguments.forEachIndexed { index, argument ->
            val expected = when {
                index == 0 && signature.kind in setOf(BuiltinKind.READ_VOLATILE, BuiltinKind.WRITE_VOLATILE, BuiltinKind.IRQ_RESTORE) -> ScalarType.U32
                index == 1 && signature.kind == BuiltinKind.WRITE_VOLATILE -> signature.type
                else -> null
            }
            val actual = expression(argument, expected)
            if (index == 0 && actual == ScalarType.U32 && signature.kind in setOf(BuiltinKind.READ_VOLATILE, BuiltinKind.WRITE_VOLATILE)) {
                val constantAddress = constants[argument] as? IntValue
                val alignment = checkNotNull(signature.type).bits / 8
                if (constantAddress != null && constantAddress.value % alignment != 0L)
                    report(CheckCode.UNALIGNED_ADDRESS, argument.span,
                        "Constant address must be aligned to $alignment bytes")
            }
        }
        if (signature.resultType == null && !allowVoid)
            report(CheckCode.VOID_VALUE, node.span, "Builtin '${node.name}' has no value")
        // Чтение и запись volatile нельзя вычислять во время проверки.
        return signature.resultType
    }

    /** Only the place base is not read; indices/calls still undergo ordinary checking. */
    private fun addressOf(node: Expression.BuiltinCall): ScalarType {
        if (node.arguments.size != 1)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "@addr_of expects exactly one lvalue")
        for (argument in node.arguments) {
            var base = argument
            while (true) {
                base = when (val current = base) {
                    is Expression.Group -> current.expression
                    is Expression.Field -> current.base
                    is Expression.Index -> current.base
                    else -> break
                }
            }
            val name = base as? Expression.Name
            val added = name != null && addressOnlyNames.add(name)
            val type = try { expression(argument, allowSlice = true) }
                finally { if (added) addressOnlyNames.remove(name) }
            if (!isPlace(argument))
                report(CheckCode.INVALID_LVALUE, argument.span, "@addr_of requires an object lvalue")
            else if (type is ScalarType.Slice)
                report(CheckCode.TYPE_MISMATCH, argument.span, "A slice lvalue has no standalone address")
        }
        return ScalarType.U32
    }

    /** Layout inspection type-checks the operand but does not read or evaluate it. */
    private fun sizeOf(node: Expression.BuiltinCall): ScalarType {
        if (node.arguments.size != 1)
            report(CheckCode.WRONG_ARGUMENT_COUNT, node.span, "@size_of expects exactly one lvalue")
        layoutOnlyDepth++
        val argumentTypes = try { node.arguments.map { expression(it, allowSlice = true) } }
            finally { layoutOnlyDepth-- }
        if (node.arguments.size == 1) {
            val argument = node.arguments.single()
            // All currently representable lvalues are mutable objects. References and
            // read-only dereferenced lvalues are not implemented in this compiler yet.
            if (!isPlace(argument))
                report(CheckCode.INVALID_LVALUE, argument.span, "@size_of requires an lvalue; const and temporary values are rvalues")
            else argumentTypes.single()?.let { type ->
                if (type is ScalarType.Slice) {
                    report(CheckCode.TYPE_MISMATCH, argument.span, "A slice lvalue has no standalone size")
                    return@let
                }
                val size = type.byteSize()
                if (size !in 1..0xffff_ffffL)
                    report(CheckCode.LITERAL_OUT_OF_RANGE, argument.span, "Object size does not fit u32")
                else constants[node] = (IntValue.of(ScalarType.U32, size) as ScalarResult.Ok).value
            }
        }
        return ScalarType.U32
    }

    // A bare array lvalue's length needs no read; calls/index side effects must survive.
    private fun lengthIsConstant(node: Expression): Boolean = constants[node] != null || when (node) {
        is Expression.Name -> true
        is Expression.Deref -> node.operand is Expression.Name
        is Expression.Group -> lengthIsConstant(node.expression)
        is Expression.Field -> lengthIsConstant(node.base)
        is Expression.Index -> constants[node.index] is IntValue && lengthIsConstant(node.base)
        else -> false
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
