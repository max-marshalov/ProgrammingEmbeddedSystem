package luch

import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

/** Заменяет пару артефактов только после сборки и подготовки обоих файлов. */
internal object ArtifactPublisher {
    private val defaultPermissions = PosixFilePermissions.fromString("rw-r--r--")

    fun publishIr(output: Path, ir: String) {
        val target = output.toAbsolutePath().normalize()
        if (Files.isSymbolicLink(target) || (Files.exists(target) && !Files.isRegularFile(target)))
            throw IOException("Output is not a regular file: $target")
        val permissions = permissionsFor(target)
        val temporary = Files.createTempFile(target.parent, ".luch-output-", ".tmp")
        try {
            Files.writeString(temporary, ir)
            applyPermissions(temporary, permissions)
            move(temporary, target)
        } finally {
            try { Files.deleteIfExists(temporary) } catch (_: IOException) { /* Не скрывать ошибку записи. */ }
        }
    }

    fun publish(elf: Path, binary: Path, elfBytes: ByteArray, binaryBytes: ByteArray) {
        val targets = listOf(elf.toAbsolutePath().normalize(), binary.toAbsolutePath().normalize())
        require(targets[0] != targets[1])
        val data = listOf(elfBytes, binaryBytes)
        val staged = mutableListOf<Path>()
        val backups = mutableMapOf<Path, Path>()
        val published = mutableListOf<Path>()
        val retainBackups = mutableSetOf<Path>()
        try {
            for ((index, target) in targets.withIndex()) {
                if (Files.isSymbolicLink(target) || (Files.exists(target) && !Files.isRegularFile(target)))
                    throw IOException("Output is not a regular file: $target")
                val parent = target.parent ?: throw IOException("Output has no parent directory: $target")
                val permissions = permissionsFor(target)
                val temporary = Files.createTempFile(parent, ".luch-output-", ".tmp")
                staged.add(temporary)
                Files.write(temporary, data[index])
                applyPermissions(temporary, permissions)
                if (Files.exists(target)) {
                    val backup = Files.createTempFile(parent, ".luch-backup-", ".tmp")
                    backups[target] = backup
                    Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                }
            }
            for ((index, target) in targets.withIndex()) {
                move(staged[index], target)
                published.add(target)
            }
        } catch (failure: IOException) {
            for (target in published.asReversed()) {
                try {
                    val backup = backups[target]
                    if (backup == null) Files.deleteIfExists(target) else move(backup, target)
                } catch (rollback: IOException) {
                    backups[target]?.let { retainBackups.add(it) }
                    failure.addSuppressed(rollback)
                }
            }
            throw failure
        } finally {
            for (file in staged + backups.values.filterNot { it in retainBackups }) {
                try { Files.deleteIfExists(file) } catch (_: IOException) { /* Не скрывать ошибку сборки. */ }
            }
        }
    }

    private fun permissionsFor(target: Path) =
        if (Files.exists(target) && supportsPosix(target)) Files.getPosixFilePermissions(target) else defaultPermissions

    private fun applyPermissions(path: Path, permissions: Set<PosixFilePermission>) {
        if (supportsPosix(path)) Files.setPosixFilePermissions(path, permissions)
    }

    private fun supportsPosix(path: Path) = path.fileSystem.supportedFileAttributeViews().contains("posix")

    private fun move(source: Path, destination: Path) {
        try {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
