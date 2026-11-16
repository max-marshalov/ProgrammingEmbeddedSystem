package luch.firmware

import luch.CompileResult
import luch.Compiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** The ISR is generated from Luch; assembly only controls and checks the interrupted thread. */
class LanguageInterruptContextTest {
    @TempDir lateinit var temp: Path

    @Test fun `generated ISR preserves interrupted registers stack and floating point context`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        Files.writeString(temp.resolve("stdlib.luch"), "pub enum Irq { SysTick = 15 };\n")
        val source = """
            import stdlib;
            fn twice(value: float) -> float { return value * 2.0; }
            #[isr(stdlib.Irq::SysTick)]
            fn tick() {
                let result: float = twice(3.0);
                if result == 6.0 { @write_volatile_u32(0x2001F008, 1); }
            }
            fn main() {}
        """.trimIndent()
        val compiled = Compiler.compileProgram(temp.resolve("main.luch").toString(), source.toByteArray())
        val ir = assertInstanceOf(CompileResult.Success::class.java, compiled, compiled.toString()).llvmIr
        check(ir.contains("define void @__luch_irq_15()"))
        val entry = "define void @luch_main()"
        check(ir.contains(entry))
        val program = harness() + ir.replace(entry, "define void @luch_unused_main()")
        run(program, Path.of(checkNotNull(llvm)), checkNotNull(qemu), "good", "2", null)

        // Deliberate corruption by test-only inline asm: the harness must reject it.
        val anchor = "define void @__luch_irq_15() {\nentry:\n"
        check(program.contains(anchor))
        val broken = program.replace(anchor, anchor + "  call void asm sideeffect \"mov.w r4, #0\", \"\"()\n")
        run(broken, Path.of(llvm), qemu, "broken", "4", "61")
    }

    private fun harness(): String = buildString {
        fun asm(line: String) { append("module asm \"").append(line).append("\"\n") }
        asm(".syntax unified")
        asm(".thumb")
        asm(".fpu fpv4-sp-d16")
        asm(".global luch_main")
        asm(".type luch_main,%function")
        asm(".thumb_func")
        asm("luch_main:")
        // Preserve the C caller's callee-saved registers and maintain 8-byte alignment.
        asm("push.w {r4-r11, lr}")
        asm("sub sp, #4")
        asm("vpush {s16-s31}")
        asm("ldr r0, =0x2001f000")
        asm("mov r1, sp")
        asm("str r1, [r0]")
        asm("str lr, [r0, #4]")
        asm("movs r1, #0")
        asm("str r1, [r0, #8]")
        asm("ldr r1, =1000000")
        asm("str r1, [r0, #12]")
        // Touch the FPU before the exception so the extended/lazy frame is exercised.
        for (index in 0..31) {
            asm("ldr r0, =${0x3f800000L + index}")
            asm("vmov s$index, r0")
        }
        for (register in 4..11) asm("mov.w r$register, #${0x40 + register}")
        asm("mov.w r2, #34")
        asm("mov.w r3, #51")
        asm("mov.w r12, #18")
        asm("ldr r0, =0xe000ed04")
        asm("ldr r1, =0x04000000")
        asm("str r1, [r0]")
        asm("dsb")
        asm("isb")
        asm(".Lwait:")
        asm("ldr r0, =0x2001f000")
        asm("ldr r1, [r0, #8]")
        asm("cmp r1, #1")
        asm("beq .Lcheck")
        asm("ldr r1, [r0, #12]")
        asm("subs r1, #1")
        asm("str r1, [r0, #12]")
        asm("bne .Lwait")
        asm("b .Ltimeout")
        asm(".Lcheck:")
        for ((register, value) in listOf(2 to 34, 3 to 51, 12 to 18) + (4..11).map { it to 0x40 + it }) {
            asm("cmp.w r$register, #$value")
            asm("bne .Lcore_bad")
        }
        asm("ldr r0, =0x2001f000")
        asm("ldr r1, [r0]")
        asm("mov r0, sp")
        asm("cmp r0, r1")
        asm("bne .Lstack_bad")
        asm("ldr r0, =0x2001f000")
        asm("ldr r1, [r0, #4]")
        asm("cmp lr, r1")
        asm("bne .Lstack_bad")
        for (index in 0..31) {
            asm("vmov r0, s$index")
            asm("ldr r1, =${0x3f800000L + index}")
            asm("cmp r0, r1")
            asm("bne .Lfloat_bad")
        }
        asm("vpop {s16-s31}")
        asm("add sp, #4")
        asm("pop.w {r4-r11, pc}")
        asm(".Lcore_bad:")
        asm("movs r0, #61")
        asm("b __luch_runtime_error")
        asm(".Lfloat_bad:")
        asm("movs r0, #62")
        asm("b __luch_runtime_error")
        asm(".Lstack_bad:")
        asm("movs r0, #63")
        asm("b __luch_runtime_error")
        asm(".Ltimeout:")
        asm("movs r0, #64")
        asm("b __luch_runtime_error")
        asm(".ltorg")
    }

    private fun run(ir: String, llvm: Path, qemu: String, name: String, state: String, error: String?) {
        val result = FirmwareBuilder.build(ir, FirmwareProfile.QEMU, Path.of("runtime"), llvm)
        val image = assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
        val elf = temp.resolve("$name.elf")
        val binary = temp.resolve("$name.bin")
        val log = temp.resolve("$name.log")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val args = mutableListOf("python", "runtime/tests/qemu_probe.py", "--qemu", qemu,
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", state)
        error?.let { args.addAll(listOf("--error", it)) }
        val process = ProcessBuilder(args).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("ISR context test timed out")
        }
        assertEquals(0, process.exitValue(), Files.readString(log))
    }
}
