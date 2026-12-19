package com.cyberfox.bot

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Clean setup & pairing screen for CyberFox Android Companion.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            setBackgroundColor(Color.parseColor("#0B0F17"))
        }

        val header = TextView(this).apply {
            text = "CyberFox · Android Companion"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 22f
        }
        val sub = TextView(this).apply {
            text = "Float CyberFox over all apps, sync with your Windows laptop over Wi-Fi, and automate phone taps."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(0, 10, 0, 28)
        }

        val laptopInput = EditText(this).apply {
            hint = "Windows Laptop Sync URL (e.g. http://192.168.1.15:8765)"
            setText(prefs.getString("laptop_url", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }

        val keyInput = EditText(this).apply {
            hint = "Optional Fallback Gemini API Key (for away from Wi-Fi)"
            setText(prefs.getString("gemini_key", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }

        val voiceChk = CheckBox(this).apply {
            text = "Cute female voice replies (TTS)"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("voice_enabled", true)
        }

        val saveBtn = Button(this).apply {
            text = "1. Save Sync Settings"
            setOnClickListener {
                prefs.edit()
                    .putString("laptop_url", laptopInput.text.toString().trim())
                    .putString("gemini_key", keyInput.text.toString().trim())
                    .putBoolean("voice_enabled", voiceChk.isChecked)
                    .apply()
                Toast.makeText(this@MainActivity, "Settings saved!", Toast.LENGTH_SHORT).show()
            }
        }

        val permOverlayBtn = Button(this).apply {
            text = "2. Grant Floating Overlay Permission"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    Toast.makeText(this@MainActivity, "Overlay permission already granted!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val permAccessBtn = Button(this).apply {
            text = "3. Enable Accessibility (Phone Automation)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val startBtn = Button(this).apply {
            text = "Launch Floating CyberFox"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Please grant Overlay Permission first!", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val svc = Intent(this@MainActivity, FloatingBotService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc)
                } else {
                    startService(svc)
                }
                Toast.makeText(this@MainActivity, "CyberFox is now floating!", Toast.LENGTH_SHORT).show()
            }
        }

        val stopBtn = Button(this).apply {
            text = "Stop Floating CyberFox"
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingBotService::class.java))
            }
        }

        listOf(header, sub, laptopInput, keyInput, voiceChk, saveBtn, permOverlayBtn, permAccessBtn, startBtn, stopBtn)
            .forEach { root.addView(it) }

        setContentView(ScrollView(this).apply { addView(root) })
    }
}
