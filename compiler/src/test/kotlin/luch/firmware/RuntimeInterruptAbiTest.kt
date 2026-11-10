package luch.firmware

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** Tests the runtime ABI with test-only ARM assembly, not Luch language ISR syntax. */
class RuntimeInterruptAbiTest {
    @TempDir lateinit var temp: Path

    private val ir = """
        @irq_seen = global i32 0
        @irq_return = global i32 0
        declare void @__luch_runtime_error(i32) noreturn

        ; Deliberately capture the hardware-provided LR before any compiler prologue.
        module asm ".syntax unified"
        module asm ".thumb"
        module asm ".global __luch_irq_15"
        module asm ".type __luch_irq_15,%function"
        module asm ".thumb_func"
        module asm "__luch_irq_15:"
        module asm "mov r0, lr"
        module asm "ldr r1, =irq_return"
        module asm "str r0, [r1]"
        module asm "ldr r1, =irq_seen"
        module asm "movs r0, #1"
        module asm "str r0, [r1]"
        module asm "bx lr"

        define void @__luch_irq_56() {
          ret void
        }
        define void @__luch_irq_95() {
          ret void
        }
        define void @__luch_irq_106() {
          ret void
        }

        define void @luch_main() {
        entry:
          ; SCB ICSR.PENDSTSET: raise SysTick while running in Thread mode.
          store volatile i32 67108864, ptr inttoptr (i32 3758157060 to ptr)
          br label %wait
        wait:
          %iteration = phi i32 [ 0, %entry ], [ %next, %retry ]
          %seen = load volatile i32, ptr @irq_seen
          %hit = icmp eq i32 %seen, 1
          br i1 %hit, label %check, label %retry
        retry:
          %next = add i32 %iteration, 1
          %timeout = icmp eq i32 %next, 1000000
          br i1 %timeout, label %fail, label %wait
        check:
          %return = load volatile i32, ptr @irq_return
          ; Thread mode, MSP, basic (non-floating-point) frame in this test.
          %correct = icmp eq i32 %return, -7
          br i1 %correct, label %done, label %fail
        fail:
          call void @__luch_runtime_error(i32 23)
          unreachable
        done:
          ret void
        }
    """.trimIndent()

    @Test fun `strong runtime handlers replace only selected weak vectors`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        assumeTrue(!llvm.isNullOrBlank(), "Set LUCH_LLVM_BIN to LLVM 23.1")
        for (profile in FirmwareProfile.entries) {
            val image = build(profile, Path.of(checkNotNull(llvm)))
            val vector = ByteBuffer.wrap(image.binary).order(ByteOrder.LITTLE_ENDIAN)
            val default = vector.getInt(2 * 4)
            val systick = vector.getInt(15 * 4)
            val exti = vector.getInt(56 * 4)
            assertNotEquals(default, systick, "${profile.name} SysTick strong handler retained")
            assertNotEquals(default, exti, "${profile.name} external strong handler retained")
            assertNotEquals(systick, exti, "distinct handlers must not alias")
            assertEquals(1, systick and 1, "SysTick Thumb bit")
            assertEquals(1, exti and 1, "external handler Thumb bit")
            assertEquals(default, vector.getInt(57 * 4), "unassigned vector uses default")
            assertEquals(0, vector.getInt(95 * 4), "reserved IRQ 79 remains zero")
            assertEquals(default, vector.getInt(3 * 4), "HardFault remains owned by runtime")
            if (profile == FirmwareProfile.FLASH) {
                val finalHandler = vector.getInt(106 * 4)
                assertNotEquals(default, finalHandler, "F427 final vector IRQ 90 overrides weak handler")
                assertEquals(1, finalHandler and 1, "F427 final handler Thumb bit")
            }
        }
    }

    @Test fun `QEMU exception returns to the interrupted thread using EXC RETURN`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val image = build(FirmwareProfile.QEMU, Path.of(checkNotNull(llvm)))
        val elf = temp.resolve("irq.elf")
        val binary = temp.resolve("irq.bin")
        val log = temp.resolve("qemu.log")
        Files.write(elf, image.elf)
        Files.write(binary, image.binary)
        val process = ProcessBuilder("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
            "--elf", elf.toString(), "--bin", binary.toString(), "--state", "2")
            .redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("Runtime IRQ ABI test timed out")
        }
        assertEquals(0, process.exitValue(), Files.readString(log))
    }

    private fun build(profile: FirmwareProfile, llvm: Path): FirmwareResult.Success {
        val result = FirmwareBuilder.build(ir, profile, Path.of("runtime"), llvm)
        return assertInstanceOf(FirmwareResult.Success::class.java, result, result.toString())
    }
}
