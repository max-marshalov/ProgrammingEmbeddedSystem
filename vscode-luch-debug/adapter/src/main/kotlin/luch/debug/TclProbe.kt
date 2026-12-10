package luch.debug

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Instant

internal class TclProbe(port: Int, private val targetName: String) : RunningReader {
    override val transport = "OpenOCD Tcl"
    init {
        require(port in 1..65535)
        require(targetName.matches(Regex("[A-Za-z_][A-Za-z0-9_.-]{0,63}"))) { "Invalid OpenOCD target name" }
    }
    private val socket = Socket().apply {
        try {
            connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 1000)
            soTimeout = 500
        } catch (e: Exception) {
            close()
            throw e
        }
    }
    private val input = socket.getInputStream().buffered()
    private val output = socket.getOutputStream()
    private var failed = false

    fun readWord(addr: Long): Long {
        require(ram(addr, 4) && addr % 4 == 0L) { "Expected an aligned word in STM32F407 SRAM" }
        return request(addr, 32, 1).single()
    }

    override fun read(addr: Long, count: Int): ByteArray {
        require(count in 1..256 && ram(addr, count)) { "Address outside STM32F407 SRAM" }
        return request(addr, 8, count).map { it.toByte() }.toByteArray()
    }

    @Synchronized private fun request(addr: Long, width: Int, count: Int): List<Long> {
        check(!failed) { "Tcl channel lost synchronization" }
        try {
            output.write("$targetName read_memory ${hex(addr)} $width $count\u001a".toByteArray(Charsets.US_ASCII))
            output.flush()
            val frame = ByteArrayOutputStream()
            val deadline = System.nanoTime() + 500_000_000L
            while (true) {
                check(System.nanoTime() < deadline) { "Tcl response timed out" }
                val b = input.read()
                if (b == 0x1a) break
                check(b >= 0 && frame.size() < 16 * count + 128) { "Incomplete or oversized Tcl response" }
                frame.write(b)
            }
            val values = frame.toString(Charsets.US_ASCII).trim().split(Regex("\\s+"))
            require(values.size == count) { "Incomplete OpenOCD read" }
            return values.map { word ->
                require(word.matches(Regex("""0x[0-9a-fA-F]{1,8}|\d{1,10}"""))) { "Invalid OpenOCD memory response" }
                address(word).also { require(it in 0 until (1L shl width)) }
            }
        } catch (e: Exception) {
            failed = true
            close() // A late frame must never become the next sample.
            throw e
        }
    }

    override fun close() = socket.close()
}

internal fun qualifyTcl(args: Array<String>) {
    require(args.size == 6) { "Usage: --qualify-tcl PORT TARGET SRAM_ADDRESS SAMPLES INTERVAL_MS" }
    val port = args[1].toInt()
    val addr = address(args[3])
    val count = args[4].toInt()
    val interval = args[5].toLong()
    require(ram(addr, 4) && addr % 4 == 0L && count in 1..100000 && interval in 100..5000)
    TclProbe(port, args[2]).use { probe ->
        repeat(count) { index ->
            val start = System.nanoTime()
            val value = probe.readWord(addr)
            println(obj("timestamp" to Instant.now().toString(), "address" to hex(addr), "value" to value,
                "latencyMs" to (System.nanoTime() - start) / 1e6))
            if (index + 1 < count) Thread.sleep(interval)
        }
    }
}
