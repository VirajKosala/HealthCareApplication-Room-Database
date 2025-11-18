package com.example.healthcare.ui.settings

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import com.example.healthcare.R
import com.example.healthcare.ui.base.BaseFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.TextView
import androidx.navigation.fragment.findNavController
import androidx.appcompat.app.AppCompatDelegate

class SettingsFragment : BaseFragment() {

    override val layoutRes: Int = R.layout.fragment_settings
    override val titleRes: Int = R.string.settings

    private val prefsName = "ayubo_prefs"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val prefs = requireContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

        // Theme dropdown
        val themes = listOf("Light", "Dark", "System")
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, themes)
        val act = view.findViewById<AutoCompleteTextView>(R.id.actTheme)
        act?.setAdapter(adapter)
        val savedTheme = prefs.getString("app_theme", "Light")
        act?.setText(savedTheme, false)
        act?.setOnItemClickListener { _, _, position, _ ->
            val choice = themes[position]
            prefs.edit().putString("app_theme", choice).apply()
            when (choice) {
                "Light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                "Dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
            // Recreate activity so theme applies instantly
            activity?.recreate()
        }

        // Notification toggle + permission badge
        val notifSwitch = view.findViewById<SwitchMaterial>(R.id.switchNotifications)
        val badge = view.findViewById<TextView>(R.id.permissionBadge)
        val hasPostNotifPerm = hasPostNotificationsPermission()
        badge?.visibility = if (hasPostNotifPerm) View.GONE else View.VISIBLE
        notifSwitch?.isChecked = prefs.getBoolean("notif_enabled", false)
        notifSwitch?.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("notif_enabled", isChecked).apply()
        }

        // Sound effects toggle
        val soundSwitch = view.findViewById<SwitchMaterial>(R.id.switchSound)
        soundSwitch?.isChecked = prefs.getBoolean("sound_enabled", true)
        soundSwitch?.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("sound_enabled", isChecked).apply()
        }

        // Quick links
        view.findViewById<MaterialButton>(R.id.btnOpenProfile)?.setOnClickListener {
            // Navigate to Profile screen
            findNavController().navigate(R.id.navigation_profile)
        }
        view.findViewById<MaterialButton>(R.id.btnNotificationSettings)?.setOnClickListener {
            // Placeholder for system notification settings screen
            // Could open system settings if needed
        }

        // About fields
        view.findViewById<TextView>(R.id.appVersionText)?.text =
            "Version " + (getAppVersionName() ?: "1.0.0")
        view.findViewById<TextView>(R.id.buildDateText)?.text =
            "Build Date: " + java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date())
        view.findViewById<TextView>(R.id.developerText)?.text = "Developer: IT2010 Lab Project"
    }

    private fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun getAppVersionName(): String? = try {
        val pInfo = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
        pInfo.versionName
    } catch (_: Exception) { null }
}
