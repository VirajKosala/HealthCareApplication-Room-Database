package com.example.healthcare.ui.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PathEffect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.example.healthcare.R
import kotlin.math.max

class WeeklyWaterChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_green_light)
    }

    private fun formatMl(ml: Int): String {
        val liters = ml / 1000f
        return if (liters % 1f == 0f) String.format("%.0fL", liters) else String.format("%.1fL", liters)
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 1f
        color = ContextCompat.getColor(context, R.color.ash_dark)
        alpha = 70 // make grid subtle
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            12f,
            resources.displayMetrics
        )
        color = ContextCompat.getColor(context, R.color.ash_dark)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var days: List<String> = emptyList()
    private var values: List<Int> = emptyList()
    private var maxValue: Int = 8
    private var valuesAreMl: Boolean = false

    // Optional Y-axis overrides (milliliters). If null, defaults are used.
    private var yMaxMlOverride: Int? = null
    private var yTickStepMlOverride: Int? = null
    // Cup size in ml (default 500ml to align with Water screen)
    private var mlPerCup: Int = 500

    // Public API to set chart data
    fun setData(days: List<String>, values: List<Int>, maxValue: Int) {
        this.days = days
        this.values = values
        this.maxValue = max(1, maxValue)
        this.valuesAreMl = false
        invalidate()
        requestLayout()
    }

    // ML-based dataset for partial values (e.g., 250ml, 750ml)
    fun setDataMl(days: List<String>, valuesMl: List<Int>, maxCupsForScale: Int) {
        this.days = days
        this.values = valuesMl
        this.maxValue = max(1, maxCupsForScale)
        this.valuesAreMl = true
        invalidate()
        requestLayout()
    }

    // Configure Y-axis scale in milliliters (e.g., max=50000 for 50L, step=5000 for 5L ticks)
    fun setYAxisMl(maxMl: Int?, tickStepMl: Int?) {
        yMaxMlOverride = maxMl
        yTickStepMlOverride = tickStepMl
        invalidate()
        requestLayout()
    }

    // Configure how many milliliters one "cup" equals
    fun setCupMl(ml: Int) {
        mlPerCup = ml.coerceAtLeast(1)
        invalidate()
        requestLayout()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Background
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        if (days.isEmpty() || values.isEmpty()) return

        val density = resources.displayMetrics.density
        val paddingLeft = (density * 40).toInt()   // more space for Y-axis labels like "1.5L"
        val paddingRight = (density * 12).toInt()
        val paddingTop = (density * 12).toInt()
        val paddingBottom = (density * 28).toInt() // space for X-axis day labels

        val chartLeft = paddingLeft.toFloat()
        val chartRight = (width - paddingRight).toFloat()
        val chartTop = paddingTop.toFloat()
        val chartBottom = (height - paddingBottom).toFloat()

        val itemCount = values.size
        val barWidth = (chartRight - chartLeft) / itemCount
        val barCorner = density * 8 // slightly rounder

        // Gradient for bars: light purple (top) to deeper purple (bottom)
        val purpleTop = android.graphics.Color.parseColor("#C4B5FD")   // light violet
        val purpleBottom = android.graphics.Color.parseColor("#7C5CFC") // deep violet
        barPaint.shader = LinearGradient(
            0f, chartTop, 0f, chartBottom,
            intArrayOf(purpleTop, purpleBottom), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )

        // Soft horizontal grid lines only (no heavy axes or Y labels)
        val maxMl = maxValue * mlPerCup
        val scaleMaxMl = (yMaxMlOverride ?: max(5000, maxMl))
        val tickCount = 6 // draw ~6 grid rows
        for (t in 1 until tickCount) {
            val fraction = t / tickCount.toFloat()
            val y = chartBottom - (chartBottom - chartTop) * fraction
            canvas.drawLine(chartLeft, y, chartRight, y, axisPaint)
        }

        // Draw axes (bottom X and left Y)
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, axisPaint)
        canvas.drawLine(chartLeft, chartTop, chartLeft, chartBottom, axisPaint)

        // Y-axis labels at fixed milliliter ticks (0.5L, 1.0L, ...), using override if provided
        val tickStepMl = (yTickStepMlOverride ?: 500) // default 0.5L
        var ml = tickStepMl
        while (ml <= scaleMaxMl) {
            val fraction = (ml.toFloat() / scaleMaxMl.toFloat()).coerceIn(0f, 1f)
            val y = chartBottom - (chartBottom - chartTop) * fraction
            val label = formatMl(ml)
            canvas.drawText(label, chartLeft - 6f - labelPaint.measureText(label), y + labelPaint.textSize / 3, labelPaint)
            // emphasize tick line slightly (reuse axisPaint)
            canvas.drawLine(chartLeft, y, chartRight, y, axisPaint)
            ml += tickStepMl
        }

        // Draw each bar and day label
        for (i in 0 until itemCount) {
            val dayLabel = days[i]
            val value = values[i].coerceAtLeast(0)
            val numeratorMl = if (valuesAreMl) value.toFloat() else value.toFloat() * mlPerCup
            val fraction = (numeratorMl / scaleMaxMl.toFloat()).coerceIn(0f, 1f)
            val barLeft = chartLeft + i * barWidth + barWidth * 0.15f
            val barRightEdge = chartLeft + (i + 1) * barWidth - barWidth * 0.15f
            val barTopY = chartBottom - (chartBottom - chartTop) * fraction
            val rect = RectF(barLeft, barTopY, barRightEdge, chartBottom)
            canvas.drawRoundRect(rect, barCorner, barCorner, barPaint)

            // Day label below each bar
            val text = dayLabel
            val textWidth = labelPaint.measureText(text)
            val cx = barLeft + (barRightEdge - barLeft) / 2
            val textY = chartBottom + labelPaint.textSize + 6f
            canvas.drawText(text, cx - textWidth / 2, textY, labelPaint)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Default height for 7 rows
        val desiredHeight = (resources.displayMetrics.density * 180).toInt()
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)
        val h = when (hMode) {
            MeasureSpec.EXACTLY -> hSize
            MeasureSpec.AT_MOST -> desiredHeight.coerceAtMost(hSize)
            else -> desiredHeight
        }
        setMeasuredDimension(w, h)
    }
}

