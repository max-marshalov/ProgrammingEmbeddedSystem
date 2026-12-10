import java.nio.file.Files
import java.nio.file.Path
import luch.firmware.FirmwareBuilder
import luch.firmware.FirmwareProfile
import luch.firmware.FirmwareResult

fun main(args: Array<String>) {
    val (ir, runtime, llvm, output) = args.map { Path.of(it) }
    val image = FirmwareBuilder.build(Files.readString(ir), FirmwareProfile.QEMU, runtime, llvm)
    check(image is FirmwareResult.Success) { image.toString() }
    Files.write(output.resolve("control.elf"), image.elf)
    Files.write(output.resolve("control.bin"), image.binary)
}
