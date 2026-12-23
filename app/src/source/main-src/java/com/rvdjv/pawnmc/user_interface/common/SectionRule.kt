package com.rvdjv.pawnmc.user_interface.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/**
 * A thin full-width rule that separates a title from the content below it.
 *
 * Matches the rule drawn under a level-1 markdown heading in the Developer Portal docs:
 * 1.dp tall, primary colour at 35% alpha, rounded ends. Shared so the Developer Portal
 * header, the Star minigame panel and the notification/help dialogs all draw the same
 * line under their title.
 */
@Composable
internal fun SectionRule(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
) {
    Spacer(Modifier.height(4.dp))
    Surface(
        color = color,
        shape = RoundedCornerShape(1.dp),
        modifier = modifier.fillMaxWidth().height(1.dp)
    ) {}
}

/** A title followed by the shared [SectionRule], for dialog headers and panels. */
@Composable
internal fun TitledHeader(
    title: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier) {
        Text(text = title, style = style, color = color)
        SectionRule()
    }
}
