package com.rvdjv.pawnmc.user_interface.editor.syntax

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_syntax.ServerConfig
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.Language
import java.io.File

/** Maps an open file to the language (highlighting + completion) the editor should use. */
object CodeLanguages {

    /** Extensions that get the Pawn syntax highlighter and Pawn completion. */
    val PAWN_EXTENSIONS: Set<String> = setOf("pawn", "pwn", "p", "inc")

    /** True when [file] is an SA-MP configuration rather than a Pawn script. */
    fun isServerConfig(file: File?): Boolean =
        file?.extension?.lowercase() in ServerConfig.EXTENSIONS

    /** True for a bare path, so callers without a [File] can use the same rule. */
    fun isServerConfig(path: String?): Boolean = isServerConfig(path?.let(::File))

    /** True when [file] gets the Pawn syntax highlighter. */
    fun isPawnSource(file: File?): Boolean =
        file?.extension?.lowercase() in PAWN_EXTENSIONS

    /** True for a bare path variant of [isPawnSource]. */
    fun isPawnSource(path: String?): Boolean = isPawnSource(path?.let(::File))

    /**
     * The language for [file].
     *
     * Syntax highlighting is applied only to the Pawn source types (`.pawn`, `.pwn`,
     * `.p`, `.inc`) and to `.cfg` (which gets the SA-MP server-config vocabulary). Any
     * other file (`.sql`, `.html`, `.log`, `.json`, `.txt`, ...) gets no highlighter
     * at all so the config/Pawn words never leak into them.
     */
    fun forFile(
        file: File?,
        appLanguage: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN
    ): Language = when {
        isServerConfig(file) -> ServerConfigLanguage(appLanguage)
        isPawnSource(file) -> CodeLanguage(appLanguage)
        else -> EmptyLanguage()
    }
}