package tw.nekomimi.nekogram.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.toPath
import org.telegram.ui.LauncherIconController
import kotlin.math.min

private class LauncherIconDrawable(
    context: Context,
    icon: LauncherIconController.LauncherIcon
) : Drawable() {
    private val extraInsetPercentage = 1 / 4f
    private val defaultViewPortScale = 1f / (1 + 2 * extraInsetPercentage)

    private val background: Drawable? =
        ContextCompat.getDrawable(context, icon.background)?.mutate()
    private val foreground: Drawable? =
        ContextCompat.getDrawable(context, icon.foreground)?.mutate()
    private val clipPath = Path()
    private val layerBounds = Rect()

    override fun onBoundsChange(bounds: Rect) {
        if (bounds.isEmpty) return

        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        val radius = min(width, height) * 0.24f

        RoundedPolygon.rectangle(
            width = width,
            height = height,
            rounding = CornerRounding(radius = radius, smoothing = 0.65f),
            centerX = bounds.exactCenterX(),
            centerY = bounds.exactCenterY()
        ).toPath(clipPath)

        if (background != null || foreground != null) {
            val scale = 1f / defaultViewPortScale
            val halfWidth = (bounds.width() * scale / 2f).toInt()
            val halfHeight = (bounds.height() * scale / 2f).toInt()
            val centerX = bounds.centerX()
            val centerY = bounds.centerY()

            layerBounds.set(
                centerX - halfWidth,
                centerY - halfHeight,
                centerX + halfWidth,
                centerY + halfHeight
            )
            background?.bounds = layerBounds
            foreground?.bounds = layerBounds
        }
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty || clipPath.isEmpty) {
            return
        }
        canvas.withClip(clipPath) {
            background?.draw(this)
            foreground?.draw(this)
        }
    }

    @Deprecated(
        "Deprecated in Java",
        ReplaceWith("PixelFormat.TRANSLUCENT", "android.graphics.PixelFormat")
    )
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setAlpha(alpha: Int) {
        background?.alpha = alpha
        foreground?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        background?.colorFilter = colorFilter
        foreground?.colorFilter = colorFilter
    }
}