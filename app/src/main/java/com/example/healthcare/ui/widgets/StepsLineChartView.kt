package com.example.healthcare.ui.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.example.healthcare.R
import kotlin.math.max

class StepsLineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_green_light)
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
        color = ContextCompat.getColor(context, R.color.ash_dark)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ash_dark)
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            12f,
            resources.displayMetrics
        )
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
        color = ContextCompat.getColor(context, R.color.brand_green)
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_green)
    }

    private var labels: List<String> = emptyList()
    private var values: List<Int> = emptyList()

    private var yMax: Int = 10000
    private var yStep: Int = 2000
    private var yStart: Int? = null
    private var yTicks: List<Int>? = null

    fun setData(labels: List<String>, values: List<Int>) {
        this.labels = labels
        this.values = values
        invalidate()
        requestLayout()
    }

    fun setYAxis(maxValue: Int, step: Int, start: Int? = null) {
        yMax = max(1000, maxValue)
        yStep = max(500, step)
        yStart = start?.coerceAtLeast(0)
        yTicks = null
        invalidate()
        requestLayout()
    }

    // Use explicit ticks (non-uniform). yMax will be the last tick value
    fun setYAxisTicks(ticks: List<Int>) {
        if (ticks.isEmpty()) return
        yTicks = ticks.sorted()
        yMax = yTicks!!.last().coerceAtLeast(1000)
        yStart = null
        invalidate()
        requestLayout()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        if (labels.isEmpty() || values.isEmpty()) return

        val density = resources.displayMetrics.density
        val paddingLeft = (40 * density)
        val paddingRight = (12 * density)
        val paddingTop = (8 * density)
        val paddingBottom = (28 * density) // x labels

        val chartLeft = paddingLeft
        val chartRight = width - paddingRight
        val chartTop = paddingTop
        val chartBottom = height - paddingBottom

        // Axes
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, axisPaint)
        canvas.drawLine(chartLeft, chartTop, chartLeft, chartBottom, axisPaint)

        // Y ticks and gridlines
        val ticks = yTicks
        if (ticks != null) {
            for (t in ticks) {
                val frac = t.toFloat() / yMax.toFloat()
                val y = chartBottom - (chartBottom - chartTop) * frac
                val text = formatSteps(t)
                canvas.drawText(text, chartLeft - 6f - labelPaint.measureText(text), y + labelPaint.textSize / 3f, labelPaint)
                canvas.drawLine(chartLeft, y, chartRight, y, axisPaint)
            }
        } else {
            var yTick = yStart ?: yStep
            while (yTick <= yMax) {
                val frac = yTick.toFloat() / yMax.toFloat()
                val y = chartBottom - (chartBottom - chartTop) * frac
                val text = formatSteps(yTick)
                canvas.drawText(text, chartLeft - 6f - labelPaint.measureText(text), y + labelPaint.textSize / 3f, labelPaint)
                canvas.drawLine(chartLeft, y, chartRight, y, axisPaint)
                yTick += yStep
            }
        }

        // X labels and points
        val n = values.size
        val spacing = (chartRight - chartLeft) / max(1, n - 1)
        for (i in 0 until n) {
            val x = chartLeft + spacing * i
            val frac = (values[i].coerceAtLeast(0)).toFloat() / yMax.toFloat()
            val y = chartBottom - (chartBottom - chartTop) * frac
            // x labels
            val label = labels[i]
            val tw = labelPaint.measureText(label)
            canvas.drawText(label, x - tw / 2f, chartBottom + labelPaint.textSize * 1.2f, labelPaint)
        }

        // Line path
        val path = Path()
        for (i in 0 until n) {
            val x = chartLeft + spacing * i
            val frac = (values[i].coerceAtLeast(0)).toFloat() / yMax.toFloat()
            val y = chartBottom - (chartBottom - chartTop) * frac
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)

        // Points
        val r = 3f * density
        for (i in 0 until n) {
            val x = chartLeft + spacing * i
            val frac = (values[i].coerceAtLeast(0)).toFloat() / yMax.toFloat()
            val y = chartBottom - (chartBottom - chartTop) * frac
            canvas.drawCircle(x, y, r, pointPaint)
        }
    }

    private fun formatSteps(v: Int): String {
        return if (v >= 1000) String.format("%dK", v / 1000) else v.toString()
    }
}

