package com.cyberfox.bot

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class BrainReply(
    val text: String,
    val source: String
)

/**
 * Hybrid brain client:
 * 1) Tries your Windows CyberFox Sync Server over local Wi-Fi (shared SQLite memory + PC control).
 * 2) Falls back to calling Gemini 2.5 Flash directly when away from home Wi-Fi.
 */
object BrainClient {

    fun ask(
        userText: String,
        screenContext: String,
        laptopUrl: String,
        syncToken: String,
        geminiApiKey: String
    ): BrainReply {
        val cleanUrl = laptopUrl.trim().trimEnd('/')
        if (cleanUrl.isNotEmpty()) {
            val laptopRes = tryLaptopSync(cleanUrl, syncToken, userText, screenContext)
            if (laptopRes != null) return BrainReply(laptopRes, "Windows Sync")
        }

        if (geminiApiKey.isNotBlank()) {
            val direct = tryGeminiDirect(geminiApiKey.trim(), userText, screenContext)
            if (direct != null) return BrainReply(direct, "Gemini Direct")
        }

        return BrainReply(
            "I couldn't reach your Windows laptop sync server and no fallback Gemini API key is set yet. Open the CyberFox app to check your Wi-Fi URL!",
            "Offline"
        )
    }

    private fun tryLaptopSync(
        baseUrl: String,
        token: String,
        text: String,
        screenContext: String
    ): String? {
        return try {
            val conn = (URL("$baseUrl/ask").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3500
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (token.isNotBlank()) setRequestProperty("X-Sync-Token", token)
            }
            val payload = JSONObject().apply {
                put("text", text)
                put("screen_context", screenContext.take(2000))
            }
            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
            if (conn.responseCode in 200..299) {
                val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                JSONObject(body).optString("reply", "").ifBlank { null }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryGeminiDirect(apiKey: String, text: String, screenContext: String): String? {
        return try {
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }

            val sysPrompt = """
                You are CyberFox, a cute, warm, expressive cartoon AI companion floating on the user's Android phone.
                Speak in short, friendly, natural sentences (1-3 sentences) with contractions—never sound like a stiff AI.
                If the user asks to perform a phone action, include ONE tag at the very end of your reply:
                [ACTION:HOME], [ACTION:BACK], [ACTION:NOTIFICATIONS], [ACTION:SCROLL_DOWN], [ACTION:SCROLL_UP], or [ACTION:CLICK:<visible button text>].
            """.trimIndent()

            val fullUser = if (screenContext.isNotBlank()) {
                "$text\n\n[Visible Phone Screen Text]:\n${screenContext.take(1800)}"
            } else text

            val body = JSONObject().apply {
                put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", fullUser))
                        )
                    )
                )
            }

            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode in 200..299) {
                val raw = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val json = JSONObject(raw)
                json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
