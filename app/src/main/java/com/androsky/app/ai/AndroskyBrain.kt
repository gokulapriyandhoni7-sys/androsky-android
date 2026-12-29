package com.androsky.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AndroskyPlan(
    val action: String,          // call | whatsapp | youtube_search | open_app | settings | web_search | back | home | recents | scroll_down | tap_text | reply
    val target: String = "",     // contact name, phone number, app name, query, or button label
    val message: String = "",    // message text for WhatsApp
    val reply: String = "",      // spoken/displayed reply
    val source: String = "offline"
)

class AndroskyBrain {

    suspend fun planCommand(command: String, apiKey: String, useGemini: Boolean): AndroskyPlan {
        if (useGemini && apiKey.isNotBlank()) {
            try {
                return withContext(Dispatchers.IO) {
                    callGemini31FlashLite(command, apiKey.trim())
                }
            } catch (_: Exception) {
                // Gracefully fall back to offline planner if API fails or offline
            }
        }
        return parseOffline(command)
    }

    private fun callGemini31FlashLite(command: String, apiKey: String): AndroskyPlan {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent?key=$apiKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }

        val prompt = """
            You are Androsky, a hands-free Android AI agent.
            Convert the user command into a single JSON object ONLY (no markdown, no explanation).
            Keys:
            - "action": one of ["call","whatsapp","youtube_search","open_app","settings","web_search","back","home","recents","scroll_down","tap_text","reply"]
            - "target": contact name, phone number, app name, search query, or UI label
            - "message": message text (only for whatsapp)
            - "reply": short friendly spoken confirmation
            User command: "$command"
        """.trimIndent()

        val body = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", prompt)
                ))
            ))
        }

        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val responseText = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) throw RuntimeException("HTTP $code")

        val json = JSONObject(responseText)
        val rawText = json.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val parsed = JSONObject(rawText)
        return AndroskyPlan(
            action = parsed.optString("action", "reply"),
            target = parsed.optString("target", ""),
            message = parsed.optString("message", ""),
            reply = parsed.optString("reply", "Done."),
            source = "gemini-3.1-flash-lite"
        )
    }

    fun parseOffline(command: String): AndroskyPlan {
        val trimmed = command.trim()
        val lower = trimmed.lowercase()

        // 1. WhatsApp message: "send hi message to 8248831280 via whatsapp"
        if (lower.contains("whatsapp")) {
            val numberMatch = Regex("(\\+?\\d[\\d\\s-]{7,14}\\d)").find(trimmed)
            val phone = numberMatch?.value?.replace(Regex("[^\\d+]"), "") ?: ""
            val msg = extractWhatsAppMessage(trimmed)
            return AndroskyPlan(
                action = "whatsapp",
                target = phone,
                message = msg,
                reply = "Opening WhatsApp to send \"$msg\" to ${if (phone.isNotBlank()) phone else "contact"}.",
                source = "offline"
            )
        }

        // 2. Call command: "call amma"
        val callMatch = Regex("^call\\s+(.+)", RegexOption.IGNORE_CASE).find(trimmed)
        if (callMatch != null) {
            val contact = callMatch.groupValues[1].trim()
            return AndroskyPlan(
                action = "call",
                target = contact,
                reply = "Calling $contact hands-free.",
                source = "offline"
            )
        }

        // 3. YouTube search
        if (lower.contains("youtube")) {
            val q = trimmed
                .replace(Regex("open\\s+youtube\\s*(and)?\\s*(search|play)?", RegexOption.IGNORE_CASE), "")
                .replace(Regex("youtube", RegexOption.IGNORE_CASE), "")
                .trim()
            return AndroskyPlan(
                action = if (q.isNotBlank()) "youtube_search" else "open_app",
                target = if (q.isNotBlank()) q else "youtube",
                reply = if (q.isNotBlank()) "Searching YouTube for $q." else "Opening YouTube.",
                source = "offline"
            )
        }

        // 4. Settings shortcuts
        if (lower.contains("bluetooth") || lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("brightness") || lower.contains("settings")) {
            return AndroskyPlan(
                action = "settings",
                target = lower,
                reply = "Opening Android settings.",
                source = "offline"
            )
        }

        // 5. Navigation commands
        if (lower == "go back" || lower == "back") {
            return AndroskyPlan(action = "back", reply = "Going back.", source = "offline")
        }
        if (lower == "go home" || lower == "home") {
            return AndroskyPlan(action = "home", reply = "Going home.", source = "offline")
        }
        if (lower.contains("scroll down")) {
            return AndroskyPlan(action = "scroll_down", reply = "Scrolling down.", source = "offline")
        }
        if (lower.startsWith("tap ")) {
            val label = trimmed.substring(4).trim()
            return AndroskyPlan(action = "tap_text", target = label, reply = "Tapping $label.", source = "offline")
        }

        // 6. Open generic app
        if (lower.startsWith("open ")) {
            val app = trimmed.substring(5).trim()
            return AndroskyPlan(action = "open_app", target = app, reply = "Opening $app.", source = "offline")
        }

        // 7. Fallback web / background search
        return AndroskyPlan(
            action = "web_search",
            target = trimmed,
            reply = "Running background search for $trimmed.",
            source = "offline"
        )
    }

    private fun extractWhatsAppMessage(raw: String): String {
        val m1 = Regex("send\\s+(?:the\\s+)?(.+?)\\s+(?:message\\s+)?to\\s+", RegexOption.IGNORE_CASE).find(raw)
        if (m1 != null) return m1.groupValues[1].trim().trim('"')
        return "hi"
    }
}
