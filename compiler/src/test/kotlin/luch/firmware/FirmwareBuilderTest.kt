package luch.firmware

import luch.CfgConfig
import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class FirmwareBuilderTest {
    @TempDir lateinit var temp: Path

    @Test fun `missing runtime is reported before running tools`() {
        val result = FirmwareBuilder.build("", FirmwareProfile.FLASH, temp.resolve("missing"), temp)
        val failure = assertInstanceOf(FirmwareResult.Failure::class.java, result)
        assertEquals(FirmwarePhase.VALIDATION, failure.phase)
        assertEquals(FirmwareError.MISSING_RUNTIME, failure.code)
    }

    @Test fun `missing LLVM tool has an explicit diagnostic`() {
        val runtime = temp.resolve("runtime")
        Files.createDirectory(runtime)
        for (name in listOf("startup.c", "vectors.S", "flash.ld")) Files.writeString(runtime.resolve(name), "")
        val result = FirmwareBuilder.build("", FirmwareProfile.FLASH, runtime, temp.resolve("missing tools"))
        val failure = assertInstanceOf(FirmwareResult.Failure::class.java, result)
        assertEquals(FirmwareError.MISSING_TOOL, failure.code)
        assertTrue(failure.message.contains("clang"))
    }

    @Test fun `garbage collected runtime ranges verify in the published ELF for each optimization mode`() {
        val directory = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(directory != null && llvm23Available(directory), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val suffix = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) ".exe" else ""
        val dump = requireNotNull(directory).resolve("llvm-dwarfdump$suffix")
        assumeTrue(Files.isRegularFile(dump), "llvm-dwarfdump is unavailable")
        val source = """
            fn main() {
                let x: u32 = 7;
                x = 8;
                @write_volatile_u32(0x20018000, x);
            }
        """.trimIndent()
        val main = Files.writeString(temp.resolve("main.luch"), source)
        val elf = temp.resolve("firmware.elf")
        val log = temp.resolve("verify.log")
        for (profile in FirmwareProfile.entries) {
            val binaries = listOf(false, true).map { debug ->
                val compiled = Compiler.compileProgram(
                    main.toString(), source.toByteArray(), CfgConfig.forProfile(profile.fileName), debug,
                )
                val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
                val built = FirmwareBuilder.build(ir, profile, Path.of("runtime"), directory, debug)
                val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
                Files.write(elf, image.elf)
                dwarfDump(log, dump.toString(), "--verify", elf.toString())
                if (debug) {
                    val info = dwarfDump(log, dump.toString(), "--debug-info", elf.toString())
                    assertTrue(info.contains("main.luch"), info)
                    assertTrue(Regex("""DW_AT_name\s+\("x"\)""").containsMatchIn(info), info)
                }
                image.binary
            }
            assertTrue(binaries[1].size > binaries[0].size, "-O0 must preserve the fixture's stores on $profile")
        }
    }

    private fun dwarfDump(log: Path, vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("llvm-dwarfdump timed out")
        }
        val output = Files.readString(log)
        assertEquals(0, process.exitValue(), output)
        return output
    }

    @Test fun `optimized aggregate stores link with runtime memory helpers`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val originalRuntime = Path.of("runtime")
        val runtime = temp.resolve("runtime")
        Files.createDirectory(runtime)
        for (name in listOf("startup.c", "vectors.S", "flash.ld", "qemu.ld")) {
            Files.copy(originalRuntime.resolve(name), runtime.resolve(name))
        }
        val source = """
            static BYTES: u8[64] = [0u8; 64];
            static WORDS: u32[64] = [0u32; 64];
            fn main() {
                let i: u32 = 0;
                while i < 64u32 { BYTES[i] = 7u8; WORDS[i] = i; i = i + 1u32; }
                i = 0;
                while i < 64u32 { BYTES[i] = 0u8; WORDS[i] = 0u32; i = i + 1u32; }
                @write_volatile_u32(0x20000000u32, WORDS[63]);
            }
        """.trimIndent()
        val compiled = Compiler.compile("main.luch", source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled).llvmIr
        for (profile in FirmwareProfile.entries) {
            val result = FirmwareBuilder.build(ir, profile, runtime, configured)
            assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
        }
    }

    @Test fun `copy helpers resolve at link time`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val originalRuntime = Path.of("runtime")
        val runtime = temp.resolve("copy runtime")
        Files.createDirectory(runtime)
        for (name in listOf("startup.c", "vectors.S", "flash.ld", "qemu.ld")) {
            Files.copy(originalRuntime.resolve(name), runtime.resolve(name))
        }
        val ir = """
            declare ptr @__aeabi_memcpy(ptr, ptr, i32)
            declare ptr @__aeabi_memcpy4(ptr, ptr, i32)
            declare ptr @__aeabi_memcpy8(ptr, ptr, i32)
            declare ptr @__aeabi_memmove(ptr, ptr, i32)
            declare ptr @__aeabi_memmove4(ptr, ptr, i32)
            declare ptr @__aeabi_memmove8(ptr, ptr, i32)
            define void @luch_main() {
              %a = alloca [64 x i8]
              %b = alloca [64 x i8]
              %ap = getelementptr [64 x i8], ptr %a, i32 0, i32 0
              %bp = getelementptr [64 x i8], ptr %b, i32 0, i32 0
              call ptr @__aeabi_memcpy(ptr %ap, ptr %bp, i32 64)
              call ptr @__aeabi_memcpy4(ptr %ap, ptr %bp, i32 64)
              call ptr @__aeabi_memcpy8(ptr %ap, ptr %bp, i32 64)
              call ptr @__aeabi_memmove(ptr %ap, ptr %bp, i32 64)
              call ptr @__aeabi_memmove4(ptr %ap, ptr %bp, i32 64)
              call ptr @__aeabi_memmove8(ptr %ap, ptr %bp, i32 64)
              ret void
            }
        """.trimIndent()
        for (profile in FirmwareProfile.entries) {
            val result = FirmwareBuilder.build(ir, profile, runtime, configured)
            assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
        }
    }

    @Test fun `LLVM links Cortex M4 firmware with dynamic signed and unsigned division`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val originalRuntime = Path.of("runtime")
        val runtime = temp.resolve("runtime with spaces")
        Files.createDirectory(runtime)
        for (name in listOf("startup.c", "vectors.S", "flash.ld", "qemu.ld"))
            Files.copy(originalRuntime.resolve(name), runtime.resolve(name))
        val source = """
            fn signed(a: i32, b: i32) -> i32 { return a / b + a % b; }
            fn unsigned(a: u32, b: u32) -> u32 { return a / b + a % b; }
            fn main() { let x: i32 = signed(-8, 3); let y: u32 = unsigned(7u32, 3u32); }
        """.trimIndent()
        val compiled = Compiler.compile("main.luch", source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled).llvmIr
        for (profile in FirmwareProfile.entries) {
            val result = FirmwareBuilder.build(ir, profile, runtime, configured)
            val image = assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
            val elf = ByteBuffer.wrap(image.elf).order(ByteOrder.LITTLE_ENDIAN)
            val bin = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(1, image.elf[4].toInt(), "ELF32")
            assertEquals(1, image.elf[5].toInt(), "little endian")
            assertEquals(40, elf.getShort(18).toInt(), "EM_ARM")
            val expectedStack = if (profile == FirmwareProfile.FLASH) 0x20030000 else 0x20020000
            assertEquals(expectedStack, bin.getInt(0))
            assertEquals(1, bin.getInt(4) and 1, "Thumb entry")
            assertEquals(bin.getInt(4), elf.getInt(24), "same ELF/BIN entry")
            val mainSymbolOffset = assertNoUndefinedSymbolsAndRetainedDebug(image.elf)
            val corrupted = image.elf.copyOf()
            corrupted[mainSymbolOffset + 14] = 0
            corrupted[mainSymbolOffset + 15] = 0
            assertTrue(FirmwareBuilder.validateSymbols(corrupted)?.contains("Undefined ELF symbol") == true)
        }
    }

    private fun assertNoUndefinedSymbolsAndRetainedDebug(bytes: ByteArray): Int {
        val elf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val table = elf.getInt(32)
        val entrySize = elf.getShort(46).toInt() and 0xffff
        val entryCount = elf.getShort(48).toInt() and 0xffff
        val namesIndex = elf.getShort(50).toInt() and 0xffff
        fun section(index: Int): Int = table + index * entrySize
        fun string(base: Int, offset: Int): String {
            val begin = base + offset
            var end = begin
            while (bytes[end].toInt() != 0) end++
            return String(bytes, begin, end - begin, Charsets.UTF_8)
        }
        val sectionStrings = elf.getInt(section(namesIndex) + 16)
        val sectionNames = (0 until entryCount).map { string(sectionStrings, elf.getInt(section(it))) }.toSet()
        assertTrue(sectionNames.containsAll(listOf(".debug_info", ".debug_line", ".debug_frame")), "DWARF must be retained")
        val symtab = (0 until entryCount).map(::section).single { elf.getInt(it + 4) == 2 }
        val stringTableIndex = elf.getInt(symtab + 24)
        val symbolStrings = elf.getInt(section(stringTableIndex) + 16)
        val symbols = elf.getInt(symtab + 16)
        val count = elf.getInt(symtab + 20) / elf.getInt(symtab + 36)
        val symbolNames = mutableSetOf<String>()
        var mainSymbolOffset = -1
        for (index in 1 until count) {
            val symbol = symbols + index * elf.getInt(symtab + 36)
            val name = string(symbolStrings, elf.getInt(symbol))
            assertTrue((elf.getShort(symbol + 14).toInt() and 0xffff) != 0, "Undefined symbol: $name")
            if (name == "luch_main") mainSymbolOffset = symbol
            symbolNames.add(name)
        }
        assertTrue(symbolNames.containsAll(listOf("Reset_Handler", "luch_main")), "Debuggable symbols must be retained")
        assertTrue("__aeabi_unwind_cpp_pr0" !in symbolNames)
        return mainSymbolOffset
    }

    @Test fun `bad IR fails without creating output artifacts`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val result = FirmwareBuilder.build("this is not LLVM IR", FirmwareProfile.FLASH, Path.of("runtime"), configured)
        val failure = assertInstanceOf(FirmwareResult.Failure::class.java, result)
        assertEquals(FirmwarePhase.PROGRAM, failure.phase)
        assertEquals(FirmwareError.TOOL_FAILED, failure.code)
    }

    @Test fun `unresolved runtime dependencies fail the link`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val ir = """
            declare void @missing_runtime_helper()
            define void @luch_main() {
              call void @missing_runtime_helper()
              ret void
            }
        """.trimIndent()
        val result = FirmwareBuilder.build(ir, FirmwareProfile.FLASH, Path.of("runtime"), configured)
        val failure = assertInstanceOf(FirmwareResult.Failure::class.java, result)
        assertEquals(FirmwarePhase.LINK, failure.phase)
        assertEquals(FirmwareError.TOOL_FAILED, failure.code)
        assertTrue(failure.message.contains("missing_runtime_helper"))
    }

    @Test fun `binary with invalid initial stack pointer is rejected`() {
        val configured = System.getenv("LUCH_LLVM_BIN")?.let(Path::of)
        assumeTrue(llvm23Available(configured), "LLVM 23.1 tools not available; set LUCH_LLVM_BIN")
        val runtime = temp.resolve("wrong stack runtime")
        Files.createDirectory(runtime)
        for (name in listOf("startup.c", "vectors.S", "flash.ld"))
            Files.copy(Path.of("runtime").resolve(name), runtime.resolve(name))
        val linker = runtime.resolve("flash.ld")
        val script = Files.readString(linker)
        val updated = script.replace("_estack = ORIGIN(RAM) + LENGTH(RAM);", "_estack = ORIGIN(RAM) + LENGTH(RAM) - 8;")
        check(updated != script)
        Files.writeString(linker, updated)
        val compiled = assertInstanceOf(CompileResult.Success::class.java,
            Compiler.compile("main.luch", "fn main() {}".toByteArray()))
        val result = FirmwareBuilder.build(compiled.llvmIr, FirmwareProfile.FLASH, runtime, configured)
        val failure = assertInstanceOf(FirmwareResult.Failure::class.java, result)
        assertEquals(FirmwarePhase.OUTPUT, failure.phase)
        assertEquals(FirmwareError.INVALID_IMAGE, failure.code)
        assertTrue(failure.message.contains("stack"))
    }

    private fun llvm23Available(directory: Path?): Boolean = runCatching {
        val suffix = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) ".exe" else ""
        listOf("clang", "ld.lld", "llvm-objcopy").all { name ->
            val executable = directory?.resolve(name + suffix)?.toString() ?: name
            val process = ProcessBuilder(executable, "--version").redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor() == 0 && Regex("\\b23\\.1(?:\\.\\d+)?\\b").containsMatchIn(output)
        }
    }.getOrDefault(false)
}
