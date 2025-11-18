package com.example.healthcare.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.healthcare.MainActivity
import com.example.healthcare.R
import com.example.healthcare.data.model.Habit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HabitsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Allow manual refresh broadcast if needed later
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, HabitsWidgetProvider::class.java))
            onUpdate(context, manager, ids)
        }
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_habits)

        val (completed, total, percent) = computeTodayCompletion(context)
        val pctText = if (total == 0) "No habits today" else "$percent%"
        val subText = if (total == 0) "Tap to open" else "$completed of $total completed"

        views.setTextViewText(R.id.habitsPctText, pctText)
        views.setTextViewText(R.id.habitsSubText, subText)
        views.setProgressBar(R.id.habitsProgress, 100, percent, false)

        // Tap opens the app
        val launchIntent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 0, launchIntent, PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.habitsWidgetRoot, pi)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun computeTodayCompletion(context: Context): Triple<Int, Int, Int> {
        val prefs = context.getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("habits_json", null)
        val type = object : TypeToken<List<Habit>>() {}.type
        val list: List<Habit> = if (json.isNullOrEmpty()) emptyList() else try {
            Gson().fromJson<List<Habit>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }

        val tz = java.util.TimeZone.getDefault()
        val sdf = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).apply { timeZone = tz }
        val todayKey = sdf.format(Date())
        val today = list.filter { h ->
            sdf.format(Date(h.date)) == todayKey || // same-day items
                // or repeat days: 0=Sun..6=Sat
                (h.repeatDays.isNotEmpty() && h.repeatDays.contains(Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1))
        }
        val total = today.size
        val completed = today.count { it.isCompleted || (it.targetCount > 0 && it.currentCount >= it.targetCount) }
        val percent = if (total == 0) 0 else ((completed.toFloat() / total) * 100).toInt().coerceIn(0, 100)
        return Triple(completed, total, percent)
    }

    companion object {
        const val ACTION_REFRESH = "com.example.healthcare.widget.ACTION_REFRESH"
    }
}
