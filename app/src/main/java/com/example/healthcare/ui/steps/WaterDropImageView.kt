package com.example.healthcare.ui.steps

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.core.content.ContextCompat
import com.example.healthcare.R

/**
 * Image-like water drop that stays compatible with WaterDropView APIs (setPercent, etc.).
 * It extends WaterDropView so StepsFragment can keep calling setPercent().
 *
 * Rendering order:
 * 1) Super draws the fill (based on percent) and a basic outline clip.
 * 2) Then we draw a vector outline on top to make it look like an "image" drop.
 */
class WaterDropImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : WaterDropView(context, attrs, defStyleAttr) {

    private var outlineDrawable: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_water_drop_large)

    override fun onDraw(canvas: Canvas) {
        // Draw the filled shape and stroke from base class
        super.onDraw(canvas)

        // Draw the vector outline on top to give an image-like look
        outlineDrawable?.let { d ->
            d.setBounds(0, 0, width, height)
            d.alpha = 255
            d.draw(canvas)
        }
    }
}
