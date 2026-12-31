package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Per-file compile result marks shown in the Workspace panel file list.
 *
 * The compiler prints `path(line) : error 10: ...` / `path(line) : warning 203: ...`
 * lines. After a compile finishes the workspace panel paints the offending file
 * reddish for an error and green for a warning; a clean compile (no diagnostic
 * lines) resets every mark.
 *
 * Pure JVM code so the parsing can be unit tested without the editor.
 */
internal object CompileFileMarks {

    enum class Mark { ERROR, WARNING }

    /**
     * One diagnostic line of the compiler: `file(line) : error ...` / `: warning ...`,
     * also accepting the `fatal error` and `user error` shapes.
     */
    private val DIAGNOSTIC_LINE = Regex(
        """^\s*(.+?)\(\s*\d+\s*\)\s*:\s*(fatal\s+error|user\s+error|error|warning|fatal)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Maps each file path that appears in [output] to its worst diagnostic mark.
     * A file with both an error and a warning is an [Mark.ERROR] (error dominates).
     * An [output] with no diagnostic line yields an empty map (all marks reset).
     */
    fun classify(output: String): Map<String, Mark> {
        val marks = linkedMapOf<String, Mark>()
        for (line in output.lineSequence()) {
            val match = DIAGNOSTIC_LINE.find(line) ?: continue
            val path = match.groupValues[1].trim().trim('"', '\'')
            if (path.isBlank()) continue
            val kind = match.groupValues[2].lowercase()
            val mark = if (kind == "warning") Mark.WARNING else Mark.ERROR
            val previous = marks[path]
            if (previous == null || mark == Mark.ERROR) marks[path] = mark
        }
        return marks
    }

    /**
     * The mark for [path]: an exact hit first, then a hit whose normalized path ends
     * with the normalized [path] tail (the compiler may print an absolute path while
     * the panel hands the path exactly as the workspace stores it).
     */
    fun markFor(marks: Map<String, Mark>, path: String): Mark? {
        marks[path]?.let { return it }
        val normalized = normalize(path)
        marks.entries.firstOrNull { normalize(it.key) == normalized }?.let { return it.value }
        return null
    }

    private fun normalize(path: String): String =
        path.replace('\\', '/').trim().removePrefix("/storage/emulated/0")
}