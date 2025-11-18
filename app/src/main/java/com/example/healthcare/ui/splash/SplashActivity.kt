package com.example.healthcare.ui.splash

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.R
import com.example.healthcare.ui.security.PinLockActivity

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Brief delay to show the splash, then navigate to the PIN screen (or main if no PIN)
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, PinLockActivity::class.java))
            finish()
        }, 900)
    }
}
