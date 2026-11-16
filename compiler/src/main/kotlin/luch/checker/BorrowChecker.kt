package luch.checker

import java.util.IdentityHashMap
import luch.frontend.Expression as E
import luch.frontend.Statement as S
import luch.frontend.FunctionDecl
import luch.semantics.*

/** Verifies ownership on typed AST before any pointer IR is emitted. */
internal object BorrowChecker {
    fun check(program: CheckedProgram): List<CheckDiagnostic> {
        val summaries = program.program.functions.associate { it.name to emptySet<RelativeRegion>() }.toMutableMap()
        // Least fixed point: recursive calls contribute only proven return regions.
        do {
            var changed = false
            for (fn in program.program.functions) {
                val analysis = LoanAnalysis(program, fn, summaries, summaryOnly = true)
                val paths = analysis.run().first
                if (summaries[fn.name] != paths) { summaries[fn.name] = paths; changed = true }
            }
        } while (changed)
        return program.program.functions.flatMap { LoanAnalysis(program, it, summaries, false).run().second }
            .distinctBy { Triple(it.code, it.span, it.message) }
    }
}

private data class RelativeRegion(val fields: List<String>, val arrayWide: Boolean)
private data class Region(val root: String, val fields: List<String> = emptyList(), val arrayWide: Boolean = false) {
    fun field(name: String) = if (arrayWide) this else copy(fields = fields + name)
    fun array() = copy(arrayWide = true)
    fun append(path: RelativeRegion) = if (arrayWide) this else copy(fields = fields + path.fields, arrayWide = path.arrayWide)
    fun overlaps(other: Region): Boolean = root == other.root &&
        (fields.take(other.fields.size) == other.fields || other.fields.take(fields.size) == fields)
    fun key() = root + fields.joinToString(".", ".") + if (arrayWide) "[]" else ""
}
private data class Loan(val id: Int, val mutable: Boolean, val regions: Set<Region>, val ancestors: Set<Int>)
private data class Binding(val id: Int, val name: String, val type: ScalarType)
private class LoanState {
    val frames = mutableListOf<MutableList<Int>>()
    val values = mutableMapOf<Int, Int?>()
    val depths = mutableMapOf<Int, Int>()
    val loans = mutableMapOf<Int, Loan>()
    val temporaries = mutableSetOf<Int>()
    val hiddenOwners = mutableSetOf<Int>()
    var next = 1
    var bad = false
    fun fork() = LoanState().also { result ->
        result.frames.addAll(frames.map { it.toMutableList() }); result.values.putAll(values)
        result.depths.putAll(depths); result.loans.putAll(loans); result.temporaries.addAll(temporaries)
        result.hiddenOwners.addAll(hiddenOwners); result.next = next; result.bad = bad
    }
    fun active(): Set<Int> = values.filterKeys { it !in hiddenOwners }.values.filterNotNull().toSet() + temporaries
    fun loan(mutable: Boolean, regions: Set<Region>, ancestors: Set<Int> = emptySet()): Int {
        val id = next++
        loans[id] = Loan(id, mutable, regions, ancestors)
        temporaries.add(id)
        return id
    }
    fun collect(normalize: Boolean = false): String {
        val live = active()
        loans.keys.retainAll(live)
        loans.replaceAll { _, loan -> loan.copy(ancestors = loan.ancestors.intersect(live)) }
        if (!normalize) return ""
        val order = (values.toSortedMap().values.filterNotNull() + temporaries.sorted()).distinct()
        val ids = order.mapIndexed { index, id -> id to index + 1 }.toMap()
        val normalized = loans.values.associate { loan ->
            ids.getValue(loan.id) to loan.copy(id = ids.getValue(loan.id), ancestors = loan.ancestors.map { ids.getValue(it) }.toSet())
        }
        values.replaceAll { _, id -> id?.let { ids.getValue(it) } }
        val temps = temporaries.map { ids.getValue(it) }; temporaries.clear(); temporaries.addAll(temps)
        loans.clear(); loans.putAll(normalized); next = loans.size + 1
        return frames.joinToString("/") { it.joinToString(",") } + ":" +
            values.toSortedMap().entries.joinToString { "${it.key}=${it.value}" } + ":" +
            loans.toSortedMap().values.joinToString { "${it.id}:${it.mutable}:${it.regions.map(Region::key).sorted()}:${it.ancestors.sorted()}" }
    }
    fun endStatement(): LoanState { temporaries.clear(); hiddenOwners.clear(); collect(); return this }
    fun leaveScope(): LoanState {
        for (id in frames.removeAt(frames.lastIndex)) { values.remove(id); depths.remove(id) }
        collect(); return this
    }
}
private data class RefEval(val state: LoanState, val reference: Int? = null)
private data class PlaceEval(val state: LoanState, val regions: Set<Region>, val primary: Int? = null)
private data class LoanFlow(val normal: List<LoanState>, val breaks: List<LoanState> = emptyList(), val continues: List<LoanState> = emptyList())

private class LoanAnalysis(
    private val checked: CheckedProgram, private val function: FunctionDecl,
    private val summaries: Map<String, Set<RelativeRegion>>, private val summaryOnly: Boolean,
) {
    private val functions = checked.program.functions.associateBy { it.name }
    private val bindings = linkedMapOf<Int, Binding>()
    private val declarations = IdentityHashMap<S.Let, Int>()
    private val diagnostics = mutableListOf<CheckDiagnostic>()
    private val returned = linkedSetOf<RelativeRegion>()
    private var returnParameter: Int? = null
    private var forbiddenReborrow: Int? = null

    private fun type(type: ScalarType): ScalarType = checked.resolvedTypes[type] ?: type
    private fun type(node: E): ScalarType? = checked.expressionTypes[node]
    private fun bind(name: String, type: ScalarType): Int = (bindings.size + 1).also { bindings[it] = Binding(it, name, type(type)) }
    private fun lookup(state: LoanState, name: String): Int? = state.frames.asReversed()
        .firstNotNullOfOrNull { frame -> frame.asReversed().firstOrNull { bindings.getValue(it).name == name } }
    private fun register(statement: S) {
        when (statement) {
            is S.Let -> declarations[statement] = bind(statement.name, statement.type)
            is S.Block -> statement.statements.forEach(::register)
            is S.If -> { register(statement.thenBranch); statement.elseBranch?.let(::register) }
            is S.Switch -> statement.arms.forEach { register(it.body) }
            is S.While -> register(statement.body)
            is S.For -> { statement.initializer?.let(::register); register(statement.body); statement.step?.let(::register) }
            is S.Critical -> register(statement.body)
            else -> Unit
        }
    }
    fun run(): Pair<Set<RelativeRegion>, List<CheckDiagnostic>> {
        val state = LoanState(); state.frames.add(mutableListOf())
        for (parameter in function.parameters) {
            val id = bind(parameter.name, parameter.type)
            state.frames.last().add(id); state.depths[id] = 0
            val ref = bindings.getValue(id).type as? ScalarType.Ref
            if (ref != null) {
                returnParameter = id
                state.values[id] = state.loan(ref.mutable, setOf(Region("p$id")))
            }
        }
        state.endStatement()
        register(function.body)
        block(function.body, listOf(state), newScope = false)
        return returned to diagnostics
    }
    private fun report(state: LoanState, code: CheckCode, span: SourceSpan, message: String) {
        if (!summaryOnly) { diagnostics.add(CheckDiagnostic(code, span, message)); state.bad = true }
    }
    private fun overlaps(left: Set<Region>, right: Set<Region>) = left.any { a -> right.any(a::overlaps) }
    private fun access(place: PlaceEval, write: Boolean, span: SourceSpan) {
        val state = place.state
        val primary = place.primary?.let { state.loans.getValue(it) }
        val permitted = if (primary == null) emptySet() else primary.ancestors + primary.id
        for (id in state.active()) {
            if (id in permitted) continue
            val loan = state.loans.getValue(id)
            if (!overlaps(place.regions, loan.regions)) continue
            if (primary?.mutable == true && primary.id in loan.ancestors)
                report(state, CheckCode.BORROW_BLOCKED, span, "Mutable reference is blocked on this part by an active reborrow")
            else if (write || loan.mutable)
                report(state, CheckCode.BORROW_CONFLICT, span, "Access conflicts with an active ${if (loan.mutable) "mref" else "ref"} loan")
        }
        if (write && primary != null && !primary.mutable)
            report(state, CheckCode.BORROW_CONFLICT, span, "Cannot mutate through a shared reference")
    }
    private fun handle(state: LoanState, node: E.Name, move: Boolean): Int {
        val binding = lookup(state, node.name) ?: error("Typed reference binding missing")
        val id = state.values[binding]
        if (id == null) {
            report(state, CheckCode.USE_AFTER_MOVE, node.span, "Reference '${node.name}' is uninitialized after move")
            return state.loan((type(node) as ScalarType.Ref).mutable, emptySet())
        }
        val loan = state.loans.getValue(id)
        if (move && loan.mutable) {
            if (state.active().any { child -> child != id && id in state.loans.getValue(child).ancestors &&
                    overlaps(loan.regions, state.loans.getValue(child).regions) })
                report(state, CheckCode.BORROW_BLOCKED, node.span, "Cannot move a mutable reference while a reborrow is active")
            state.values[binding] = null; state.temporaries.add(id)
        }
        return id
    }
    private fun lifetime(state: LoanState, id: Int, depth: Int, span: SourceSpan) {
        for (region in state.loans.getValue(id).regions) {
            if (region.root.startsWith("v")) {
                val root = region.root.drop(1).toInt()
                if ((state.depths[root] ?: Int.MAX_VALUE) > depth)
                    report(state, CheckCode.DANGLING_REFERENCE, span, "Reference would outlive its source object")
            }
        }
    }
    private fun value(node: E, state: LoanState, move: Boolean = true): List<RefEval> = when (node) {
        is E.Name -> if (type(node) is ScalarType.Ref) listOf(RefEval(state, handle(state, node, move))) else {
            place(node, state).map { access(it, false, node.span); RefEval(it.state) }
        }
        is E.Group -> value(node.expression, state, move)
        is E.Borrow -> place(node.operand, state).map { target ->
            if (target.regions.any { it.root.startsWith("s:") })
                report(target.state, CheckCode.BORROW_STATIC, node.span, "Cannot borrow static storage")
            if (target.primary != null && target.primary == forbiddenReborrow)
                report(target.state, CheckCode.SELF_REBORROW, node.span, "Cannot overwrite a mutable reference with a reborrow created from itself")
            access(target, node.mutable, node.span)
            val parent = target.primary?.let { target.state.loans.getValue(it) }
            RefEval(target.state, target.state.loan(node.mutable, target.regions,
                if (parent == null) emptySet() else parent.ancestors + parent.id))
        }
        is E.Deref, is E.Field, is E.Index -> place(node, state).map { access(it, false, node.span); RefEval(it.state) }
        is E.Range -> error("Bare range passed typed validation")
        is E.Call -> call(node, state)
        is E.BuiltinCall -> {
            if (node.name == "@size_of" || (node.name == "@len" && node in checked.constants)) listOf(RefEval(state))
            else if (node.name == "@addr_of") place(node.arguments.single(), state).map { target ->
                // Taking an address does not read/borrow its object. Computing it
                // still evaluates references/indices; blocked mutable paths stay blocked.
                val primary = target.primary?.let { target.state.loans.getValue(it) }
                if (primary?.mutable == true && target.state.active().any { id ->
                        val child = target.state.loans.getValue(id)
                        primary.id in child.ancestors && overlaps(target.regions, child.regions)
                    }) report(target.state, CheckCode.BORROW_BLOCKED, node.span,
                        "Cannot compute an address through a blocked mutable reference")
                RefEval(target.state)
            }
            else if (node.name == "@len" && type(node.arguments.single()) is ScalarType.Ref)
                value(node.arguments.single(), state, move = false).map { RefEval(it.state) }
            else sequence(node.arguments, state).map { RefEval(it) }
        }
        is E.Unary -> value(node.operand, state).map { RefEval(it.state) }
        is E.Cast -> value(node.operand, state).map { RefEval(it.state) }
        is E.Binary -> value(node.left, state).flatMap { left ->
            val short = node.op == BinaryOp.AND || node.op == BinaryOp.OR
            val known = checked.constants[node.left] as? BoolValue
            val skip = short && (known == null || known.value == (node.op == BinaryOp.OR))
            val take = !short || known == null || known.value == (node.op == BinaryOp.AND)
            (if (skip) listOf(RefEval(left.state.fork())) else emptyList()) +
                if (take) value(node.right, left.state).map { RefEval(it.state) } else emptyList()
        }
        is E.ArrayLiteral -> sequence(node.elements, state).map { RefEval(it) }
        is E.StructLiteral -> sequence(node.fields.map { it.value }, state).map { RefEval(it) }
        else -> listOf(RefEval(state))
    }
    private fun sequence(expressions: List<E>, initial: LoanState): List<LoanState> {
        var states = listOf(initial)
        for (expr in expressions) states = states.flatMap { value(expr, it).map(RefEval::state) }
        return states
    }
    private fun call(node: E.Call, initial: LoanState): List<RefEval> {
        val callee = functions.getValue((node.callee as E.Name).name)
        var alternatives = listOf(initial to emptyList<Int?>())
        for (argument in node.arguments) alternatives = alternatives.flatMap { (state, refs) ->
            value(argument, state).map { eval ->
                eval.reference?.let { eval.state.temporaries.add(it) }
                eval.state to refs + eval.reference
            }
        }
        val result = callee.returnType?.let(::type) as? ScalarType.Ref
        return alternatives.map { (state, arguments) ->
            if (result == null) RefEval(state) else {
                val index = callee.parameters.indexOfFirst { type(it.type) is ScalarType.Ref }
                val argument = state.loans.getValue(checkNotNull(arguments[index]))
                val regions = argument.regions.flatMap { source -> summaries.getValue(callee.name).map(source::append) }.toSet()
                RefEval(state, state.loan(result.mutable, regions, argument.ancestors + argument.id))
            }
        }
    }
    private fun referencePlace(base: E, state: LoanState): List<PlaceEval> = value(base, state, move = false).map { eval ->
        val id = checkNotNull(eval.reference)
        PlaceEval(eval.state, eval.state.loans.getValue(id).regions, id)
    }
    private fun basePlace(base: E, state: LoanState): List<PlaceEval> =
        if (type(base) is ScalarType.Ref) referencePlace(base, state) else place(base, state)
    private fun place(node: E, state: LoanState): List<PlaceEval> = when (node) {
        is E.Name -> listOf(PlaceEval(state, setOf(lookup(state, node.name)?.let { Region("v$it") } ?: Region("s:${node.name}"))))
        is E.Group -> place(node.expression, state)
        is E.Deref -> referencePlace(node.operand, state)
        is E.Field -> basePlace(node.base, state).map { it.copy(regions = it.regions.map { r -> r.field(node.name) }.toSet()) }
        is E.Index -> basePlace(node.base, state).flatMap { base ->
            value(node.index, base.state).map { PlaceEval(it.state, base.regions.map(Region::array).toSet(), base.primary) }
        }
        is E.Range -> basePlace(node.base, state).flatMap { base ->
            sequence(listOfNotNull(node.start, node.end), base.state).map { PlaceEval(it, base.regions.map(Region::array).toSet(), base.primary) }
        }
        // A struct/array temporary is an independent copy, not its source place.
        else -> value(node, state).map { PlaceEval(it.state, emptySet()) }
    }
    private fun unique(states: List<LoanState>): List<LoanState> = states.filterNot { it.bad }.distinctBy { it.collect(normalize = true) }
    private fun finish(flow: LoanFlow) = LoanFlow(unique(flow.normal.map { it.endStatement() }),
        unique(flow.breaks.map { it.endStatement() }), unique(flow.continues.map { it.endStatement() }))
    private fun block(block: S.Block, inputs: List<LoanState>, newScope: Boolean = true): LoanFlow {
        if (newScope) inputs.forEach { it.frames.add(mutableListOf()) }
        var normal = inputs
        val breaks = mutableListOf<LoanState>(); val continues = mutableListOf<LoanState>()
        for (statement in block.statements) {
            val flow = statement(statement, normal)
            normal = flow.normal; breaks.addAll(flow.breaks); continues.addAll(flow.continues)
        }
        val flow = LoanFlow(normal, breaks, continues)
        return if (!newScope) flow else LoanFlow(flow.normal.map { it.leaveScope() },
            flow.breaks.map { it.leaveScope() }, flow.continues.map { it.leaveScope() })
    }
    private fun statement(node: S, inputs: List<LoanState>): LoanFlow {
        val result = when (node) {
            is S.Block -> block(node, inputs)
            is S.Critical -> block(node.body, inputs)
            is S.Let -> LoanFlow(inputs.flatMap { value(node.initializer, it) }.map { eval ->
                val id = declarations.getValue(node)
                eval.state.frames.last().add(id); eval.state.depths[id] = eval.state.frames.lastIndex
                if (bindings.getValue(id).type is ScalarType.Ref) {
                    val ref = checkNotNull(eval.reference)
                    lifetime(eval.state, ref, eval.state.frames.lastIndex, node.span)
                    eval.state.values[id] = ref
                }
                eval.state
            })
            is S.Assign -> LoanFlow(inputs.flatMap { state ->
                val id = lookup(state, node.name)
                if (id != null && bindings.getValue(id).type is ScalarType.Ref) {
                    val old = state.values[id]
                    state.hiddenOwners.add(id)
                    val previous = forbiddenReborrow
                    forbiddenReborrow = if ((bindings.getValue(id).type as ScalarType.Ref).mutable) old else null
                    val values = try { value(node.value, state) } finally { forbiddenReborrow = previous }
                    values.map { eval ->
                        val ref = checkNotNull(eval.reference)
                        lifetime(eval.state, ref, eval.state.depths.getValue(id), node.span)
                        eval.state.values[id] = ref; eval.state.hiddenOwners.remove(id); eval.state
                    }
                } else value(node.value, state).map { eval ->
                    access(PlaceEval(eval.state, setOf(if (id == null) Region("s:${node.name}") else Region("v$id"))), true, node.span)
                    eval.state
                }
            })
            is S.IndexedAssign -> LoanFlow(inputs.flatMap { place(node.target, it) }.flatMap { target ->
                value(node.value, target.state).map { eval -> access(target.copy(state = eval.state), true, node.target.span); eval.state }
            })
            is S.ExpressionStatement -> {
                val evaluated = inputs.flatMap { value(node.expression, it, move = false).map(RefEval::state) }
                LoanFlow(if (BuiltinSignatures.terminates(node.expression)) emptyList() else evaluated)
            }
            is S.Return -> {
                for (state in inputs) {
                    val values = node.value?.let { value(it, state) } ?: listOf(RefEval(state))
                    for (eval in values) if (eval.reference != null) {
                        val loan = eval.state.loans.getValue(eval.reference)
                        for (region in loan.regions) {
                            if (region.root != "p$returnParameter")
                                report(eval.state, CheckCode.INVALID_REFERENCE_RETURN, node.span, "Returned reference must originate from the sole reference parameter")
                            else returned.add(RelativeRegion(region.fields, region.arrayWide))
                        }
                    }
                }
                LoanFlow(emptyList())
            }
            is S.Break -> LoanFlow(emptyList(), breaks = inputs)
            is S.Continue -> LoanFlow(emptyList(), continues = inputs)
            is S.If -> {
                val states = inputs.flatMap { value(node.condition, it).map { v -> v.state.endStatement() } }
                val known = (checked.constants[node.condition] as? BoolValue)?.value
                val a = if (known != false) block(node.thenBranch, states.map { it.fork() }) else LoanFlow(emptyList())
                val b = if (known != true) node.elseBranch?.let { statement(it, states) } ?: LoanFlow(states) else LoanFlow(emptyList())
                LoanFlow(a.normal + b.normal, a.breaks + b.breaks, a.continues + b.continues)
            }
            is S.Switch -> {
                val states = inputs.flatMap { value(node.operand, it).map { v -> v.state.endStatement() } }
                val matching = checked.reachableSwitchArms.getValue(node).map { node.arms[it] }
                val flows = matching.map { block(it.body, states.map { state -> state.fork() }) }
                LoanFlow(flows.flatMap { it.normal }, flows.flatMap { it.breaks }, flows.flatMap { it.continues })
            }
            is S.While -> loop(node.condition, node.body, null, inputs)
            is S.For -> {
                inputs.forEach { it.frames.add(mutableListOf()) }
                val initialized = node.initializer?.let { statement(it, inputs).normal } ?: inputs
                val loop = loop(node.condition, node.body, node.step, initialized)
                LoanFlow(loop.normal.map { it.leaveScope() })
            }
        }
        return finish(result)
    }
    private fun loop(condition: E?, body: S.Block, step: S?, inputs: List<LoanState>): LoanFlow {
        val queue = ArrayDeque<LoanState>(); val visited = mutableSetOf<String>(); val exits = mutableListOf<LoanState>()
        fun enqueue(states: List<LoanState>) {
            for (state in states.filterNot { it.bad }) if (visited.add(state.collect(normalize = true))) queue.addLast(state)
        }
        enqueue(inputs)
        while (queue.isNotEmpty()) {
            val header = queue.removeFirst()
            val conditions = condition?.let { value(it, header).map { v -> v.state.endStatement() } } ?: listOf(header)
            val known = if (condition == null) true else (checked.constants[condition] as? BoolValue)?.value
            if (known != true) exits.addAll(conditions.map { it.fork() })
            if (known != false) {
                val flow = block(body, conditions.map { it.fork() })
                exits.addAll(flow.breaks)
                val back = flow.normal + flow.continues
                enqueue(if (step == null) back else statement(step, back).normal)
            }
        }
        return LoanFlow(unique(exits))
    }
}
