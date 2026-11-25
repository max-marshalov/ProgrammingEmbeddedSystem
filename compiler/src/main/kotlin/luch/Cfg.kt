package luch

import luch.frontend.Attribute
import luch.frontend.AttributeArgument
import luch.frontend.Program

/** Compile-time configuration. Profiles are fixed by the firmware target. */
data class CfgConfig(val profile: String, val target: String, val features: Set<String> = emptySet()) {
    companion object {
        val HOST = CfgConfig("host", "host")
        fun forProfile(profile: String, features: Set<String> = emptySet()): CfgConfig = when (profile) {
            "host" -> CfgConfig("host", "host", features)
            "qemu" -> CfgConfig("qemu", "f405", features)
            "flash" -> CfgConfig("flash", "f427", features)
            else -> throw IllegalArgumentException("unknown profile '$profile'")
        }
    }
}

data class CfgResult(val program: Program, val diagnostics: List<CompileDiagnostic>)

/**
 * Removes inactive declarations and import edges before import resolution.
 * cfg predicates are deliberately resolved here, not in the checker: inactive
 * code must not require its imports or types to exist.
 */
object CfgFilter {
    private const val INVALID_ARGUMENT = "cfg argument must be key = \"value\" or a nested all/any/not call"

    fun filter(program: Program, config: CfgConfig): CfgResult {
        val diagnostics = mutableListOf<CompileDiagnostic>()

        fun active(attributes: List<Attribute>): Boolean {
            var result = true
            for (attribute in attributes) {
                if (attribute.name != "cfg") continue
                val argument = attribute.arguments.singleOrNull()
                if (argument == null) {
                    diagnostics += CompileDiagnostic("INVALID_CFG", attribute.span, "cfg requires exactly one predicate")
                    result = false
                    continue
                }
                result = evaluate(argument, config, diagnostics) && result
            }
            return result
        }

        fun <T> keep(items: List<T>, attributes: (T) -> List<Attribute>, copy: (T, List<Attribute>) -> T): List<T> =
            items.mapNotNull { item ->
                val attrs = attributes(item)
                if (active(attrs)) copy(item, attrs.filter { it.name != "cfg" }) else null
            }

        val filtered = Program(
            functions = keep(program.functions, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
            statics = keep(program.statics, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
            imports = keep(program.imports, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
            enums = keep(program.enums, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
            constants = keep(program.constants, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
            structs = keep(program.structs, { it.attributes }) { item, attrs -> item.copy(attributes = attrs) },
        )
        return CfgResult(filtered, diagnostics)
    }

    private fun evaluate(
        argument: AttributeArgument,
        config: CfgConfig,
        diagnostics: MutableList<CompileDiagnostic>,
    ): Boolean = when (argument) {
        is AttributeArgument.KeyValue -> when (argument.key) {
            "profile" -> config.profile == argument.value
            "target" -> config.target == argument.value
            "feature" -> argument.value in config.features
            else -> {
                diagnostics += CompileDiagnostic("UNKNOWN_CFG_KEY", argument.span, "Unknown cfg key '${argument.key}'")
                false
            }
        }
        is AttributeArgument.Call -> when (argument.name) {
            "all" -> combine(argument.arguments, true, config, diagnostics) { left, right -> left && right }
            "any" -> combine(argument.arguments, false, config, diagnostics) { left, right -> left || right }
            "not" -> {
                if (argument.arguments.size != 1) {
                    diagnostics += CompileDiagnostic("INVALID_CFG", argument.span, "cfg not() requires exactly one argument")
                    false
                } else {
                    val before = diagnostics.size
                    val value = evaluate(argument.arguments.single(), config, diagnostics)
                    if (diagnostics.size != before) false else !value
                }
            }
            else -> {
                diagnostics += CompileDiagnostic("UNKNOWN_CFG_KEY", argument.span, "Unknown cfg function '${argument.name}'")
                false
            }
        }
        is AttributeArgument.Text -> {
            diagnostics += CompileDiagnostic("INVALID_CFG_ARGUMENT", argument.span, INVALID_ARGUMENT)
            false
        }
        else -> {
            diagnostics += CompileDiagnostic("INVALID_CFG_ARGUMENT", argument.span, INVALID_ARGUMENT)
            false
        }
    }

    private fun combine(
        arguments: List<AttributeArgument>,
        identity: Boolean,
        config: CfgConfig,
        diagnostics: MutableList<CompileDiagnostic>,
        operator: (Boolean, Boolean) -> Boolean,
    ): Boolean {
        val before = diagnostics.size
        var result = identity
        for (argument in arguments) result = operator(evaluate(argument, config, diagnostics), result)
        return result && diagnostics.size == before
    }
}