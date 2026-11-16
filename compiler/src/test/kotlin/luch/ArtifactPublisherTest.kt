package luch

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions

class ArtifactPublisherTest {
    @TempDir lateinit var temp: Path

    @Test fun `publishes new IR with 0644 permissions`() {
        assumeTrue(posix())
        val output = temp.resolve("output.ll")
        ArtifactPublisher.publishIr(output, "define void @luch_main() {}")
        assertPermissions(output, "rw-r--r--")
    }

    @Test fun `preserves permissions of an existing IR target`() {
        assumeTrue(posix())
        val output = temp.resolve("output.ll")
        Files.writeString(output, "old")
        Files.setPosixFilePermissions(output, PosixFilePermissions.fromString("rw-r-----"))
        ArtifactPublisher.publishIr(output, "new")
        assertPermissions(output, "rw-r-----")
    }

    @Test fun `publishes a new pair with 0644 permissions`() {
        assumeTrue(posix())
        val elf = temp.resolve("output.elf")
        val binary = temp.resolve("output.bin")
        ArtifactPublisher.publish(elf, binary, byteArrayOf(1), byteArrayOf(2))
        assertPermissions(elf, "rw-r--r--")
        assertPermissions(binary, "rw-r--r--")
    }

    @Test fun `preserves pair target permissions`() {
        assumeTrue(posix())
        val elf = temp.resolve("output.elf")
        val binary = temp.resolve("output.bin")
        Files.write(elf, byteArrayOf(3))
        Files.write(binary, byteArrayOf(4))
        Files.setPosixFilePermissions(elf, PosixFilePermissions.fromString("rw-r-----"))
        Files.setPosixFilePermissions(binary, PosixFilePermissions.fromString("rw-r-----"))
        ArtifactPublisher.publish(elf, binary, byteArrayOf(1), byteArrayOf(2))
        assertPermissions(elf, "rw-r-----")
        assertPermissions(binary, "rw-r-----")
    }

    private fun assertPermissions(path: Path, expected: String) {
        val actual = PosixFilePermissions.toString(Files.getPosixFilePermissions(path))
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual)
    }

    private fun posix(): Boolean = FileSystems.getDefault().supportedFileAttributeViews().contains("posix")
}
