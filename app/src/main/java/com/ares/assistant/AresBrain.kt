package com.ares.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AresBrain {
    private const val ENDPOINT =
        "https://" + "foundation-models.api.cloud.ru/v1/chat/completions"
    private const val MODEL = "GigaChat/GigaChat-4-708B-A41"
    private const val SYSTEM_PROMPT =
        "Ты — Арес, удобный и живой голосовой помощник на каждый день. " +
            "Говори просто, спокойно и по делу, без лишних символов и разметки, " +
            "так как ответ озвучивается голосом."

    fun ask(userText: String): String {
        val apiKey = BuildConfig.ARES_API_KEY.trim()
        if (apiKey.isEmpty()) {
            return "Не задан ключ ARES_API_KEY при сборке приложения."
        }

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            .put(JSONObject().put("role", "user").put("content", userText))

        val payload = JSONObject()
            .put("model", MODEL)
            .put("messages", messages)
            .toString()

        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()

        if (code !in 200..299) {
            return "Ошибка сервера $code"
        }

        val content = JSONObject(raw)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")

        return content
            .replace(Regex("<think>[\\s\\S]*?</think>"), "")
            .replace(Regex("[*_`#]+"), "")
            .trim()
    }
}
