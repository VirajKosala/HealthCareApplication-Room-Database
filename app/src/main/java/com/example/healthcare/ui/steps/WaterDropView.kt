package com.example.healthcare.ui.steps

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import com.example.healthcare.R
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

open class WaterDropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val path = Path()
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2
        color = Color.parseColor("#90CAF9") // light blue stroke
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = resources.getColor(R.color.water_blue, context.theme)
    }
    // No base fill; start truly empty and fill as percent increases

    private var percent: Int = 0 // 0..100
    private var percentAnimator: ValueAnimator? = null
    private var waveAnimator: ValueAnimator? = null
    private var wavePhase: Float = 0f
    private val wavePath = Path()
    private val waveAmplitudePx: Float = resources.displayMetrics.density * 6f  // ~6dp gentle wave
    private val waveWavelengthPx: Float get() = width.coerceAtLeast(1) * 0.8f   // ~80% of width

    @get:ColorInt
    var fillColor: Int
        get() = fillPaint.color
        set(value) { fillPaint.color = value; invalidate() }

    fun setPercent(p: Int) {
        val target = p.coerceIn(0, 100)
        if (target == percent) return
        // Cancel any running animation and start a new one toward the target
        percentAnimator?.cancel()
        val start = percent
        percentAnimator = ValueAnimator.ofInt(start, target).apply {
            duration = 1200L // slow and smooth
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                percent = anim.animatedValue as Int
                invalidate()
            }
            start()
        }
    }

    // Optional: immediate jump without animation (not used now but handy)
    fun setPercentImmediate(p: Int) {
        val clamped = p.coerceIn(0, 100)
        percentAnimator?.cancel()
        if (clamped != percent) {
            percent = clamped
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        buildDropPath(path, width.toFloat(), height.toFloat())

        // Compute fill top Y from bottom up by percent
        val fillTop = height * (1f - percent / 100f)

        val checkpoint = canvas.save()
        // Clip to drop shape first
        canvas.clipPath(path)
        // Build and draw a wavy surface path from left to right at 'fillTop'
        wavePath.reset()
        val amp = waveAmplitudePx
        val len = waveWavelengthPx
        val twoPi = (2f * PI).toFloat()
        // Start at bottom-left, go up to the first wave point
        wavePath.moveTo(0f, height.toFloat())
        wavePath.lineTo(0f, fillTop)
        val step = (width / 36f).coerceAtLeast(1f)
        var x = 0f
        while (x <= width) {
            val y = (fillTop + amp * sin(twoPi * (x / len) + wavePhase)).coerceIn(0f, height.toFloat())
            wavePath.lineTo(x, y)
            x += step
        }
        wavePath.lineTo(width.toFloat(), height.toFloat())
        wavePath.close()
        canvas.drawPath(wavePath, fillPaint)
        canvas.restoreToCount(checkpoint)

        // Draw outline
        canvas.drawPath(path, strokePaint)
    }

    private fun buildDropPath(path: Path, w: Float, h: Float) {
        path.reset()
        // Build a simple teardrop using cubic Bezier from top to sides and a rounded bottom.
        val topX = w / 2f
        val topY = 0f + paddingTop
        val bottomY = h - paddingBottom
        val midY = h * 0.55f
        val ctrlOffsetX = w * 0.45f
        val ctrlOffsetY = h * 0.2f

        path.moveTo(topX, topY)
        // Left curve from top to bottom-left
        path.cubicTo(
            topX - ctrlOffsetX, topY + ctrlOffsetY,
            0f + paddingLeft, midY,
            w * 0.20f, bottomY
        )
        // Bottom arc to bottom-right
        path.cubicTo(
            w * 0.40f, bottomY,
            w * 0.60f, bottomY,
            w * 0.80f, bottomY
        )
        // Right curve back to top
        path.cubicTo(
            w - paddingRight, midY,
            topX + ctrlOffsetX, topY + ctrlOffsetY,
            topX, topY
        )
        path.close()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startWave()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopWave()
    }

    private fun startWave() {
        if (waveAnimator?.isRunning == true) return
        waveAnimator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 2500L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                wavePhase = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopWave() {
        waveAnimator?.cancel()
        waveAnimator = null
    }
}

