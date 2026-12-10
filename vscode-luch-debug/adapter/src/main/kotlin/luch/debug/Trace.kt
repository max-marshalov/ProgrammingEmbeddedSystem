package luch.debug

import java.net.InetAddress
import java.net.ServerSocket

/** Configures the local OpenOCD instance for a single explicit trace capture. */
internal class Trace {
    private var mode = ""
    private var port = 0

    fun start(gdb: Gdb, args: Obj): Obj {
        check(mode.isEmpty()) { "Stop the current trace capture first" }
        val source = args.str("source")
        require(source in setOf("rtt", "swo"))
        val clock = args.num("clockHz")
        val baud = args.num("baud")
        if (source == "swo") require(clock in 1..168000000 && baud in 1..clock)
        port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        mode = source
        try {
            if (source == "rtt") {
                gdb.console("monitor rtt setup 0x20000000 0x20000")
                gdb.console("monitor rtt start")
                gdb.console("monitor rtt server start $port 0")
            } else {
                gdb.console("monitor stm32f4x.tpiu configure -protocol uart -formatter 0 -traceclk $clock -pin-freq $baud -output :$port")
                gdb.console("monitor stm32f4x.tpiu enable")
            }
        } catch (e: Exception) {
            runCatching { stop(gdb) }
            mode = ""
            throw e
        }
        return obj("port" to port)
    }

    fun stop(gdb: Gdb) {
        if (mode == "swo") gdb.console("monitor stm32f4x.tpiu disable")
        if (mode == "rtt") {
            try { gdb.console("monitor rtt server stop $port") }
            finally { gdb.console("monitor rtt stop") }
        }
        mode = ""
    }
}
