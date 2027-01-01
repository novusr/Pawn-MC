package com.rvdjv.pawnmc.user_interface.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Picture
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.painter.Painter
import com.caverock.androidsvg.SVG

/** Loads a raw SVG from app assets and renders it through Compose's Painter API. */
class SvgAssetPainter(context: Context, assetPath: String) : Painter() {
    private val picture: Picture = SVG.getFromAsset(context.assets, assetPath).renderToPicture()
    private var alpha = 1f

    override val intrinsicSize: Size
        get() = Size(picture.width.toFloat(), picture.height.toFloat())

    override fun applyAlpha(alpha: Float): Boolean {
        this.alpha = alpha
        return true
    }

    override fun applyColorFilter(colorFilter: ColorFilter?): Boolean = false

    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            val nativeCanvas = canvas.nativeCanvas
            nativeCanvas.save()
            nativeCanvas.scale(size.width / picture.width, size.height / picture.height)
            if (alpha < 1f) {
                nativeCanvas.saveLayerAlpha(
                    0f,
                    0f,
                    picture.width.toFloat(),
                    picture.height.toFloat(),
                    (alpha * 255f).toInt(),
                    Canvas.ALL_SAVE_FLAG
                )
            }
            nativeCanvas.drawPicture(picture)
            if (alpha < 1f) nativeCanvas.restore()
            nativeCanvas.restore()
        }
    }
}
