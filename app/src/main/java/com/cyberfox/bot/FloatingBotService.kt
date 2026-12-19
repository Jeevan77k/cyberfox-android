package com.cyberfox.bot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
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
import android.widget.ImageView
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
 * Floating AI Flow Bit / CyberFox companion overlay for Android:
 * - 4 live switchable outfits (Casual Vibe, Cozy Look, Minimal Chic, Chibi)
 * - Live push-to-talk SpeechRecognizer voice input with selectable language
 * - ElevenLabs cute female voice (eleven_flash_v2_5) with automatic TTS fallback
 * - Always-allow AccessibilityService actions (no approval popup)
 * - Zero-think fast replies synced with Windows laptop or Gemini Direct
 */
class FloatingBotService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_CHANGE_OUTFIT = "com.cyberfox.bot.ACTION_CHANGE_OUTFIT"
        const val EXTRA_OUTFIT_KEY = "outfit_key"

        val OUTFIT_KEYS = listOf("burgundy_chibi", "casual_vibe", "cozy_look", "minimal_chic", "chibi_flow")
        val OUTFIT_LABELS = mapOf(
            "burgundy_chibi" to "Burgundy Chibi",
            "casual_vibe" to "Casual Vibe",
            "cozy_look" to "Cozy Look",
            "minimal_chic" to "Minimal Chic",
            "chibi_flow" to "Chibi Flow"
        )
        val ELEVENLABS_VOICES = mapOf(
            "el_jessica" to "cgSgspJ2msm6clMCkdW9",
            "el_sarah" to "EXAVITQu4vr4xnSDxMaL",
            "el_lily" to "pFZP5JQG7iQjIQuC4Bku",
            "el_matilda" to "XrExE9yKIg1WjnnlVkGX"
        )
    }

    private lateinit var wm: WindowManager
    private lateinit var botView: ImageView
    private lateinit var botParams: WindowManager.LayoutParams

    private var bubbleView: LinearLayout? = null
    private var replyTextView: TextView? = null
    private var statusTextView: TextView? = null
    private var micButton: Button? = null

    private val frames = mutableListOf<Bitmap>()
    private val states = mutableMapOf<String, List<Int>>()
    private var currentOutfit = "casual_vibe"
    private var currentState = "idle"
    private var frameIdx = 0
    private var facingLeft = false

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val ttsExecutor = Executors.newSingleThreadExecutor()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    private val outfitReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CHANGE_OUTFIT) {
                val key = intent.getStringExtra(EXTRA_OUTFIT_KEY) ?: return
                if (OUTFIT_KEYS.contains(key)) {
                    applyOutfit(key)
                }
            }
        }
    }

    private val animRunnable = object : Runnable {
        override fun run() {
            val seq = states[currentState] ?: listOf(0)
            if (frames.isNotEmpty() && seq.isNotEmpty()) {
                val fid = seq[frameIdx % seq.size].coerceIn(0, frames.lastIndex)
                var bmp = frames[fid]
                if (facingLeft) {
                    val m = Matrix().apply { preScale(-1f, 1f) }
                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, false)
                }
                botView.setImageBitmap(bmp)
                frameIdx = (frameIdx + 1) % seq.size
            }
            val delay = when (currentState) {
                "walk" -> 125L
                "talk" -> 140L
                else -> 190L
            }
            handler.postDelayed(this, delay)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        currentOutfit = prefs.getString("outfit_preset", "burgundy_chibi") ?: "burgundy_chibi"
        if (!OUTFIT_KEYS.contains(currentOutfit)) currentOutfit = "burgundy_chibi"

        loadSpriteAssets(currentOutfit)
        tts = TextToSpeech(this, this)
        createFloatingBot()

        val filter = IntentFilter(ACTION_CHANGE_OUTFIT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(outfitReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(outfitReceiver, filter)
        }

        handler.post(animRunnable)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            tts?.setPitch(1.22f)
            tts?.setSpeechRate(1.08f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    handler.post { setState("talk") }
                }

                override fun onDone(utteranceId: String?) {
                    handler.post { setState("idle") }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handler.post { setState("idle") }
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
            .setContentTitle("CyberFox is floating on your screen")
            .setContentText("Tap her anytime to talk, switch outfits, or automate your phone")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        startForeground(1001, notif)
    }

    private fun applyOutfit(outfitKey: String) {
        currentOutfit = outfitKey
        getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
            .edit()
            .putString("outfit_preset", outfitKey)
            .apply()
        loadSpriteAssets(outfitKey)
        statusTextView?.text = "Outfit: ${OUTFIT_LABELS[outfitKey] ?: outfitKey}"
    }

    private fun cycleOutfit() {
        val idx = OUTFIT_KEYS.indexOf(currentOutfit)
        val next = OUTFIT_KEYS[(idx + 1) % OUTFIT_KEYS.size]
        applyOutfit(next)
    }

    private fun loadSpriteAssets(outfitKey: String) {
        val manifestStr = assets.open("cyberfox_manifest.json").bufferedReader().use { it.readText() }
        val json = JSONObject(manifestStr)
        val sheet = try {
            BitmapFactory.decodeStream(assets.open("outfits/$outfitKey.png"))
        } catch (_: Exception) {
            BitmapFactory.decodeStream(assets.open("cyberfox_sheet.png"))
        }

        val newFrames = mutableListOf<Bitmap>()
        val framesArr = json.getJSONArray("frames")
        for (i in 0 until framesArr.length()) {
            val f = framesArr.getJSONObject(i)
            val crop = Bitmap.createBitmap(
                sheet,
                f.getInt("x"),
                f.getInt("y"),
                f.getInt("w"),
                f.getInt("h")
            )
            newFrames.add(Bitmap.createScaledBitmap(crop, 240, 240, true))
        }
        frames.clear()
        frames.addAll(newFrames)

        states.clear()
        val statesObj = json.getJSONObject("states")
        val keys = statesObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = statesObj.getJSONObject(k).getJSONArray("frames")
            val list = mutableListOf<Int>()
            for (j in 0 until arr.length()) list.add(arr.getInt(j))
            states[k] = list
        }
        frameIdx = 0
    }

    private fun setState(state: String) {
        if (states.containsKey(state) && currentState != state) {
            currentState = state
            frameIdx = 0
        }
    }

    private fun createFloatingBot() {
        botView = ImageView(this)
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        botParams = WindowManager.LayoutParams(
            240,
            240,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 60
            y = 400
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
                    setState("drag")
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    facingLeft = dx < 0
                    botParams.x = startX + dx
                    botParams.y = startY + dy
                    wm.updateViewLayout(botView, botParams)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    setState("idle")
                    if (!moved) toggleChatBubble()
                    true
                }

                else -> false
            }
        }

        wm.addView(botView, botParams)
    }

    private fun makeSmallButton(label: String, bgHex: String = "#1E293B", textHex: String = "#38BDF8"): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor(textHex))
            isAllCaps = false
            setPadding(16, 8, 16, 8)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 18f
                setStroke(2, Color.parseColor("#334155"))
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
            setPadding(30, 22, 30, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F00F172A"))
                cornerRadius = 36f
                setStroke(3, Color.parseColor("#38BDF8"))
            }
        }

        val title = TextView(this).apply {
            text = "CyberFox · AI Flow Bit"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 14f
        }
        val status = TextView(this).apply {
            text = "Outfit: ${OUTFIT_LABELS[currentOutfit] ?: currentOutfit} · Ready"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
            setPadding(0, 2, 0, 6)
        }
        statusTextView = status

        val reply = TextView(this).apply {
            text = "Heyy! Tap Mic to talk live, or ask me to do anything on your phone!"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 8, 0, 14)
        }
        replyTextView = reply

        // Quick action chips row
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        val screenChip = makeSmallButton("Screen")
        screenChip.setOnClickListener {
            sendPrompt("Look at my screen and briefly tell me what you see.")
        }
        val outfitChip = makeSmallButton("Outfit")
        outfitChip.setOnClickListener { cycleOutfit() }
        val stopChip = makeSmallButton("Stop", "#1E293B", "#F87171")
        stopChip.setOnClickListener {
            stopAllAudio()
            stopVoiceInput()
            statusTextView?.text = "Stopped"
        }
        val clearChip = makeSmallButton("Clear", "#1E293B", "#CBD5E1")
        clearChip.setOnClickListener {
            replyTextView?.text = "Fresh start! What can I do for you?"
            statusTextView?.text = "Cleared"
        }
        chipRow.addView(screenChip)
        chipRow.addView(outfitChip)
        chipRow.addView(stopChip)
        chipRow.addView(clearChip)

        val input = EditText(this).apply {
            hint = "Ask CyberFox..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 14f
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }
        val micBtn = makeSmallButton("Mic", "#1E293B", "#38BDF8")
        micBtn.setOnClickListener {
            if (isListening) stopVoiceInput() else startVoiceInput()
        }
        micButton = micBtn

        val sendBtn = makeSmallButton("Send", "#38BDF8", "#020617")
        sendBtn.setOnClickListener {
            val msg = input.text.toString().trim()
            if (msg.isNotEmpty()) {
                input.setText("")
                sendPrompt(msg)
            }
        }
        val closeBtn = makeSmallButton("Close", "#1E293B", "#CBD5E1")
        closeBtn.setOnClickListener { toggleChatBubble() }

        btnRow.addView(micBtn)
        btnRow.addView(sendBtn)
        btnRow.addView(closeBtn)

        card.addView(title)
        card.addView(status)
        card.addView(reply)
        card.addView(chipRow)
        card.addView(input)
        card.addView(btnRow)

        val params = WindowManager.LayoutParams(
            880,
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

    private fun startVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusTextView?.text = "Speech recognition unavailable on this device"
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
                        setState("think")
                    }

                    override fun onBeginningOfSpeech() {
                        statusTextView?.text = "Hearing you..."
                    }

                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        statusTextView?.text = "Transcribing..."
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        micButton?.text = "Mic"
                        statusTextView?.text = "Didn't catch that (tap Mic to retry)"
                        setState("idle")
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        micButton?.text = "Mic"
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val heard = list?.firstOrNull()?.trim() ?: ""
                        if (heard.isNotEmpty()) {
                            statusTextView?.text = "Heard: $heard"
                            sendPrompt(heard)
                        } else {
                            statusTextView?.text = "No speech detected"
                            setState("idle")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = list?.firstOrNull()?.trim() ?: ""
                        if (partial.isNotEmpty()) {
                            statusTextView?.text = partial
                        }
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
        setState("idle")
    }

    private fun speakCuteVoice(text: String) {
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        if (!prefs.getBoolean("voice_enabled", true)) {
            setState("idle")
            return
        }
        val clean = text.replace(Regex("[`*_#>]"), "").trim()
        if (clean.isEmpty()) {
            setState("idle")
            return
        }

        val elKey = prefs.getString("elevenlabs_key", "")?.trim() ?: ""
        val voicePreset = prefs.getString("voice_preset", "el_jessica") ?: "el_jessica"
        val voiceId = ELEVENLABS_VOICES[voicePreset] ?: "cgSgspJ2msm6clMCkdW9"

        if (elKey.isNotEmpty()) {
            ttsExecutor.execute {
                val played = tryPlayElevenLabs(clean, elKey, voiceId)
                if (!played) {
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
            setState("idle")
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
            FileOutputStream(tempFile).use { out ->
                conn.inputStream.copyTo(out)
            }
            handler.post {
                try {
                    stopAllAudio()
                    setState("talk")
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .build()
                        )
                        setDataSource(tempFile.absolutePath)
                        setOnCompletionListener {
                            setState("idle")
                            tempFile.delete()
                            it.release()
                            mediaPlayer = null
                        }
                        setOnErrorListener { mp, _, _ ->
                            setState("idle")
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
                    setState("idle")
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun sendPrompt(userText: String) {
        stopAllAudio()
        setState("think")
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

            // Always-allow action execution (no approval popup)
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
        handler.removeCallbacks(animRunnable)
        stopVoiceInput()
        stopAllAudio()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(outfitReceiver)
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
