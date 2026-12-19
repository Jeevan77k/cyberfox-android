package com.cyberfox.bot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Draws the animated CyberFox cartoon overlay on top of ALL Android apps,
 * supports smooth dragging, floating chat bubble, cute female TTS voice,
 * and AccessibilityService phone actions.
 */
class FloatingBotService : Service(), TextToSpeech.OnInitListener {

    private lateinit var wm: WindowManager
    private lateinit var botView: ImageView
    private lateinit var botParams: WindowManager.LayoutParams

    private var bubbleView: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var replyTextView: TextView? = null

    private val frames = mutableListOf<Bitmap>()
    private val states = mutableMapOf<String, List<Int>>()
    private var currentState = "idle"
    private var frameIdx = 0
    private var facingLeft = false

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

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
            val delay = if (currentState == "walk") 125L else 190L
            handler.postDelayed(this, delay)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        loadSpriteAssets()
        tts = TextToSpeech(this, this)
        createFloatingBot()
        handler.post(animRunnable)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            // Cute, bright female pitch & lively natural cadence
            tts?.setPitch(1.22f)
            tts?.setSpeechRate(1.06f)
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
            .setContentText("Tap her anytime to chat or automate your phone")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        startForeground(1001, notif)
    }

    private fun loadSpriteAssets() {
        val manifestStr = assets.open("cyberfox_manifest.json").bufferedReader().use { it.readText() }
        val json = JSONObject(manifestStr)
        val sheet = BitmapFactory.decodeStream(assets.open("cyberfox_sheet.png"))
        val framesArr = json.getJSONArray("frames")
        for (i in 0 until framesArr.length()) {
            val f = framesArr.getJSONObject(i)
            val crop = Bitmap.createBitmap(sheet, f.getInt("x"), f.getInt("y"), f.getInt("w"), f.getInt("h"))
            frames.add(Bitmap.createScaledBitmap(crop, 210, 210, true))
        }
        val statesObj = json.getJSONObject("states")
        val keys = statesObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = statesObj.getJSONObject(k).getJSONArray("frames")
            val list = mutableListOf<Int>()
            for (j in 0 until arr.length()) list.add(arr.getInt(j))
            states[k] = list
        }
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
            210,
            210,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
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

    private fun toggleChatBubble() {
        if (bubbleView != null) {
            wm.removeView(bubbleView)
            bubbleView = null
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
            setPadding(32, 24, 32, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0F172A"))
                cornerRadius = 36f
                setStroke(3, Color.parseColor("#38BDF8"))
            }
        }

        val title = TextView(this).apply {
            text = "CyberFox · Mobile Companion"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 14f
        }
        val reply = TextView(this).apply {
            text = "Heyy! Ask me anything or tell me what to tap on your phone!"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 12, 0, 16)
        }
        replyTextView = reply

        val input = EditText(this).apply {
            hint = "Ask CyberFox..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 14f
        }

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sendBtn = Button(this).apply {
            text = "Send"
            setOnClickListener {
                val msg = input.text.toString().trim()
                if (msg.isNotEmpty()) {
                    input.setText("")
                    sendPrompt(msg)
                }
            }
        }
        val closeBtn = Button(this).apply {
            text = "Close"
            setOnClickListener { toggleChatBubble() }
        }
        btnRow.addView(sendBtn)
        btnRow.addView(closeBtn)

        card.addView(title)
        card.addView(reply)
        card.addView(input)
        card.addView(btnRow)

        val params = WindowManager.LayoutParams(
            820,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            y = 140
        }

        bubbleView = card
        bubbleParams = params
        wm.addView(card, params)
    }

    private fun sendPrompt(userText: String) {
        setState("think")
        replyTextView?.text = "Thinking..."
        val prefs = getSharedPreferences("cyberfox_prefs", MODE_PRIVATE)
        val laptopUrl = prefs.getString("laptop_url", "") ?: ""
        val syncToken = prefs.getString("sync_token", "") ?: ""
        val apiKey = prefs.getString("gemini_key", "") ?: ""
        val screenCtx = CyberFoxAccessibilityService.instance?.readScreenText() ?: ""

        executor.execute {
            val res = BrainClient.ask(userText, screenCtx, laptopUrl, syncToken, apiKey)
            var cleanReply = res.text

            // Execute optional phone action tag if returned
            val actionRegex = Regex("""\[ACTION:([^\]]+)\]""")
            val match = actionRegex.find(cleanReply)
            if (match != null) {
                val tag = match.groupValues[1]
                cleanReply = cleanReply.replace(match.value, "").trim()
                handler.post { CyberFoxAccessibilityService.instance?.executeActionTag(tag) }
            }

            handler.post {
                replyTextView?.text = "[${res.source}] $cleanReply"
                if (ttsReady && prefs.getBoolean("voice_enabled", true)) {
                    tts?.speak(cleanReply, TextToSpeech.QUEUE_FLUSH, null, "cf_utt")
                } else {
                    setState("idle")
                }
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(animRunnable)
        if (::botView.isInitialized) wm.removeView(botView)
        bubbleView?.let { wm.removeView(it) }
        tts?.shutdown()
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
