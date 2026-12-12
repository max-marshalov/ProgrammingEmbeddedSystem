package luch

import luch.frontend.*
import luch.frontend.Expression as E
import luch.frontend.Statement as S
import luch.semantics.ScalarType as T
import luch.semantics.SourceSpan
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Resolve source namespaces before the shared type/constant/borrowing/LLVM pipeline. */
internal object ModuleResolver {
    data class Resolution(val program: Program, val irqAliases: Map<String, Map<String, Int>>,
        val diagnostics: List<CompileDiagnostic>, val displayNames: Map<String, String> = emptyMap()) {
        fun describe(message: String): String = displayNames.entries.sortedByDescending { it.key.length }
            .fold(message) { text, (internal, source) -> text.replace(internal, source) }
    }

    fun resolve(file: String, program: Program, config: CfgConfig, sourceMaps: MutableMap<String, SourceMap>? = null): Resolution =
        Loader(file, program, config, sourceMaps).run()

    private data class Member(val public: Boolean, val kind: String, val span: SourceSpan)
    private class Module(val id: String, val file: String, val source: Program, val root: Boolean = false) {
        val members = linkedMapOf<String, Member>()
        val imports = linkedMapOf<String, Module>()
        val directory: Path = Path.of(file).toAbsolutePath().normalize().parent
    }

    private class Loader(file: String, source: Program, private val config: CfgConfig,
                         private val sourceMaps: MutableMap<String, SourceMap>?) {
        private val rootDirectory = Path.of(file).toAbsolutePath().normalize().parent
        private val root = Module(Path.of(file).fileName.toString().removeSuffix(".luch"), file, source, true)
        private val modules = linkedMapOf(root.id to root)
        // A module name can resolve to an already loaded file under a different
        // name; keep that mapping separate from the visited-module set.
        private val names = linkedMapOf(root.id to root)
        // The root program can arrive as bytes without a file on disk, so keep
        // its normalized path as the identity used by self-import detection.
        private val rootPath = runCatching { Path.of(file).toRealPath() }
            .getOrElse { Path.of(file).toAbsolutePath().normalize() }
        private val files = mutableMapOf(rootPath to root)
        private val failed = mutableSetOf<Path>()
        private var loadFailed = false
        private val diagnostics = mutableListOf<CompileDiagnostic>()
        private val irqAliases = linkedMapOf<String, Map<String, Int>>()
        private val displayNames = linkedMapOf<String, String>()
        private fun error(code: String, span: SourceSpan, message: String) { diagnostics.add(CompileDiagnostic(code, span, message)) }
        // '$' cannot occur in Luch identifiers. Length-prefixed segments avoid path collisions.
        private fun symbol(module: Module, name: String): String {
            if (module.root) return name
            val internal = "__module\$" + module.id.split('.').joinToString("_") { "${it.length}_$it" } + "\$$name"
            displayNames[internal] = "${module.id}.$name"
            return internal
        }
        private fun irqAlias(module: Module, alias: String) = "__irq\$${symbol(module, alias)}"
        private fun rewriteAttribute(module: Module, attribute: Attribute): Attribute {
            if (attribute.name != "isr") return attribute
            return attribute.copy(arguments = attribute.arguments.map { argument ->
                if (argument is AttributeArgument.Path) argument.copy(alias = irqAlias(module, argument.alias)) else argument
            })
        }

        fun run(): Resolution {
            // Explicit DFS stack: long import chains cannot exhaust the JVM call stack.
            val active = mutableSetOf(root.id)
            val stack = ArrayDeque<Pair<Module, Iterator<ImportDecl>>>()
            stack.addLast(root to root.source.imports.iterator())
            while (stack.isNotEmpty()) {
                val (module, imports) = stack.last()
                if (!imports.hasNext()) { active.remove(module.id); stack.removeLast(); continue }
                val declaration = imports.next()
                if (declaration.alias in module.imports) {
                    error("DUPLICATE_MODULE_NAME", declaration.span, "Duplicate module alias '${declaration.alias}'")
                    continue
                }
                // The root may exist only as in-memory bytes; recognize it by
                // name before probing the filesystem so self-imports stay cycles.
                if (declaration.module == root.id) {
                    if (root.id in active) {
                        error("CYCLIC_IMPORT", declaration.span, "Cyclic import of '${root.id}'")
                    } else {
                        module.imports[declaration.alias] = root
                    }
                    continue
                }
                // stdlib is a program-level module. Other imports prefer the
                // declaring module's directory and fall back to the program
                // directory, so both relative and legacy root-relative imports work.
                val relative = declaration.module.replace('.', '/') + ".luch"
                val bases = if (declaration.module == "stdlib") listOf(rootDirectory) else
                    listOf(module.directory, rootDirectory).distinct()
                val path = bases.map { it.resolve(relative) }.firstOrNull { Files.isRegularFile(it) }
                    ?: bases.first().resolve(relative)
                val absolute = path.toAbsolutePath().normalize()
                val canonical = if (absolute == rootPath) rootPath else try { path.toRealPath() } catch (e: IOException) {
                    error("MISSING_MODULE", declaration.span, "Cannot read module '${declaration.module}': ${e.message}")
                    continue
                }
                if (canonical in failed) continue
                // A module is a file, even when the host resolves two paths to it.
                val existing = files[canonical]
                if (existing != null) {
                    val named = names[declaration.module]
                    if (named != null && named !== existing) {
                        error("DUPLICATE_MODULE_NAME", declaration.span,
                            "Module '${declaration.module}' resolves to both '${named.file}' and '${existing.file}'")
                        continue
                    }
                    names.putIfAbsent(declaration.module, existing)
                    module.imports[declaration.alias] = existing
                    if (existing.id in active) error("CYCLIC_IMPORT", declaration.span, "Cyclic import of '${existing.id}'")
                    continue
                }
                val named = names[declaration.module]
                if (named != null) {
                    error("DUPLICATE_MODULE_NAME", declaration.span,
                        "Module '${declaration.module}' resolves to both '${named.file}' and '$path'")
                    continue
                }
                val bytes = try { Files.readAllBytes(path) } catch (e: IOException) {
                    error("MISSING_MODULE", declaration.span, "Cannot read module '${declaration.module}': ${e.message}")
                    continue
                }
                val parsed = when (val result = Frontend.parse(path.toString(), bytes, sourceMaps)) {
                    is ParseResult.Failure -> {
                        failed.add(canonical)
                        loadFailed = true
                        diagnostics.addAll(result.diagnostics.map { CompileDiagnostic(it.code.name, it.span, it.message) })
                        continue
                    }
                    is ParseResult.Success -> result.program
                }
                val cfged = CfgFilter.filter(parsed, config)
                if (cfged.diagnostics.isNotEmpty()) {
                    failed.add(canonical)
                    loadFailed = true
                    diagnostics.addAll(cfged.diagnostics)
                    continue
                }
                val filtered = cfged.program
                val target = Module(declaration.module, path.toString(), filtered)
                modules[target.id] = target
                names[target.id] = target
                files[canonical] = target
                module.imports[declaration.alias] = target
                active.add(target.id)
                stack.addLast(target to filtered.imports.iterator())
            }
            if (loadFailed) return Resolution(root.source, irqAliases, diagnostics)
            for (module in modules.values) collect(module)
            for (module in modules.values) {
                for (declaration in module.source.imports) {
                    if (declaration.alias !in module.imports) continue
                    if (declaration.alias in module.members || declaration.module.substringAfterLast('.') in module.members)
                        error("DUPLICATE_MODULE_NAME", declaration.span, "Imported module name or alias collides with a member")
                }
                if (!module.root) module.source.functions.filter { it.name == "main" }.forEach {
                    error("INVALID_MAIN_MODULE", it.nameSpan, "Function main must be declared only in the main module")
                }
            }
            val stdlib = runCatching { files[rootDirectory.resolve("stdlib.luch").toRealPath()] }.getOrNull()?.takeUnless { it.root }
            if (stdlib != null) {
                val irq = IrqModule.validate(stdlib.source, SourceSpan(stdlib.file, 0, 0))
                diagnostics.addAll(irq.diagnostics)
                irq.aliases["stdlib"]?.let { variants ->
                    for (module in modules.values) for ((alias, target) in module.imports)
                        if (target === stdlib) irqAliases[irqAlias(module, alias)] = variants
                }
            }
            if (diagnostics.isNotEmpty()) return Resolution(root.source, irqAliases, diagnostics)
            val lowered = modules.values.map { Rewriter(it).rewrite() }
            return Resolution(Program(lowered.flatMap { it.functions }, lowered.flatMap { it.statics },
                enums = lowered.flatMap { it.enums }, constants = lowered.flatMap { it.constants },
                structs = lowered.flatMap { it.structs }), irqAliases, diagnostics, displayNames)
        }

        private fun collect(module: Module) {
            // cfg is removed before resolution; any attribute left on an import
            // is invalid and would otherwise disappear with the import list.
            for (declaration in module.source.imports) for (attribute in declaration.attributes) {
                val code = if (attribute.name == "isr") "INVALID_ATTRIBUTE_TARGET" else "UNKNOWN_ATTRIBUTE"
                val message = if (attribute.name == "isr")
                    "Attribute 'isr' is not allowed on import" else "Unknown attribute '${attribute.name}'"
                error(code, attribute.span, message)
            }
            fun member(name: String, public: Boolean, kind: String, span: SourceSpan) {
                val previous = module.members.putIfAbsent(name, Member(public, kind, span))
                if (previous != null) {
                    val code = if (previous.kind != kind) "DUPLICATE_MODULE_NAME" else when (kind) {
                        "function" -> "DUPLICATE_FUNCTION"
                        "static" -> "DUPLICATE_STATIC"
                        "const" -> "DUPLICATE_CONSTANT"
                        else -> "DUPLICATE_MODULE_NAME"
                    }
                    error(code, span, "Duplicate member '$name' in module '${module.id}'")
                }
            }
            module.source.functions.forEach { member(it.name, it.public, "function", it.nameSpan) }
            module.source.statics.forEach { member(it.name, it.public, "static", it.nameSpan) }
            module.source.constants.forEach { member(it.name, it.public, "const", it.nameSpan) }
            module.source.structs.forEach { member(it.name, it.public, "struct", it.nameSpan) }
            module.source.enums.forEach { member(it.name, it.public, "enum", it.span) }
        }

        private inner class Rewriter(private val module: Module) {
            private val locals = ArrayDeque<MutableSet<String>>()
            private fun local(name: String) = locals.any { name in it }
            private fun bind(name: String, span: SourceSpan) {
                if (name in module.imports) error("SHADOWED_MODULE", span, "A module alias cannot be shadowed")
                locals.last().add(name)
            }
            private fun own(name: String, span: SourceSpan): String {
                if (name in module.imports) error("INVALID_MODULE_USE", span, "Module alias '$name' is not a value or type")
                return if (local(name)) name else symbol(module, name)
            }
            private fun imported(alias: String, name: String, span: SourceSpan): String {
                val target = module.imports[alias]
                if (target == null) {
                    error("UNKNOWN_MODULE", span, "No imported alias '$alias'")
                    return "__invalid\$$alias\$$name"
                }
                val member = target.members[name]
                if (member == null) error("UNKNOWN_MODULE_MEMBER", span, "Module '${target.id}' has no member '$name'")
                else if (!member.public) error("PRIVATE_MEMBER", span, "Member '${target.id}.$name' is private")
                return symbol(target, name)
            }
            private fun named(name: String, span: SourceSpan): String =
                if ('.' in name) imported(name.substringBefore('.'), name.substringAfter('.'), span) else symbol(module, name)

            private fun type(type: T, span: SourceSpan): T = when (type) {
                is T.Named -> {
                    if (type.sourceAlias != null) T.Named(imported(type.sourceAlias, type.name.substringAfterLast('.'), span))
                    else {
                        if (type.name in module.imports) error("INVALID_MODULE_USE", span, "A module alias is not a type")
                        T.Named(symbol(module, type.name))
                    }
                }
                is T.ArraySyntax -> T.ArraySyntax(type(type.element, span), expression(type.count), type.span)
                is T.Ref -> T.Ref(type(type.target, span), type.mutable)
                is T.Slice -> T.Slice(type(type.element, span))
                else -> type
            }
            private fun exposed(type: T, span: SourceSpan, code: String = "PRIVATE_TYPE") {
                when (type) {
                    is T.ArraySyntax -> exposed(type.element, span, code)
                    is T.Ref -> exposed(type.target, span, code)
                    is T.Slice -> exposed(type.element, span, code)
                    is T.Named -> if (type.sourceAlias == null && module.members[type.name]?.let {
                            it.kind in setOf("struct", "enum") && !it.public
                        } == true) error(code, span, "Public declaration exposes private type '${type.name}'")
                    else -> Unit
                }
            }

            fun rewrite(): Program {
                val source = module.source
                return Program(
                    functions = source.functions.map { fn ->
                        if (fn.public) { fn.parameters.forEach { exposed(it.type, it.nameSpan) }; fn.returnType?.let { exposed(it, fn.nameSpan) } }
                        // Signatures resolve in module scope; parameters are visible only in body.
                        val parameters = fn.parameters.map { it.copy(type = type(it.type, it.span)) }
                        val result = fn.returnType?.let { type(it, fn.nameSpan) }
                        locals.addLast(mutableSetOf())
                        fn.parameters.forEach { bind(it.name, it.nameSpan) }
                        val body = block(fn.body)
                        locals.removeLast()
                        fn.copy(name = symbol(module, fn.name), parameters = parameters, returnType = result,
                            body = body, attributes = fn.attributes.map { rewriteAttribute(module, it) })
                    },
                    statics = source.statics.map {
                        if (it.public) exposed(it.type, it.nameSpan)
                        it.copy(name = symbol(module, it.name), type = type(it.type, it.nameSpan), initializer = expression(it.initializer))
                    },
                    constants = source.constants.map {
                        if (it.public) exposed(it.type, it.nameSpan)
                        it.copy(name = symbol(module, it.name), type = type(it.type, it.nameSpan), initializer = expression(it.initializer))
                    },
                    enums = source.enums.map { it.copy(name = symbol(module, it.name)) },
                    structs = source.structs.map { decl ->
                        decl.copy(name = symbol(module, decl.name), fields = decl.fields.map {
                            if (decl.public) exposed(it.type, it.span, "PRIVATE_FIELD_TYPE")
                            it.copy(type = type(it.type, it.span))
                        })
                    },
                )
            }

            private fun block(node: S.Block): S.Block {
                locals.addLast(mutableSetOf())
                val result = node.copy(statements = node.statements.map(::statement))
                locals.removeLast()
                return result
            }
            private fun statement(node: S): S = when (node) {
                is S.Block -> block(node)
                is S.Let -> {
                    val value = expression(node.initializer); val type = type(node.type, node.nameSpan)
                    bind(node.name, node.nameSpan)
                    node.copy(type = type, initializer = value)
                }
                is S.Assign -> node.copy(name = own(node.name, node.nameSpan), value = expression(node.value))
                is S.IndexedAssign -> {
                    val target = expression(node.target); val value = expression(node.value)
                    if (target is E.Name) S.Assign(target.name, target.span, value, node.span)
                    else node.copy(target = target, value = value)
                }
                is S.ExpressionStatement -> node.copy(expression = expression(node.expression))
                is S.Return -> node.copy(value = node.value?.let(::expression))
                is S.If -> node.copy(condition = expression(node.condition), thenBranch = block(node.thenBranch), elseBranch = node.elseBranch?.let(::statement))
                is S.While -> node.copy(condition = expression(node.condition), body = block(node.body))
                is S.Switch -> node.copy(operand = expression(node.operand), arms = node.arms.map {
                    it.copy(labels = it.labels.map(::expression), body = block(it.body))
                })
                is S.For -> {
                    locals.addLast(mutableSetOf())
                    val init = node.initializer?.let(::statement)
                    val condition = node.condition?.let(::expression)
                    val body = block(node.body)
                    val step = node.step?.let(::statement)
                    locals.removeLast()
                    node.copy(initializer = init, condition = condition, step = step, body = body)
                }
                is S.Critical -> node.copy(body = block(node.body))
                is S.Break, is S.Continue -> node
            }

            private fun expression(node: E): E = when (node) {
                is E.Name -> node.copy(name = own(node.name, node.span))
                is E.Field -> if (node.base is E.Name && node.base.name in module.imports)
                    E.Name(imported(node.base.name, node.name, node.nameSpan), node.span)
                    else node.copy(base = expression(node.base))
                is E.EnumVariant -> node.copy(qualifier = named(node.qualifier, node.span))
                is E.StructLiteral -> node.copy(name = named(node.name, node.nameSpan), fields = node.fields.map { it.copy(value = expression(it.value)) })
                is E.Borrow -> node.copy(operand = expression(node.operand))
                is E.Deref -> node.copy(operand = expression(node.operand))
                is E.Range -> node.copy(base = expression(node.base), start = node.start?.let(::expression), end = node.end?.let(::expression))
                is E.Index -> node.copy(base = expression(node.base), index = expression(node.index))
                is E.Group -> node.copy(expression = expression(node.expression))
                is E.ArrayLiteral -> node.copy(elements = node.elements.map(::expression), count = node.count?.let(::expression))
                is E.Unary -> node.copy(operand = expression(node.operand))
                is E.Binary -> node.copy(left = expression(node.left), right = expression(node.right))
                is E.Cast -> node.copy(operand = expression(node.operand), destination = type(node.destination, node.span))
                is E.Call -> {
                    if (node.callee is E.Name && local(node.callee.name))
                        error("INVALID_CALLEE", node.callee.span, "A local value is not callable")
                    node.copy(callee = expression(node.callee), arguments = node.arguments.map(::expression))
                }
                is E.BuiltinCall -> node.copy(arguments = node.arguments.map(::expression))
                is E.IntLiteral, is E.FloatLiteral, is E.BoolLiteral -> node
            }
        }
    }
}
