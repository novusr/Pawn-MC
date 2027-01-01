package com.rvdjv.pawnmc.apps_data.data_compiler

import java.io.File

/**
 * Process-wide snapshot of the files currently open as editor tabs.
 *
 * The editor (workspace tabs and the standalone single file) publishes the list on
 * every change; the post-compile CompileBracketScan picks its candidate from here, so
 * only files the user actually has open are ever examined - files sitting in a
 * workspace folder but never opened are never touched.
 */
internal object OpenedEditors {

    @Volatile
    private var snapshot: List<File> = emptyList()

    /** Replaces the current open-editor list with [files]. */
    fun publish(files: List<File>) {
        snapshot = files.filter { it.path.isNotBlank() }.distinctBy { it.absolutePath }
    }

    /** Files currently open in the editor, in the order they were published. */
    fun files(): List<File> = snapshot
}