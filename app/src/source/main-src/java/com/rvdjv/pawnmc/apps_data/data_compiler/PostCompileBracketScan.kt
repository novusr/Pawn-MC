package com.rvdjv.pawnmc.apps_data.data_compiler

import android.content.Context
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File

/**
 * Post-compile pass for unclosed-bracket colour runs (the "cause2" hint).
 *
 * Runs only when the Explain Output option is enabled. Walks the files of the
 * workspace panel (`.pwn`, `.pawn`, `.p`) that were not checked by the previous
 * compile, scans each for a [BracketRunScanner.Run], and for every run adds an
 * explainer entry covering the run's lines (the opening line plus the following
 * lines) to `injector_data.json` (same store as the main `**{{COMPILER}}` hints, keyed
 * `kind = "cause2"`). The checked list is written to `explainer_checked.json` so
 * the next compile checks the next batch of files instead.
 *
 * Returns the first file that got a cause2 hint so the caller can open it.
 */
object PostCompileBracketScan {

    private val SOURCE_EXTENSIONS = setOf("pwn", "pawn", "p")

    data class Hit(val path: String, val openLine: Int, val endLine: Int)

    /**
     * Scans [files] (the workspace documents) and records cause2 hints.
     *
     * @return the first [Hit] found, or null when no file has a run.
     */
    fun run(context: Context?, files: List<File>, language: ContentConfig.AppLanguage): Hit? {
        val config = context?.let { ContentConfig.getInstanceOrNull() }
        val explainOn = config?.let { it.n_explain_output || it.n_explain_auto } ?: false
        if (!explainOn) return null
        // The colour-run scan relies on the syntax highlighter's bracket-depth colouring:
        // with `_noSyntaxH` active no span is painted, so the check is skipped instead of
        // treating plain text as a damaged colour run.
        if (context != null &&
            !com.rvdjv.pawnmc.user_interface.editor.syntax.SyntaxHighlightState
                .shouldRunColorIntegrityChecks(context)
        ) return null
        val checked = ExplainerCheckedStore.checkedPaths(context)
        val fresh = files.filter { file ->
            file.isFile && file.extension.lowercase() in SOURCE_EXTENSIONS &&
                file.absolutePath.replace('\\', '/') !in checked
        }
        if (fresh.isEmpty()) return null
        var firstHit: Hit? = null
        val newChecked = mutableListOf<ExplainerCheckedStore.Entry>()
        for (file in fresh) {
            newChecked += ExplainerCheckedStore.Entry(file.name, file.absolutePath.replace('\\', '/'))
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            val runs = BracketRunScanner.scan(text)
            if (runs.isEmpty()) continue
            val fileLines = text.split('\n')
            val existing = runCatching {
                DiagnosticsStore.load(DiagnosticsStore.fileFor(context))[DiagnosticsStore.keyOf(file.absolutePath)]
            }.getOrNull().orEmpty()
            val entries = mutableListOf<DiagnosticsStore.Entry>()
            for (run in runs) {
                val explainer = cause2Text(language, run.bracket, run.openLine)
                // The run (or its hint line) was already edited by the explainer system:
                // the cause2 hint is already on that line (printed in the file or recorded
                // in the store). Do not add it again and do not force-open the file.
                val alreadyExplained = runAlreadyExplained(run, fileLines, existing, explainer)
                if (alreadyExplained) continue
                for (line in run.openLine..run.endLine) {
                    entries += DiagnosticsStore.Entry(
                        line = line,
                        code = "cause2",
                        kind = "cause2",
                        message = "Unclosed ${run.bracket} since line ${run.openLine}",
                        explainer = explainer,
                        at = System.currentTimeMillis()
                    )
                }
            }
            if (entries.isNotEmpty()) {
                runCatching { DiagnosticsStore.addEntries(context, file.absolutePath, entries) }
                    .onFailure { android.util.Log.e("BracketScan", "Failed to record cause2 hints", it) }
            }
            val firstNew = runs.firstOrNull { run ->
                val explainer = cause2Text(language, run.bracket, run.openLine)
                !runAlreadyExplained(run, fileLines, existing, explainer)
            }
            if (firstHit == null && firstNew != null) {
                firstHit = Hit(file.absolutePath, firstNew.openLine, firstNew.endLine)
            }
        }
        ExplainerCheckedStore.replace(context, newChecked)
        return firstHit
    }

    /**
     * True when [run] already carries its cause2 explainer: a line of the run in the
     * file text contains the explainer comment (the `//// ...` hint the editor prints)
     * or the diagnostics store already holds a cause2 entry on one of the run's lines.
     *
     * Such a run was already edited by the explainer system, so the scan neither adds
     * the hint again nor opens the file automatically.
     */
    internal fun runAlreadyExplained(
        run: BracketRunScanner.Run,
        fileLines: List<String>,
        existing: List<DiagnosticsStore.Entry>,
        explainer: String
    ): Boolean {
        val hasExplainerText = (run.openLine..run.endLine).any { line ->
            val text = fileLines.getOrNull(line - 1) ?: return@any false
            text.contains(explainer) || text.contains("[cause2]") ||
                text.contains("**{{COMPILER}}")
        }
        if (hasExplainerText) return true
        return existing.any { it.kind == "cause2" && it.line in run.openLine..run.endLine }
    }

    /** Localized cause2 text: `[cause2] ...`. */
    fun cause2Text(language: ContentConfig.AppLanguage, bracket: Char, openLine: Int): String = when (language) {
        ContentConfig.AppLanguage.ID ->
            "[cause2] Kurung '${bracket}' di baris $openLine belum ditutup; tambahkan penutupnya."
        ContentConfig.AppLanguage.ES ->
            "[cause2] El '${bracket}' de la linea $openLine no se cerro; agrega su cierre."
        ContentConfig.AppLanguage.RU ->
            "[cause2] Skobka '${bracket}' v stroke $openLine ne zakryta; dobavte zakryvayushchuyu."
        ContentConfig.AppLanguage.TL ->
            "[cause2] Hindi sarado ang '${bracket}' sa linya $openLine; idagdag ang pang-sara."
        ContentConfig.AppLanguage.EN ->
            "[cause2] The '${bracket}' on line $openLine is never closed; add the closing bracket."
    }
}
