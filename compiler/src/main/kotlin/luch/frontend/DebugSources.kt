package luch.frontend

import luch.semantics.SourceSpan

/** Source coordinates and names for one compilation, including imports and in-memory input. */
internal class DebugSources(
    val rootFile: String,
    private val sourceMaps: Map<String, SourceMap>,
    private val displayNames: Map<String, String>,
    val pointerBits: Int,
) {
    fun position(span: SourceSpan): Pair<Int, Int> = sourceMaps.getValue(span.file).lineColumn(span.start)

    fun sourceName(linkage: String): String = displayNames[linkage]?.substringAfterLast('.') ?: linkage
}
