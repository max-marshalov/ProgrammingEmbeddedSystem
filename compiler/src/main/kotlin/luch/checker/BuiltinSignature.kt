package luch.checker

import luch.semantics.ScalarType
import luch.frontend.Expression

internal enum class BuiltinKind(val terminates: Boolean = false) {
    READ_VOLATILE, WRITE_VOLATILE, DMB, DSB, ISB, IRQ_SAVE, IRQ_RESTORE,
    TRAP(true), UNREACHABLE(true), ATOMIC_LOAD, ATOMIC_STORE, ATOMIC_FETCH_ADD, SIZE_OF, ADDR_OF
}
internal data class BuiltinSignature(val kind: BuiltinKind, val type: ScalarType? = null) {
    val resultType: ScalarType? get() = when (kind) {
        BuiltinKind.READ_VOLATILE, BuiltinKind.IRQ_SAVE, BuiltinKind.ATOMIC_LOAD,
        BuiltinKind.ATOMIC_FETCH_ADD, BuiltinKind.SIZE_OF, BuiltinKind.ADDR_OF -> type
        else -> null
    }
    val argumentCount: Int get() = when (kind) {
        BuiltinKind.READ_VOLATILE, BuiltinKind.IRQ_RESTORE, BuiltinKind.ATOMIC_LOAD,
        BuiltinKind.SIZE_OF, BuiltinKind.ADDR_OF -> 1
        BuiltinKind.WRITE_VOLATILE, BuiltinKind.ATOMIC_STORE, BuiltinKind.ATOMIC_FETCH_ADD -> 2
        else -> 0
    }
}

/** Единственный перечень встроенных операций, доступный проверке и кодогенератору. */
internal object BuiltinSignatures {
    fun find(name: String): BuiltinSignature? {
        if (name == "@addr_of") return BuiltinSignature(BuiltinKind.ADDR_OF, ScalarType.U32)
        if (name == "@size_of") return BuiltinSignature(BuiltinKind.SIZE_OF, ScalarType.U32)
        if (name == "@dmb") return BuiltinSignature(BuiltinKind.DMB)
        if (name == "@dsb") return BuiltinSignature(BuiltinKind.DSB)
        if (name == "@isb") return BuiltinSignature(BuiltinKind.ISB)
        if (name == "@irq_save") return BuiltinSignature(BuiltinKind.IRQ_SAVE, ScalarType.U32)
        if (name == "@irq_restore") return BuiltinSignature(BuiltinKind.IRQ_RESTORE)
        if (name == "@trap") return BuiltinSignature(BuiltinKind.TRAP)
        if (name == "@unreachable") return BuiltinSignature(BuiltinKind.UNREACHABLE)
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

    /** Только явный void-builtin завершает путь; обычным функциям noreturn не выводится. */
    fun terminates(expression: Expression): Boolean = when (expression) {
        is Expression.Group -> terminates(expression.expression)
        is Expression.BuiltinCall -> find(expression.name)?.kind?.terminates == true
        else -> false
    }
}
