package luch

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

/** На этом этапе CLI создаёт LLVM IR одного файла, не прошивку и не ELF. */
object Main {
    @JvmStatic fun main(args: Array<String>) {
        exitProcess(run(args))
    }

    internal fun run(args: Array<String>): Int {
        if (args.size != 3 || args[1] != "-o") {
            System.err.println("Usage: luch <source.luch> -o <output.ll>")
            return 2
        }
        val source = Path.of(args[0])
        val output = Path.of(args[2])
        if (source.toAbsolutePath().normalize() == output.toAbsolutePath().normalize() ||
            (Files.exists(output) && runCatching { Files.isSameFile(source, output) }.getOrDefault(false))) {
            System.err.println("Source and output must be different files")
            return 2
        }
        val bytes = try { Files.readAllBytes(source) } catch (e: IOException) {
            System.err.println("Cannot read '$source': ${e.message}")
            return 2
        }
        return when (val result = Compiler.compile(source.toString(), bytes)) {
            is CompileResult.Failure -> {
                for (diagnostic in result.diagnostics) {
                    val span = diagnostic.span
                    val (line, column) = position(bytes, span.start)
                    System.err.println("[ERROR] ${span.file}:$line:$column: ${diagnostic.code}: ${diagnostic.message}")
                }
                1
            }
            is CompileResult.Success -> {
                try { Files.writeString(output, result.llvmIr) } catch (e: IOException) {
                    System.err.println("Cannot write '$output': ${e.message}")
                    return 2
                }
                0
            }
        }
    }

    private fun position(bytes: ByteArray, offset: Int): Pair<Int, Int> {
        var text = bytes.copyOfRange(0, offset.coerceIn(0, bytes.size)).toString(Charsets.UTF_8)
        if (text.startsWith('\uFEFF')) text = text.substring(1)
        var line = 1
        var column = 1
        var index = 0
        while (index < text.length) {
            val point = text.codePointAt(index)
            index += Character.charCount(point)
            if (point == '\r'.code && index < text.length && text[index] == '\n') {
                index++
                line++
                column = 1
            } else if (point == '\n'.code) {
                line++
                column = 1
            } else column++
        }
        return line to column
    }
}
