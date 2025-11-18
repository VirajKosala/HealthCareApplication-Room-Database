package com.example.healthcare.ui.steps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.healthcare.MainActivity
import com.example.healthcare.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HydrationReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SETUP = "com.example.healthcare.HYDRATION_SETUP"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_SETUP) {
            val nextAt = intent.getLongExtra("next_at", System.currentTimeMillis())
            showSetupNotification(context, nextAt)
            appendLog(context, "Hydration reminders set — Next at: ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nextAt))}")
            return
        }

        // Increment app bell badge counter for actual reminder pings
        val prefs = context.getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val current = prefs.getInt("notif_count", 0)
        prefs.edit().putInt("notif_count", current + 1).apply()

        val notificationType = intent.getStringExtra("notification_type") ?: "Notification only"
        showReminderNotification(context, notificationType)
        appendLog(context, "Time to drink water — ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}")
    }

    private fun showReminderNotification(context: Context, notificationType: String) {
        val channelId = "hydration_reminders"
        ensureChannel(context, channelId)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pIntent = PendingIntent.getActivity(
            context,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle("Time to drink water")
            .setContentText("Stay hydrated! Tap to open Medislot.")
            .setContentIntent(pIntent)
            .setAutoCancel(true)
            .setColor(context.getColor(R.color.brand_green))

        when (notificationType.lowercase()) {
            "sound" -> builder.setDefaults(NotificationCompat.DEFAULT_SOUND)
            "vibration" -> builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            "sound + vibration", "sound & vibration", "sound+vibration" -> builder.setDefaults(NotificationCompat.DEFAULT_ALL)
            else -> builder.setDefaults(0)
        }

        with(NotificationManagerCompat.from(context)) {
            notify(3001, builder.build())
        }
    }

    private fun showSetupNotification(context: Context, nextAtMillis: Long) {
        val channelId = "hydration_reminders"
        ensureChannel(context, channelId)

        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val title = "Hydration reminders set"
        val content = "Next at: ${fmt.format(Date(nextAtMillis))}"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setColor(context.getColor(R.color.brand_green))

        with(NotificationManagerCompat.from(context)) {
            notify(3000, builder.build())
        }
    }

    private fun ensureChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Hydration Reminders"
            val desc = "Periodic reminders to drink water"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(channelId, name, importance).apply {
                description = desc
                enableLights(true)
                lightColor = Color.GREEN
                enableVibration(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun appendLog(context: Context, line: String) {
        val prefs = context.getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val sep = "\u0001" // unit separator to avoid conflicts
        val existing = prefs.getString("notif_log", "") ?: ""
        val updated = if (existing.isBlank()) line else existing + sep + line
        prefs.edit().putString("notif_log", updated).apply()
    }
}

