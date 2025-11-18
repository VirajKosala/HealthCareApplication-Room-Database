package com.example.healthcare.ui.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.ContextCompat
import com.example.healthcare.R
import kotlin.math.min

class WaterGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#DDE3FF")
        strokeWidth = dp(10f)
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#5B5FEF")
        strokeWidth = dp(10f)
    }

    private val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.water_blue)
        alpha = (0.55f * 255).toInt()
    }

    private val waterPaintBack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.water_blue)
        alpha = (0.35f * 255).toInt()
    }

    private val circlePath = Path()
    private val waterPath = Path()
    private val waterPathBack = Path()

    private var percent: Float = 0f // 0..100
    private var anim: ValueAnimator? = null

    fun setPercentAnimated(target: Int, durationMs: Long = 1200L) {
        val clamped = target.coerceIn(0, 100).toFloat()
        anim?.cancel()
        val start = percent
        anim = ValueAnimator.ofFloat(start, clamped).apply {
            duration = durationMs
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { a ->
                percent = a.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun setPercentImmediate(value: Int) {
        percent = value.coerceIn(0, 100).toFloat()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (min(width, height) / 2f) - dp(6f)

        // Base ring (light)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        // Progress arc (dark) grows with percent
        val arcRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val sweep = (percent.coerceIn(0f, 100f) / 100f) * 360f
        if (sweep > 0.5f) { // show only if non-zero
            canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)
        }

        // Clip to inner circle area (slightly inside the ring)
        val innerRadius = radius - dp(10f)
        circlePath.reset()
        circlePath.addCircle(cx, cy, innerRadius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(circlePath)

        // Compute water baseline based on percent (0% = bottom, 100% = top)
        val p = (percent / 100f).coerceIn(0f, 1f)
        val bottom = cy + innerRadius
        val top = cy - innerRadius
        val baseline = bottom - (bottom - top) * p

        // Wave amplitude small and reduces as it fills
        val amp = dp(6f) * (1f - 0.6f * p)

        // BACK wave (slightly lower)
        buildWavePath(waterPathBack, left = cx - innerRadius, right = cx + innerRadius, baseY = baseline + dp(6f), amplitude = amp * 0.7f)
        canvas.drawPath(waterPathBack, waterPaintBack)

        // FRONT wave
        buildWavePath(waterPath, left = cx - innerRadius, right = cx + innerRadius, baseY = baseline, amplitude = amp)
        canvas.drawPath(waterPath, waterPaint)

        canvas.restore()
    }

    private fun buildWavePath(path: Path, left: Float, right: Float, baseY: Float, amplitude: Float) {
        val mid = (left + right) / 2f
        path.reset()
        path.moveTo(left, baseY)
        // gentle wavy top edge
        path.cubicTo(
            left + (right - left) * 0.25f, baseY - amplitude,
            left + (right - left) * 0.45f, baseY + amplitude,
            mid, baseY
        )
        path.cubicTo(
            left + (right - left) * 0.55f, baseY - amplitude,
            left + (right - left) * 0.80f, baseY + amplitude,
            right, baseY
        )
        // close downwards to ensure entire bottom area is filled
        path.lineTo(right, height.toFloat())
        path.lineTo(left, height.toFloat())
        path.close()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
