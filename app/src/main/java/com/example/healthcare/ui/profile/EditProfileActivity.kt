package com.example.healthcare.ui.profile

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Patterns
import androidx.activity.result.contract.ActivityResultContracts
import android.text.InputFilter
import android.text.Spanned
import androidx.appcompat.app.AppCompatActivity
import com.example.healthcare.R
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.button.MaterialButton
import java.text.DecimalFormat

class EditProfileActivity : AppCompatActivity() {

    private var selectedUri: Uri? = null
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            findViewById<ShapeableImageView>(R.id.editAvatar).setImageURI(uri)
        }
    }

    // Allows only English letters and spaces
    private class LettersOnlyInputFilter : InputFilter {
        private val regex = Regex("[A-Za-z ]+")
        override fun filter(
            source: CharSequence?, start: Int, end: Int,
            dest: Spanned?, dstart: Int, dend: Int
        ): CharSequence? {
            if (source == null) return null
            val sub = source.subSequence(start, end)
            return if (regex.matches(sub)) null else sub.replace(Regex("[^A-Za-z ]"), "")
        }
    }
    // Limits decimal places in an EditText input
    private class DecimalDigitsInputFilter(private val digitsAfterZero: Int) : InputFilter {
        override fun filter(
            source: CharSequence?, start: Int, end: Int,
            dest: Spanned?, dstart: Int, dend: Int
        ): CharSequence? {
            val newText = StringBuilder(dest ?: "").apply {
                replace(dstart, dend, source?.subSequence(start, end)?.toString() ?: "")
            }.toString()
            val dot = newText.indexOf('.')
            return if (dot >= 0) {
                val decimals = newText.length - dot - 1
                if (decimals > digitsAfterZero) "" else null
            } else null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_profile)

        val prefs = getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)
        val nameEt = findViewById<TextInputEditText>(R.id.inputName)
        val ageEt = findViewById<TextInputEditText>(R.id.inputAge)
        val emailEt = findViewById<TextInputEditText>(R.id.inputEmail)
        val heightEt = findViewById<TextInputEditText>(R.id.inputHeight)
        val weightEt = findViewById<TextInputEditText>(R.id.inputWeight)
        val pinEt = findViewById<TextInputEditText>(R.id.inputPin)
        val tilName = findViewById<TextInputLayout>(R.id.tilName)
        val tilAge = findViewById<TextInputLayout>(R.id.tilAge)
        val tilEmail = findViewById<TextInputLayout>(R.id.tilEmail)
        val tilHeight = findViewById<TextInputLayout>(R.id.tilHeight)
        val tilWeight = findViewById<TextInputLayout>(R.id.tilWeight)
        val tilPin = findViewById<TextInputLayout>(R.id.tilPin)
        val avatar = findViewById<ShapeableImageView>(R.id.editAvatar)

        // Input restrictions
        ageEt.filters = arrayOf(InputFilter.LengthFilter(3)) // max 3 digits
        nameEt.filters = arrayOf(LettersOnlyInputFilter())    // letters only
        val decimal3 = DecimalDigitsInputFilter(3)
        heightEt.filters = arrayOf(decimal3, InputFilter.LengthFilter(4))
        weightEt.filters = arrayOf(InputFilter.LengthFilter(3))

        nameEt.setText(prefs.getString("profile_name", "TestName"))
        ageEt.setText(prefs.getInt("profile_age", 24).toString())
        emailEt.setText(prefs.getString("profile_email", ""))
        // Load height in meters; migrate legacy cm value if present
        val heightM = when {
            prefs.contains("profile_height_m") -> prefs.getFloat("profile_height_m", 0f)
            prefs.contains("profile_height_cm") -> prefs.getFloat("profile_height_cm", 0f) / 100f
            else -> 0f
        }
        val df2 = DecimalFormat("#.##")
        heightEt.setText(if (heightM > 0f) df2.format(heightM) else "")
        weightEt.setText(prefs.getFloat("profile_weight_kg", 0f).let { if (it > 0f) df2.format(it) else "" })
        pinEt.setText(prefs.getString("profile_pin", ""))
        prefs.getString("profile_avatar_uri", null)?.let {
            try { selectedUri = Uri.parse(it); avatar.setImageURI(selectedUri) } catch (_: Throwable) {}
        }

        findViewById<MaterialButton>(R.id.btnChangePhoto).setOnClickListener {
            pickImage.launch("image/*")
        }

        findViewById<MaterialButton>(R.id.btnSaveProfile).setOnClickListener {
            // reset errors
            listOf(tilName, tilAge, tilEmail, tilHeight, tilWeight, tilPin).forEach { it.error = null }

            val name = nameEt.text?.toString()?.trim().orEmpty()
            val ageStr = ageEt.text?.toString()?.trim().orEmpty()
            val age = ageStr.toIntOrNull()
            val email = emailEt.text?.toString()?.trim().orEmpty()
            val pin = pinEt.text?.toString()?.trim().orEmpty()
            val height = heightEt.text?.toString()?.trim()?.toFloatOrNull() ?: 0f // meters
            val weight = weightEt.text?.toString()?.trim()?.toFloatOrNull() ?: 0f

            var valid = true
            if (name.isEmpty()) { tilName.error = "Name is required"; valid = false }
            else if (!name.matches(Regex("[A-Za-z ]+"))) { tilName.error = "Letters only (A–Z, a–z)"; valid = false }
            if (age == null || age !in 10..120) { tilAge.error = "Enter a valid age (10-120)"; valid = false }
            if (email.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) { tilEmail.error = "Invalid email"; valid = false }
            if (height != 0f && (height < 0.5f || height > 10f)) { tilHeight.error = "Height must be 0.5–10 m"; valid = false }
            if (weight != 0f && (weight < 20f || weight > 300f)) { tilWeight.error = "Weight must be 20–300 kg"; valid = false }
            if (pin.isNotEmpty() && (pin.length !in 4..6 || !pin.all { it.isDigit() })) { tilPin.error = "PIN must be 4–6 digits"; valid = false }

            if (!valid) return@setOnClickListener

            prefs.edit()
                .putString("profile_name", if (name.isEmpty()) "TestName" else name)
                .putInt("profile_age", age ?: 24)
                .putString("profile_email", email)
                .putFloat("profile_height_m", height)
                .putFloat("profile_weight_kg", weight)
                .putString("profile_pin", pin)
                .putString("profile_avatar_uri", selectedUri?.toString())
                .apply()
            setResult(Activity.RESULT_OK, Intent())
            finish()
        }

        findViewById<MaterialButton>(R.id.btnCancel).setOnClickListener { finish() }
    }
}

