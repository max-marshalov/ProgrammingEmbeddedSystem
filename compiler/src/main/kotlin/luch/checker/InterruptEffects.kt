package luch.checker

import luch.frontend.Expression as E
import luch.frontend.Statement as S
import luch.semantics.BinaryOp
import luch.semantics.BoolValue
import luch.semantics.IntValue

/** Консервативный эффект разрешения IRQ, включая импортированные функции и рекурсию. */
internal object InterruptEffects {
    fun check(program: CheckedProgram): List<CheckDiagnostic> {
        val summaries = program.program.functions.associate { function ->
            function.name to Scan(program).also { it.run(function.body) }
        }
        val callers = mutableMapOf<String, MutableSet<String>>()
        for ((name, scan) in summaries) for (callee in scan.calls)
            callers.getOrPut(callee) { mutableSetOf() }.add(name)
        val dangerous = summaries.filterValues { it.enables }.keys.toMutableSet()
        val pending = ArrayDeque(dangerous)
        while (pending.isNotEmpty()) {
            for (caller in callers[pending.removeFirst()].orEmpty())
                if (dangerous.add(caller)) pending.addLast(caller)
        }
        return summaries.values.flatMap { scan -> scan.criticalCalls.mapNotNull { call ->
            val callee = call.callee as E.Name
            if (callee.name !in dangerous) null else CheckDiagnostic(CheckCode.IRQ_ENABLE_IN_CRITICAL,
                callee.span, "Call to '${callee.name}' may enable interrupts inside @critical")
        } }.distinctBy { it.span }
    }

    private class Scan(private val program: CheckedProgram) {
        val calls = mutableSetOf<String>()
        val criticalCalls = mutableListOf<E.Call>()
        var enables = false
        private var critical = false
        private val unstable = mutableSetOf<String>()
        private val scopes = ArrayDeque<MutableMap<String, Boolean>>()

        fun run(body: S.Block) {
            // Первый проход собирает присваивания и выдачу mutable/raw aliases.
            // Второй доказывает безопасное восстановление неизменённого save-state.
            statement(body)
            calls.clear(); criticalCalls.clear(); enables = false
            statement(body)
        }

        private fun name(node: E): String? = when (node) {
            is E.Name -> node.name
            is E.Group -> name(node.expression)
            else -> null
        }

        private fun masked(node: E): Boolean {
            (program.constants[node] as? IntValue)?.let { return it.value and 1L != 0L }
            return when (node) {
                is E.Group -> masked(node.expression)
                is E.Name -> node.name !in unstable && scopes.reversed().firstNotNullOfOrNull { it[node.name] } == true
                // Все save происходят при маске 1, если нет другого разрешающего эффекта.
                // Такой другой эффект всё равно попадёт в summary или граф вызовов.
                is E.BuiltinCall -> BuiltinSignatures.find(node.name)?.kind == BuiltinKind.IRQ_SAVE
                else -> false
            }
        }

        private fun expression(node: E) {
            // Layout-only операнды и свёрнутые выражения не исполняют вложенные вызовы.
            if (node in program.constants) return
            when (node) {
                is E.BuiltinCall -> {
                    if (node.name == "@size_of") return
                    if (node.name == "@addr_of") node.arguments.forEach { name(it)?.let(unstable::add) }
                    if (BuiltinSignatures.find(node.name)?.kind == BuiltinKind.IRQ_RESTORE) {
                        if (!masked(node.arguments.single())) enables = true
                    }
                    node.arguments.forEach(::expression)
                }
                is E.Call -> {
                    calls.add((node.callee as E.Name).name)
                    if (critical) criticalCalls.add(node)
                    node.arguments.forEach(::expression)
                }
                is E.Binary -> {
                    expression(node.left)
                    val known = program.constants[node.left] as? BoolValue
                    if (!((node.op == BinaryOp.AND && known?.value == false) ||
                            (node.op == BinaryOp.OR && known?.value == true))) expression(node.right)
                }
                is E.Group -> expression(node.expression)
                is E.Borrow -> {
                    if (node.mutable) name(node.operand)?.let(unstable::add)
                    expression(node.operand)
                }
                is E.Deref -> expression(node.operand)
                is E.Field -> expression(node.base)
                is E.Index -> { expression(node.base); expression(node.index) }
                is E.Range -> { expression(node.base); node.start?.let(::expression); node.end?.let(::expression) }
                is E.ArrayLiteral -> node.elements.forEach(::expression)
                is E.StructLiteral -> node.fields.forEach { expression(it.value) }
                is E.Unary -> expression(node.operand)
                is E.Cast -> expression(node.operand)
                is E.Name, is E.IntLiteral, is E.FloatLiteral, is E.BoolLiteral, is E.EnumVariant -> Unit
            }
        }

        /** false означает отсутствие обычного продолжения; тела циклов рассматриваются консервативно. */
        fun statement(node: S): Boolean = when (node) {
            is S.Block -> {
                scopes.addLast(mutableMapOf())
                var normal = true
                for (child in node.statements) if (normal) normal = statement(child)
                scopes.removeLast()
                normal
            }
            is S.Critical -> {
                val old = critical
                critical = true
                try { statement(node.body) } finally { critical = old }
            }
            is S.Let -> {
                expression(node.initializer)
                scopes.last()[node.name] = masked(node.initializer)
                true
            }
            is S.Assign -> { unstable.add(node.name); expression(node.value); true }
            is S.IndexedAssign -> {
                name(node.target)?.let(unstable::add)
                expression(node.target); expression(node.value); true
            }
            is S.ExpressionStatement -> { expression(node.expression); !BuiltinSignatures.terminates(node.expression) }
            is S.Return -> { node.value?.let(::expression); false }
            is S.Break, is S.Continue -> false
            is S.If -> {
                expression(node.condition)
                val known = (program.constants[node.condition] as? BoolValue)?.value
                val thenNormal = if (known != false) statement(node.thenBranch) else false
                val elseNormal = if (known != true) node.elseBranch?.let(::statement) ?: true else false
                thenNormal || elseNormal
            }
            is S.Switch -> {
                expression(node.operand)
                program.reachableSwitchArms.getValue(node).map { statement(node.arms[it].body) }.any { it }
            }
            is S.While -> {
                expression(node.condition)
                if (program.constants[node.condition] != BoolValue(false)) statement(node.body)
                true
            }
            is S.For -> {
                scopes.addLast(mutableMapOf())
                val initialized = node.initializer?.let(::statement) ?: true
                if (initialized) {
                    node.condition?.let(::expression)
                    if (node.condition == null || program.constants[node.condition] != BoolValue(false)) {
                        statement(node.body)
                        node.step?.let(::statement)
                    }
                }
                scopes.removeLast()
                initialized
            }
        }
    }
}
