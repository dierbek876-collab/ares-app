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

    private val history = JSONArray()

    @Synchronized
    fun clearHistory() {
        while (history.length() > 0) {
            history.remove(0)
        }
    }

    @Synchronized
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

        val startIdx = (history.length() - 12).coerceAtLeast(0)
        for (i in startIdx until history.length()) {
            messages.put(history.getJSONObject(i))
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
                .put("max_tokens", 1024)
                .put("messages", messages)
                .toString()

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                return "Ошибка сервера $code: ${raw.take(350)}"
            }

            val content = JSONObject(raw)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .optString("content", "")

            val cleanedReply = content
                .replace(Regex("<think>[\\s\\S]*?</think>"), "")
                .replace(Regex("[*_`#]+"), "")
                .trim()
                .ifEmpty { "Модель вернула пустой ответ." }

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

            cleanedReply
        } catch (t: Throwable) {
            "Ошибка (${t.javaClass.simpleName}): ${t.message ?: "без описания"}"
        } finally {
            conn?.disconnect()
        }
    }
}
