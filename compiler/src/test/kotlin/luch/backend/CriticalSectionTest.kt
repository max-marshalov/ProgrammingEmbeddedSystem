package luch.backend

import luch.CompileResult
import luch.Compiler
import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class CriticalSectionTest {
    @TempDir lateinit var temp: Path

    private fun compile(source: String): String = assertInstanceOf(
        CompileResult.Success::class.java, Compiler.compile("main.luch", source.toByteArray()), source,
    ).llvmIr

    @Test fun `critical is a scoped statement with optional semicolon`() {
        compile("""
            fn f() {
                let n: u32 = 1;
                @critical { let n: u32 = 2; @critical { let inner: u32 = n; }; }
                let again: u32 = n;
            }
        """.trimIndent())
        for (source in listOf(
            "@critical {}",
            "fn f() { let x: u32 = @critical {}; }",
            "fn f() { @critical(); }",
            "fn f() { @critical { let x: u32 = 1; } let y: u32 = x; }",
            "fn f() { @critical { @irq_save(); } }",
            "fn f() { @critical { @irq_restore(0u32); } }",
        )) {
            assertInstanceOf(CompileResult.Failure::class.java, Compiler.compile("main.luch", source.toByteArray()), source)
        }
    }

    @Test fun `returns restore nested sections in reverse order after evaluating the value`() {
        val ir = compile("""
            fn value() -> u32 { return 7u32; }
            fn f() -> u32 { @critical { @critical { return value(); } } }
        """.trimIndent())
        val body = ir.substringAfter("@luch_f(").substringBefore("\n}")
        val masks = Regex("(?m)^\\s*(%\\w+) = call i32 asm sideeffect \\\"mrs")
            .findAll(body).map { it.groupValues[1] }.toList()
        assertEquals(2, masks.size, body)
        val value = body.indexOf("call i32 @luch_value()")
        val inner = body.indexOf("msr primask, \$0\", \"r,~{memory}\"(i32 ${masks[1]})")
        val outer = body.indexOf("msr primask, \$0\", \"r,~{memory}\"(i32 ${masks[0]})")
        val returned = body.indexOf("ret i32")
        assertTrue(value >= 0 && inner > value && outer > inner && returned > outer, body)
    }

    @Test fun `loop exits restore only sections that the branch leaves`() {
        val ir = compile("""
            fn inner_loop() { @critical { while true { break; } } }
            fn outer_loop() { while true { @critical { break; } } }
            fn mixed() { @critical { while true { @critical { break; } } } }
            fn outer_continue() { while true { @critical { continue; } } }
        """.trimIndent())
        fun body(name: String) = ir.substringAfter("@luch_$name(").substringBefore("\n}")
        val inner = body("inner_loop")
        val outer = body("outer_loop")
        val mixed = body("mixed")
        val continuing = body("outer_continue")
        fun restores(text: String) = Regex("msr primask").findAll(text).map { it.range.first }.toList()
        assertEquals(1, restores(inner).size, inner)
        assertTrue(inner.indexOf("br label %while_end") < restores(inner).single(), inner)
        assertEquals(1, restores(outer).size, outer)
        assertTrue(restores(outer).single() < outer.indexOf("br label %while_end"), outer)
        assertEquals(2, restores(mixed).size, mixed)
        val breakBranch = mixed.indexOf("br label %while_end")
        assertTrue(restores(mixed)[0] < breakBranch && restores(mixed)[1] > breakBranch, mixed)
        assertEquals(1, restores(continuing).size, continuing)
        val continueBranch = continuing.lastIndexOf("br label %while_cond")
        assertTrue(restores(continuing).single() < continueBranch, continuing)
    }

    @Test fun `ARM optimization retains interrupt masking instructions and compiler barriers`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val input = temp.resolve("critical.ll")
        Files.writeString(input, compile("""
            fn f(a: u32) -> u32 {
                let value: u32 = @read_volatile_u32(a);
                @critical { @write_volatile_u32(a, value + 1u32); }
                return @read_volatile_u32(a);
            }
        """.trimIndent()))
        val clang = executable(checkNotNull(llvm), "clang")
        for (level in listOf("-O0", "-O2", "-Os")) {
            val optimized = temp.resolve("critical${level.substring(1)}.ll")
            val result = command(clang, "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb", level,
                "-S", "-emit-llvm", "-x", "ir", input.toString(), "-o", optimized.toString())
            assertEquals(0, result.first, result.second)
            val ir = Files.readString(optimized).lowercase()
            val enter = ir.indexOf("cpsid")
            val exit = ir.indexOf("msr primask")
            assertTrue(enter >= 0 && exit > enter, ir)
            assertTrue(ir.substringBefore("cpsid").contains("mrs"), ir)
            assertTrue(Regex("~\\{memory}").findAll(ir).count() >= 2, ir)
            val assembly = temp.resolve("critical${level.substring(1)}.s")
            val assembled = command(clang, "--target=armv7em-none-eabihf", "-mcpu=cortex-m4", "-mthumb", level,
                "-S", "-x", "ir", input.toString(), "-o", assembly.toString())
            assertEquals(0, assembled.first, assembled.second)
            val arm = Files.readString(assembly).lowercase()
            assertTrue(Regex("\\bmrs\\b").containsMatchIn(arm), arm)
            assertTrue(Regex("\\bcpsid\\b").containsMatchIn(arm), arm)
            assertTrue(Regex("\\bmsr\\b").containsMatchIn(arm), arm)
        }
    }

    @Test fun `optimization reloads ordinary static across critical boundaries`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        val input = temp.resolve("static.ll")
        val output = temp.resolve("static-optimized.ll")
        Files.writeString(input, compile("""
            static shared: u32 = 0u32;
            fn set(x: u32) { shared = x; }
            fn f() -> u32 {
                let before: u32 = shared;
                @critical { let inside: u32 = shared; shared = inside + before; }
                return shared;
            }
        """.trimIndent()))
        val result = command(executable(checkNotNull(llvm), "clang"), "-O2", "-S", "-emit-llvm", "-x", "ir",
            input.toString(), "-o", output.toString())
        assertEquals(0, result.first, result.second)
        val body = Files.readString(output).substringAfter("@luch_f(").substringBefore("\n}")
        val before = body.indexOf("load i32, ptr @luch.static.shared")
        val enter = body.indexOf("cpsid")
        val inside = body.indexOf("load i32, ptr @luch.static.shared", before + 1)
        val exit = body.indexOf("msr primask")
        val after = body.indexOf("load i32, ptr @luch.static.shared", inside + 1)
        assertTrue(before >= 0 && enter > before && inside > enter && exit > inside && after > exit, body)
    }

    @Test fun `QEMU restores masks across nested sections loops and return`() {
        val source = """
            // These two functions are replaced by test-only C helpers after compilation.
            fn probe() -> u32 { return 0u32; }
            fn disable() {}
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            fn returned() -> u32 { @critical { @critical { return probe(); } } }
            fn main() {
                if probe() != 0u32 { fail(); }
                @critical {
                    if probe() != 1u32 { fail(); }
                    @critical { if probe() != 1u32 { fail(); } }
                    if probe() != 1u32 { fail(); }
                    let i: u32 = 0;
                    while i < 3u32 {
                        i = i + 1u32;
                        if i == 1u32 { continue; }
                        break;
                    }
                    if probe() != 1u32 { fail(); }
                }
                if probe() != 0u32 { fail(); }
                if returned() != 1u32 { fail(); }
                if probe() != 0u32 { fail(); }
                let j: u32 = 0;
                while j < 3u32 {
                    j = j + 1u32;
                    @critical { @critical { if j == 1u32 { continue; } break; } }
                }
                if j != 2u32 { fail(); }
                if probe() != 0u32 { fail(); }
                disable();
                @critical { if probe() != 1u32 { fail(); } }
                if probe() != 1u32 { fail(); }
            }
        """.trimIndent()
        runQemuWithProbe(source)
    }

    @Test fun `QEMU for exits restore only departed masks before step and preserve return`() {
        val source = """
            fn probe() -> u32 { return 0u32; }
            fn disable() {}
            fn fail() { let zero: i32 = 0; let x: i32 = 1 / zero; }
            static steps: u32 = 0u32;
            static expected: u32 = 0u32;
            fn advance() {
                if probe() != expected { fail(); }
                steps = steps + 1u32;
            }
            fn returned() -> u32 {
                for (;;advance()) { @critical { @critical { return probe(); } } }
            }
            fn main() {
                // continue покидает две секции до исполнения step; break не исполняет step.
                for (steps = 0u32; steps < 4u32; advance()) {
                    @critical { @critical {
                        if probe() != 1u32 { fail(); }
                        if steps < 2u32 { continue; }
                        break;
                    } }
                }
                if steps != 2u32 || probe() != 0u32 { fail(); }
                // Цикл внутри секции не восстанавливает внешнюю маску при continue/break.
                expected = 1u32;
                @critical {
                    for (steps = 0u32; steps < 3u32; advance()) {
                        @critical { if steps < 2u32 { continue; } break; }
                    }
                    if probe() != 1u32 || steps != 2u32 { fail(); }
                }
                if probe() != 0u32 { fail(); }
                expected = 0u32;
                steps = 0u32;
                if returned() != 1u32 || probe() != 0u32 || steps != 0u32 { fail(); }
                let sum: u32 = 0u32;
                for (let i: u32 = 0u32; i < 3u32; i = i + 1u32) {
                    for (let j: u32 = 0u32; j < 4u32; j = j + 1u32) {
                        if j == 1u32 { continue; }
                        if j == 3u32 { break; }
                        sum = sum + 1u32;
                    }
                }
                if sum != 6u32 { fail(); }
                disable();
                expected = 1u32;
                for (steps = 0u32; steps < 2u32; advance()) { @critical { continue; } }
                if steps != 2u32 || probe() != 1u32 { fail(); }
            }
        """.trimIndent()
        compile(source)
        runQemuWithProbe(source)
    }

    private fun runQemuWithProbe(source: String) {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        assumeTrue(!qemu.isNullOrBlank(), "Set LUCH_QEMU to QEMU")
        var ir = compile(source)
        for ((name, result) in listOf("probe" to "i32", "disable" to "void")) {
            val definition = Regex("(?ms)^define $result @luch_$name\\(\\) \\{.*?^}\\s*")
            assertEquals(1, definition.findAll(ir).count(), "Test helper $name definition missing")
            ir = definition.replace(ir, "declare $result @luch_$name()\n\n")
        }
        val runtime = temp.resolve("runtime")
        Files.createDirectories(runtime)
        for (name in listOf("vectors.S", "qemu.ld")) Files.copy(Path.of("runtime", name), runtime.resolve(name))
        val startup = Files.readString(Path.of("runtime", "startup.c")) + """

            uint32_t luch_probe(void) {
                uint32_t mask;
                __asm__ volatile ("mrs %0, primask" : "=r" (mask) :: "memory");
                return mask;
            }
            void luch_disable(void) { __asm__ volatile ("cpsid i" ::: "memory"); }
        """.trimIndent()
        Files.writeString(runtime.resolve("startup.c"), startup)
        val built = FirmwareBuilder.build(ir, FirmwareProfile.QEMU, runtime, Path.of(checkNotNull(llvm)))
        val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
        val elf = temp.resolve("critical.elf")
        val binary = temp.resolve("critical.bin")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val result = command("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2", "--error", "0")
        assertEquals(0, result.first, result.second)
    }

    private fun executable(path: String, name: String): String = Path.of(path).resolve(
        name + if (System.getProperty("os.name").startsWith("Windows", true)) ".exe" else ""
    ).toString()

    private fun command(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "Command timed out: ${args[0]}" }
        return process.exitValue() to process.inputStream.bufferedReader().readText()
    }
}
