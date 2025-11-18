package com.example.healthcare.ui.widgets

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.healthcare.R
import kotlin.math.min

class MoodPieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Slice(val label: String, val value: Float, val color: Int)

    private var slices: List<Slice> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.colorOnSurface)
        textSize = 52f // legend text size
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        // soft shadow to improve readability on light backgrounds
        setShadowLayer(4f, 0f, 2f, Color.argb(60, 0, 0, 0))
    }
    private val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f // slice percentage text size
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 2f, Color.argb(90, 0, 0, 0))
    }

    fun setData(map: Map<String, Float>) {
        // Filter out zero values to avoid drawing/legend noise
        val positives = map.filterValues { it > 0f }
        if (positives.isEmpty()) {
            slices = emptyList()
            invalidate()
            return
        }
        // Fallback wheel (if a label doesn't match our named mapping)
        val colorWheel = listOf(
            Color.parseColor("#FF0000"), // Red
            Color.parseColor("#808080"), // Gray
            Color.parseColor("#8A2BE2"), // Purple
            Color.parseColor("#22C55E"), // Green
            Color.parseColor("#FFFF00"), // Yellow
            Color.parseColor("#006400"), // DarkGreen
            Color.parseColor("#FFA500"), // Orange
            Color.parseColor("#D8BFD8"), // Thistle
            Color.parseColor("#C71585"), // VioletRed
            Color.parseColor("#00FFFF"), // Aqua
            Color.parseColor("#40E0D0"), // Turquoise
            Color.parseColor("#DDA0DD"), // Light Purple
            Color.parseColor("#FFB6C1")  // Light Pink
        )
        val total = positives.values.sum()
        val entries = positives.entries.sortedBy { it.key }
        slices = entries.mapIndexed { idx, (k, v) ->
            val color = colorFor(k) ?: colorWheel[idx % colorWheel.size]
            Slice(k, (v / total) * 100f, color)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (slices.isEmpty()) {
            // Centered placeholder when no data
            val msg = "No data"
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textPaint.color
                textSize = 48f
                textAlign = Paint.Align.CENTER
            }
            val x = width / 2f
            val y = height / 2f - (p.descent() + p.ascent()) / 2
            canvas.drawText(msg, x, y, p)
            return
        }

        val padding = 32f
        val diameter = min(width, height) - padding * 2
        val radius = diameter / 2f
        val cx = padding + radius
        val cy = padding + radius
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        var startAngle = -90f
        slices.forEach { s ->
            paint.style = Paint.Style.FILL
            paint.color = s.color
            val sweep = 360f * (s.value / 100f)
            canvas.drawArc(rect, startAngle, sweep, true, paint)
            // Percentage label inside slice if large enough
            if (s.value >= 6f) {
                val midAngle = Math.toRadians((startAngle + sweep / 2).toDouble())
                val lr = radius * 0.6f
                val lx = (cx + lr * Math.cos(midAngle)).toFloat()
                val ly = (cy + lr * Math.sin(midAngle)).toFloat() + 12f
                val text = "${String.format("%.0f", s.value)}%"
                // Ensure contrast: white on dark, black on light
                val luminance = (0.299 * Color.red(s.color) + 0.587 * Color.green(s.color) + 0.114 * Color.blue(s.color)) / 255.0
                labelPaint.color = if (luminance < 0.6) Color.WHITE else Color.BLACK
                canvas.drawText(text, lx, ly, labelPaint)
            }
            startAngle += sweep
        }

        // Prepare legend lines with emoji and labels
        val box = 30f
        val spacing = 32f // extra space between legend lines
        val lines = slices.map { s ->
            val upper = s.label.uppercase()
            val emoji = when (upper) {
                "HAPPY" -> "😊"
                "NEUTRAL" -> "😐"
                "SAD" -> "😞"
                "ANGRY" -> "😠"
                "TIRED" -> "😴"
                "OTHER" -> "✨"
                "LOVE" -> "❤️"
                "SICK" -> "🤒"
                else -> s.label // for custom slices, label itself is the emoji
            }
            // For all slices show emoji + name; for custom emoji, derive a friendly name
            val legendText = "$emoji ${nameForLabel(s.label)}"
            Triple(s, emoji, legendText)
        }

        // Measure widest legend line
        val maxTextWidth = lines.maxOfOrNull { (_, _, label) -> textPaint.measureText(label) } ?: 0f
        val legendWidth = box + 14f + maxTextWidth + 16f
        val legendHeight = lines.size * (box + spacing) + 16f

        // Place legend to the right if space allows, otherwise below the pie
        val rightX = cx + radius + 40f
        val placeRight = rightX + legendWidth + 16f <= width
        val legendX = if (placeRight) rightX else padding
        var legendY = if (placeRight) padding + 16f else (cy + radius + 24f)

        // Draw legend background panel
        val bgLeft = legendX - 12f
        val bgTop = legendY - 12f
        val bgRight = legendX + legendWidth
        val bgBottom = legendY + legendHeight
        val bgRect = RectF(bgLeft, bgTop, bgRight, bgBottom)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.colorSurface) }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.ash_light); style = Paint.Style.STROKE; strokeWidth = 2f }
        canvas.drawRoundRect(bgRect, 12f, 12f, bgPaint)
        canvas.drawRoundRect(bgRect, 12f, 12f, strokePaint)

        // Draw legend items
        lines.forEach { (s, _, label) ->
            legendPaint.color = s.color
            canvas.drawRect(legendX, legendY, legendX + box, legendY + box, legendPaint)
            canvas.drawText(label, legendX + box + 14f, legendY + box - 4f, textPaint)
            legendY += box + spacing
        }
    }

    private fun colorFor(label: String): Int? {
        val up = label.uppercase()
        // Standard moods - use colors from resources
        when (up) {
            "ANGRY" -> return ContextCompat.getColor(context, R.color.mood_angry)
            "NEUTRAL" -> return ContextCompat.getColor(context, R.color.mood_neutral)
            "SAD" -> return ContextCompat.getColor(context, R.color.mood_sad)
            "HAPPY" -> return ContextCompat.getColor(context, R.color.mood_happy) // This will now use the yellow color
            "TIRED" -> return ContextCompat.getColor(context, R.color.mood_tired)
            "LOVE" -> return ContextCompat.getColor(context, R.color.mood_happy) // Reuse happy color for love
            "SICK" -> return ContextCompat.getColor(context, R.color.mood_neutral) // Reuse neutral color for sick
        }
        // Custom emoji mapping - use colors from resources where possible
        return when (label) {
            "😴" -> ContextCompat.getColor(context, R.color.mood_tired) // Reuse tired color for sleeping
            "🤕" -> ContextCompat.getColor(context, R.color.mood_angry) // Reuse angry color for injured
            "🥱" -> ContextCompat.getColor(context, R.color.mood_tired) // Reuse tired color for yawning
            "😄" -> ContextCompat.getColor(context, R.color.mood_happy) // Reuse happy color for laughing
            "😢" -> ContextCompat.getColor(context, R.color.mood_sad) // Reuse sad color for crying
            "😎" -> ContextCompat.getColor(context, R.color.mood_happy) // Reuse happy color for cool
            "🥳" -> ContextCompat.getColor(context, R.color.mood_happy) // Reuse happy color for celebrating
            "😍" -> ContextCompat.getColor(context, R.color.mood_happy) // Reuse happy color for loving
            else -> null
        }
    }

    private fun nameForLabel(label: String): String {
        val up = label.uppercase()
        when (up) {
            "HAPPY", "NEUTRAL", "SAD", "ANGRY", "TIRED", "LOVE", "SICK", "OTHER" -> return up
        }
        // Map common emojis to readable names (aligned with picker)
        return when (label) {
            "🙂" -> "Slightly happy"
            "😊" -> "Happy"
            "😁" -> "Beaming"
            "😄" -> "Laughing"
            "😃" -> "Grinning"
            "😅" -> "Relieved"
            "😉" -> "Wink"
            "😐" -> "Neutral"
            "😶" -> "No mouth"
            "😴" -> "Sleeping"
            "🥱" -> "Yawning"
            "😪" -> "Sleepy"
            "🤒" -> "Sick"
            "🤕" -> "Injured"
            "😞" -> "Sad"
            "😢" -> "Crying"
            "😭" -> "Sobbing"
            "😡" -> "Enraged"
            "😠" -> "Angry"
            "🤬" -> "Cursing"
            "😤" -> "Frustrated"
            "🤗" -> "Hugging"
            "🤩" -> "Star-struck"
            "🥳" -> "Celebrating"
            "😇" -> "Innocent"
            "😎" -> "Cool"
            "🫠" -> "Melting"
            "🥲" -> "Tearful"
            "😍" -> "Loving"
            else -> "Custom"
        }
    }
}

