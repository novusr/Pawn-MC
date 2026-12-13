package com.pocketsamp.server.user_interface

import com.pocketsamp.server.DisnotifyBridge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketsamp.server.Locales
import com.pocketsamp.server.user_interface.theme.ServerThemeColors

private data class PendingButtonInfo(
    val id: String,
    val label: String,
    val action: () -> Unit
)

private val LocalButtonInfoController =
    staticCompositionLocalOf<ButtonInfoController?> { null }

private object ButtonInfoSession {
    val acknowledged = mutableSetOf<String>()
}

@Composable
internal fun PocketButtonInfoHost(content: @Composable () -> Unit) {
    val controller = remember { ButtonInfoController() }
    CompositionLocalProvider(LocalButtonInfoController provides controller) {
        content()
    }
    controller.Dialog()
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

private class ButtonInfoController {
    private var pending by mutableStateOf<PendingButtonInfo?>(null)

    fun onClick(id: String, label: String, action: () -> Unit) {
        if (DisnotifyBridge.isSuppressed() || id in ButtonInfoSession.acknowledged) {
            action()
        } else {
            pending = PendingButtonInfo(id, label, action)
        }
    }

    @Composable
    fun Dialog() {
        val info = pending ?: return
        val lang = Locales.current
        val actionLabel = Locales.text(lang, "button.info.action")
            .replace("{action}", info.label)

        AlertDialog(
            onDismissRequest = {
                ButtonInfoSession.acknowledged += info.id
                pending = null
            },
            title = {
                Text(
                    text = Locales.text(lang, "Hey!"),
                    color = ServerThemeColors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoSection(Locales.text(lang, "button.info.what"), actionLabel)
                    InfoSection(
                        Locales.text(lang, "button.info.benefit"),
                        Locales.text(lang, "button.info.benefit.generic")
                    )
                    InfoSection(
                        Locales.text(lang, "button.info.note"),
                        Locales.text(lang, "button.info.note.generic")
                    )
                    // Full-width "Don't notify" below the content: as a small inline
                    // button its taps used to land only sometimes, so it gets a wide,
                    // tall target the pointer always reaches.
                    Button(
                        onClick = {
                            runCatching {
                                com.pocketsamp.server.DisnotifyBridge.createMarker()
                            }.onSuccess { created ->
                                if (created) {
                                    ButtonInfoSession.acknowledged.clear()
                                    pending = null
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ServerThemeColors.surface,
                            contentColor = ServerThemeColors.accent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(Locales.text(lang, "button.info.disable_notifications"))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        ButtonInfoSession.acknowledged += info.id
                        pending = null
                        info.action()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServerThemeColors.accent,
                        contentColor = ServerThemeColors.bg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    Text(Locales.text(lang, "button.info.continue"))
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        ButtonInfoSession.acknowledged += info.id
                        pending = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ServerThemeColors.surface,
                        contentColor = ServerThemeColors.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(Locales.text(lang, "button.info.close"))
                }
            },
            containerColor = ServerThemeColors.card.copy(alpha = 0.76f)
        )
    }

    @Composable
    private fun InfoSection(label: String, body: String) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = ServerThemeColors.accent
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = ServerThemeColors.textPrimary
            )
        }
    }
}
