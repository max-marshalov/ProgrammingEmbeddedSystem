package luch.firmware

import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit

/** Поддерживаются только профили с локальным рантаймом и известным скриптом компоновки. */
enum class FirmwareProfile(val fileName: String) { FLASH("flash"), QEMU("qemu") }

enum class FirmwarePhase { VALIDATION, TOOLCHAIN, PROGRAM, RUNTIME, LINK, BINARY, OUTPUT }
enum class FirmwareError { MISSING_RUNTIME, MISSING_TOOL, UNSUPPORTED_TOOLCHAIN, TOOL_FAILED, TIMEOUT, INVALID_IMAGE, IO_ERROR }

sealed interface FirmwareResult {
    /** Оба результата относятся к одной сборке и передаются вызывающему одновременно. */
    data class Success(val elf: ByteArray, val binary: ByteArray) : FirmwareResult
    data class Failure(val phase: FirmwarePhase, val code: FirmwareError, val message: String) : FirmwareResult
}

/**
 * Собирает проверенный LLVM IR одного модуля с выбранным bare-metal рантаймом.
 * Вызывающая сторона проверяет точку входа и публикует оба результата только после успеха.
 * llvmBin — каталог clang, ld.lld и llvm-objcopy; null означает поиск в PATH.
 */
object FirmwareBuilder {
    fun build(llvmIr: String, profile: FirmwareProfile, runtimeDir: Path, llvmBin: Path? = null): FirmwareResult =
        build(llvmIr, profile, runtimeDir, llvmBin, debug = false)

    fun build(llvmIr: String, profile: FirmwareProfile, runtimeDir: Path, llvmBin: Path?, debug: Boolean): FirmwareResult {
        val startup = runtimeDir.resolve("startup.c")
        val vectors = runtimeDir.resolve("vectors.S")
        val linker = runtimeDir.resolve("${profile.fileName}.ld")
        for (file in listOf(startup, vectors, linker)) {
            if (!Files.isRegularFile(file)) return FirmwareResult.Failure(
                FirmwarePhase.VALIDATION, FirmwareError.MISSING_RUNTIME, "Missing runtime file: $file"
            )
        }
        val tools = listOf("clang", "ld.lld", "llvm-objcopy").associateWith { executable(it, llvmBin) }
        if (llvmBin != null) {
            for ((name, path) in tools) {
                if (!Files.isRegularFile(Path.of(path))) return FirmwareResult.Failure(
                    FirmwarePhase.VALIDATION, FirmwareError.MISSING_TOOL, "Missing LLVM tool '$name': $path"
                )
            }
        }

        var work: Path? = null
        try {
            work = Files.createTempDirectory("luch-firmware-")
            val log = work.resolve("tool.log")
            for ((name, executable) in tools) {
                val version = run(listOf(executable, "--version"), FirmwarePhase.TOOLCHAIN, log)
                if (!Regex("\\b23\\.1(?:\\.\\d+)?\\b").containsMatchIn(version)) {
                    throw BuildFailure(FirmwareResult.Failure(
                        FirmwarePhase.TOOLCHAIN, FirmwareError.UNSUPPORTED_TOOLCHAIN,
                        "LLVM 23.1 is required; '$name --version' returned: ${version.trim()}"
                    ))
                }
            }

            val ir = work.resolve("program.ll")
            val programObject = work.resolve("program.o")
            val startupObject = work.resolve("startup.o")
            val vectorsObject = work.resolve("vectors.o")
            val linkedElf = work.resolve("linked.elf")
            val elf = work.resolve("firmware.elf")
            val binary = work.resolve("firmware.bin")
            Files.writeString(ir, llvmIr)

            val clang = tools.getValue("clang")
            val common = listOf(clang, "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb",
                "-mfpu=fpv4-sp-d16", "-mfloat-abi=hard", "-ffreestanding", "-fno-builtin",
                "-fno-stack-protector", "-ffunction-sections", "-fdata-sections")
            val programOptimization = if (debug) "-O0" else "-Os"
            run(common + listOf(programOptimization, "-x", "ir", "-c", ir.toString(), "-o", programObject.toString()),
                FirmwarePhase.PROGRAM, log)
            val startupFlags = if (debug) listOf("-DLUCH_DEBUG_CFI=1") else emptyList()
            val debugRoot = System.getenv("LUCH_DEBUG_ROOT")?.takeIf { it.isNotBlank() }
            val runtimeDebugPaths = if (debug && debugRoot != null) {
                val root = Path.of(debugRoot).toAbsolutePath().normalize()
                val absoluteRuntime = runtimeDir.toAbsolutePath().normalize()
                val absRuntimeStr = absoluteRuntime.toString()
                if (absoluteRuntime.startsWith(root) && '=' !in absRuntimeStr) {
                    val relativeRuntime = root.relativize(absoluteRuntime).joinToString("/").ifEmpty { "." }
                    listOf("-fdebug-compilation-dir=.", "-fdebug-prefix-map=$absRuntimeStr=$relativeRuntime")
                } else emptyList()
            } else emptyList()
            run(common + startupFlags + runtimeDebugPaths + listOf("-Os", "-std=c11", "-g", "-gdwarf-4", "-c", startup.toAbsolutePath().normalize().toString(),
                "-o", startupObject.toString()), FirmwarePhase.RUNTIME, log)
            val vectorTarget = if (profile == FirmwareProfile.FLASH) "-DLUCH_STM32F427=1" else "-DLUCH_STM32F405=1"
            run(common + runtimeDebugPaths + listOf("-Os", vectorTarget, "-g", "-gdwarf-4", "-c", vectors.toAbsolutePath().normalize().toString(),
                "-o", vectorsObject.toString()), FirmwarePhase.RUNTIME, log)
            // Mark references to discarded code with DWARF tombstones. Zero in .debug_info
            // would give several dead functions overlapping ranges starting at address 0.
            // DWARF 4 reserves all-ones in range/location lists for a base-address entry.
            run(listOf(tools.getValue("ld.lld"), "-T", linker.toAbsolutePath().toString(), "--gc-sections", "--no-undefined",
                "-z", "dead-reloc-in-nonalloc=.debug_*=0xffffffff",
                "-z", "dead-reloc-in-nonalloc=.debug_ranges=0xfffffffe",
                "-z", "dead-reloc-in-nonalloc=.debug_loc=0xfffffffe",
                "-o", linkedElf.toString(), programObject.toString(), startupObject.toString(), vectorsObject.toString()),
                FirmwarePhase.LINK, log)
            // LLD retains unused personalities from discarded .ARM.exidx. Larger array
            // stack frames can select pr1 as well as pr0. Keep strict validation of all
            // other undefined symbols; DWARF is not stripped.
            run(listOf(tools.getValue("llvm-objcopy"), "--strip-unneeded-symbol=__aeabi_unwind_cpp_pr0",
                "--strip-unneeded-symbol=__aeabi_unwind_cpp_pr1",
                linkedElf.toString(), elf.toString()), FirmwarePhase.LINK, log)
            run(listOf(tools.getValue("llvm-objcopy"), "-O", "binary", elf.toString(), binary.toString()),
                FirmwarePhase.BINARY, log)
            if (!Files.isRegularFile(elf) || !Files.isRegularFile(binary) || Files.size(binary) == 0L)
                return FirmwareResult.Failure(FirmwarePhase.OUTPUT, FirmwareError.IO_ERROR, "Toolchain produced no firmware image")
            val maxBinary = if (profile == FirmwareProfile.FLASH) 2L * 1024 * 1024 else 128L * 1024
            if (Files.size(elf) > 64L * 1024 * 1024 || Files.size(binary) > maxBinary)
                return FirmwareResult.Failure(FirmwarePhase.OUTPUT, FirmwareError.INVALID_IMAGE, "Firmware exceeds profile size limits")
            val elfBytes = Files.readAllBytes(elf)
            val binaryBytes = Files.readAllBytes(binary)
            val error = validateImage(profile, elfBytes, binaryBytes)
            if (error != null) return FirmwareResult.Failure(FirmwarePhase.OUTPUT, FirmwareError.INVALID_IMAGE, error)
            return FirmwareResult.Success(elfBytes, binaryBytes)
        } catch (failure: BuildFailure) {
            return failure.failure
        } catch (failure: IOException) {
            return FirmwareResult.Failure(FirmwarePhase.OUTPUT, FirmwareError.IO_ERROR, failure.message ?: "I/O failure")
        } finally {
            if (work != null) removeTemporaryDirectory(work)
        }
    }

    private fun validateImage(profile: FirmwareProfile, elf: ByteArray, binary: ByteArray): String? {
        if (elf.size < 52 || elf[0] != 0x7f.toByte() || elf[1] != 'E'.code.toByte() ||
            elf[2] != 'L'.code.toByte() || elf[3] != 'F'.code.toByte() || elf[4].toInt() != 1 ||
            elf[5].toInt() != 1 || u16(elf, 16) != 2 || u16(elf, 18) != 40)
            return "Expected a 32-bit little-endian ARM executable ELF"
        if (binary.size < 8) return "Firmware does not contain an initial vector table"
        val stack = u32(binary, 0)
        val reset = u32(binary, 4)
        val expectedStack = if (profile == FirmwareProfile.FLASH) 0x20030000L else 0x20020000L
        val base = if (profile == FirmwareProfile.FLASH) 0x08000000L else 0x20000000L
        if (stack != expectedStack || (stack and 7L) != 0L) return "Invalid initial stack pointer"
        if ((reset and 1L) == 0L || (reset and 1L.inv()) !in base until (base + binary.size))
            return "Reset vector is not a Thumb address in the image"
        if (u32(elf, 24) != reset) return "ELF entry point does not match the binary reset vector"
        val symbolError = validateSymbols(elf)
        if (symbolError != null) return symbolError
        return null
    }

    /** Проверяем обе таблицы символов: --no-undefined не удаляет отброшенные записи. */
    internal fun validateSymbols(elf: ByteArray): String? {
        val sectionOffset = u32(elf, 32)
        val sectionSize = u16(elf, 46)
        val sectionCount = u16(elf, 48)
        if (sectionCount == 0 || sectionSize < 40 || sectionOffset + sectionSize.toLong() * sectionCount > elf.size)
            return "Invalid ELF section table"
        var hasSymbolTable = false
        for (section in 0 until sectionCount) {
            val pos = (sectionOffset + section.toLong() * sectionSize).toInt()
            val type = u32(elf, pos + 4)
            if (type != 2L && type != 11L) continue // SHT_SYMTAB / SHT_DYNSYM
            if (type == 2L) hasSymbolTable = true
            val offset = u32(elf, pos + 16)
            val length = u32(elf, pos + 20)
            val entrySize = u32(elf, pos + 36)
            if (entrySize < 16 || length % entrySize != 0L || offset + length > elf.size)
                return "Invalid ELF symbol table"
            var index = 1L // STN_UNDEF — обязательная пустая запись, не ссылка на символ.
            while (index < length / entrySize) {
                val symbol = (offset + index * entrySize).toInt()
                if (u16(elf, symbol + 14) == 0) return "Undefined ELF symbol in table $section at index $index"
                index++
            }
        }
        if (!hasSymbolTable) return "ELF symbol table is missing"
        return null
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (0 until 4).fold(0L) { result, index -> result or ((bytes[offset + index].toLong() and 0xffL) shl (8 * index)) }

    private fun executable(name: String, directory: Path?): String {
        if (directory == null) return name
        val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
        return directory.toAbsolutePath().resolve(name + if (windows) ".exe" else "").toString()
    }

    private fun run(command: List<String>, phase: FirmwarePhase, log: Path): String {
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        } catch (failure: IOException) {
            throw BuildFailure(FirmwareResult.Failure(phase, FirmwareError.MISSING_TOOL,
                "Cannot start '${command.first()}': ${failure.message}"))
        }
        val completed = try {
            process.waitFor(90, TimeUnit.SECONDS)
        } catch (failure: InterruptedException) {
            process.destroyForcibly()
            Thread.currentThread().interrupt()
            throw BuildFailure(FirmwareResult.Failure(phase, FirmwareError.TOOL_FAILED, "Tool execution interrupted"))
        }
        if (!completed) {
            process.destroyForcibly()
            process.waitFor()
            throw BuildFailure(FirmwareResult.Failure(phase, FirmwareError.TIMEOUT, "Tool timed out: ${command.first()}"))
        }
        val output = Files.newInputStream(log).use { String(it.readNBytes(16384), Charsets.UTF_8) }
        if (process.exitValue() != 0) throw BuildFailure(FirmwareResult.Failure(phase, FirmwareError.TOOL_FAILED,
            "${command.first()} failed with exit code ${process.exitValue()}: ${output.trim()}"))
        return output
    }

    private fun removeTemporaryDirectory(directory: Path) {
        // Удаляется только каталог, возвращённый createTempDirectory для этой сборки; ссылки не обходятся.
        try {
            Files.walkFileTree(directory, object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.deleteIfExists(file)
                    return FileVisitResult.CONTINUE
                }
                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    if (exc == null) Files.deleteIfExists(dir)
                    return FileVisitResult.CONTINUE
                }
            })
        } catch (_: IOException) {
            // Ошибка очистки временных файлов не меняет результат компиляции.
        }
    }

    private class BuildFailure(val failure: FirmwareResult.Failure) : Exception()
}
