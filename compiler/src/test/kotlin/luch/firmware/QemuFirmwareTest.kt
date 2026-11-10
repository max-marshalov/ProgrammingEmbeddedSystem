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

class QemuFirmwareTest {
    @TempDir lateinit var temp: Path

    @Test fun `QEMU executes compiled programs through normal return and language error`() {
        val llvm = System.getenv("LUCH_LLVM_BIN")
        val qemu = System.getenv("LUCH_QEMU")
        assumeTrue(!llvm.isNullOrBlank() && !qemu.isNullOrBlank(), "Set LUCH_LLVM_BIN and LUCH_QEMU")
        val cases = listOf(
            Triple("fn f(n: i32) -> i32 { if n <= 1 { return 1; } return n * f(n - 1); } " +
                "fn main() { let n: i32 = f(6); if n != 720 { let z: i32 = 0; let x: i32 = 1 / z; } }", "2", null),
            Triple("fn main() { let z: i32 = 0; let x: i32 = 1 / z; }", "4", "1")
        )
        for ((index, case) in cases.withIndex()) {
            val compiled = assertInstanceOf(CompileResult.Success::class.java,
                Compiler.compileProgram("main.luch", case.first.toByteArray()))
            val built = FirmwareBuilder.build(compiled.llvmIr, FirmwareProfile.QEMU, Path.of("runtime"), Path.of(checkNotNull(llvm)))
            val image = assertInstanceOf(FirmwareResult.Success::class.java, built, built.toString())
            val elf = temp.resolve("$index.elf")
            val binary = temp.resolve("$index.bin")
            Files.write(elf, image.elf)
            Files.write(binary, image.binary)
            val args = mutableListOf("python", "runtime/tests/qemu_probe.py", "--qemu", checkNotNull(qemu),
                "--elf", elf.toString(), "--bin", binary.toString(), "--state", case.second)
            case.third?.let { args.addAll(listOf("--error", it)) }
            val process = ProcessBuilder(args).redirectErrorStream(true).start()
            check(process.waitFor(30, TimeUnit.SECONDS)) { "QEMU test timed out" }
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.exitValue(), output)
        }
    }
}
