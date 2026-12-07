import java.nio.file.Files;
import java.nio.file.Path;
import luch.firmware.FirmwareBuilder;
import luch.firmware.FirmwareProfile;
import luch.firmware.FirmwareResult;

// Feed the annotated fixture to the same builder as the production CLI.
class BuildControl {
    public static void main(String[] args) throws Exception {
        var result = FirmwareBuilder.INSTANCE.build(Files.readString(Path.of(args[0])),
                FirmwareProfile.QEMU, Path.of(args[1]), Path.of(args[2]));
        if (!(result instanceof FirmwareResult.Success image)) {
            throw new IllegalStateException(result.toString());
        }
        Files.write(Path.of(args[3], "control.elf"), image.getElf());
        Files.write(Path.of(args[3], "control.bin"), image.getBinary());
    }
}
