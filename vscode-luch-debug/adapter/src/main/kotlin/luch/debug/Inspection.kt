package luch.debug

import java.io.File
import java.util.Base64

private data class Frame(val thread: Int, val level: Int)
private sealed interface Handle {
    data class Locals(val frame: Frame) : Handle
    data class Children(val name: String) : Handle
    data object Registers : Handle
}

internal class Inspection(private val s: Session) {
    private val frames = mutableMapOf<Int, Frame>()
    private val handles = mutableMapOf<Int, Handle>()
    private val handleIds = mutableMapOf<Handle, Int>()
    private val roots = mutableMapOf<Pair<Frame?, String>, Obj>()
    private var serial = 0
    private var epoch = -1L
    private val gdb get() = s.gdb

    private fun prepare() {
        check(s.state == "HALTED") { "Target must be halted" }
        if (epoch != s.epoch) {
            frames.clear()
            handles.clear()
            handleIds.clear()
            // MI varobjs survive continue and must be explicitly deleted.
            roots.values.forEach { gdb.cmd("-var-delete ${it.str("name")}") }
            roots.clear()
            epoch = s.epoch
        }
    }
    fun invalidate() { epoch = -1 }
    private fun handle(h: Handle) = handleIds.getOrPut(h) {
        check(handles.size < 16384) { "Too many expanded values in this frame" }
        (++serial).also { handles[it] = h }
    }
    private fun frame(id: Int) = frames[id] ?: error("Stale stack frame")
    private fun Frame.options() = "--thread $thread --frame $level"

    fun registers(): List<Obj> {
        prepare()
        val names = gdb.cmd("-data-list-register-names").items("register-names")
        return gdb.cmd("-data-list-register-values x").items("register-values").mapNotNull { value ->
            val reg = value.asJsonObject
            val name = names.getOrNull(reg.num("number"))?.asString.orEmpty()
            if (name.isBlank()) null else obj("name" to name, "value" to reg.str("value"), "variablesReference" to 0)
        }
    }

    private fun variable(expression: String, frame: Frame?, label: String, fallback: String? = null): Obj {
        val options = frame?.options().orEmpty()
        val key = frame to expression
        val v = roots[key] ?: runCatching {
            check(roots.size < 1024) { "Too many expanded expressions at this stop" }
            gdb.cmd("-var-create $options - * " + miQuote(expression))
        }.getOrElse { return obj("name" to label, "value" to (fallback ?: throw it), "variablesReference" to 0) }
        val name = v.str("name")
        val ref = if (v.num("numchild") > 0) {
            roots[key] = v
            handle(Handle.Children(name))
        } else {
            gdb.cmd("-var-delete $name")
            0
        }
        return obj("name" to label, "value" to v.str("value", "<unavailable>"), "type" to v.str("type"),
            "evaluateName" to expression, "variablesReference" to ref)
    }

    fun request(cmd: String, a: Obj): Obj {
        prepare()
        return when (cmd) {
            "stackTrace" -> {
                val id = a.num("threadId")
                val start = a.num("startFrame")
                val count = a.num("levels").takeIf { it > 0 }?.coerceAtMost(256) ?: 128
                require(start >= 0 && id > 0)
                val stack = gdb.cmd("-stack-list-frames --thread $id $start ${start.toLong()+count-1}").items("stack")
                obj("stackFrames" to stack.map { element ->
                    val f = element.asJsonObject
                    val level = f.num("level")
                    val key = Frame(id, level)
                    val ref = frames.entries.find { it.value == key }?.key ?: (++serial).also { frames[it] = key }
                    val path = s.toEditor(f.str("fullname", f.str("file")))
                    obj("id" to ref, "name" to f.str("func","??"), "line" to f.num("line"),
                        "column" to 1, "instructionPointerReference" to f.str("addr"),
                        "source" to path.takeIf { it.isNotEmpty() }?.let { obj("name" to File(it).name, "path" to it) })
                })
            }
            "scopes" -> obj("scopes" to listOf(
                obj("name" to "Locals", "presentationHint" to "locals", "expensive" to false,
                    "variablesReference" to handle(Handle.Locals(frame(a.num("frameId"))))),
                obj("name" to "CPU Registers", "presentationHint" to "registers", "expensive" to true,
                    "variablesReference" to handle(Handle.Registers))))
            "variables" -> {
                val vars = when (val h = handles[a.num("variablesReference")] ?: error("Stale variable reference")) {
                    Handle.Registers -> registers()
                    is Handle.Locals -> gdb.cmd("-stack-list-variables ${h.frame.options()} --simple-values").items("variables").map {
                        val v = it.asJsonObject
                        variable(v.str("name"), h.frame, v.str("name"), v.str("value", "<unavailable>"))
                    }
                    is Handle.Children -> {
                        val from = a.num("start").coerceAtLeast(0)
                        val count = a.num("count").takeIf { it > 0 }?.coerceAtMost(256) ?: 128
                        gdb.cmd("-var-list-children --all-values ${h.name} $from ${from.toLong()+count}").items("children").map {
                            val v = it.asJsonObject
                            obj("name" to v.str("exp"), "type" to v.str("type"), "value" to v.str("value", "{…}"),
                                "variablesReference" to if (v.num("numchild") > 0) handle(Handle.Children(v.str("name"))) else 0)
                        }
                    }
                }
                obj("variables" to vars)
            }
            "evaluate" -> {
                val expr = a.str("expression")
                require(expr.length in 1..256 && expr.matches(Regex("""[\w. ()\[\]+*/%&|^!<>-]+"""))
                    && !expr.contains("++") && !expr.contains("--") && !Regex("""\w\s*\(""").containsMatchIn(expr)) {
                    "Watch accepts side-effect-free GDB expressions"
                }
                val v = variable(expr, if (a.has("frameId")) frame(a.num("frameId")) else null, expr)
                obj("result" to v.str("value"), "type" to v.str("type"), "variablesReference" to v.num("variablesReference"))
            }
            "readMemory" -> {
                val addr = Math.addExact(address(a.str("memoryReference")), a.num("offset").toLong())
                val requested = a.num("count")
                require(requested in 1..4096 && ram(addr, 1)) { "Read range outside approved SRAM" }
                val size = minOf(requested.toLong(), 0x20020000L-addr).toInt()
                val bytes = s.readRam(addr, size)
                obj("address" to hex(addr), "data" to Base64.getEncoder().encodeToString(bytes), "unreadableBytes" to requested - bytes.size)
            }
            else -> error("Unsupported inspection request")
        }
    }
}
