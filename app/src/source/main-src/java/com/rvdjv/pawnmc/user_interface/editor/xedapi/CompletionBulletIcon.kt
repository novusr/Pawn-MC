package com.rvdjv.pawnmc.user_interface.editor.xedapi

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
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
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val bounds = Rect()

    override fun draw(canvas: Canvas) {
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

        // Roman numerals, centred, white ink so it reads on both halves.
        textPaint.color = WHITE
        textPaint.textSize = size * 0.42f
        val textWidth = textPaint.measureText(strokes)
        val metrics = textPaint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        canvas.drawText(
            strokes,
            cx,
            cy - textHeight / 2f - metrics.ascent,
            textPaint
        )
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        textPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        textPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
