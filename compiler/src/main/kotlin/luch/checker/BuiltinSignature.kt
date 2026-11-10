package luch.checker

import luch.semantics.ScalarType

internal enum class BuiltinKind { READ_VOLATILE, WRITE_VOLATILE, DMB }
internal data class BuiltinSignature(val kind: BuiltinKind, val type: ScalarType? = null)

/** Единственный перечень встроенных операций, доступный проверке и кодогенератору. */
internal object BuiltinSignatures {
    fun find(name: String): BuiltinSignature? {
        if (name == "@dmb") return BuiltinSignature(BuiltinKind.DMB)
        val (kind, suffix) = when {
            name.startsWith("@read_volatile_") -> BuiltinKind.READ_VOLATILE to name.removePrefix("@read_volatile_")
            name.startsWith("@write_volatile_") -> BuiltinKind.WRITE_VOLATILE to name.removePrefix("@write_volatile_")
            else -> return null
        }
        val type = ScalarType.entries.firstOrNull { it.isInteger && it.spelling == suffix } ?: return null
        return BuiltinSignature(kind, type)
    }
}
