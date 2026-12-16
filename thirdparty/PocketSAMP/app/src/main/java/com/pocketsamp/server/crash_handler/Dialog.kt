package com.pocketsamp.server.crash_handler

import android.content.Intent
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.pocketsamp.server.MainActivity
import com.pocketsamp.server.user_interface.screens._CrashInfo
import com.pocketsamp.server.user_interface.theme.PocketSAMPTheme
import com.pocketsamp.server.user_interface.theme.ServerThemeColors

class CrashDialog : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val crashId = intent.getStringExtra(Handler.EXTRA_CRASH_ID)

        setContent {
            PocketSAMPTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ServerThemeColors.bg
                ) {
                    _CrashInfo(
                        initialCrashId = crashId,
                        isCrashDialog = true,
                        onRestartApp = { restartApp() }
                    )
                }
            }
        }
    }

    /** Restarts the whole app in a clean task and kills the current process so nothing of the crashed session lingers. */
    private fun restartApp() {
        // Drop the crash-report cache so the relaunched process starts with a fresh,
        // empty crash list instead of re-showing the same fatal report.
        try {
            com.pocketsamp.server.crash_handler.Manager.clearAllCrashes(this)
        } catch (ignored: Exception) {
            // Best effort: the relaunch still proceeds even if the cache cannot be cleared.
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
        finish()
        Process.killProcess(Process.myPid())
    }
}
