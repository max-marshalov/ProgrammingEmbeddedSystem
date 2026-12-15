package luch.debug

import java.io.File
import java.net.BindException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

internal fun ram(addr: Long, count: Int) =
    count in 1..65536 && addr >= 0x20000000L && addr <= 0x20020000L - count

internal interface RunningReader : AutoCloseable {
    val transport: String
    fun read(addr: Long, count: Int): ByteArray
}

internal class Qmp(private val socket: Socket) : RunningReader {
    override val transport = "QMP"
    private val input = socket.getInputStream().bufferedReader()
    private val output = socket.getOutputStream().bufferedWriter()
    init {
        socket.soTimeout = 800
        check(parseJson(input.readLine() ?: error("QMP disconnected before greeting")).has("QMP")) { "Invalid QMP greeting" }
        execute(obj("execute" to "qmp_capabilities"))
    }
    private fun execute(request: Obj): com.google.gson.JsonElement {
        output.write(request.toString() + "\n")
        output.flush()
        while (true) {
            val message = parseJson(input.readLine() ?: error("QMP disconnected"))
            if (message.has("event")) continue
            return message.get("return") ?: error("QMP read rejected: ${message.get("error")}")
        }
    }
    override fun read(addr: Long, count: Int): ByteArray {
        require(ram(addr, count) && count <= 256) { "Read outside approved SRAM" }
        val text = execute(obj("execute" to "human-monitor-command", "arguments" to
            obj("command-line" to "xp /${count}bx ${hex(addr)}"))).asString
        val result = mutableListOf<Byte>()
        for (line in text.lineSequence().filter { it.isNotBlank() }) {
            require(line.substringBefore(':').trim().toLong(16) == addr + result.size) { "Unexpected QMP address" }
            for (byte in line.substringAfter(':').trim().split(Regex("\\s+"))) {
                require(byte.matches(Regex("0x[0-9a-fA-F]{2}"))) { "Invalid QMP byte" }
                result.add(byte.drop(2).toInt(16).toByte())
            }
        }
        require(result.size == count) { "Incomplete QMP read" }
        return result.toByteArray()
    }
    override fun close() = socket.close()
}

internal fun endpoint(value: String): String {
    val match = Regex("""([a-zA-Z0-9][a-zA-Z0-9.-]*|\[[0-9a-fA-F:]+]):(\d{1,5})""").matchEntire(value)
    require(match != null && match.groupValues[2].toInt() in 1..65535) { "Expected GDB host:port" }
    return value
}

internal class Target(val config: Obj, val request: String, val log: (String) -> Unit) : AutoCloseable {
    val server = config.child("server")
    val kind = server.str("kind")
    val mode = server.str("mode")
    val cwd = File(config.str("cwd", ".")).absoluteFile
    var elf = File(config.str("program")).let { if (it.isAbsolute) it else File(cwd, it.path) }
    var reader: RunningReader? = null
        private set
    var rtosPort: Int? = null
        private set
    var readerError: String? = null
        private set
    private var process: Process? = null
    private var cliCopy: File? = null
    private var lease: TargetLease? = null
    private val timeout = server.num("startupTimeoutMs", if (kind == "openocd") 30000 else 10000)
        .also { require(it in 100..60000) }

    fun start(): String {
        require(kind in setOf("qemu", "openocd") && mode in setOf("managed", "external")) { "Unknown server kind or mode" }
        require(elf.isFile) { "ELF missing after build: $elf" }
        if (request == "attach") require(mode == "external" && config.flag("haltOnAttach")
            && !config.flag("flashOnLaunch") && !config.flag("verifyFlash") && !config.has("resetMode")
            && !config.has("runToEntryPoint")) { "Attach requires external mode and haltOnAttach; flash/reset/entry are forbidden" }
        if (kind == "qemu") require(!config.flag("flashOnLaunch") && !config.has("resetMode")) { "QEMU uses its existing RAM image" }
        if (config.has("resetMode")) require(config.str("resetMode") == "system") { "Unsupported reset mode" }
        if (mode == "external") {
            val address = endpoint(server.str("gdbAddress"))
            if (server.has("rtosTclPort")) {
                require(kind == "openocd" && server.has("rtosTarget"))
                rtosPort = server.num("rtosTclPort").also {
                    require(it in 1..65535)
                    require(it != address.substringAfterLast(':').toInt()) { "RTOS Tcl and GDB ports must differ" }
                }
            }
            lease = TargetLease.acquire(address, config.str("targetId"))
            return address
        }
        return if (kind == "qemu") startQemu() else startOpenOcd()
    }

    private fun launch(args: List<String>, onLine: (String) -> Unit, onEof: () -> Unit) {
        val child = ProcessBuilder(args).directory(cwd).redirectErrorStream(true).start()
        process = child
        thread(isDaemon = true, name = "luch-server-log") {
            try {
                child.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { log(it + "\n"); onLine(it) }
                }
            } finally { onEof() }
        }
    }

    private fun startQemu(): String {
        val runner = Files.createTempFile("luch-debug-", ".py").toFile()
        cliCopy = runner
        requireNotNull(javaClass.getResourceAsStream("/luch_debug.py")).use { src ->
            runner.outputStream().use { src.copyTo(it) }
        }
        val ready = CompletableFuture<Pair<String, File>>()
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { listener ->
            listener.soTimeout = timeout
            val args = mutableListOf(server.str("python", if (File.separatorChar == '\\') "python" else "python3"),
                "-u", runner.path, elf.absolutePath, "--serve", "0", "--inspect-port", listener.localPort.toString())
            for ((key, option) in mapOf("executable" to "--qemu", "llvmBin" to "--llvm-bin", "bin" to "--bin"))
                if (server.has(key)) args.addAll(listOf(option, server.str(key)))
            var address: String? = null
            var image: File? = null
            launch(args, { line ->
                if (line.startsWith("GDB server: ")) address = endpoint(line.substringAfter(": "))
                if (line.startsWith("ELF: ")) image = File(line.removePrefix("ELF: "))
                val actual = address
                val file = image
                if (actual != null && file != null) ready.complete(actual to file)
            }, { ready.completeExceptionally(IllegalStateException("QEMU launcher exited; see Target Log")) })
            val (port, snapshot) = ready.get(timeout.toLong(), TimeUnit.MILLISECONDS)
            elf = snapshot
            val socket = listener.accept()
            try { reader = Qmp(socket) } catch (e: Exception) {
                socket.close()
                log("QEMU live inspection unavailable: ${e.message}\n")
            }
            return port
        }
    }

    private fun startOpenOcd(): String {
        val port = server.num("gdbPort", 3333)
        require(port in 1..65535)
        val files = server.items("configFiles")
        require(files.isNotEmpty()) { "Missing OpenOCD configFiles" }
        lease = TargetLease.acquire("127.0.0.1:$port", config.str("targetId"))
        try {
            ServerSocket().use { socket ->
                // Unix permits rebinding TIME_WAIT. Winsock uses this flag to share active ports.
                socket.reuseAddress = File.separatorChar != '\\'
                socket.bind(InetSocketAddress("127.0.0.1", port))
            }
        } catch (_: BindException) {
            error("GDB port 127.0.0.1:$port is unavailable. Stop the previous server or attach with an external profile.")
        }
        val executable = server.str("executable", "openocd")
        val args = mutableListOf(executable)
        // CubeIDE ships the binary and the matching ST target scripts in separate plugins.
        val plugin = File(executable).parentFile?.parentFile?.parentFile
        if (plugin != null && plugin.name.startsWith("com.st.stm32cube.ide.mcu.externaltools.openocd.")) {
            val scripts = plugin.parentFile.listFiles().orEmpty()
                .filter { it.name.startsWith("com.st.stm32cube.ide.mcu.debug.openocd_") }
                .map { File(it, "resources/openocd/st_scripts") }
                .filter { it.isDirectory }
                .maxByOrNull { it.lastModified() }
            requireNotNull(scripts) { "STM32CubeIDE OpenOCD scripts missing in ${plugin.parent}" }
            args.addAll(listOf("-s", scripts.absolutePath, "-c", "set LUCH_STLINK_DAP 1"))
        }
        val wire = server.str("interface")
        require(wire in setOf("", "jtag", "swd")) { "Invalid probe interface" }
        files.forEachIndexed { index, file ->
            args.addAll(listOf("-f", file.asString))
            if (index == 0 && wire.isNotEmpty()) args.addAll(listOf("-c", "transport select $wire"))
        }
        if (server.has("adapterSpeedKHz")) {
            val speed = server.num("adapterSpeedKHz")
            require(speed in 1..50000)
            args.addAll(listOf("-c", "adapter speed $speed"))
        }
        val expressionsTcl = config.child("live").str("transport") == "openocd-tcl"
        if (expressionsTcl) require(config.str("device") == "STM32F407VG") { "Tcl live sampling requires STM32F407VG" }
        val tclPort = if (expressionsTcl || server.has("rtosTarget")) {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        } else null
        args.addAll(listOf("-c", "bindto 127.0.0.1; gdb_port $port; tcl_port ${tclPort ?: "disabled"}; telnet_port disabled"))
        val ready = CompletableFuture<Unit>()
        val tclReady = CompletableFuture<Unit>()
        val startupError = AtomicReference<String>()
        val errorPrefix = Regex("""\berror\s*:""", RegexOption.IGNORE_CASE)
        fun diagnostic(): String = startupError.get()?.let { " $it" } ?: ""
        log("Starting managed OpenOCD on 127.0.0.1:$port ($executable)\n")
        launch(args, { line ->
            if (!ready.isDone && errorPrefix.containsMatchIn(line)) startupError.set(line.trim().take(500))
            if (line.contains("Listening on port $port for gdb connections")) ready.complete(Unit)
            if (line.contains("Listening on port $tclPort for tcl connections")) tclReady.complete(Unit)
        }, {
            val error = IllegalStateException("OpenOCD exited during startup.${diagnostic()} See Output > Luch Target.")
            ready.completeExceptionally(error)
            tclReady.completeExceptionally(error)
        })
        try { ready.get(timeout.toLong(), TimeUnit.MILLISECONDS) }
        catch (_: java.util.concurrent.TimeoutException) {
            val stage = if (tclReady.isDone && !tclReady.isCompletedExceptionally)
                "OpenOCD opened its Tcl port $tclPort, but GDB port $port was not ready"
            else "OpenOCD did not report GDB port $port ready"
            error("$stage within ${timeout}ms.${diagnostic()} Check the probe connection and target power. See Output > Luch Target.")
        }
        check(process?.isAlive == true) { "OpenOCD failed to bind its port" }
        if (tclPort != null) {
            try {
                tclReady.get(minOf(timeout, 5000).toLong(), TimeUnit.MILLISECONDS)
                if (server.has("rtosTarget")) rtosPort = tclPort
                if (expressionsTcl) reader = TclProbe(tclPort, "stm32f4x.cpu")
            } catch (e: Exception) {
                readerError = "OpenOCD Tcl unavailable on port $tclPort (${e.javaClass.simpleName}). Pause to sample via GDB."
                log("$readerError\n")
            }
        }
        return "127.0.0.1:$port"
    }

    private fun stopProcesses() {
        process?.let { child ->
            // Let the CLI reap QEMU and clean its private snapshot, including on Windows.
            child.descendants().use { children -> children.forEach { it.destroyForcibly() } }
            if (kind != "qemu" || !child.waitFor(2, TimeUnit.SECONDS)) child.destroy()
            if (!child.waitFor(2, TimeUnit.SECONDS)) child.destroyForcibly().waitFor()
        }
    }

    override fun close() {
        try {
            reader?.close()
        } catch (e: Exception) {
            log("Failed to close live reader: ${e.message}\n")
        } finally {
            try { stopProcesses() } finally {
                try { cliCopy?.delete() } finally { lease?.close() }
            }
        }
    }
}
