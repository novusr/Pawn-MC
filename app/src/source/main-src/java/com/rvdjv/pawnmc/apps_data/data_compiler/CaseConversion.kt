package com.rvdjv.pawnmc.apps_data.data_compiler

import java.io.File

/** Case-insensitive file lookup used by the Inspector and editor tab recovery. */
object CaseConversion {
    /** Finds a file inside [dir] whose name matches [name] ignoring case. */
    fun findFileIgnoreCase(dir: File, name: String): File? =
        dir.walkTopDown().firstOrNull { it.isFile && it.name.equals(name, ignoreCase = true) }
}
