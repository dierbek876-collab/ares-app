package com.ares.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object AresBrain {

    private const val ENDPOINT = "https://cloud.ru"
    private const val MODEL_NAME = "GigaChat/GigaChat-4-708B-A41"
    private const val MAX_HISTORY_MESSAGES = 20

    private const val SYSTEM_PROMPT =
        "Ты — голосовой ассистент Арес. Отвечай кратко, по делу и на русском языке, без лишней разметки."

    private val historyLock = Any()
    private val conversationHistory = mutableListOf<JSONObject>()

    fun clearHistory() {
        synchronized(historyLock) {
            conversationHistory.clear()
        }
    }

    fun ask(
        userText: String,
        screenContext: String? = null,
        imageBase64: String? = null,
        fileText: String? = null
    ): String {
        val trimmedInput = userText.trim()
        if (trimmedInput.isEmpty() && fileText.isNullOrBlank() && imageBase64.isNullOrBlank()) {
            return "Скажи или напиши вопрос."
        }

        val cleanKey = BuildConfig.ARES_API_KEY.trim().replace(Regex("\\s+"), "")
        if (cleanKey.isEmpty()) {
            return "Не задан API-ключ ARES_API_KEY."
        }

        val parts = mutableListOf<String>()
        if (!screenContext.isNullOrBlank()) {
            parts.add("Контекст экрана:\n${screenContext.trim()}")
        }
        if (!fileText.isNullOrBlank()) {
            parts.add("Содержимое файла:\n${fileText.trim()}")
        }
        if (trimmedInput.isNotEmpty()) {
            parts.add(trimmedInput)
        }
        val fullUserText = parts.joinToString("\n\n").ifEmpty { "Опиши изображение." }

        val userContent: Any = if (!imageBase64.isNullOrBlank()) {
            val cleanBase64 = imageBase64.trim()
            val dataUrl = if (cleanBase64.startsWith("data:")) {
                cleanBase64
            } else {
                "data:image/jpeg;base64,$cleanBase64"
            }
            JSONArray()
                .put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", fullUserText)
                )
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", dataUrl))
                )
        } else {
            fullUserText
        }

        val messagesPayload = synchronized(historyLock) {
            conversationHistory.add(
                JSONObject()
                    .put("role", "user")
                    .put("content", userContent)
            )
            trimHistoryLocked()

            JSONArray().apply {
                put(
                    JSONObject()
                        .put("role", "system")
                        .put("content", SYSTEM_PROMPT)
                )
                for (item in conversationHistory) {
                    put(item)
                }
            }
        }

        val requestBody = JSONObject()
            .put("model", MODEL_NAME)
            .put("messages", messagesPayload)
            .put("max_tokens", 2500)
            .toString()

        var connection: HttpURLConnection? = null
        return try {
            val url = URL(ENDPOINT)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 60_000
                doOutput = true
                useCaches = false

                setRequestProperty("Authorization", "Bearer $cleanKey")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AresAssistant/1.0"
                )
            }

            OutputStreamWriter(connection.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(requestBody)
                writer.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val rawResponse = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()

            if (code !in 200..299) {
                rollbackLastUserMessage()
                return "Ошибка сервера $code: $rawResponse"
            }

            val reply = extractReplyText(rawResponse)
            if (reply.isEmpty()) {
                rollbackLastUserMessage()
                return "Сервер вернул пустой ответ."
            }

            synchronized(historyLock) {
                conversationHistory.add(
                    JSONObject()
                        .put("role", "assistant")
                        .put("content", reply)
                )
                trimHistoryLocked()
            }
            reply
        } catch (e: Exception) {
            rollbackLastUserMessage()
            "Ошибка соединения: ${e.localizedMessage ?: e.javaClass.simpleName}"
        } finally {
            connection?.disconnect()
        }
    }

    private fun trimHistoryLocked() {
        while (conversationHistory.size > MAX_HISTORY_MESSAGES) {
            conversationHistory.removeAt(0)
        }
        while (conversationHistory.isNotEmpty() && conversationHistory[0].optString("role") != "user") {
            conversationHistory.removeAt(0)
        }
    }

    private fun rollbackLastUserMessage() {
        synchronized(historyLock) {
            if (conversationHistory.isNotEmpty() &&
                conversationHistory.last().optString("role") == "user"
            ) {
                conversationHistory.removeAt(conversationHistory.lastIndex)
            }
        }
    }

    private fun extractReplyText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val firstChoice = choices.optJSONObject(0) ?: return ""
        val message = firstChoice.optJSONObject("message") ?: return ""
        val content = message.optString("content", "")
        return content
            .replace(Regex("(?s)<think>.*?</think>"), "")
            .trim()
    }
}
