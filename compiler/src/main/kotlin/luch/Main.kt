package luch

import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

/** Создание IR одного модуля или ELF/BIN одной программы. */
object Main {
    @JvmStatic fun main(args: Array<String>) {
        exitProcess(run(args))
    }

    internal fun run(args: Array<String>): Int {
        if (args.size == 3 && args[1] == "-o") return emitIr(args[0], args[2])
        return emitFirmware(args)
    }

    private fun emitIr(sourceName: String, outputName: String): Int {
        if (!outputName.endsWith(".ll")) {
            System.err.println("LLVM IR output must have the .ll extension; use --profile to build firmware")
            return 2
        }
        val source = Path.of(sourceName)
        val output = Path.of(outputName)
        if (sameFile(source, output)) {
            System.err.println("Source and output must be different files")
            return 2
        }
        val bytes = read(source) ?: return 2
        return when (val result = Compiler.compile(source.toString(), bytes)) {
            is CompileResult.Failure -> { report(result, bytes, source); 1 }
            is CompileResult.Success -> {
                try { ArtifactPublisher.publishIr(output, result.llvmIr) } catch (e: IOException) {
                    System.err.println("Cannot write '$output': ${e.message}")
                    return 2
                }
                0
            }
        }
    }

    private fun emitFirmware(args: Array<String>): Int {
        if (args.isEmpty() || args.size % 2 != 1) return usage()
        val options = mutableMapOf<String, String>()
        var index = 1
        while (index < args.size) {
            val key = args[index]
            if (key !in setOf("--profile", "--llvm-bin", "--runtime", "-o") || options.putIfAbsent(key, args[index + 1]) != null)
                return usage()
            index += 2
        }
        val profile = when (options["--profile"]) {
            "flash" -> FirmwareProfile.FLASH
            "qemu" -> FirmwareProfile.QEMU
            else -> return usage()
        }
        val outputName = options["-o"] ?: return usage()
        if (!outputName.endsWith(".bin")) {
            System.err.println("Firmware output must have the .bin extension")
            return 2
        }
        val source = Path.of(args[0])
        val binary = Path.of(outputName)
        val elf = binary.resolveSibling(binary.fileName.toString().removeSuffix(".bin") + ".elf")
        val map = binary.resolveSibling(binary.fileName.toString().removeSuffix(".bin") + ".map")
        if (sameFile(source, binary) || sameFile(source, elf) || sameFile(source, map) || sameFile(binary, elf)) {
            System.err.println("Source, ELF, MAP and BIN must be different files")
            return 2
        }
        val bytes = read(source) ?: return 2
        val result = when (val compiled = Compiler.compileProgram(source.toString(), bytes)) {
            is CompileResult.Failure -> { report(compiled, bytes, source); return 1 }
            is CompileResult.Success -> FirmwareBuilder.build(
                compiled.llvmIr, profile, runtimeDirectory(options["--runtime"], applicationDirectory(), Path.of("")),
                options["--llvm-bin"]?.let(Path::of), map
            )
        }
        return when (result) {
            is FirmwareResult.Failure -> {
                System.err.println("[ERROR] ${result.phase} ${result.code}: ${result.message}")
                1
            }
            is FirmwareResult.Success -> {
                try { ArtifactPublisher.publish(elf, binary, result.elf, result.binary) }
                catch (e: IOException) {
                    System.err.println("Cannot publish firmware: ${e.message}")
                    for (suppressed in e.suppressed) System.err.println("Rollback failed: ${suppressed.message}")
                    return 2
                }
                println("32-bit ARM Cortex-M4 firmware: $binary, $elf, $map")
                0
            }
        }
    }

    /** Упакованный app-image содержит runtime рядом с JAR, обычный JAR использует cwd. */
    private fun applicationDirectory(): Path? = runCatching {
        val location = Path.of(Main::class.java.protectionDomain.codeSource.location.toURI())
        if (Files.isDirectory(location)) location else location.parent
    }.getOrNull()

    internal fun runtimeDirectory(override: String?, application: Path?, working: Path): Path {
        if (override != null) return Path.of(override)
        val bundled = application?.resolve("runtime")
        return if (bundled != null && Files.isDirectory(bundled)) bundled else working.resolve("runtime")
    }

    private fun usage(): Int {
        System.err.println("Usage: luch <source.luch> -o <output.ll>")
        System.err.println("       luch <main.luch> --profile <flash|qemu> [--llvm-bin <dir>] [--runtime <dir>] -o <output.bin>")
        return 2
    }

    private fun sameFile(first: Path, second: Path): Boolean =
        first.toAbsolutePath().normalize() == second.toAbsolutePath().normalize() ||
            (Files.exists(first) && Files.exists(second) && runCatching { Files.isSameFile(first, second) }.getOrDefault(false))

    private fun read(source: Path): ByteArray? = try { Files.readAllBytes(source) } catch (e: IOException) {
            System.err.println("Cannot read '$source': ${e.message}")
            null
        }

    private fun report(result: CompileResult.Failure, bytes: ByteArray, source: Path) {
        for (diagnostic in result.diagnostics) {
            val span = diagnostic.span
            val location = Path.of(span.file)
            val contents = if (location.toAbsolutePath().normalize() == source.toAbsolutePath().normalize()) bytes
                else runCatching { Files.readAllBytes(location) }.getOrDefault(byteArrayOf())
            val (line, column) = position(contents, span.start)
            System.err.println("[ERROR] ${span.file}:$line:$column: ${diagnostic.code}: ${diagnostic.message}")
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
