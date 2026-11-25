package luch

import luch.frontend.Attribute
import luch.frontend.AttributeArgument
import luch.frontend.Program
import luch.semantics.SourceSpan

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
                result = evaluate(argument, attribute.span, config, diagnostics) && result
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
        span: SourceSpan,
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
            "all" -> argument.arguments.all { evaluate(it, span, config, diagnostics) }
            "any" -> argument.arguments.any { evaluate(it, span, config, diagnostics) }
            "not" -> {
                if (argument.arguments.size != 1) {
                    diagnostics += CompileDiagnostic("INVALID_CFG", argument.span, "cfg not() requires exactly one argument")
                    false
                } else !evaluate(argument.arguments.single(), span, config, diagnostics)
            }
            else -> {
                diagnostics += CompileDiagnostic("UNKNOWN_CFG_KEY", argument.span, "Unknown cfg function '${argument.name}'")
                false
            }
        }
        is AttributeArgument.Text -> {
            diagnostics += CompileDiagnostic("INVALID_CFG_ARGUMENT", span, "cfg value must be key = \"value\"")
            false
        }
        else -> {
            diagnostics += CompileDiagnostic("INVALID_CFG_ARGUMENT", span, "cfg value must be key = \"value\"")
            false
        }
    }
}