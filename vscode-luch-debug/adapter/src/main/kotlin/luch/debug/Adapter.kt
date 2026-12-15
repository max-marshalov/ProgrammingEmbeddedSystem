package luch.debug

import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.concurrent.thread

internal class Session(val dap: Dap) : AutoCloseable {
    val lock = ReentrantLock(true)
    @Volatile var state = "DISCONNECTED"
        private set
    private val stops = AtomicLong()
    val epoch get() = stops.get()
    private val connectedHalt = CompletableFuture<Unit>()
    @Volatile var generation = 0
        private set
    private var target: Target? = null
    private lateinit var config: Obj
    lateinit var gdb: Gdb
        private set
    private val inspection = Inspection(this)
    private val diagnostics = Diagnostics(::readBytes)
    private val trace = Trace()
    private var live: Live? = null
    private var peripherals: Peripherals? = null
    private val breakpoints = mutableMapOf<String, MutableMap<String, Obj>>()
    @Volatile private var configured = false
    @Volatile private var lastStop: Obj? = null
    @Volatile private var breakpointStop: CompletableFuture<Boolean>? = null
    @Volatile private var lastMotion = ""
    @Volatile private var closing = false
    @Volatile private var disconnecting = false
    @Volatile var finished = false
        private set
    private var launched = false

    fun log(text: String) = dap.event("output", obj("category" to "console", "output" to text))
    fun startupFailure(): String {
        val stage = state
        if (stage !in setOf("DISCONNECTED", "STARTING_SERVER")) change("UNKNOWN")
        return stage
    }
    private fun status() = obj("state" to state, "generation" to generation, "stopEpoch" to epoch,
        "ownership" to target?.mode, "target" to target?.kind, "runningRead" to (live?.runningAvailable == true),
        "liveReason" to live?.reason, "ready" to (live != null && !closing),
        "rtosPort" to target?.rtosPort, "rtosError" to target?.readerError, "elf" to target?.elf?.absolutePath)
    fun publishStatus() {
        dap.event("luch.target.state", status())
    }
    @Synchronized private fun change(next: String) {
        state = next
        publishStatus()
    }
    @Synchronized private fun event(r: Record) {
        if (closing) return
        when {
            r.kind in "~@&" -> log(r.text)
            r.kind == '*' && r.name == "running" -> {
                change("RUNNING")
                if (configured) dap.event("continued", obj("threadId" to (r.data.str("thread-id").toIntOrNull() ?: 1), "allThreadsContinued" to true))
            }
            r.kind == '*' && r.name == "stopped" -> {
                val why = r.data.str("reason")
                if (why.startsWith("exited")) {
                    change("DISCONNECTED")
                    finished = true
                    return
                }
                stops.incrementAndGet()
                val reason = when (why) {
                    "breakpoint-hit" -> "breakpoint"
                    "watchpoint-trigger", "read-watchpoint-trigger", "access-watchpoint-trigger" -> "data breakpoint"
                    "end-stepping-range", "function-finished", "location-reached" -> "step"
                    "signal-received" -> if (r.data.str("signal-name") == "SIGINT") "pause" else "exception"
                    else -> "pause"
                }
                val stop = obj("reason" to reason, "description" to why, "threadId" to r.data.num("thread-id", 1),
                    "allThreadsStopped" to true, "hitBreakpointIds" to r.data.str("bkptno").toIntOrNull()?.let { listOf(it) })
                lastStop = stop
                state = "HALTED"
                connectedHalt.complete(Unit)
                val waiter = breakpointStop
                // Only consume the SIGINT requested for this edit. A coincident
                // breakpoint, exception, completed step or user pause stays visible.
                if (waiter != null && lastMotion == "continue" && r.data.str("signal-name") == "SIGINT" &&
                    why in setOf("", "signal-received") && waiter.complete(true)) return
                publishStatus()
                if (configured) dap.event("stopped", stop)
                waiter?.complete(false)
            }
            r.kind == '=' && r.name in setOf("thread-created","thread-exited") ->
                dap.event("thread", obj("reason" to if (r.name == "thread-created") "started" else "exited", "threadId" to r.data.num("id")))
            r.kind == '=' && r.name == "breakpoint-modified" && configured ->
                dap.event("breakpoint", obj("reason" to "changed", "breakpoint" to breakpoint(r.data.child("bkpt"))))
            r.kind == '=' && r.name == "thread-group-exited" && configured && !disconnecting -> {
                change(if (r.data.has("exit-code")) "DISCONNECTED" else "UNKNOWN")
                finished = true
            }
        }
    }

    private fun awaitInitialHalt() {
        try {
            connectedHalt.get(5, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            // Some remote stubs acknowledge the connection without a stop
            // notification. A connection alone does not authorize flashing.
            if (state == "CONNECTING") confirmInitialStop(gdb.cmd("-thread-info"))
        }
        check(state == "HALTED") { "Server did not confirm a halt on connect" }
    }

    @Synchronized private fun confirmInitialStop(info: Obj) {
        // A newer async record takes precedence over the thread snapshot.
        if (state != "CONNECTING") return
        val threads = info.items("threads").map { it.asJsonObject }
        if (threads.isEmpty() || threads.any { it.str("state") != "stopped" }) return
        val id = info.str("current-thread-id", threads.first().str("id"))
        if ((id.toIntOrNull() ?: 0) > 0 && threads.any { it.str("id") == id }) {
            event(Record("", '*', "stopped", obj("thread-id" to id)))
        }
    }

    fun toEditor(path: String): String {
        val source = config.child("sourceFileMap").entrySet().sortedByDescending { it.key.length }
            .firstOrNull { path.startsWith(it.key) } ?: return path
        return source.value.asString + path.removePrefix(source.key)
    }
    private fun toDebugger(path: String): String {
        val input = path.replace('\\','/')
        val map = config.child("sourceFileMap").entrySet().sortedByDescending { it.value.asString.length }
        for ((from, to) in map) {
            val prefix = to.asString.replace('\\','/')
            if (input.startsWith(prefix, ignoreCase = File.separatorChar == '\\')) return from + input.drop(prefix.length)
        }
        return input
    }

    private fun start(request: String, args: Obj) {
        check(target == null)
        config = args
        val liveConfig = args.child("live")
        val settings = LiveSettings(liveConfig)
        require(args.str("disconnectPolicy") in setOf("", "resume", "leaveHalted")) { "Invalid disconnect policy" }
        require(!args.has("runToEntryPoint") || args.str("runToEntryPoint").matches(Regex("[A-Za-z_][A-Za-z0-9_.]*"))) { "Invalid entry symbol" }
        val device = Target(args, request, ::log)
        target = device
        launched = request == "launch"
        change("STARTING_SERVER")
        val address = device.start()
        change("CONNECTING")
        gdb = Gdb(args.str("gdbPath", System.getenv("LUCH_GDB") ?: "gdb-multiarch"), device.cwd, ::event) { why ->
            if (!closing) {
                change("UNKNOWN")
                log("$why\n")
                finished = true
            }
        }
        gdb.cmd("-gdb-set mi-async on")
        gdb.cmd("-gdb-set pagination off")
        gdb.cmd("-gdb-set print elements 128")
        gdb.cmd("-gdb-set may-call-functions off")
        gdb.cmd("-file-exec-and-symbols " + miQuote(device.elf.absolutePath.replace('\\','/')))
        check(gdb.cmd("-file-list-exec-source-files").items("files").isNotEmpty()) { "No source debug information in ELF" }
        gdb.cmd("-target-select remote $address")
        awaitInitialHalt()
        generation++
        if (launched && device.kind == "openocd") {
            val reset = args.has("resetMode")
            val flash = args.flag("flashOnLaunch")
            if (reset) gdb.console("monitor reset halt")
            if (flash) {
                change("FLASHING")
                gdb.run("-target-download", 90)
            }
            if (args.flag("verifyFlash", true) || !flash) verifyImage()
            // OpenOCD can change the system clock while programming flash.
            if (flash && reset) gdb.console("monitor reset halt")
            change("HALTED")
        }
        val llvm = device.server.str("llvmBin", System.getenv("LUCH_LLVM_BIN") ?: "")
        val dump = liveConfig.str("dwarfdumpPath", if (llvm.isEmpty()) "llvm-dwarfdump" else File(llvm, "llvm-dwarfdump").path)
        val symbols = runCatching { Dwarf.load(dump, device.elf) }
        symbols.exceptionOrNull()?.let { log("Live resolver unavailable: ${it.message}\n") }
        live = Live(this, settings, symbols.getOrNull(), symbols.exceptionOrNull()?.message, device.reader, device.readerError)
        args.str("svdPath").takeIf { it.isNotEmpty() }?.let {
            peripherals = runCatching { Peripherals(File(it), args.str("device")) }
                .onFailure { e -> log("Peripheral view unavailable: ${e.message}\n") }.getOrNull()
        }
        dap.event("initialized")
        dap.event("luch.target.state", status())
    }

    private fun verifyImage() {
        val report = gdb.console("compare-sections -r", 60)
        val sections = report.lineSequence().map(String::trim).filter { it.startsWith("Section ") }.toList()
        check(sections.isNotEmpty() && sections.all { it.endsWith(": matched.") }
            && !Regex("mis-?match|differ|warning", RegexOption.IGNORE_CASE).containsMatchIn(report)) {
            "ELF verification failed: $report"
        }
    }

    fun readRam(addr: Long, count: Int): ByteArray {
        check(target?.kind == "qemu" || config.str("device") == "STM32F407VG") { "No approved SRAM map for this device" }
        require(ram(addr, count)) { "Outside approved SRAM" }
        return readBytes(addr, count)
    }

    private fun readBytes(addr: Long, count: Int): ByteArray {
        check(state == "HALTED") { "Read requires HALTED" }
        val blocks = gdb.cmd("-data-read-memory-bytes ${hex(addr)} $count").items("memory")
        val bytes = java.io.ByteArrayOutputStream()
        for (block in blocks.map { it.asJsonObject }) {
            if (address(block.str("begin")) != addr + bytes.size()) break
            val data = block.str("contents")
            require(data.length % 2 == 0 && data.length / 2 <= count - bytes.size())
            data.chunked(2).forEach { bytes.write(it.toInt(16)) }
        }
        return bytes.toByteArray()
    }

    private fun breakpoint(b: Obj) = obj("verified" to (b.str("addr").startsWith("0x") || b.str("addr") == "<MULTIPLE>"),
        "id" to b.str("number").toIntOrNull(), "line" to b.str("line").toIntOrNull(),
        "source" to b.str("fullname").takeIf { it.isNotBlank() }?.let { obj("path" to toEditor(it)) })

    private fun atBreakpointStop(edit: () -> Obj): Obj {
        if (state == "HALTED") return edit()
        check(state == "RUNNING") { "Target is busy; cannot change breakpoints" }
        val waiter = CompletableFuture<Boolean>()
        breakpointStop = waiter
        try {
            if (state == "RUNNING") {
                // A step or an earlier user pause already has a stop pending.
                if (lastMotion == "continue") {
                    try { gdb.cmd("-exec-interrupt --all") }
                    catch (e: Exception) { if (state != "HALTED") throw e }
                }
                try { waiter.get(3, TimeUnit.SECONDS) }
                catch (_: TimeoutException) { error("GDB did not confirm a stop for the breakpoint update") }
            }
            check(state == "HALTED" && !finished) { "Target disconnected during breakpoint update" }
            return edit()
        } finally {
            waiter.complete(false)
            breakpointStop = null
            if (waiter.getNow(false) && state == "HALTED" && !finished) {
                try { control("continue") } catch (e: Exception) {
                    if (state == "HALTED") {
                        publishStatus()
                        lastStop?.let { dap.event("stopped", it) }
                    }
                    throw e
                }
            }
        }
    }

    private fun breaks(cmd: String, a: Obj): Obj {
        val file = if (cmd == "setBreakpoints") toDebugger(a.child("source").str("path")) else ""
        val key = "$cmd:$file"
        val saved = breakpoints.getOrPut(key) { mutableMapOf() }
        val wanted = a.items("breakpoints").map { it.asJsonObject }
        fun location(b: Obj) = when (cmd) {
            "setBreakpoints" -> "$file:${b.num("line")}"
            "setFunctionBreakpoints" -> b.str("name").also { require(it.matches(Regex("[A-Za-z_][A-Za-z0-9_.:]*"))) }
            else -> "*" + hex(Math.addExact(address(b.str("instructionReference")), b.num("offset").toLong()))
        }
        fun supported(b: Obj) = !b.has("condition") && !b.has("logMessage") && !b.has("hitCondition")
        val keys = wanted.map { if (supported(it)) runCatching { location(it) }.getOrNull() else null }
        val desired = keys.filterNotNull().toSet()
        fun apply(): Obj {
            for (obsolete in saved.keys - desired) {
                gdb.cmd("-break-delete ${saved.getValue(obsolete).num("id")}")
                saved.remove(obsolete)
            }
            val result = wanted.mapIndexed { i, b -> runCatching {
                require(supported(b)) { "Unsupported breakpoint condition" }
                val loc = keys[i] ?: error("Invalid breakpoint location")
                saved.getOrPut(loc) { breakpoint(gdb.cmd("-break-insert " + miQuote(loc)).child("bkpt")) }
            }.getOrElse { obj("verified" to false, "message" to it.message) } }
            return obj("breakpoints" to result)
        }
        return if (saved.keys == desired) apply() else atBreakpointStop(::apply)
    }

    private fun control(cmd: String, granularity: String = ""): Obj {
        if (cmd == "pause") {
            check(state == "RUNNING")
            lastMotion = cmd
            gdb.cmd("-exec-interrupt --all")
        } else {
            check(state == "HALTED") { "Target must be halted" }
            lastMotion = cmd
            val op = mapOf("continue" to "continue", "next" to "next", "stepIn" to "step", "stepOut" to "finish").getValue(cmd)
            val instruction = granularity == "instruction" && cmd in setOf("next", "stepIn")
            gdb.cmd("-exec-" + op + if (instruction) "-instruction" else "")
        }
        return if (cmd == "continue") obj("allThreadsContinued" to true) else Obj()
    }

    private fun reset(run: Boolean) {
        check(launched && target?.kind == "openocd" && state == "HALTED") { "Reset requires a halted OpenOCD launch" }
        change("RESETTING")
        try {
            gdb.console("monitor reset halt")
            val frame = gdb.cmd("-stack-info-frame").child("frame")
            check(frame.has("addr")) { "Reset halt unconfirmed" }
            generation++
            stops.incrementAndGet()
            change("HALTED")
            dap.event("invalidated")
            if (run) control("continue")
        } catch (e: Exception) { change("UNKNOWN"); throw e }
    }

    fun handle(cmd: String, a: Obj): Obj {
        when (cmd) {
            "initialize" -> return obj("supportsConfigurationDoneRequest" to true, "supportsFunctionBreakpoints" to true,
                "supportsInstructionBreakpoints" to true, "supportsReadMemoryRequest" to true, "supportsEvaluateForHovers" to true,
                "supportsDisassembleRequest" to true, "supportsSteppingGranularity" to true)
            "launch","attach" -> start(cmd, a)
            "configurationDone" -> {
                val stopped = lastStop ?: error("No confirmed stop")
                val entry = config.str("runToEntryPoint")
                val resume = launched && (!config.flag("stopOnEntry", true) || entry.isNotEmpty())
                if (launched && config.flag("stopOnEntry", true) && entry.isNotEmpty()) {
                    require(entry.matches(Regex("[A-Za-z_][A-Za-z0-9_.]*")))
                    gdb.cmd("-break-insert -t " + miQuote(entry))
                }
                configured = true
                if (config.flag("__luchFlashOnly")) {
                    check(launched && target?.kind == "openocd" && config.flag("flashOnLaunch") && config.flag("verifyFlash"))
                    log("Flash verification completed. Closing the session at the confirmed halt.\n")
                    finished = true
                } else if (resume) control("continue") else dap.event("stopped", stopped)
            }
            "setBreakpoints","setFunctionBreakpoints","setInstructionBreakpoints" -> return breaks(cmd,a)
            "setExceptionBreakpoints" -> require(a.items("filters").isEmpty())
            "continue","next","stepIn","stepOut","pause" -> return control(cmd, a.str("granularity"))
            "threads" -> return obj("threads" to gdb.cmd("-thread-info").items("threads").map { e ->
                val t = e.asJsonObject
                obj("id" to t.num("id"), "name" to t.str("name", t.str("target-id","Cortex-M")))
            })
            "scopes","variables","stackTrace","evaluate","readMemory" -> return inspection.request(cmd, a)
            "disassemble" -> return disassemble(a)
            "luch.getCapabilities" -> return obj("protocolVersion" to 1, "runningRead" to (live?.runningAvailable == true),
                "liveReason" to live?.reason, "sfr" to (peripherals != null), "liveWrite" to false)
            "luch.getTargetState" -> return status()
            "luch.memory.resolve" -> {
                val symbol = a.str("symbol")
                require(symbol.length in 1..160 && state in setOf("HALTED", "RUNNING"))
                return obj("address" to hex(requireNotNull(live).symbolAddress(symbol)), "generation" to generation)
            }
            "luch.memory.readRunning" -> {
                val addr = address(a.str("address"))
                val count = a.num("count")
                val before = epoch
                require(count in 1..256 && ram(addr, 1) && state == "RUNNING" && a.num("generation") == generation)
                val size = minOf(count.toLong(), 0x20020000L - addr).toInt()
                val bytes = requireNotNull(live).readRunning(addr, size)
                check(state == "RUNNING" && epoch == before) { "Target state changed during memory read" }
                return obj("address" to hex(addr), "data" to java.util.Base64.getEncoder().encodeToString(bytes),
                    "unreadableBytes" to count - bytes.size)
            }
            "luch.registers.list" -> return obj("registers" to inspection.registers())
            "luch.trace.start","luch.trace.stop" -> {
                check(state == "HALTED" && target?.kind == "openocd" && target?.mode == "managed" &&
                    config.str("device") == "STM32F407VG") { "Pause the managed F4 Discovery target to configure trace" }
                if (cmd == "luch.trace.start") return trace.start(gdb, a)
                trace.stop(gdb)
            }
            "luch.fault.snapshot" -> {
                check(state == "HALTED" && (config.str("device") == "STM32F407VG" || target?.kind == "qemu")) { "Pause a supported Cortex-M4 target first" }
                return diagnostics.faults(inspection::registers, gdb)
            }
            "luch.rtos.snapshot" -> {
                check(state == "HALTED") { "Pause the RTOS target first" }
                return diagnostics.rtos(gdb)
            }
            "luch.registers.write" -> {
                val name = a.str("name").lowercase()
                val value = a.str("value")
                require(state == "HALTED" && a.flag("confirmed") && a.num("generation") == generation
                    && a.num("stopEpoch").toLong() == epoch && name.matches(Regex("r(?:1[0-2]|[0-9])"))
                    && value.matches(Regex("0x[0-9a-fA-F]{1,8}"))) { "A confirmed general-purpose register write at the current halt is required" }
                val number = gdb.cmd("-data-list-register-names").items("register-names").indexOfFirst { it.asString == name }
                require(number >= 0) { "Register unavailable on this core" }
                gdb.cmd("-data-write-register-values x $number $value")
                inspection.invalidate()
                dap.event("invalidated")
            }
            "luch.sfr.list" -> return obj("registers" to peripherals?.list().orEmpty(), "warnings" to peripherals?.diagnostics().orEmpty())
            "luch.sfr.describe" -> return obj("fields" to requireNotNull(peripherals).fields(a.str("id")))
            "luch.sfr.read" -> {
                val catalog = peripherals ?: error("No SVD")
                val reg = catalog.readable(a.str("id"))
                val bytes = readBytes(reg.address, reg.size)
                check(bytes.size == reg.size)
                return obj("value" to ("0x" + bytes.reversed().joinToString("") { "%02x".format(it) }))
            }
            "luch.memory.write" -> {
                val addr = address(a.str("address"))
                val bytes = a.str("hex")
                require(config.str("device") == "STM32F407VG" || target?.kind == "qemu")
                require(state == "HALTED" && a.flag("confirmed") && a.num("generation") == generation && a.num("stopEpoch").toLong() == epoch
                    && bytes.matches(Regex("(?:[0-9a-fA-F]{2}){1,256}")) && ram(addr, bytes.length/2)) { "Write requires confirmed halted SRAM" }
                try {
                    gdb.cmd("-data-write-memory-bytes ${hex(addr)} $bytes")
                    val actual = java.util.HexFormat.of().formatHex(readRam(addr, bytes.length/2))
                    check(actual.equals(bytes, ignoreCase = true)) { "SRAM read-back differs" }
                } catch (e: Exception) {
                    error("Write unconfirmed; SRAM may be partially modified. ${e.message}")
                } finally {
                    inspection.invalidate()
                    dap.event("invalidated")
                }
                return obj("bytesWritten" to bytes.length/2)
            }
            "luch.target.reset" -> {
                require(a.str("after") in setOf("halt", "run")) { "Expected halt or run after reset" }
                reset(a.str("after") == "run")
            }
            "luch.live.setExpressions" -> return requireNotNull(live).replace(a)
            "luch.live.subscribe" -> {
                val id = a.str("consumerId")
                require(id in setOf("view","plot"))
                requireNotNull(live).consumers.add(id)
                return obj("subscriptionId" to id)
            }
            "luch.live.unsubscribe" -> live?.consumers?.remove(a.str("subscriptionId"))
            "luch.live.setEnabled" -> requireNotNull(live).enabled = a.flag("enabled")
            "luch.live.sampleNow" -> requireNotNull(live).sample()?.let { dap.event("luch.live.samples", it) }
            "disconnect","terminate" -> {
                disconnecting = true
                finished = true
                if (configured) {
                    when (config.str("disconnectPolicy")) {
                        "resume" -> if (state == "HALTED") control("continue")
                        "leaveHalted" -> if (state == "RUNNING") {
                            control("pause")
                            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
                            while (state == "RUNNING" && System.nanoTime() < deadline) Thread.sleep(10)
                            check(state == "HALTED") { "Timeout waiting for halt before disconnect" }
                        }
                    }
                    if (state in setOf("HALTED", "RUNNING")) gdb.cmd("-target-disconnect")
                }
            }
            else -> error("Unsupported request $cmd")
        }
        return Obj()
    }

    private fun disassemble(a: Obj): Obj {
        check(state == "HALTED")
        val addr = Math.addExact(address(a.str("memoryReference")), a.num("offset").toLong())
        val offset = a.num("instructionOffset")
        val count = a.num("instructionCount")
        require(count in 1..512 && offset in -512..512 && addr in 0..0xffffffffL)
        val start = addr and 1L.inv()
        // Cortex-M Thumb instructions have variable width. Decode from a function boundary for negative offsets.
        val list = if (offset < 0) gdb.cmd("-data-disassemble -a ${hex(start)} -- 2")
            else gdb.cmd("-data-disassemble -s ${hex(start)} -e ${hex(start + 4L*(count+offset))} -- 2")
        val decoded = list.items("asm_insns").map { it.asJsonObject }
        val base = decoded.indexOfFirst { address(it.str("address")) == start }
        require(base >= 0) { "Instruction boundary unavailable" }
        return obj("instructions" to (0 until count).map { i ->
            decoded.getOrNull(base+offset+i)?.let { line -> obj("address" to line.str("address"),
                "instruction" to line.str("inst"), "instructionBytes" to line.str("opcodes").replace(" ",""),
                "symbol" to line.str("func-name")) } ?: obj("address" to "0x0", "instruction" to "<unavailable>", "presentationHint" to "invalid")
        })
    }

    override fun close() {
        lock.withLock {
            if (closing) return
            closing = true
            live?.close()
            try { if (::gdb.isInitialized) gdb.close() } finally { target?.close() }
        }
    }
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--qualify-tcl") return qualifyTcl(args)
    require(args.isEmpty()) { "Unknown adapter option" }
    val dap = Dap()
    val session = Session(dap)
    val cleanup = Thread { session.close() }
    Runtime.getRuntime().addShutdownHook(cleanup)
    // Let backend loss wake the dispatcher even when the editor sends nothing
    // further on stdin. The bounded queue applies backpressure to the client.
    val input = ArrayBlockingQueue<Obj>(8)
    val eof = Obj()
    thread(isDaemon = true, name = "dap-input") {
        try {
            while (true) input.put(dap.read() ?: break)
        } catch (e: Exception) {
            System.err.println("DAP input: ${e.message}")
        } finally { input.put(eof) }
    }
    try {
        while (!session.finished) {
            val msg = input.poll(250, TimeUnit.MILLISECONDS) ?: continue
            if (msg === eof) break
            val cmd = msg.str("command")
            try {
                val body = session.lock.withLock {
                    try { session.handle(cmd, msg.child("arguments")) }
                    finally {
                        // The editor can dispose the adapter immediately after a stop reply.
                        if (session.finished) session.close()
                    }
                }
                dap.reply(msg, body)
            } catch (e: Exception) {
                val detail = e.cause?.message ?: e.message ?: e.javaClass.simpleName
                if (cmd in setOf("launch","attach","configurationDone")) {
                    val stage = session.startupFailure()
                    session.close()
                    dap.reply(msg, error = "$stage: $detail")
                    break
                }
                dap.reply(msg, error = detail)
            }
        }
    } finally {
        session.close()
        dap.event("terminated")
        Runtime.getRuntime().removeShutdownHook(cleanup)
    }
}
