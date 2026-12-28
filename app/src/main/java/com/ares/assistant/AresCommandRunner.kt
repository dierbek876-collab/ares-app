package com.ares.assistant

import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

object AresCommandRunner {

    private var loopJob: Job? = null

    private val quickAliases = mapOf(
        "ютуб" to "com.google.android.youtube",
        "youtube" to "com.google.android.youtube",
        "телега" to "org.telegram.messenger",
        "тг" to "org.telegram.messenger",
        "telegram" to "org.telegram.messenger",
        "ватсап" to "com.whatsapp",
        "whatsapp" to "com.whatsapp",
        "хром" to "com.android.chrome",
        "chrome" to "com.android.chrome"
    )

    private val blockedFinalWords = listOf("отправить", "завершить", "сдать", "submit", "finish")

    fun tryOpenByVoice(context: Context, rawText: String): Boolean {
        val text = rawText.lowercase().trim()
        val prefixes = listOf("открой ", "запусти ", "включи ")
        val matchedPrefix = prefixes.firstOrNull { text.startsWith(it) } ?: return false
        val target = text.removePrefix(matchedPrefix).trim()
        if (target.isEmpty()) return false

        if (target.contains("вайфай") || target.contains("wi-fi") || target.contains("wifi")) {
            context.startActivity(
                Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }
        if (target.contains("настройк")) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }

        val pm = context.packageManager
        val aliasPkg = quickAliases.entries.firstOrNull { target.contains(it.key) }?.value
        if (aliasPkg != null) {
            pm.getLaunchIntentForPackage(aliasPkg)?.let {
                context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            }
        }

        val installed = pm.getInstalledApplications(0)
        val matchedApp = installed.firstOrNull { app ->
            pm.getApplicationLabel(app).toString().lowercase().contains(target)
        } ?: return false

        val launchIntent = pm.getLaunchIntentForPackage(matchedApp.packageName) ?: return false
        context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun isLoopCommand(rawText: String): Boolean {
        val text = rawText.lowercase()
        return text.contains("решай этот тест") || text.contains("решай этот текст")
    }

    fun startScreenStepLoop(
        scope: CoroutineScope,
        maxSteps: Int = 12,
        readScreen: () -> String,
        askModelJson: suspend (String) -> String,
        clickByText: (String) -> Boolean,
        scrollDown: () -> Boolean,
        onStatus: (String) -> Unit
    ) {
        stopLoop()
        loopJob = scope.launch(Dispatchers.Main) {
            var lastScreen = ""
            repeat(maxSteps) { step ->
                if (!isActive) return@launch
                val screenText = readScreen().trim()
                if (screenText.isEmpty() || screenText == lastScreen) {
                    onStatus("Остановка: экран пустой или не изменился")
                    return@launch
                }
                lastScreen = screenText

                val reply = askModelJson(screenText)
                val json = runCatching { JSONObject(reply) }.getOrNull()
                if (json == null) {
                    onStatus("Остановка: модель вернула не JSON")
                    return@launch
                }

                val action = json.optString("action", "stop")
                val target = json.optString("target", "").trim()

                when (action) {
                    "click" -> {
                        val lowerTarget = target.lowercase()
                        if (target.isEmpty() || blockedFinalWords.any { lowerTarget.contains(it) }) {
                            onStatus("Пауза перед финальной кнопкой: $target")
                            return@launch
                        }
                        if (!clickByText(target)) {
                            onStatus("Не нашёл кнопку: $target")
                            return@launch
                        }
                        onStatus("Шаг ${step + 1}: нажато «$target»")
                    }
                    "scroll" -> {
                        scrollDown()
                        onStatus("Шаг ${step + 1}: прокрутка вниз")
                    }
                    else -> {
                        onStatus("Готово: цикл остановлен")
                        return@launch
                    }
                }
                delay(1500)
            }
            onStatus("Достигнут лимит шагов ($maxSteps)")
        }
    }

    fun stopLoop() {
        loopJob?.cancel()
        loopJob = null
    }
}
