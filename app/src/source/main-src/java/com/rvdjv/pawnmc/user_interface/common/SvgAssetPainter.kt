package com.rvdjv.pawnmc.user_interface.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color
import android.graphics.Picture
import android.graphics.PorterDuff
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.painter.Painter
import com.caverock.androidsvg.SVG
import kotlin.math.roundToInt

/** Loads a raw SVG from app assets and renders it through Compose's Painter API. */
class SvgAssetPainter(context: Context, assetPath: String) : Painter() {
    private val picture: Picture = SVG.getFromAsset(context.assets, assetPath).renderToPicture()
    private var alpha = 1f
    private var bitmap: Bitmap? = null
    private var bitmapWidth = 0
    private var bitmapHeight = 0

    override val intrinsicSize: Size
        get() = Size(picture.width.toFloat(), picture.height.toFloat())

    override fun applyAlpha(alpha: Float): Boolean {
        this.alpha = alpha
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean = false

    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            val width = size.width.roundToInt().coerceAtLeast(1)
            val height = size.height.roundToInt().coerceAtLeast(1)
            val target = if (bitmapWidth == width && bitmapHeight == height) {
                bitmap
            } else {
                bitmap?.recycle()
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    bitmap = it
                    bitmapWidth = width
                    bitmapHeight = height
                }
            }
            val targetBitmap = target ?: return@drawIntoCanvas
            val bitmapCanvas = AndroidCanvas(targetBitmap)
            bitmapCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            bitmapCanvas.save()
            bitmapCanvas.scale(
                width.toFloat() / picture.width,
                height.toFloat() / picture.height
            )
            bitmapCanvas.drawPicture(picture)
            bitmapCanvas.restore()
            canvas.drawImage(
                targetBitmap.asImageBitmap(),
                Offset.Zero,
                Paint().apply { this.alpha = this@SvgAssetPainter.alpha }
            )
        }
    }
}
