package luch.debug

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

private data class Die(val tag: String, val attributes: MutableMap<String, String> = mutableMapOf(),
                       val children: MutableList<Die> = mutableListOf()) {
    fun name() = attributes["name"]?.removeSurrounding("\"")
    fun number(key: String) = attributes[key]?.substringBefore(' ')?.let(::address)
}

internal data class Location(val address: Long, val size: Int, val type: String, val encoding: String,
                            val children: List<String> = emptyList(), val labels: Map<Long, String> = emptyMap()) {
    fun decode(bytes: ByteArray): String {
        require(bytes.size == size)
        if (encoding == "DW_ATE_float") {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return when (size) { 4 -> buf.float.toString(); 8 -> buf.double.toString(); else -> error("Invalid float width") }
        }
        val signed = encoding in setOf("DW_ATE_signed", "DW_ATE_signed_char")
        val bigEndian = bytes.reversedArray()
        val number = if (signed) java.math.BigInteger(bigEndian) else java.math.BigInteger(1, bigEndian)
        return if (encoding == "DW_ATE_boolean") (number.signum() != 0).toString() else number.toString()
    }
}

/** Fixed storage only. Locations depending on a frame, register or pointer never enter a read plan. */
internal class Dwarf(lines: Sequence<String>) {
    private val dies = mutableMapOf<Long, Die>()
    private val variables = mutableMapOf<String, MutableList<Die>>()
    init {
        val tag = Regex("""^0x([0-9a-fA-F]+):( +)DW_TAG_(\w+).*""")
        val attribute = Regex("""^\s+DW_AT_(\w+)\s+\((.*)\)$""")
        val parents = mutableListOf<Pair<Int, Die>>()
        var current: Die? = null
        var dieCount = 0
        for (line in lines) {
            if (line.startsWith("0x")) {
                val match = tag.matchEntire(line)
                current = null
                if (match == null) continue
                require(++dieCount <= 100_000) { "DWARF entry limit exceeded" }
                val (offset, indent, name) = match.destructured
                val die = Die(name)
                while (parents.isNotEmpty() && parents.last().first >= indent.length) parents.removeAt(parents.lastIndex)
                parents.lastOrNull()?.second?.children?.add(die)
                parents.add(indent.length to die)
                dies[offset.toLong(16)] = die
                current = die
            } else {
                val die = current ?: continue
                val (key, value) = (attribute.matchEntire(line) ?: continue).destructured
                die.attributes[key] = value
            }
        }
        dies.values.filter { it.tag == "variable" && it.attributes["location"]?.matches(Regex("DW_OP_addr 0x[0-9a-fA-F]+")) == true }
            .forEach { v -> v.name()?.let { variables.getOrPut(it) { mutableListOf() }.add(v) } }
    }

    private fun type(die: Die): Die {
        var next = dies[die.number("type")] ?: error("No DWARF type")
        repeat(16) {
            if (next.tag !in setOf("typedef", "volatile_type", "const_type", "restrict_type")) return next
            next = dies[next.number("type")] ?: error("Incomplete DWARF type")
        }
        error("Recursive DWARF type")
    }

    private fun count(array: Die): Int {
        val range = array.children.singleOrNull { it.tag == "subrange_type" } ?: error("Unsupported array dimensions")
        return (range.number("count") ?: range.number("upper_bound")?.plus(1) ?: error("Dynamic array")).toInt()
    }

    fun resolve(path: String): Location {
        val name = path.takeWhile { it.isLetterOrDigit() || it == '_' }
        val variable = variables[name]?.singleOrNull()
            ?: error("No unique fixed SRAM location for $name. Inspect local variables in Watch at a breakpoint.")
        var addr = address(variable.attributes.getValue("location").substringAfter(' '))
        var typ = type(variable)
        var tail = path.removePrefix(name)
        while (tail.isNotEmpty()) {
            if (tail.startsWith(".")) {
                val field = tail.drop(1).takeWhile { it.isLetterOrDigit() || it == '_' }
                require(typ.tag == "structure_type") { "Expected a structure" }
                val member = typ.children.singleOrNull { it.tag == "member" && it.name() == field } ?: error("Unknown member $field")
                require(member.attributes.keys.none { "bit" in it }) { "Bitfield excluded" }
                addr += member.number("data_member_location") ?: error("Dynamic field offset")
                typ = type(member)
                tail = tail.drop(1 + field.length)
            } else {
                require(tail.startsWith("[") && typ.tag == "array_type") { "Only fixed arrays can be indexed" }
                val index = tail.substringAfter('[').substringBefore(']').toInt()
                require(index in 0 until count(typ)) { "Array index outside bounds" }
                typ = type(typ)
                addr += index * (typ.number("byte_size") ?: error("Unknown element size"))
                tail = tail.substringAfter(']')
            }
        }
        val label = typ.name() ?: typ.tag
        val children = when (typ.tag) {
            "structure_type" -> typ.children.filter { it.tag == "member" }.mapNotNull { it.name()?.let { n -> ".$n" } }.take(64)
            "array_type" -> (0 until minOf(64, count(typ))).map { "[$it]" }
            else -> emptyList()
        }
        if (children.isNotEmpty()) return Location(addr, 0, label, "aggregate", children)
        val base = if (typ.tag == "enumeration_type") type(typ) else typ
        require(base.tag == "base_type") { "Unsupported type $label" }
        val size = base.number("byte_size")?.toInt() ?: error("No scalar width")
        require(size in listOf(1, 2, 4, 8) && ram(addr, size)) { "Location outside approved SRAM" }
        val encoding = base.attributes.getValue("encoding")
        require(encoding in setOf("DW_ATE_boolean","DW_ATE_signed","DW_ATE_unsigned","DW_ATE_signed_char","DW_ATE_unsigned_char","DW_ATE_float"))
        val labels = typ.children.filter { it.tag == "enumerator" }.associate { it.number("const_value")!! to it.name().orEmpty() }
        return Location(addr, size, label, encoding, labels = labels)
    }

    companion object {
        fun load(executable: String, elf: File): Dwarf {
            require(elf.length() in 1..64L * 1024 * 1024) { "Missing or oversized ELF for live inspection" }
            val proc = ProcessBuilder(executable, "--debug-info", elf.absolutePath).redirectErrorStream(true).start()
            try {
                val result = CompletableFuture.supplyAsync {
                    proc.inputStream.bufferedReader().useLines { Dwarf(it) }
                }.get(15, TimeUnit.SECONDS)
                check(proc.waitFor(1, TimeUnit.SECONDS) && proc.exitValue() == 0) { "llvm-dwarfdump failed" }
                return result
            } finally { if (proc.isAlive) proc.destroyForcibly() }
        }
    }
}
