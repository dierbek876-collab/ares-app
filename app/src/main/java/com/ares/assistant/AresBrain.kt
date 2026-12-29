package com.ares.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AresBrain {
    private const val ENDPOINT =
        "https://cloud.ru"

    private const val MODEL = "GigaChat/GigaChat-4-708B-A41"
    private const val SYSTEM_PROMPT =
        "Ты — Арес, удобный и живой голосовой помощник на каждый день. " +
            "Говори просто, спокойно и по делу, без лишних символов и разметки, " +
            "так как ответ озвучивается голосом."

    private const val MAX_HISTORY_MESSAGES = 12
    private val historyLock = Any()
    private val history = JSONArray()

    fun clearHistory() {
        synchronized(historyLock) {
            while (history.length() > 0) {
                history.remove(0)
            }
        }
    }

    fun ask(
        userText: String,
        imageBase64Jpeg: String? = null,
        attachedFileName: String? = null,
        attachedFileText: String? = null
    ): String {
        val apiKey = BuildConfig.ARES_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "null") {
            return "Не задан ключ ARES_API_KEY при сборке приложения."
        }

        val combinedText = buildString {
            if (userText.isNotBlank()) append(userText.trim())
            if (!attachedFileName.isNullOrBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("[Файл: ").append(attachedFileName).append("]\n")
                append(attachedFileText.orEmpty())
            }
            if (isEmpty() && !imageBase64Jpeg.isNullOrBlank()) {
                append("Опиши это изображение и ответь по его содержимому.")
            }
        }

        if (combinedText.isBlank()) {
            return "Пустой запрос."
        }

        val userContent: Any = if (!imageBase64Jpeg.isNullOrBlank()) {
            JSONArray()
                .put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", combinedText)
                )
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                        )
                )
        } else {
            combinedText
        }

        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", SYSTEM_PROMPT)
            )

        synchronized(historyLock) {
            var startIdx = (history.length() - MAX_HISTORY_MESSAGES).coerceAtLeast(0)
            while (startIdx < history.length() &&
                history.getJSONObject(startIdx).optString("role") != "user"
            ) {
                startIdx++
            }
            for (i in startIdx until history.length()) {
                val item = history.getJSONObject(i)
                messages.put(JSONObject(item.toString()))
            }
        }

        messages.put(
            JSONObject()
                .put("role", "user")
                .put("content", userContent)
        )

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 60000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

            val payload = JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 2500)
                .put("messages", messages)
                .toString()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                return "Ошибка сервера $code: ${raw.take(350)}"
            }

            val choices = JSONObject(raw).optJSONArray("choices")
            val message = choices?.optJSONObject(0)?.optJSONObject("message")
            val content = if (message != null && !message.isNull("content")) {
                message.optString("content", "")
            } else {
                ""
            }

            val cleanedReply = content
                .replace(Regex("<think>[\\s\\S]*?</think>"), "")
                .replace(Regex("<think>[\\s\\S]*$"), "")
                .replace(Regex("[*_`#]+"), "")
                .trim()
                .ifEmpty { "Модель вернула пустой ответ." }

            synchronized(historyLock) {
                history.put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", combinedText)
                )
                history.put(
                    JSONObject()
                        .put("role", "assistant")
                        .put("content", cleanedReply)
                )
            }

            cleanedReply
        } catch (t: Throwable) {
            "Ошибка (${t.javaClass.simpleName}): ${t.message ?: "без описания"}"
        } finally {
            conn?.disconnect()
        }
    }
}
