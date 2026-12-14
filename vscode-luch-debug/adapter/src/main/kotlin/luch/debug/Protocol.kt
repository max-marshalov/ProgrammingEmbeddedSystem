package luch.debug

import com.google.gson.*
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream

internal val gson = GsonBuilder().disableHtmlEscaping().create()
internal typealias Obj = JsonObject
internal fun obj(vararg pairs: Pair<String, Any?>) = Obj().apply {
    for ((key, value) in pairs) if (value != null) add(key, gson.toJsonTree(value))
}
internal fun Obj.str(key: String, default: String = "") = get(key)?.asString ?: default
internal fun Obj.num(key: String, default: Int = 0) = get(key)?.asInt ?: default
internal fun Obj.flag(key: String, default: Boolean = false) = get(key)?.asBoolean ?: default
internal fun Obj.child(key: String) = getAsJsonObject(key) ?: Obj()
internal fun Obj.items(key: String) = getAsJsonArray(key)?.toList().orEmpty()
internal fun parseJson(text: String) = JsonParser.parseString(text).asJsonObject
internal fun miQuote(text: String): String {
    require(text.none { it.code < 32 }) { "Control character in debugger argument" }
    return gson.toJson(text)
}
internal fun hex(address: Long) = "0x" + address.toString(16)
internal fun address(value: String) = if (value.startsWith("0x", ignoreCase = true)) value.drop(2).toLong(16) else value.toLong()

internal class Dap {
    private val input = BufferedInputStream(System.`in`)
    private var seq = 0

    fun read(): Obj? {
        val header = ByteArrayOutputStream()
        var suffix = 0
        while (suffix != 0x0d0a0d0a) {
            val byte = input.read()
            if (byte == -1 && header.size() == 0) return null
            require(byte != -1 && header.size() < 4096) { "Incomplete DAP header" }
            header.write(byte)
            suffix = (suffix shl 8) or byte
        }
        val length = Regex("(?im)^Content-Length: ?([0-9]+)\\r?$").find(
            header.toString(Charsets.US_ASCII))?.groupValues?.get(1)?.toIntOrNull()
        require(length != null && length in 1..4_194_304) { "Invalid DAP Content-Length" }
        val bytes = input.readNBytes(length)
        require(bytes.size == length) { "Incomplete DAP request" }
        return parseJson(bytes.toString(Charsets.UTF_8))
    }

    @Synchronized private fun send(message: Obj) {
        message.addProperty("seq", ++seq)
        val body = gson.toJson(message).toByteArray()
        System.out.write("Content-Length: ${body.size}\r\n\r\n".toByteArray(Charsets.US_ASCII))
        System.out.write(body)
        System.out.flush()
    }

    fun event(name: String, body: Obj = Obj()) = send(obj("type" to "event", "event" to name, "body" to body))
    fun reply(req: Obj, body: Obj = Obj(), error: String? = null) = send(obj("type" to "response",
        "request_seq" to req.num("seq"), "command" to req.str("command"), "success" to (error == null),
        "message" to error, "body" to body))
}
