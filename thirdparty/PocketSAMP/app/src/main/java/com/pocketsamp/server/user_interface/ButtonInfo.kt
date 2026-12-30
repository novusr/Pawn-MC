package com.pocketsamp.server.user_interface

import android.widget.Toast
import com.pocketsamp.server.components.Disnotify.DisnotifyBridge
import com.pocketsamp.server.Locales

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

private val LocalButtonInfoController =
    staticCompositionLocalOf<ButtonInfoController?> { null }

@Composable
internal fun PocketButtonInfoHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val controller = remember(context) { ButtonInfoController(context) }
    CompositionLocalProvider(LocalButtonInfoController provides controller) {
        content()
    }
}

@Composable
internal fun pocketButtonInfoAction(
    id: String,
    label: String,
    action: () -> Unit
): () -> Unit {
    val controller = LocalButtonInfoController.current
    return remember(controller, id, label, action) {
        { controller?.onClick(id, label, action) ?: action() }
    }
}

/**
 * Button info, reduced to a toast.
 *
 * Tapping a wrapped button runs the action immediately and shows a short toast
 * carrying the button's title, e.g. tapping Upload file shows "Unggah file".
 * While the shared `Documents/PawnMC/._DISABLE_BUTTON_INFO` marker exists, no
 * toast is shown at all.
 */
private class ButtonInfoController(private val context: android.content.Context) {
    fun onClick(id: String, label: String, action: () -> Unit) {
        action()
        if (DisnotifyBridge.isSuppressed()) return
        Toast.makeText(
            context,
            Locales.text(Locales.current, "button.info.title.$id").takeIf { it != "button.info.title.$id" } ?: label,
            Toast.LENGTH_SHORT
        ).show()
    }
}
