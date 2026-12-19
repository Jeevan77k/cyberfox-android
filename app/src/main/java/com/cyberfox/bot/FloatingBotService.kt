package com.cyberfox.bot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Floating futuristic robot companion overlay for Android (v2.0):
 * - Live 30 FPS vector RobotAvatarView (blinking, hovering, talking EQ, thinking dots, listening sonar)
 * - 3 live switchable skins (Arctic Cyan, Sakura Coral, Midnight Neon)
 * - Modern glassmorphism chat bubble matching active skin accent
 * - Smart local chips: Screen, Battery, 5m Timer, Skin, Mic, Stop, Clear
 * - ElevenLabs cute female voice (eleven_flash_v2_5) with automatic TTS fallback
 */
class FloatingBotService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_CHANGE_SKIN = "com.cyberfox.bot.ACTION_CHANGE_SKIN"
        const val EXTRA_SKIN_KEY = "skin_key"
        const val ACTION_CHANGE_OUTFIT = ACTION_CHANGE_SKIN
        const val EXTRA_OUTFIT_KEY = EXTRA_SKIN_KEY
    }

    private lateinit var wm: WindowManager
    private lateinit var botView: RobotAvatarView
    private lateinit var botParams: WindowManager.LayoutParams

    private var bubbleView: LinearLayout? = null
    private var replyTextView: TextView? = null
    private var statusTextView: TextView? = null
    private var micButton: Button? = null

    private var currentSkin: RobotSkin = RobotSkins.ALL.first()
    private var currentDesign: String = "hover_orb"
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val ttsExecutor = Executors.newSingleThreadExecutor()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var activeTimerRunnable: Runnable? = null

    private val skinReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CHANGE_SKIN) {
                intent.getStringExtra(EXTRA_SKIN_KEY)?.let { applySkin(it) }
                intent.getStringExtra("design_key")?.let { d ->
                    currentDesign = d
                    if (::botView.isInitialized) botView.design = d
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        currentSkin = RobotSkins.byKey(prefs.getString("robot_skin", "arctic_cyan"))
        currentDesign = prefs.getString("robot_design", "hover_orb") ?: "hover_orb"

        tts = TextToSpeech(this, this)
        createFloatingBot()

        val filter = IntentFilter(ACTION_CHANGE_SKIN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(skinReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(skinReceiver, filter)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            tts?.setPitch(1.22f)
            tts?.setSpeechRate(1.08f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    handler.post { botView.state = "talk" }
                }

                override fun onDone(utteranceId: String?) {
                    handler.post { botView.state = "idle" }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handler.post { botView.state = "idle" }
                }
            })
            ttsReady = true
        }
    }

    private fun startForegroundNotification() {
        val channelId = "cyberfox_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "CyberFox Floating Companion",
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("CyberFox Bot is floating")
            .setContentText("Tap your robot anytime to chat, check battery, or set a timer")
            .setSmallIcon(R.drawable.ic_launcher)
            .setOngoing(true)
            .build()
        startForeground(1001, notif)
    }

    private fun applySkin(skinKey: String) {
        currentSkin = RobotSkins.byKey(skinKey)
        getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
            .edit()
            .putString("robot_skin", currentSkin.key)
            .apply()
        if (::botView.isInitialized) {
            botView.skin = currentSkin
        }
        bubbleView?.background = GradientDrawable().apply {
            setColor(Color.parseColor("#EB0B1220"))
            cornerRadius = 46f
            setStroke(3, currentSkin.accent)
        }
        statusTextView?.text = "Skin: ${currentSkin.label}"
    }

    private fun cycleDesign() {
        val idx = RobotDesigns.KEYS.indexOf(currentDesign)
        val next = RobotDesigns.KEYS[(idx + 1) % RobotDesigns.KEYS.size]
        currentDesign = next
        getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
            .edit().putString("robot_design", next).apply()
        if (::botView.isInitialized) botView.design = next
        statusTextView?.text = "Bot: ${RobotDesigns.labelOf(next)}"
    }

    private fun cycleSkin() {
        val idx = RobotSkins.ALL.indexOfFirst { it.key == currentSkin.key }
        val next = RobotSkins.ALL[(idx + 1) % RobotSkins.ALL.size]
        applySkin(next.key)
    }

    private fun createFloatingBot() {
        botView = RobotAvatarView(this).apply {
            skin = currentSkin
            design = currentDesign
            state = "idle"
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        botParams = WindowManager.LayoutParams(
            230,
            230,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 60
            y = 420
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        botView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = botParams.x
                    startY = botParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    botView.state = "drag"
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        botView.state = "walk"
                        botView.facingLeft = dx < 0
                    }
                    botParams.x = startX + dx
                    botParams.y = startY + dy
                    wm.updateViewLayout(botView, botParams)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    botView.state = if (isListening) "listen" else "idle"
                    if (!moved) toggleChatBubble()
                    true
                }

                else -> false
            }
        }

        wm.addView(botView, botParams)
    }

    private fun makeChipButton(label: String, bgColor: Int, textColor: Int, borderColor: Int = Color.parseColor("#334155")): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(textColor)
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(22, 12, 22, 12)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 24f
                setStroke(2, borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 10, 0)
            }
        }
    }

    private fun toggleChatBubble() {
        if (bubbleView != null) {
            stopVoiceInput()
            wm.removeView(bubbleView)
            bubbleView = null
            replyTextView = null
            statusTextView = null
            micButton = null
            return
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 28, 34, 28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB0B1220"))
                cornerRadius = 46f
                setStroke(3, currentSkin.accent)
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "● CyberFox Bot"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeChip = makeChipButton("×", Color.parseColor("#1E293B"), Color.parseColor("#CBD5E1"))
        closeChip.setOnClickListener { toggleChatBubble() }
        headerRow.addView(title)
        headerRow.addView(closeChip)

        val status = TextView(this).apply {
            text = "${currentSkin.label} · Ready"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
            setPadding(0, 4, 0, 12)
        }
        statusTextView = status

        val replyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#BF020617"))
                cornerRadius = 28f
                setStroke(2, Color.parseColor("#334155"))
            }
        }
        val reply = TextView(this).apply {
            text = "Heyy! Tap Mic to talk live, or use the quick chips below."
            setTextColor(Color.parseColor("#F1F5F9"))
            textSize = 13f
        }
        replyBox.addView(reply)
        replyTextView = reply

        // Quick smart chips row 1
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 14, 0, 10)
        }
        val screenChip = makeChipButton("Screen", Color.parseColor("#1E293B"), Color.parseColor("#E2E8F0"))
        screenChip.setOnClickListener {
            sendPrompt("Look at my screen and briefly tell me what you see.")
        }
        val batteryChip = makeChipButton("Battery", Color.parseColor("#1E293B"), Color.parseColor("#E2E8F0"))
        batteryChip.setOnClickListener { checkBattery() }
        val timerChip = makeChipButton("Timer 5m", Color.parseColor("#1E293B"), Color.parseColor("#E2E8F0"))
        timerChip.setOnClickListener { startQuickTimer(5) }
        val botChip = makeChipButton("Bot", Color.parseColor("#1E293B"), currentSkin.accentGlow)
        botChip.setOnClickListener { cycleDesign() }
        val skinChip = makeChipButton("Skin", Color.parseColor("#1E293B"), currentSkin.accentGlow)
        skinChip.setOnClickListener { cycleSkin() }
        chipRow.addView(screenChip)
        chipRow.addView(batteryChip)
        chipRow.addView(timerChip)
        chipRow.addView(botChip)
        chipRow.addView(skinChip)

        val input = EditText(this).apply {
            hint = "Ask CyberFox anything..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60F172A"))
                cornerRadius = 26f
                setStroke(2, currentSkin.accent)
            }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 12, 0, 0)
        }
        val micBtn = makeChipButton("Mic", Color.parseColor("#1E293B"), currentSkin.accentGlow, currentSkin.accent)
        micBtn.setOnClickListener {
            if (isListening) stopVoiceInput() else startVoiceInput()
        }
        micButton = micBtn

        val sendBtn = makeChipButton("Send", currentSkin.accent, Color.parseColor("#020617"), currentSkin.accent)
        sendBtn.setOnClickListener {
            val msg = input.text.toString().trim()
            if (msg.isNotEmpty()) {
                input.setText("")
                sendPrompt(msg)
            }
        }
        val stopChip = makeChipButton("Stop", Color.parseColor("#1E293B"), Color.parseColor("#F87171"))
        stopChip.setOnClickListener {
            stopAllAudio()
            stopVoiceInput()
            statusTextView?.text = "Stopped"
        }
        val clearChip = makeChipButton("Clear", Color.parseColor("#1E293B"), Color.parseColor("#CBD5E1"))
        clearChip.setOnClickListener {
            replyTextView?.text = "Fresh start! What can I do for you?"
            statusTextView?.text = "Cleared"
        }

        btnRow.addView(micBtn)
        btnRow.addView(sendBtn)
        btnRow.addView(stopChip)
        btnRow.addView(clearChip)

        card.addView(headerRow)
        card.addView(status)
        card.addView(replyBox)
        card.addView(chipRow)
        card.addView(input)
        card.addView(btnRow)

        val params = WindowManager.LayoutParams(
            900,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            y = 110
        }

        bubbleView = card
        wm.addView(card, params)
    }

    private fun checkBattery() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val msg = "Battery is at $pct% (${if (charging) "charging" else "on battery"})."
        replyTextView?.text = msg
        statusTextView?.text = "Battery checked"
        speakCuteVoice(msg)
    }

    private fun startQuickTimer(minutes: Int) {
        activeTimerRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            val alert = "Hey! Your $minutes-minute timer is up!"
            replyTextView?.text = alert
            statusTextView?.text = "Timer done!"
            speakCuteVoice(alert)
        }
        activeTimerRunnable = r
        handler.postDelayed(r, minutes * 60_000L)
        val msg = "Got it! Timer set for $minutes minutes."
        replyTextView?.text = msg
        statusTextView?.text = "Timer active: ${minutes}m"
        speakCuteVoice(msg)
    }

    private fun startVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusTextView?.text = "Speech recognition unavailable"
            return
        }
        stopAllAudio()
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                        micButton?.text = "Stop"
                        statusTextView?.text = "Listening... speak now!"
                        botView.state = "listen"
                    }

                    override fun onBeginningOfSpeech() {
                        statusTextView?.text = "Hearing you..."
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        botView.audioLevel = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        statusTextView?.text = "Transcribing..."
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        botView.audioLevel = 0f
                        micButton?.text = "Mic"
                        statusTextView?.text = "Didn't catch that (tap Mic)"
                        botView.state = "idle"
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        botView.audioLevel = 0f
                        micButton?.text = "Mic"
                        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim() ?: ""
                        if (heard.isNotEmpty()) {
                            statusTextView?.text = "Heard: $heard"
                            sendPrompt(heard)
                        } else {
                            statusTextView?.text = "No speech detected"
                            botView.state = "idle"
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim() ?: ""
                        if (partial.isNotEmpty()) statusTextView?.text = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }

        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        val lang = prefs.getString("speech_lang", "en-US") ?: "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (exc: Exception) {
            statusTextView?.text = "Mic error: ${exc.message}"
        }
    }

    private fun stopVoiceInput() {
        isListening = false
        botView.audioLevel = 0f
        micButton?.text = "Mic"
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun stopAllAudio() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        if (::botView.isInitialized) botView.state = "idle"
    }

    private fun speakCuteVoice(text: String) {
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean("voice_enabled", true)) {
            botView.state = "idle"
            return
        }
        val clean = text.replace(Regex("[`*_#>]"), "").trim()
        if (clean.isEmpty()) {
            botView.state = "idle"
            return
        }

        val elKey = prefs.getString("elevenlabs_key", "")?.trim() ?: ""
        val voicePreset = prefs.getString("voice_preset", "el_jessica") ?: "el_jessica"
        val voiceId = when (voicePreset) {
            "el_sarah" -> "EXAVITQu4vr4xnSDxMaL"
            "el_lily" -> "pFZP5JQG7iQjIQuC4Bku"
            "el_matilda" -> "XrExE9yKIg1WjnnlVkGX"
            else -> "cgSgspJ2msm6clMCkdW9"
        }

        if (elKey.isNotEmpty()) {
            ttsExecutor.execute {
                if (!tryPlayElevenLabs(clean, elKey, voiceId)) {
                    handler.post { speakAndroidFallback(clean) }
                }
            }
        } else {
            speakAndroidFallback(clean)
        }
    }

    private fun speakAndroidFallback(clean: String) {
        if (ttsReady) {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "cf_utt")
        } else {
            botView.state = "idle"
        }
    }

    private fun tryPlayElevenLabs(text: String, apiKey: String, voiceId: String): Boolean {
        return try {
            val url = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("xi-api-key", apiKey)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }
            val settings = JSONObject().apply {
                put("stability", 0.38)
                put("similarity_boost", 0.85)
                put("style", 0.55)
                put("use_speaker_boost", true)
            }
            val payload = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_flash_v2_5")
                put("voice_settings", settings)
            }
            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
            if (conn.responseCode !in 200..299) return false

            val tempFile = File.createTempFile("cf_el_", ".mp3", cacheDir)
            FileOutputStream(tempFile).use { out -> conn.inputStream.copyTo(out) }
            handler.post {
                try {
                    stopAllAudio()
                    botView.state = "talk"
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .build()
                        )
                        setDataSource(tempFile.absolutePath)
                        setOnCompletionListener {
                            botView.state = "idle"
                            tempFile.delete()
                            it.release()
                            mediaPlayer = null
                        }
                        setOnErrorListener { mp, _, _ ->
                            botView.state = "idle"
                            tempFile.delete()
                            mp.release()
                            mediaPlayer = null
                            true
                        }
                        prepare()
                        start()
                    }
                } catch (_: Exception) {
                    tempFile.delete()
                    botView.state = "idle"
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sendPrompt(userText: String) {
        stopAllAudio()
        botView.state = "think"
        replyTextView?.text = "Thinking..."
        statusTextView?.text = "Thinking..."

        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        val laptopUrl = prefs.getString("laptop_url", "") ?: ""
        val syncToken = prefs.getString("sync_token", "") ?: ""
        val apiKey = prefs.getString("gemini_key", "") ?: ""
        val concise = prefs.getBoolean("fast_mode", true)
        val screenCtx = CyberFoxAccessibilityService.instance?.readScreenText() ?: ""

        executor.execute {
            val res = BrainClient.ask(userText, screenCtx, laptopUrl, syncToken, apiKey, concise)
            var cleanReply = res.text

            val actionRegex = Regex("""\[ACTION:([^\]]+)\]""")
            val match = actionRegex.find(cleanReply)
            if (match != null) {
                val tag = match.groupValues[1]
                cleanReply = cleanReply.replace(match.value, "").trim()
                handler.post { CyberFoxAccessibilityService.instance?.executeActionTag(tag) }
            }

            handler.post {
                replyTextView?.text = "[${res.source}] $cleanReply"
                statusTextView?.text = "Ready · ${res.source}"
                speakCuteVoice(cleanReply)
            }
        }
    }

    override fun onDestroy() {
        activeTimerRunnable?.let { handler.removeCallbacks(it) }
        stopVoiceInput()
        stopAllAudio()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(skinReceiver)
        } catch (_: Exception) {
        }
        if (::botView.isInitialized) wm.removeView(botView)
        bubbleView?.let { wm.removeView(it) }
        tts?.shutdown()
        executor.shutdownNow()
        ttsExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
