package luch.frontend

import luch.semantics.SourceSpan
import java.nio.file.Path

/** Source coordinates and names for one compilation, including imports and in-memory input. */
internal class DebugSources(
    val rootFile: String,
    private val sourceMaps: Map<String, SourceMap>,
    private val displayNames: Map<String, String>,
    val pointerBits: Int,
    private val debugRoot: Path? = System.getenv("LUCH_DEBUG_ROOT")
        ?.takeIf { it.isNotBlank() }?.let { Path.of(it).toAbsolutePath().normalize() },
) {
    fun position(span: SourceSpan): Pair<Int, Int> = sourceMaps.getValue(span.file).lineColumn(span.start)

    fun debugPath(filename: String): Path {
        val path = Path.of(filename).toAbsolutePath().normalize()
        return if (debugRoot != null && path.startsWith(debugRoot)) debugRoot.relativize(path) else path
    }

    fun sourceName(linkage: String): String = displayNames[linkage]?.substringAfterLast('.') ?: linkage
}
