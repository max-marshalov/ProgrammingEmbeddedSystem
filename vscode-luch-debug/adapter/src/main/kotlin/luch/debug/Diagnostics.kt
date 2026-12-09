package luch.debug

import com.google.gson.JsonParser
import java.nio.file.Files

/** Snapshot at a confirmed stop. All SCB reads have fixed Cortex-M4 addresses. */
internal class Diagnostics(private val read: (Long, Int) -> ByteArray) {
    private val faultBits = mapOf(0 to "Instruction access violation", 1 to "Data access violation",
        3 to "MemManage unstacking error", 4 to "MemManage stacking error", 5 to "MemManage lazy FP error",
        8 to "Instruction bus error", 9 to "Precise data bus error", 10 to "Imprecise data bus error",
        11 to "Bus unstacking error", 12 to "Bus stacking error", 13 to "Bus lazy FP error",
        16 to "Undefined instruction", 17 to "Invalid execution state", 18 to "Invalid exception return",
        19 to "Coprocessor unavailable", 24 to "Unaligned access", 25 to "Division by zero")

    private fun word(addr: Long): Long {
        val bytes = read(addr, 4)
        check(bytes.size == 4) { "Incomplete read at ${hex(addr)}" }
        return bytes.indices.fold(0L) { v, i -> v or ((bytes[i].toLong() and 255) shl (8*i)) }
    }

    fun faults(registers: () -> List<Obj>, gdb: Gdb): Obj {
        val rows = mutableListOf<Obj>()
        fun row(name: String, value: String) { rows.add(obj("name" to name, "value" to value)) }
        fun scb(name: String, offset: Int): Long? = runCatching { word(0xe000ed00L + offset) }
            .onSuccess { row(name, hex(it)) }.onFailure { row(name, "Unavailable") }.getOrNull()
        val cfsr = scb("CFSR", 0x28)
        val hfsr = scb("HFSR", 0x2c)
        scb("DFSR", 0x30)
        scb("SHCSR", 0x24)
        if (cfsr != null) {
            for ((bit, meaning) in faultBits) if ((cfsr and (1L shl bit)) != 0L) row("CFSR[$bit]", meaning)
            if (cfsr and 0x80 != 0L) scb("MMFAR", 0x34)
            if (cfsr and 0x8000 != 0L) scb("BFAR", 0x38)
        }
        if (hfsr != null) {
            if (hfsr and 2 != 0L) row("VECTTBL", "Vector table read fault")
            if (hfsr and (1L shl 30) != 0L) row("FORCED", "Configurable fault escalated to HardFault")
            if (hfsr and (1L shl 31) != 0L) row("DEBUGEVT", "Debug event")
        }
        runCatching {
            val regs = registers().associate { it.str("name").lowercase() to it.str("value") }
            fun reg(name: String) = regs[name]?.let { runCatching { address(it) }.getOrNull() }
            val lr = reg("lr")
            val psr = reg("xpsr")
            check(psr != null && psr and 511 != 0L && lr in setOf(0xfffffff1L,0xfffffff9L,0xfffffffdL,0xffffffe1L,0xffffffe9L,0xffffffedL)) { "No exception entry frame at the current PC" }
            check(cfsr != null && cfsr and 0x3838 == 0L) { "Stacking status unavailable or faulted" }
            val stack = if (lr!! and 4 != 0L) "psp" else "msp"
            val base = requireNotNull(reg(stack)) { "$stack unavailable" }
            // The core frame begins at SP for both basic and extended frames;
            // optional FP registers and alignment padding follow stacked xPSR.
            check(base % 4 == 0L && ram(base, if (lr and 16 == 0L) 104 else 32)) { "Stack outside SRAM" }
            check(word(base + 28) and (1L shl 24) != 0L) { "Invalid stacked xPSR" }
            val pc = word(base + 24)
            row("Stacked PC", hex(pc))
            row("Stacked LR", hex(word(base + 20)))
            row("Source", gdb.console("info line *${hex(pc)}").trim())
        }.onFailure { row("Exception frame", it.message ?: "Unavailable") }
        return obj("rows" to rows)
    }

    private var rtosLoaded = false
    fun rtos(gdb: Gdb): Obj {
        if (!rtosLoaded) {
            val script = Files.createTempFile("luch-rtos-", ".py")
            try {
                requireNotNull(javaClass.getResourceAsStream("/luch_rtos_gdb.py")).use { src ->
                    Files.newOutputStream(script).use { src.copyTo(it) }
                }
                gdb.console("source " + script.toAbsolutePath().toString().replace('\\','/'))
                rtosLoaded = true
            } finally { Files.deleteIfExists(script) }
        }
        fun snapshot(kind: String) = JsonParser.parseString(gdb.console("rtos $kind")).asJsonArray
        return obj("tasks" to snapshot("tasks"), "resources" to snapshot("resources"))
    }
}
