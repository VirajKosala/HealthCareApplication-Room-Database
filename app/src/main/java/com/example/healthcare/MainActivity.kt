package com.example.healthcare

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.findNavController
import androidx.navigation.ui.setupWithNavController
import com.example.healthcare.databinding.ActivityMainBinding
import com.google.android.material.bottomnavigation.BottomNavigationView
import dagger.hilt.android.AndroidEntryPoint
import com.example.healthcare.R
import androidx.navigation.NavOptions
import androidx.appcompat.app.AppCompatDelegate
import androidx.navigation.fragment.NavHostFragment

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Apply saved theme BEFORE inflating views to avoid flicker/crash on mode change
        try {
            val prefs = getSharedPreferences("ayubo_prefs", MODE_PRIVATE)
            when (prefs.getString("app_theme", "Light")) {
                "Dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                "System" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
        } catch (_: Throwable) { }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navView: BottomNavigationView = binding.bottomNavigation
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController

        // Force bottom-nav selections to go to their root destinations and dismiss Notifications
        navView.setOnItemSelectedListener { item ->
            val options = NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setPopUpTo(R.id.nav_graph, false)
                .build()

            // If Notifications is currently displayed, remove it first
            if (navController.currentDestination?.id == R.id.navigation_notifications) {
                navController.popBackStack()
            }

            when (item.itemId) {
                R.id.navigation_home -> {
                    navController.navigate(R.id.navigation_home, null, options)
                    true
                }
                R.id.navigation_habits -> {
                    navController.navigate(R.id.navigation_habits, null, options)
                    true
                }
                R.id.navigation_steps -> {
                    navController.navigate(R.id.navigation_steps, null, options)
                    true
                }
                R.id.navigation_mood -> {
                    navController.navigate(R.id.navigation_mood, null, options)
                    true
                }
                R.id.navigation_settings -> {
                    navController.navigate(R.id.navigation_settings, null, options)
                    true
                }
                else -> false
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController
        return navController.navigateUp() || super.onSupportNavigateUp()
    }

    override fun onResume() {
        super.onResume()
        // If user re-enters app and Notifications is on top, redirect to Home automatically
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController
        if (navController.currentDestination?.id == R.id.navigation_notifications) {
            navController.popBackStack(R.id.navigation_home, false)
            navController.navigate(R.id.navigation_home)
            // Sync bottom nav selection to Home
            binding.bottomNavigation.selectedItemId = R.id.navigation_home
        }
    }
}
