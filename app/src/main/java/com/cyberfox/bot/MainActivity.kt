package com.cyberfox.bot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Setup, outfit switcher, voice settings & pairing screen for CyberFox / AI Flow Bit Android Companion.
 */
class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    private val outfitKeys = listOf("burgundy_chibi", "casual_vibe", "cozy_look", "minimal_chic", "chibi_flow")
    private val outfitLabels = listOf(
        "Burgundy Cardigan (3D Chibi)",
        "Casual Vibe (Blue Shirt)",
        "Cozy Look (Navy Jacket)",
        "Minimal Chic (Black Dress)",
        "Chibi Version (Cute)"
    )

    private val voiceKeys = listOf("el_jessica", "el_sarah", "el_lily", "el_matilda")
    private val voiceLabels = listOf(
        "ElevenLabs: Jessica (Cute & Playful)",
        "ElevenLabs: Sarah (Soft & Sweet)",
        "ElevenLabs: Lily (Bright & Warm)",
        "ElevenLabs: Matilda (Friendly & Natural)"
    )

    private val langKeys = listOf("en-US", "en-IN", "en-GB", "hi-IN", "ta-IN", "te-IN", "ml-IN")
    private val langLabels = listOf(
        "English (US)",
        "English (India)",
        "English (UK)",
        "Hindi (India)",
        "Tamil (India)",
        "Telugu (India)",
        "Malayalam (India)"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 56, 48, 56)
            setBackgroundColor(Color.parseColor("#0B0F17"))
        }

        val header = TextView(this).apply {
            text = "CyberFox · AI Flow Bit"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 22f
        }
        val sub = TextView(this).apply {
            text = "Floating 4-outfit companion with live voice, ElevenLabs TTS, fast Gemini replies, and Wi-Fi laptop sync."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(0, 8, 0, 22)
        }

        fun makeLabel(txt: String): TextView = TextView(this).apply {
            text = txt
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
            setPadding(0, 14, 0, 4)
        }

        val laptopInput = EditText(this).apply {
            hint = "Windows Laptop Sync URL (e.g. http://192.168.1.15:8765)"
            setText(prefs.getString("laptop_url", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }

        val keyInput = EditText(this).apply {
            hint = "Optional Fallback Gemini API Key"
            setText(prefs.getString("gemini_key", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }

        val elKeyInput = EditText(this).apply {
            hint = "Optional ElevenLabs API Key (for cute human voice)"
            setText(prefs.getString("elevenlabs_key", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
        }

        val outfitSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, outfitLabels)
            val cur = prefs.getString("outfit_preset", "burgundy_chibi") ?: "burgundy_chibi"
            setSelection(outfitKeys.indexOf(cur).coerceAtLeast(0))
        }

        val voiceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, voiceLabels)
            val cur = prefs.getString("voice_preset", "el_jessica") ?: "el_jessica"
            setSelection(voiceKeys.indexOf(cur).coerceAtLeast(0))
        }

        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, langLabels)
            val cur = prefs.getString("speech_lang", "en-US") ?: "en-US"
            setSelection(langKeys.indexOf(cur).coerceAtLeast(0))
        }

        val voiceChk = CheckBox(this).apply {
            text = "Cute female voice replies"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("voice_enabled", true)
        }

        val fastChk = CheckBox(this).apply {
            text = "Fast mode (brief snappy voice replies)"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("fast_mode", true)
        }

        val saveBtn = Button(this).apply {
            text = "1. Save Settings & Apply Outfit"
            setOnClickListener {
                val chosenOutfit = outfitKeys[outfitSpinner.selectedItemPosition]
                val chosenVoice = voiceKeys[voiceSpinner.selectedItemPosition]
                val chosenLang = langKeys[langSpinner.selectedItemPosition]
                prefs.edit()
                    .putString("laptop_url", laptopInput.text.toString().trim())
                    .putString("gemini_key", keyInput.text.toString().trim())
                    .putString("elevenlabs_key", elKeyInput.text.toString().trim())
                    .putString("outfit_preset", chosenOutfit)
                    .putString("voice_preset", chosenVoice)
                    .putString("speech_lang", chosenLang)
                    .putBoolean("voice_enabled", voiceChk.isChecked)
                    .putBoolean("fast_mode", fastChk.isChecked)
                    .apply()

                sendBroadcast(
                    Intent(FloatingBotService.ACTION_CHANGE_OUTFIT)
                        .setPackage(packageName)
                        .putExtra(FloatingBotService.EXTRA_OUTFIT_KEY, chosenOutfit)
                )
                Toast.makeText(this@MainActivity, "Saved & outfit applied!", Toast.LENGTH_SHORT).show()
            }
        }

        val testSyncBtn = Button(this).apply {
            text = "Test Windows Laptop Sync"
            setOnClickListener {
                val url = laptopInput.text.toString().trim()
                val token = prefs.getString("sync_token", "") ?: ""
                if (url.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Enter your Laptop Sync URL first!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                executor.execute {
                    val ok = BrainClient.pingLaptop(url, token)
                    runOnUiThread {
                        val msg = if (ok) "Laptop sync connected!" else "Couldn't reach laptop (check Wi-Fi/URL)"
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        val permMicBtn = Button(this).apply {
            text = "2. Grant Microphone Permission (Live Voice)"
            setOnClickListener {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(Manifest.permission.RECORD_AUDIO),
                        200
                    )
                } else {
                    Toast.makeText(this@MainActivity, "Microphone permission already granted!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val permOverlayBtn = Button(this).apply {
            text = "3. Grant Floating Overlay Permission"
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
            text = "4. Enable Accessibility (Always-Allow Actions)"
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

        listOf(
            header,
            sub,
            makeLabel("Sync & AI Keys"),
            laptopInput,
            keyInput,
            elKeyInput,
            makeLabel("Outfit (AI Flow Bit)"),
            outfitSpinner,
            makeLabel("ElevenLabs Cute Female Voice"),
            voiceSpinner,
            makeLabel("Speech Recognition Language"),
            langSpinner,
            voiceChk,
            fastChk,
            saveBtn,
            testSyncBtn,
            permMicBtn,
            permOverlayBtn,
            permAccessBtn,
            startBtn,
            stopBtn
        ).forEach { root.addView(it) }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
