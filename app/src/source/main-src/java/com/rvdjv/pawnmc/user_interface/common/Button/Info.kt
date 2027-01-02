package com.rvdjv.pawnmc.user_interface.common.Button

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig

private val LocalButtonInfoController =
    staticCompositionLocalOf<ButtonInfoController?> { null }

@Composable
internal fun ButtonInfoHost(
    context: Context,
    language: ContentConfig.AppLanguage,
    content: @Composable () -> Unit
) {
    val localizer = remember(context) { AppLocalization.shared(context) }
    val controller = remember(context, localizer) {
        ButtonInfoController(context, localizer, language)
    }
    CompositionLocalProvider(LocalButtonInfoController provides controller) {
        content()
    }
}

@Composable
internal fun buttonInfoAction(
    id: String,
    label: String = id.replace('-', ' ').replaceFirstChar(Char::uppercase),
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
 * Tapping a wrapped button no longer opens the old explanation dialog ("What it
 * does / Why use it / Note" plus Continue / Don't notify / Close): the action runs
 * immediately and the only feedback is a short toast carrying the button's title,
 * still localized, e.g. tapping the editor button shows "Editor". The action
 * never waits and nothing blocks the tap.
 *
 * Suppression moved entirely to the marker: while
 * `Documents/PawnMC/._DISABLE_BUTTON_INFO` exists, no toast is shown at all. That
 * marker is what the Developer Portal `disnotify` command toggles, so its shifted
 * meaning is simply "no button-info toasts until the marker is removed".
 */
private class ButtonInfoController(
    private val context: Context,
    private val localizer: AppLocalization,
    private val language: ContentConfig.AppLanguage
) {
    companion object {
        @Volatile
        private var currentToast: Toast? = null
    }

    fun onClick(id: String, label: String, action: () -> Unit) {
        // Run the real action first: the toast is commentary, never a gate.
        action()
        if (AppStorage.disnotifyMarker(context)?.isFile == true) return
        // The title comes from the localization table keyed by the button id, with
        // the caller-supplied label as default, so the toast reads the same word
        // the interface shows on the button itself.
        val title = localizer.get("button.info.title.$id", language, label)
        currentToast?.cancel()
        currentToast = Toast.makeText(context, title, Toast.LENGTH_SHORT).also { it.show() }
    }
}
