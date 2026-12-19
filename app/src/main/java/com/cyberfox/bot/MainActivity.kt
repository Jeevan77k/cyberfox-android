package com.cyberfox.bot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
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
 * Modern card-based dark glassmorphism dashboard for CyberFox Bot (v2.0):
 * - Live animated RobotAvatarView hero preview
 * - Skin switcher (Arctic Cyan, Sakura Coral, Midnight Neon)
 * - Sync & AI Keys card with live connection status badge
 * - Voice & Language card (ElevenLabs + SpeechRecognizer)
 * - Permissions checklist card with live status badges
 */
class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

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

    private fun makeCard(strokeColor: Int = Color.parseColor("#243247")): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 30, 36, 30)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111A2B"))
                cornerRadius = 36f
                setStroke(2, strokeColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 26)
            }
        }
    }

    private fun makeCardTitle(txt: String, color: Int = Color.parseColor("#38BDF8")): TextView {
        return TextView(this).apply {
            text = txt
            setTextColor(color)
            textSize = 14f
            setPadding(0, 0, 0, 14)
        }
    }

    private fun makeInput(hintText: String, value: String, secret: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 13f
            if (secret) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1220"))
                cornerRadius = 22f
                setStroke(2, Color.parseColor("#293548"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, 16)
            }
        }
    }

    private fun makeButton(label: String, bgColor: Int, textColor: Int): Button {
        return Button(this).apply {
            text = label
            setTextColor(textColor)
            textSize = 13f
            isAllCaps = false
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 26f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8, 0, 6)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        val initialSkin = RobotSkins.byKey(prefs.getString("robot_skin", "arctic_cyan"))
        val initialDesign = prefs.getString("robot_design", "hover_orb") ?: "hover_orb"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 48, 40, 60)
            setBackgroundColor(Color.parseColor("#060B16"))
        }

        // --- HERO CARD ---
        val heroCard = makeCard(initialSkin.accent).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val previewBot = RobotAvatarView(this).apply {
            skin = initialSkin
            design = initialDesign
            state = "idle"
            layoutParams = LinearLayout.LayoutParams(320, 320).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        val heroTitle = TextView(this).apply {
            text = "CyberFox Bot"
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
        }
        val syncBadge = TextView(this).apply {
            text = "● Ready · v2.0"
            setTextColor(initialSkin.accentGlow)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 0)
        }
        heroCard.addView(previewBot)
        heroCard.addView(heroTitle)
        heroCard.addView(syncBadge)

        // --- CONNECTION & KEYS CARD ---
        val connCard = makeCard()
        connCard.addView(makeCardTitle("Sync & AI Keys", initialSkin.accent))
        val laptopInput = makeInput(
            "Laptop Sync URL (http://192.168.1.15:8765)",
            prefs.getString("laptop_url", "") ?: ""
        )
        val tokenInput = makeInput(
            "Sync Token (from Laptop Tray → Phone Sync)",
            prefs.getString("sync_token", "") ?: "",
            secret = true
        )
        val keyInput = makeInput(
            "Fallback Gemini API Key (optional)",
            prefs.getString("gemini_key", "") ?: "",
            secret = true
        )
        val elKeyInput = makeInput(
            "ElevenLabs API Key (cute human voice)",
            prefs.getString("elevenlabs_key", "") ?: "",
            secret = true
        )
        val testSyncBtn = makeButton("Test Windows Laptop Sync", Color.parseColor("#1E293B"), Color.parseColor("#E2E8F0"))
        connCard.addView(laptopInput)
        connCard.addView(tokenInput)
        connCard.addView(keyInput)
        connCard.addView(elKeyInput)
        connCard.addView(testSyncBtn)

        // --- SKIN & VOICE CARD ---
        val skinCard = makeCard()
        skinCard.addView(makeCardTitle("Bot Skin & Voice", initialSkin.accent))

        val designSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, RobotDesigns.LABELS)
            setSelection(RobotDesigns.KEYS.indexOf(initialDesign).coerceAtLeast(0))
        }
        designSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                previewBot.design = RobotDesigns.KEYS[position]
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val skinLabels = RobotSkins.ALL.map { it.label }
        val skinSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, skinLabels)
            setSelection(RobotSkins.ALL.indexOfFirst { it.key == initialSkin.key }.coerceAtLeast(0))
        }
        skinSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = RobotSkins.ALL[position]
                previewBot.skin = chosen
                heroCard.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#111A2B"))
                    cornerRadius = 36f
                    setStroke(2, chosen.accent)
                }
                syncBadge.setTextColor(chosen.accentGlow)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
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
            text = "Fast mode (brief snappy replies)"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("fast_mode", true)
        }

        skinCard.addView(designSpinner)
        skinCard.addView(skinSpinner)
        skinCard.addView(voiceSpinner)
        skinCard.addView(langSpinner)
        skinCard.addView(voiceChk)
        skinCard.addView(fastChk)

        val saveBtn = makeButton("Save Settings & Apply Skin", initialSkin.accent, Color.parseColor("#020617"))
        skinCard.addView(saveBtn)

        // --- PERMISSIONS CARD ---
        val permCard = makeCard()
        permCard.addView(makeCardTitle("Permissions Checklist", initialSkin.accent))

        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayOk = Settings.canDrawOverlays(this)
        val permMicBtn = makeButton(
            if (micOk) "✓ Microphone Granted (Live Voice)" else "! Grant Microphone Permission",
            Color.parseColor(if (micOk) "#0F2A22" else "#1E293B"),
            Color.parseColor(if (micOk) "#4ADE80" else "#FBBF24")
        )
        val permOverlayBtn = makeButton(
            if (overlayOk) "✓ Floating Overlay Granted" else "! Grant Floating Overlay Permission",
            Color.parseColor(if (overlayOk) "#0F2A22" else "#1E293B"),
            Color.parseColor(if (overlayOk) "#4ADE80" else "#FBBF24")
        )
        val permAccessBtn = makeButton(
            "Enable Accessibility (Always-Allow Actions)",
            Color.parseColor("#1E293B"),
            Color.parseColor("#CBD5E1")
        )
        permCard.addView(permMicBtn)
        permCard.addView(permOverlayBtn)
        permCard.addView(permAccessBtn)

        // --- PRIMARY LAUNCH / STOP BUTTONS ---
        val launchBtn = makeButton("Launch Floating Robot", Color.parseColor("#38BDF8"), Color.parseColor("#020617"))
        val stopBtn = makeButton("Stop Floating Robot", Color.parseColor("#1E293B"), Color.parseColor("#F87171"))

        // Wire handlers
        saveBtn.setOnClickListener {
            val chosenDesign = RobotDesigns.KEYS[designSpinner.selectedItemPosition]
            val chosenSkin = RobotSkins.ALL[skinSpinner.selectedItemPosition].key
            val chosenVoice = voiceKeys[voiceSpinner.selectedItemPosition]
            val chosenLang = langKeys[langSpinner.selectedItemPosition]
            prefs.edit()
                .putString("laptop_url", laptopInput.text.toString().trim())
                .putString("sync_token", tokenInput.text.toString().trim())
                .putString("gemini_key", keyInput.text.toString().trim())
                .putString("elevenlabs_key", elKeyInput.text.toString().trim())
                .putString("robot_design", chosenDesign)
                .putString("robot_skin", chosenSkin)
                .putString("voice_preset", chosenVoice)
                .putString("speech_lang", chosenLang)
                .putBoolean("voice_enabled", voiceChk.isChecked)
                .putBoolean("fast_mode", fastChk.isChecked)
                .apply()

            sendBroadcast(
                Intent(FloatingBotService.ACTION_CHANGE_SKIN)
                    .setPackage(packageName)
                    .putExtra(FloatingBotService.EXTRA_SKIN_KEY, chosenSkin)
                    .putExtra("design_key", chosenDesign)
            )
            Toast.makeText(this, "Settings saved & skin applied!", Toast.LENGTH_SHORT).show()
        }

        testSyncBtn.setOnClickListener {
            val url = laptopInput.text.toString().trim()
            val token = tokenInput.text.toString().trim()
            if (url.isEmpty()) {
                Toast.makeText(this, "Enter your Laptop Sync URL first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            syncBadge.text = "● Testing sync..."
            executor.execute {
                val ok = BrainClient.pingLaptop(url, token)
                runOnUiThread {
                    syncBadge.text = if (ok) "● Laptop Sync Connected" else "● Offline (using Gemini Direct)"
                    syncBadge.setTextColor(Color.parseColor(if (ok) "#4ADE80" else "#FBBF24"))
                    Toast.makeText(
                        this,
                        if (ok) "Laptop sync connected!" else "Couldn't reach laptop — check Wi-Fi/URL",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        permMicBtn.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 200)
            } else {
                Toast.makeText(this, "Microphone already granted!", Toast.LENGTH_SHORT).show()
            }
        }

        permOverlayBtn.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } else {
                Toast.makeText(this, "Overlay already granted!", Toast.LENGTH_SHORT).show()
            }
        }

        permAccessBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        launchBtn.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant Overlay Permission first!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val svc = Intent(this, FloatingBotService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
            Toast.makeText(this, "CyberFox Bot is floating!", Toast.LENGTH_SHORT).show()
        }

        stopBtn.setOnClickListener {
            stopService(Intent(this, FloatingBotService::class.java))
        }

        root.addView(heroCard)
        root.addView(connCard)
        root.addView(skinCard)
        root.addView(permCard)
        root.addView(launchBtn)
        root.addView(stopBtn)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#060B16"))
            addView(root)
        })
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
