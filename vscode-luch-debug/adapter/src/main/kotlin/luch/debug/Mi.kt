package luch.debug

import com.google.gson.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

internal data class Record(val token: String, val kind: Char, val name: String, val data: Obj, val text: String = "")

private class MiParser(val line: String, var pos: Int) {
    fun string(): String {
        require(line[pos++] == '"')
        val bytes = ByteArrayOutputStream()
        while (line[pos] != '"') {
            if (line[pos] != '\\') {
                val start = pos
                while (line[pos] != '"' && line[pos] != '\\') pos++
                bytes.write(line.substring(start, pos).toByteArray())
                continue
            }
            pos++
            val c = line[pos++]
            if (c in '0'..'7') {
                var value = c - '0'
                repeat(2) { if (line.getOrNull(pos) in '0'..'7') value = value * 8 + (line[pos++] - '0') }
                bytes.write(value)
            } else bytes.write(when (c) { 'n' -> 10; 'r' -> 13; 't' -> 9; else -> c.code })
        }
        pos++
        return bytes.toString(Charsets.UTF_8)
    }

    private fun key(): String {
        val end = line.indexOf('=', pos)
        require(end > pos) { "Invalid MI field" }
        return line.substring(pos, end).also { pos = end + 1 }
    }

    fun fields(end: Char? = null): Obj = Obj().apply {
        while (pos < line.length && line[pos] != end) {
            if (line[pos] == ',') pos++
            add(key(), value())
        }
    }

    private fun value(): JsonElement = when (line[pos]) {
        '"' -> JsonPrimitive(string())
        '{' -> { pos++; fields('}').also { require(line[pos++] == '}') } }
        '[' -> JsonArray().apply {
            pos++
            while (line[pos] != ']') {
                if (line[pos] == ',') pos++
                if (line[pos] !in "\"[{") key() // Named array entries, e.g. stack=[frame={...}].
                add(value())
            }
            pos++
        }
        else -> error("Invalid GDB/MI value")
    }
}

internal fun parseMi(line: String): Record? {
    val pos = line.indexOfFirst { !it.isDigit() }
    // Status records are advisory. GDB emits +download with an unnamed tuple
    // for progress; the token-matched ^done or ^error completes the download.
    if (pos < 0 || line[pos] !in "^*=~@&") return null
    val token = line.take(pos)
    val kind = line[pos]
    if (kind in "~@&") return Record(token, kind, "", Obj(), MiParser(line, pos + 1).string())
    val end = line.indexOf(',', pos).takeIf { it >= 0 } ?: line.length
    return Record(token, kind, line.substring(pos + 1, end), MiParser(line, end).fields())
}

internal class Gdb(exe: String, cwd: File, private val event: (Record) -> Unit,
                   private val exited: (String) -> Unit) : AutoCloseable {
    private val process = ProcessBuilder(exe, "-nx", "-q", "-iex", "set auto-load off", "--interpreter=mi2")
        .directory(cwd).start()
    private val writer = process.outputStream.bufferedWriter(Charsets.UTF_8)
    private data class Pending(val token: String, val capture: Boolean, val result: CompletableFuture<Record>,
                               val console: StringBuilder = StringBuilder())
    @Volatile private var pending: Pending? = null
    private var seq = 0

    init {
        thread(isDaemon = true, name = "gdb-stderr") {
            process.errorStream.bufferedReader().useLines { lines ->
                lines.forEach { event(Record("", '&', "", Obj(), it + "\n")) }
            }
        }
        thread(isDaemon = true, name = "gdb-mi") {
            var why = "GDB closed its MI channel"
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        val r = try { parseMi(line) } catch (e: RuntimeException) {
                            val preview = gson.toJson(line.take(160))
                            event(Record("", '&', "", Obj(), "Ignoring malformed GDB/MI record (${e.javaClass.simpleName}): $preview\n"))
                            continue
                        } ?: continue
                        val p = pending
                        if (r.kind == '^' && p?.token == r.token) p.result.complete(r)
                        else {
                            if (r.kind == '~' && p?.capture == true && p.console.length < 1_048_576) p.console.append(r.text)
                            event(r)
                        }
                    }
                }
            } catch (e: Exception) {
                why = "MI read failed: ${e.message}"
            } finally {
                pending?.result?.completeExceptionally(IllegalStateException(why))
                exited(why)
            }
        }
    }

    @Synchronized fun run(command: String, timeout: Long = 10, capture: Boolean = false): Pair<Obj, String> {
        check(process.isAlive) { "GDB disconnected" }
        val p = Pending((++seq).toString(), capture, CompletableFuture())
        pending = p
        try {
            writer.write(p.token + command)
            writer.newLine()
            writer.flush()
            val record = p.result.get(timeout, TimeUnit.SECONDS)
            check(record.name in setOf("connected", "done", "running", "exit")) { record.data.str("msg", record.name) }
            return record.data to p.console.toString()
        } catch (e: TimeoutException) {
            process.destroyForcibly()
            error("GDB timed out during ${command.substringBefore(' ')}")
        } finally {
            pending = null
        }
    }

    fun cmd(command: String) = run(command).first
    fun console(command: String, timeout: Long = 10) = run("-interpreter-exec console " + miQuote(command), timeout, true).second
    override fun close() {
        process.destroyForcibly().waitFor(3, TimeUnit.SECONDS)
        writer.close()
    }
}
