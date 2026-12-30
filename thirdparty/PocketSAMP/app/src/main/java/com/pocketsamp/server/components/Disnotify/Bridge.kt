package com.pocketsamp.server.components.Disnotify

import com.pocketsamp.server.configuration._DirectoryManager
import java.io.File

/**
 * Creates the `._DISABLE_BUTTON_INFO` marker inside `Documents/PawnMC`.
 *
 * The marker is shared with the PawnMC host app: when it exists, both apps
 * suppress their button-help notification dialogs.
 */
object DisnotifyBridge {

    /** True when the marker now exists (created here or already present). */
    fun createMarker(): Boolean {
        val marker = File(_DirectoryManager.getDocumentsPawnMcDir(), "._DISABLE_BUTTON_INFO")
        return runCatching {
            marker.parentFile?.isDirectory == true || marker.parentFile?.mkdirs() == true
        }.map { marker.isFile || marker.createNewFile() }.getOrDefault(false)
    }

    /** True while the marker exists. */
    fun isSuppressed(): Boolean =
        File(_DirectoryManager.getDocumentsPawnMcDir(), "._DISABLE_BUTTON_INFO").isFile
}
