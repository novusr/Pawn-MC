package com.rvdjv.pawnmc.user_interface.editor.xedapi

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Completion popup bullet icon, drawn by us instead of sora's auto drawer.
 *
 * Sora's default icon names each item kind with the first letter of its
 * [io.github.rosemoe.sora.lang.completion.CompletionItemKind] name and tints it
 * per kind, which made the bullets read as random letters (an `F` for every
 * function) in a rainbow of tints.
 *
 * This drawer replaces both:
 *  - the letter becomes a Roman-numeral rank: `I` for functions, `II` for
 *    callbacks, and `III` for everything else (the cap is three strokes), so the
 *    rows no longer carry an arbitrary letter;
 *  - the numeral is drawn as strokes, not text: a sans-serif capital I is just a
 *    plain bar, so each stroke is a vertical bar topped and tailed by two short
 *    horizontal crossbars - the serif look the previous build drew by handing the
 *    glyph to a font the device rendered as a bare standard `i`;
 *  - the colour is fixed: the circle is a vertical two-tone, orange on the left
 *    half and red on the right half, the same on every row in every theme.
 */
internal class CompletionBulletIcon(
    private val strokes: String,
    private val leftColor: Int,
    private val rightColor: Int
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    // Stroke paints, not text: the numeral is geometry (bars + crossbars), so no
    // font can turn it back into a lowercase letter on some device.
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bounds = Rect()
    // Float-precision scratch rect for drawRoundRect, which takes a RectF (the
    // int-based `bounds` is only the Drawable's frame, reported by the host).
    private val strokeRect = RectF()

    override fun draw(canvas: Canvas) {
        if (strokes.isEmpty()) return
        val rect = bounds.takeIf { !it.isEmpty } ?: copyBounds().also { bounds.set(it) }
        val size = min(rect.width(), rect.height()).toFloat()
        if (size <= 0f) return
        val cx = rect.exactCenterX()
        val cy = rect.exactCenterY()
        val radius = size / 2f

        // Left half: orange. Right half: red. One clip each, so the seam sits
        // exactly on the vertical centre line (the "split at |" look).
        val seam = cx
        canvas.save()
        canvas.clipRect(cx - radius, cy - radius, seam, cy + radius)
        fillPaint.color = leftColor
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(seam, cy - radius, cx + radius, cy + radius)
        fillPaint.color = rightColor
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.restore()

        // Roman numeral as strokes: each stroke is a sans-serif capital I - a
        // vertical bar with two horizontal crossbars (top and bottom serifs),
        // centred, white ink so it reads on both halves. Strokes are packed
        // side by side across the middle so II and III stay one glyph-width wide.
        barPaint.color = WHITE
        val strokeCount = strokes.length.coerceIn(1, 3)
        val strokeBarWidth = size * 0.09f
        val strokeCrossWidth = size * 0.30f
        val numeralHeight = size * 0.46f
        val numeralTop = cy - numeralHeight / 2f
        val numeralBottom = cy + numeralHeight / 2f
        val crossThickness = size * 0.075f
        val gap = size * 0.06f
        val totalWidth = strokeCount * strokeCrossWidth + (strokeCount - 1) * gap
        var strokeLeft = cx - totalWidth / 2f
        repeat(strokeCount) {
            val strokeCentre = strokeLeft + strokeCrossWidth / 2f
            // The spine: one vertical bar, sans-serif core.
            strokeRect.set(
                strokeCentre - strokeBarWidth / 2f,
                numeralTop,
                strokeCentre + strokeBarWidth / 2f,
                numeralBottom
            )
            canvas.drawRoundRect(strokeRect, strokeBarWidth / 2f, strokeBarWidth / 2f, barPaint)
            // The two horizontal crossbars: the serifs that make it read as "I".
            strokeRect.set(
                strokeCentre - strokeCrossWidth / 2f,
                numeralTop,
                strokeCentre + strokeCrossWidth / 2f,
                numeralTop + crossThickness
            )
            canvas.drawRoundRect(strokeRect, crossThickness / 2f, crossThickness / 2f, barPaint)
            strokeRect.set(
                strokeCentre - strokeCrossWidth / 2f,
                numeralBottom - crossThickness,
                strokeCentre + strokeCrossWidth / 2f,
                numeralBottom
            )
            canvas.drawRoundRect(strokeRect, crossThickness / 2f, crossThickness / 2f, barPaint)
            strokeLeft += strokeCrossWidth + gap
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        barPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        barPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
