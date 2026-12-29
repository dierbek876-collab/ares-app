package com.ares.assistant

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

object AresBrain {

    private const val ENDPOINT =
        "https://" + "foundation-models.api.cloud.ru" + "/v1/chat/completions"
    private const val MODEL_NAME = "GigaChat/GigaChat-4-708B-A41"
    private const val MAX_HISTORY_MESSAGES = 20

    private const val SYSTEM_PROMPT =
        "Ты — голосовой ассистент Арес. Отвечай кратко, по делу и на русском языке, без лишней разметки."

    @Volatile
    var pendingMessageRecipient: String? = null

    @Volatile
    var pendingMessageText: String? = null

    private val historyLock = Any()
    private val conversationHistory = mutableListOf<JSONObject>()

    private val customSslSocketFactory: SSLSocketFactory? by lazy {
        buildAndroidUserAndSystemSslFactory()
    }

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

        handleLocalMessageCommand(trimmedInput)?.let { return it }
        handleLocalCallCommand(trimmedInput)?.let { return it }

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
                if (this is HttpsURLConnection) {
                    customSslSocketFactory?.let { sslSocketFactory = it }
                }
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
        private fun buildAndroidUserAndSystemSslFactory(): SSLSocketFactory? {
        return try {
            val combinedStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
            }
            var index = 0

            val defaultTmf = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm()
            ).apply {
                init(null as KeyStore?)
            }
            defaultTmf.trustManagers
                .filterIsInstance<X509TrustManager>()
                .forEach { tm ->
                    tm.acceptedIssuers.forEach { cert ->
                        combinedStore.setCertificateEntry("sys_${index++}", cert)
                    }
                }

            val androidCaStore = KeyStore.getInstance("AndroidCAStore").apply {
                load(null, null)
            }
            val aliases = androidCaStore.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                val cert = androidCaStore.getCertificate(alias)
                if (cert != null) {
                    combinedStore.setCertificateEntry("ca_${index++}_$alias", cert)
                }
            }

            val tmf = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm()
            ).apply {
                init(combinedStore)
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, tmf.trustManagers, null)
            }
            sslContext.socketFactory
        } catch (_: Exception) {
            null
        }
    }

    private fun handleLocalMessageCommand(rawText: String): String? {
        val cleaned = rawText.trim().replace(Regex("\\s+"), " ")
        val match = Regex(
            "^(?:арес\\s+|арис\\s+|алекс\\s+)?(?:напиши|отправь\\s+сообщение)\\s+([^,.:]+?)(?:[,.:]?\\s+(?:что\\s+)?(.+))?$",
            RegexOption.IGNORE_CASE
        ).find(cleaned) ?: return null

        val rawTarget = match.groupValues[1]
            .replace(
                Regex("\\s*(?:в\\s+максе|в\\s+макс|через\\s+макс|в\\s+max|через\\s+max)\\s*", RegexOption.IGNORE_CASE),
                " "
            )
            .trim()
        val messageText = match.groupValues[2].trim()

        if (rawTarget.isEmpty()) return null

        val lowerTarget = rawTarget.lowercase()
        val lookupName = when {
            lowerTarget.startsWith("мам") -> "Мама"
            lowerTarget.startsWith("пап") -> "Папа"
            else -> rawTarget.replaceFirstChar { it.uppercase() }
        }

        val appContext = resolveAppContext()
            ?: return "Не удалось получить контекст приложения для отправки сообщения."

        if (messageText.isEmpty()) {
            return "Что именно написать $lookupName?"
        }

        val readyText = messageText.replaceFirstChar { it.uppercase() }
        pendingMessageRecipient = lookupName
        pendingMessageText = readyText

        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ares_msg", readyText))

        return try {
            AresCallHelper.callInMax(appContext, lookupName)
            "Открываю MAX для $lookupName и копирую текст: «$readyText»."
        } catch (e: Exception) {
            "Не удалось открыть MAX: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }
    }

    private fun handleLocalCallCommand(rawText: String): String? {
        val normalized = rawText.lowercase()
            .replace(Regex("[.,!?;:]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val callMatch = Regex("^(?:арес\\s+|арис\\s+|алекс\\s+)?(?:позвони|набери)\\s+(.+)$")
            .find(normalized) ?: return null

        var target = callMatch.groupValues[1].trim()
        val explicitPhone = target.contains("по телефону") || target.contains("по сотовой")
        target = target
            .replace(Regex("\\s*(?:в\\s+максе|в\\s+макс|через\\s+макс|в\\s+max|через\\s+max)\\s*"), " ")
            .replace(Regex("\\s*(?:по\\s+телефону|по\\s+сотовой)\\s*"), " ")
            .trim()

        if (target.isEmpty()) return null

        val lookupName = when {
            target.startsWith("мам") -> "Мама"
            target.startsWith("пап") -> "Папа"
            else -> target.replaceFirstChar { it.uppercase() }
        }

        val appContext = resolveAppContext()
            ?: return "Не удалось получить контекст приложения для звонка."

        return try {
            if (explicitPhone) {
                AresCallHelper.callByPhone(appContext, lookupName)
                "Набираю $lookupName по телефону."
            } else {
                AresCallHelper.callInMax(appContext, lookupName)
                "Открываю звонок $lookupName в MAX."
            }
        } catch (e: Exception) {
            "Не удалось позвонить $lookupName: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }
    }

    private fun resolveAppContext(): Context? {
        return try {
            val activityThread = Class.forName("android.app.ActivityThread")
            val method = activityThread.getMethod("currentApplication")
            method.invoke(null) as? Application
        } catch (_: Exception) {
            null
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
