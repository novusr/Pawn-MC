package com.pocketsamp.server

import com.pocketsamp.server.configuration._DirectoryManager
import java.io.File

/**
 * Creates the `_disnotify` marker inside `Documents/PawnMC`.
 *
 * The marker is shared with the PawnMC host app: when it exists, both apps
 * suppress their button-help notification dialogs.
 */
object DisnotifyBridge {

    /** True when the marker now exists (created here or already present). */
    fun createMarker(): Boolean {
        val marker = File(_DirectoryManager.getDocumentsPawnMcDir(), "_disnotify")
        return runCatching {
            marker.parentFile?.isDirectory == true || marker.parentFile?.mkdirs() == true
        }.map { marker.isFile || marker.createNewFile() }.getOrDefault(false)
    }

    /** True while the marker exists. */
    fun isSuppressed(): Boolean =
        File(_DirectoryManager.getDocumentsPawnMcDir(), "_disnotify").isFile
}
