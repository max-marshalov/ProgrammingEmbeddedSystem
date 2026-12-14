package luch.debug

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

private fun Element.elements() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
private fun Element.children(tag: String) = elements().filter { it.tagName == tag }
private fun Element.value(tag: String) = children(tag).singleOrNull()?.textContent?.trim()
private val nodes = setOf("peripheral", "cluster", "register", "field")

private data class Definition(val layers: List<Element>) {
    fun value(key: String) = layers.firstNotNullOfOrNull { it.value(key) }
    fun entries(wrapper: String?): List<Element> {
        val members = linkedMapOf<Pair<String, String?>, Element>()
        for (layer in layers.asReversed()) {
            val containers = if (wrapper == null) listOf(layer) else layer.children(wrapper)
            for (child in containers.flatMap { it.elements() }.filter { it.tagName in nodes })
                members[child.tagName to child.value("name")] = child
        }
        return members.values.toList()
    }
    fun forEachInstance(block: (String, Long) -> Unit) {
        val name = requireNotNull(value("name")) { "Missing SVD name" }
        val count = value("dim")?.let(::address) ?: return block(name, 0)
        require(count in 1..512) { "Unsupported dimension on $name" }
        val stride = address(requireNotNull(value("dimIncrement")) { "Missing dimension increment" })
        val indices = when (val input = value("dimIndex")) {
            null -> (0 until count.toInt()).map { it.toString() }
            else -> when {
                ',' in input -> input.split(',').map(String::trim)
                input.matches(Regex("""\d+-\d+""")) -> {
                    val first = input.substringBefore('-').toInt()
                    require(input.substringAfter('-').toLong() - first + 1 == count)
                    (0 until count.toInt()).map { (first + it).toString() }
                }
                input.matches(Regex("[A-Za-z]-[A-Za-z]")) -> (input.first()..input.last()).map(Char::toString)
                else -> listOf(input)
            }
        }
        require(indices.size.toLong() == count) { "SVD dimension/index mismatch on $name" }
        for ((i, index) in indices.withIndex()) {
            require(index.length <= 64) { "Oversized SVD dimension index" }
            val label = if ("%s" in name) name.replace("%s", index) else "$name[$index]"
            block(label, Math.multiplyExact(i.toLong(), stride))
        }
    }
}

internal data class Register(val id: String, val address: Long, val size: Int, val reason: String,
                             val description: String, val fields: List<Obj>)

/** SVD describes the UI. The board allowlist independently controls physical access. */
private val f407ReadableAddresses = buildMap<String, Long> {
    // GPIO and RCC register layouts from ST's stm32f407xx.h. Exclude the
    // write-only GPIO set/reset register and the lock-sequence register.
    val offsets = mapOf("MODER" to 0, "OTYPER" to 4, "OSPEEDR" to 8, "PUPDR" to 12,
        "IDR" to 16, "ODR" to 20, "AFRL" to 32, "AFRH" to 36)
    for (port in 'A'..'I') for ((reg, offset) in offsets) {
        put("GPIO$port.$reg", 0x40020000L + (port - 'A') * 0x400 + offset)
    }
    val rcc = mapOf("CR" to 0, "PLLCFGR" to 4, "CFGR" to 8, "AHB1ENR" to 0x30,
        "AHB2ENR" to 0x34, "AHB3ENR" to 0x38, "APB1ENR" to 0x40, "APB2ENR" to 0x44)
    for ((reg, offset) in rcc) put("RCC.$reg", 0x40023800L + offset)
}

internal class Peripherals(file: File, device: String) {
    private val registers = linkedMapOf<String, Register>()
    private val definitions = mutableMapOf<String, Element>()
    private val paths = mutableMapOf<Element, String>()
    private val warnings = linkedSetOf<String>()
    private val deviceOk: Boolean
    private var expanded = 0
    private class CatalogLimit : IllegalStateException("SVD expansion exceeds the catalog limit")

    init {
        require(file.length() in 1..16_777_216) { "Missing or oversized SVD" }
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setAttribute("http://www.oracle.com/xml/jaxp/properties/maxElementDepth", "64")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        val root = factory.newDocumentBuilder().parse(file).documentElement
        require(root.tagName == "device") { "Expected a CMSIS-SVD device" }
        deviceOk = device == "STM32F407VG" && root.value("name") in setOf("STM32F407","STM32F407xx","STM32F407VG")
            && (root.value("addressUnitBits") ?: "8") == "8"
        val peripherals = root.children("peripherals").flatMap { it.children("peripheral") }
        peripherals.forEach { index(it, "") }
        peripherals.forEach { p -> inspect(p) {
            val def = resolve(p)
            val base = address(requireNotNull(def.value("baseAddress")))
            def.forEachInstance { name, extra ->
                walk(def.entries("registers"), name, Math.addExact(base, extra), listOf(Definition(listOf(root)), def))
            }
        } }
    }

    private fun index(element: Element, parent: String) {
        val name = element.value("name").orEmpty()
        require(name.length <= 128) { "Oversized SVD name" }
        val path = if (parent.isEmpty()) name else "$parent.$name"
        definitions[path] = element
        paths[element] = path
        val children = element.elements().flatMap {
            if (it.tagName in setOf("registers","fields")) it.elements() else listOf(it)
        }
        children.filter { it.tagName in nodes }.forEach { index(it, path) }
    }

    private fun resolve(element: Element): Definition {
        val layers = mutableListOf<Element>()
        var node = element
        while (true) {
            require(node !in layers && layers.size < 32) { "SVD derivedFrom cycle" }
            layers.add(node)
            val source = node.getAttribute("derivedFrom")
            if (source.isEmpty()) return Definition(layers)
            val parent = paths[node].orEmpty().substringBeforeLast('.', "")
            node = (definitions["$parent.$source"] ?: definitions[source])
                ?.takeIf { it.tagName == element.tagName } ?: error("Unknown derivedFrom $source")
        }
    }

    private fun inspect(element: Element, block: () -> Unit) {
        try { block() } catch (e: RuntimeException) {
            if (e is CatalogLimit) throw e
            if (warnings.size < 64) warnings.add("${paths[element]}: ${e.message ?: "unsupported definition"}")
        }
    }

    private fun walk(elements: List<Element>, path: String, base: Long, parents: List<Definition>) {
        for (element in elements) inspect(element) {
            val def = resolve(element)
            val offset = address(requireNotNull(def.value("addressOffset")))
            val chain = parents + def
            def.forEachInstance { name, extra ->
                if (++expanded > 32000) throw CatalogLimit()
                val addr = Math.addExact(base, Math.addExact(offset, extra))
                require(addr in 0..0xffffffffL) { "Address outside the Cortex-M address space" }
                val id = "$path.$name"
                if (element.tagName == "cluster") walk(def.entries(null), id, addr, chain)
                else if (element.tagName == "register") register(id, addr, def, chain)
            }
        }
    }

    private fun register(id: String, addr: Long, def: Definition, parents: List<Definition>) {
        require(registers.size < 20000) { "SVD register limit reached" }
        val bits = address(parents.asReversed().firstNotNullOfOrNull { it.value("size") } ?: "32")
        require(bits in 1..64) { "Unsupported register size" }
        val fields = mutableListOf<Obj>()
        val fieldDefs = def.entries("fields").map(::resolve)
        for (field in fieldDefs) {
            val range = field.value("bitRange")?.let { Regex("""\[(\d+):(\d+)]""").matchEntire(it) }
            val lsb = (field.value("bitOffset") ?: field.value("lsb") ?: range?.groupValues?.get(2))?.let(::address)
                ?: error("Unknown field position")
            val width = field.value("bitWidth")?.let(::address)
                ?: (field.value("msb") ?: range?.groupValues?.get(1))?.let { address(it)-lsb+1 } ?: 1L
            val labels = linkedMapOf<String,String>()
            for (layer in field.layers.asReversed()) for (values in layer.children("enumeratedValues")) {
                for (entry in values.children("enumeratedValue")) {
                    val value = entry.value("value")?.let { runCatching { address(it) }.getOrNull() }
                    if (value != null) labels[value.toString()] = entry.value("name").orEmpty()
                }
            }
            field.forEachInstance { name, delta ->
                if (fields.size >= 256) throw IllegalArgumentException("Too many register fields")
                val offset = Math.addExact(lsb, delta)
                require(offset >= 0 && width in 1..bits && offset <= bits-width) { "Field outside register" }
                fields.add(obj("name" to name,"offset" to offset,"width" to width,"labels" to labels,
                    "description" to field.value("description")))
            }
        }
        val metadata = (parents + fieldDefs).flatMap { it.layers }
        val reason = when {
            !deviceOk -> "Device/SVD mismatch or unsupported address unit"
            metadata.any { it.value("readAction") != null || it.value("access") in setOf("write-only","writeOnce")
                || it.value("modifiedWriteValues") != null } -> "Side effects or restricted access"
            bits != 32L || f407ReadableAddresses[id] != addr -> "Outside the board's manual-read allowlist"
            else -> ""
        }
        registers[id] = Register(id, addr, ((bits + 7) / 8).toInt(), reason, def.value("description").orEmpty(), fields)
    }

    fun list() = registers.values.map { obj("id" to it.id, "address" to hex(it.address), "reason" to it.reason,
        "hasFields" to it.fields.isNotEmpty(), "description" to it.description) }
    fun diagnostics() = warnings.toList()
    fun fields(id: String) = registers[id]?.fields ?: error("Unknown SFR")
    fun readable(id: String) = requireNotNull(registers[id]) { "Unknown SFR" }.also { check(it.reason.isEmpty()) { it.reason } }
}
