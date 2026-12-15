package com.rvdjv.pawnmc.user_interface.common.Button

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig

private data class ButtonHelp(
    val id: String,
    val label: String,
    val action: () -> Unit
)

private object ButtonInfoSession {
    val acknowledged = mutableSetOf<String>()
}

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
    controller.language = language
    CompositionLocalProvider(LocalButtonInfoController provides controller) {
        content()
    }
    controller.Dialog()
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

private class ButtonInfoController(
    private val context: Context,
    private val localizer: AppLocalization,
    language: ContentConfig.AppLanguage
) {
    var language by mutableStateOf(language)
    private var pending by mutableStateOf<ButtonHelp?>(null)

    fun onClick(id: String, label: String, action: () -> Unit) {
        val disabled = AppStorage.disnotifyMarker(context)?.isFile == true
        if (disabled || id in ButtonInfoSession.acknowledged) {
            action()
        } else {
            pending = ButtonHelp(id, label, action)
        }
    }

    @Composable
    fun Dialog() {
        val help = pending ?: return
        // Full-width "Don't notify" rendered above the action row. It used to live
        // inside the text slot as a plain button, where its small touch target (and
        // the text slot's own gesture handling) made taps land only sometimes; a
        // fillMaxWidth surface below the content always receives the pointer.
        val details = localizer.get(
            "button.info.action.${help.id}",
            language,
            localizer.get("button.info.generic.details", language, "")
        ).replace("{action}", help.label).split('\n', limit = 3)
        val information = details.getOrNull(0).orEmpty().ifBlank { help.label }
        val benefit = details.getOrNull(1).orEmpty()
        val disclaimer = details.getOrNull(2).orEmpty()

        AlertDialog(
            onDismissRequest = {
                ButtonInfoSession.acknowledged += help.id
                pending = null
            },
            // No title: the action id (e.g. "main.header.expand") is developer
            // vocabulary, not user-facing copy, so the dialog opens straight on the
            // three info sections and the compact layout below absorbs the space the
            // title used to take.
            text = {
                androidx.compose.foundation.layout.Column {
                    InfoSection(
                        localizer.get("button.info.information.label", language, "What it does"),
                        information
                    )
                    InfoSection(
                        localizer.get("button.info.benefit.label", language, "Why use it"),
                        benefit
                    )
                    InfoSection(
                        localizer.get("button.info.disclaimer.label", language, "Note"),
                        disclaimer
                    )
                    // Full-width "stop notifying" action. Idempotent: it only creates
                    // the `Documents/PawnMC/._DISABLE_BUTTON_INFO` marker, never
                    // toggles it off, so the tap always means the same thing.
                    Button(
                        onClick = {
                            val marker = AppStorage.disnotifyMarker(context)
                            val created = runCatching {
                                marker != null && (marker.isFile || marker.createNewFile())
                            }.getOrDefault(false)
                            if (created) {
                                ButtonInfoSession.acknowledged.clear()
                                pending = null
                            } else {
                                // The marker lives in shared storage, so without the
                                // all-files grant it cannot be created. Say so instead of
                                // failing silently.
                                android.widget.Toast.makeText(
                                    context,
                                    localizer.get(
                                        "button.info.permission.required",
                                        language,
                                        "Grant storage permission first"
                                    ),
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            // A wide, tall target: taps used to land only sometimes
                            // when the button was a small inline control in the text
                            // slot of the dialog.
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(localizer.get("button.info.disable_notifications", language, "Don't notify"))
                    }
                    // Full-width "Continue" directly below "Don't notify", styled the
                    // same and sharing the same tap target, so the two stacked actions
                    // read as one pair.
                    Button(
                        onClick = {
                            ButtonInfoSession.acknowledged += help.id
                            pending = null
                            help.action()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(localizer.get("button.info.continue", language, "Continue"))
                    }
                }
            },
            // Required by the `text` overload of AlertDialog, but intentionally empty:
            // both actions ("Don't notify" and "Continue") are rendered stacked inside
            // the text column above, and Close was dropped, so this slot stays blank.
            confirmButton = {},
            // The Close button was dropped together with the title: dismissing is
            // still available via the system back gesture / tap outside, and every
            // meaningful choice is represented by the stacked actions.
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.76f)
        )
    }

    @Composable
    private fun InfoSection(label: String, value: String) {
        if (value.isBlank()) return
        androidx.compose.foundation.layout.Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
    }
}
