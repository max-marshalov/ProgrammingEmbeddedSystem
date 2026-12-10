package luch.debug

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit


internal class LiveSettings(config: Obj) {
    val interval = config.num("intervalMs", 200).also { require(it in 100..5000) { "intervalMs must be 100–5000" } }
    val maxBytes = config.num("maxBytesPerCycle", 1024).also { require(it in 1..4096) { "Invalid live byte budget" } }
    val maxReads = config.num("maxReadRequestsPerCycle", 16).also { require(it in 1..64) { "Invalid live read budget" } }
    val enabled = config.flag("enabled", true)
    init {
        require(config.num("historySeconds", 60) in 1..3600) { "historySeconds must be 1–3600" }
        require(!config.flag("allowWrites")) { "Live writes are unsupported" }
    }
}

internal class Live(private val session: Session, settings: LiveSettings, private val dwarf: Dwarf?,
                    private val resolverError: String?, private var reader: RunningReader?, readerError: String?) : AutoCloseable {
    var revision = -1
        private set
    private val interval = settings.interval
    private val maxBytes = settings.maxBytes
    private val maxReads = settings.maxReads
    var enabled = settings.enabled
    val consumers = mutableSetOf<String>()
    private var rotation = 0
    private var skipped = 0L
    private var lastSample = 0L
    private var failure = readerError.orEmpty()
    private var plans = emptyMap<String, Result<Expr>>()
    private val locations = mutableMapOf<String, Result<Location>>()
    val runningAvailable get() = reader != null && dwarf != null
    val reason get() = resolverError ?: failure.ifEmpty { if (reader == null) "This session samples at a halt. Pause the target to read its current value." else "" }
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "luch-live").apply { isDaemon = true } }
    init {
        timer.scheduleWithFixedDelay({
            if (session.lock.tryLock()) try {
                if (enabled && consumers.isNotEmpty() && plans.isNotEmpty() && session.state in setOf("HALTED","RUNNING")) {
                    sample()?.let { session.dap.event("luch.live.samples", it) }
                } else lastSample = 0
            } catch (e: Exception) {
                enabled = false
                session.log("Live sampling suspended: ${e.message}\n")
            } finally { session.lock.unlock() } else skipped++
        }, interval.toLong(), interval.toLong(), TimeUnit.MILLISECONDS)
    }

    fun replace(args: Obj): Obj {
        val next = args.num("revision", -1)
        val items = args.items("expressions")
        require(next >= 0 && items.size <= 128 && items.all { it.isJsonPrimitive && it.asJsonPrimitive.isString && it.asString.length <= 160 })
        if (next > revision) {
            plans = items.map { it.asString }.associateWith { runCatching { Formula(it).parse() } }
            locations.clear()
            revision = next
            rotation = 0
        }
        return obj("revision" to revision)
    }

    fun symbolAddress(path: String): Long = (dwarf ?: error(reason)).resolve(path).address

    fun readRunning(address: Long, size: Int): ByteArray {
        require(ram(address, size) && size <= 256) { "Read outside approved SRAM page" }
        val channel = reader ?: error(reason)
        try {
            return channel.read(address, size)
        } catch (e: Exception) {
            failure = "${channel.transport} disconnected: ${e.message}. Pause to sample via GDB."
            reader = null
            channel.close()
            session.publishStatus()
            error(failure)
        }
    }

    fun sample(): Obj? {
        val start = System.nanoTime()
        val epoch = session.epoch
        val state = session.state
        require(state in setOf("HALTED","RUNNING")) { "Target busy" }
        val reads = mutableMapOf<Pair<Long, Int>, Result<ByteArray>>()
        var used = 0
        var requests = 0
        var received = 0
        var deferred: Int? = null
        val expressions = plans.entries.toList()
        val rows = expressions.indices.map { position ->
            if (session.lock.hasQueuedThreads() || session.epoch != epoch || session.state != state) return null
            val index = (rotation + position) % expressions.size
            val (text, plan) = expressions[index]
            val row = obj("expression" to text)
            try {
                val root = plan.getOrThrow()
                fun location(path: String) = locations.getOrPut(path) {
                    runCatching { (dwarf ?: error(reason)).resolve(path) }
                }.getOrThrow()
                fun read(loc: Location): String {
                    val bytes = reads.getOrPut(loc.address to loc.size) {
                        require(loc.size <= maxBytes) { "Value is larger than the cycle byte budget" }
                        if (requests >= maxReads || used + loc.size > maxBytes) {
                            if (deferred == null) deferred = index
                            error("Cycle budget exceeded")
                        }
                        val channel = reader
                        runCatching {
                            check(channel != null || (state == "HALTED" && session.state == state && epoch == session.epoch)) { reason }
                            requests++
                            used += loc.size
                            if (channel == null || (state == "HALTED" && channel is TclProbe)) session.readRam(loc.address, loc.size)
                            else readRunning(loc.address, loc.size)
                        }.onSuccess { received += it.size }
                    }.getOrThrow()
                    return loc.decode(bytes)
                }
                if (root is Expr.Ref) {
                    val loc = location(root.path)
                    row.addProperty("type", loc.type)
                    row.addProperty("address", hex(loc.address))
                    if (loc.children.isNotEmpty()) {
                        row.add("children", gson.toJsonTree(loc.children))
                        row.addProperty("value", loc.type)
                    } else {
                        val value = read(loc)
                        row.addProperty("value", value)
                        loc.labels[value.toLongOrNull()]?.let { row.addProperty("label", it) }
                    }
                } else {
                    val (type, value) = calculate(root, ::location, ::read)
                    row.addProperty("type", type)
                    row.addProperty("value", value)
                }
                row.addProperty("quality", state)
            } catch (e: Exception) {
                row.addProperty("quality", "unavailable")
                row.addProperty("message", e.message ?: "Invalid expression")
            }
            row
        }
        if (session.epoch != epoch || session.state != state) return null
        rotation = deferred?.let { if (it == rotation) (it + 1) % expressions.size else it } ?: 0
        val duration = (System.nanoTime() - start) / 1e6
        skipped += (duration / interval).toLong()
        val hz = if (lastSample == 0L) 0.0 else 1e9 / (start - lastSample)
        lastSample = start
        return obj("rows" to rows, "revision" to revision, "generation" to session.generation,
            "stopEpoch" to epoch, "state" to state, "timestamp" to System.currentTimeMillis(),
            "monotonicMs" to start / 1e6, "durationMs" to duration, "hz" to hz,
            "reads" to requests, "bytes" to received, "skipped" to skipped)
    }
    override fun close() { timer.shutdownNow() }
}
