package com.rvdjv.pawnmc.apps_data.data_compiler

import android.content.Context
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File

/**
 * Post-compile bracket scan for unclosed-bracket colour runs.
 *
 * Runs only when the Explain Output option is enabled, right after the main explainer
 * pass. It looks at **opened editors only** ([OpenedEditors]): files that are not open
 * in a tab are never touched, and the scan never forces a file open in the editor.
 *
 * One compile checks one file: the first opened editor whose path is not yet listed in
 * the "already commented" store (`explainer_checked.json`, [ExplainerCheckedStore]) is
 * scanned with [BracketRunScanner]. When it has an unclosed-bracket run, the hint
 * entries are recorded for the run's lines and the file is added to the store. The next
 * compile skips the listed files and checks the next opened editor, and so on. When
 * none of the opened editors shows a single-colour run, the store is cleared so the
 * cycle can start over.
 *
 * The scan is skipped when the syntax highlighter is disabled (`_noSyntaxH`): the
 * colour-run check relies on its bracket-depth colouring.
 */
object CompileBracketScan {

    private val SOURCE_EXTENSIONS = setOf("pwn", "pawn", "p")

    /** One scan run: the file that was commented and the run that was found. */
    data class Hit(val path: String, val openLine: Int, val endLine: Int)

    /**
     * Scans the opened editors ([openedFiles]) and records hints for at most one file.
     *
     * @return the [Hit] for the file that was commented, or null when nothing was found
     *         (or the scan is disabled / no file is open).
     */
    fun run(
        context: Context?,
        openedFiles: List<File> = OpenedEditors.files(),
        language: ContentConfig.AppLanguage
    ): Hit? {
        val currentContext = context ?: return null
        val config = ContentConfig.getInstanceOrNull()
        val explainOn = config?.let { it.n_explain_output || it.n_explain_auto } ?: false
        if (!explainOn) return null
        if (!com.rvdjv.pawnmc.user_interface.editor.syntax.SyntaxHighlightState
                .shouldRunColorIntegrityChecks(currentContext)
        ) return null

        val valid = openedFiles
            .filter { it.isFile && it.extension.lowercase() in SOURCE_EXTENSIONS }
            .distinctBy { it.absolutePath }
        if (valid.isEmpty()) return null

        val commented = ExplainerCheckedStore.checkedPaths(context)
        val candidates = valid.filter { it.absolutePath.replace('\\', '/') !in commented }
        if (candidates.isEmpty()) {
            // Every opened editor was already commented: reset the marker store so the
            // next compile can look again.
            clearCommented(context)
            return null
        }

        for (file in candidates) {
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            val runs = BracketRunScanner.scan(text)
            if (runs.isEmpty()) continue
            val fileLines = text.split('\n')
            val entries = mutableListOf<DiagnosticsStore.Entry>()
            for (run in runs) {
                val explainer = bracketExplainerText(language, run.bracket, run.openLine)
                if (runAlreadyExplained(run, fileLines)) continue
                for (line in run.openLine..run.endLine) {
                    entries += DiagnosticsStore.Entry(
                        line = line,
                        code = "unclosed",
                        kind = "error",
                        message = "Unclosed ${run.bracket} since line ${run.openLine}",
                        explainer = explainer,
                        at = System.currentTimeMillis()
                    )
                }
            }
            if (entries.isNotEmpty()) {
                runCatching { DiagnosticsStore.addEntries(context, file.absolutePath, entries) }
                    .onFailure { android.util.Log.e("BracketScan", "Failed to record bracket hints", it) }
            }
            // The file is now a "commented" file: record its path so later compiles
            // skip it and check the other opened editors.
            val updated = (commented + file.absolutePath.replace('\\', '/')).distinct()
            ExplainerCheckedStore.replace(
                context,
                updated.map { path -> ExplainerCheckedStore.Entry(File(path).name, path) }
            )
            return Hit(file.absolutePath, runs.first().openLine, runs.first().endLine)
        }

        // No opened editor has a single-colour run: clear the store again.
        clearCommented(context)
        return null
    }

    private fun clearCommented(context: Context?) {
        ExplainerCheckedStore.replace(context, emptyList())
    }

    /**
     * True when [run] must be left alone: one of its lines already has a comment (the
     * explainer hint the editor prints, or any comment the user wrote).
     *
     * Such a line needs neither a hint again nor a forced replacement.
     */
    internal fun runAlreadyExplained(
        run: BracketRunScanner.Run,
        fileLines: List<String>
    ): Boolean = (run.openLine..run.endLine).any { line ->
        val text = fileLines.getOrNull(line - 1) ?: return@any false
        ExplainHints.hasComment(text)
    }

    /** Localized unclosed-bracket hint, carrying the standard `<<error>>` marker. */
    fun bracketExplainerText(language: ContentConfig.AppLanguage, bracket: Char, openLine: Int): String =
        when (language) {
            ContentConfig.AppLanguage.ID ->
                "<<error>> Kurung '${bracket}' di baris $openLine belum ditutup; tambahkan penutupnya."
            ContentConfig.AppLanguage.ES ->
                "<<error>> El '${bracket}' de la linea $openLine no se cerro; agrega su cierre."
            ContentConfig.AppLanguage.RU ->
                "<<error>> Skobka '${bracket}' v stroke $openLine ne zakryta; dobavte zakryvayushchuyu."
            ContentConfig.AppLanguage.TL ->
                "<<error>> Hindi sarado ang '${bracket}' sa linya $openLine; idagdag ang pang-sara."
            ContentConfig.AppLanguage.EN ->
                "<<error>> The '${bracket}' on line $openLine is never closed; add the closing bracket."
        }
}