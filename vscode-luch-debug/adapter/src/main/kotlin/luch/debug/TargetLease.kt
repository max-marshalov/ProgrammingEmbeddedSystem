package luch.debug

import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest

/** Kernel file locks are released if the JVM exits, including abnormal exits.
 * The small lock files remain so two contenders always refer to the same inode. */
internal class TargetLease private constructor(private val files: List<FileChannel>) : AutoCloseable {
    override fun close() = files.forEach { it.close() }

    companion object {
        fun acquire(serverAddress: String, targetId: String): TargetLease {
            val host = serverAddress.substringBeforeLast(':').lowercase()
            val port = serverAddress.substringAfterLast(':')
            val local = host in setOf("localhost", "127.0.0.1", "[::1]")
            val keys = mutableListOf("endpoint/${if (local) "loopback" else host}/$port")
            if (targetId.isNotBlank()) keys.add("target/$targetId")
            val directory = Path.of(System.getProperty("java.io.tmpdir"), "luch-debug-leases")
            Files.createDirectories(directory)
            val files = mutableListOf<FileChannel>()
            try {
                for (key in keys) {
                    val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
                    val name = java.util.HexFormat.of().formatHex(hash)
                    val file = FileChannel.open(directory.resolve(name), CREATE, WRITE)
                    files.add(file)
                    val lock = try { file.tryLock() } catch (_: OverlappingFileLockException) { null }
                    check(lock != null) { "A Luch session already owns $key" }
                }
                return TargetLease(files)
            } catch (e: Exception) {
                files.forEach { it.close() }
                throw e
            }
        }
    }
}
