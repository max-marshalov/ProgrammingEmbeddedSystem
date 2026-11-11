package luch.checker

import luch.semantics.ScalarType

internal enum class BuiltinKind { READ_VOLATILE, WRITE_VOLATILE, DMB, ATOMIC_LOAD, ATOMIC_STORE, ATOMIC_FETCH_ADD, SIZE_OF, ADDR_OF }
internal data class BuiltinSignature(val kind: BuiltinKind, val type: ScalarType? = null)

/** Единственный перечень встроенных операций, доступный проверке и кодогенератору. */
internal object BuiltinSignatures {
    fun find(name: String): BuiltinSignature? {
        if (name == "@addr_of") return BuiltinSignature(BuiltinKind.ADDR_OF, ScalarType.U32)
        if (name == "@size_of") return BuiltinSignature(BuiltinKind.SIZE_OF, ScalarType.U32)
        if (name == "@dmb") return BuiltinSignature(BuiltinKind.DMB)
        when (name) {
            "@atomic_load" -> return BuiltinSignature(BuiltinKind.ATOMIC_LOAD, ScalarType.U32)
            "@atomic_store" -> return BuiltinSignature(BuiltinKind.ATOMIC_STORE, ScalarType.U32)
            "@atomic_fetch_add" -> return BuiltinSignature(BuiltinKind.ATOMIC_FETCH_ADD, ScalarType.U32)
        }
        val (kind, suffix) = when {
            name.startsWith("@read_volatile_") -> BuiltinKind.READ_VOLATILE to name.removePrefix("@read_volatile_")
            name.startsWith("@write_volatile_") -> BuiltinKind.WRITE_VOLATILE to name.removePrefix("@write_volatile_")
            else -> return null
        }
        val type = ScalarType.entries.firstOrNull { it.isInteger && it.spelling == suffix } ?: return null
        return BuiltinSignature(kind, type)
    }
}
