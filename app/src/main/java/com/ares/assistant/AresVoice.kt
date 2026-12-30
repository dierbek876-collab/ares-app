package com.ares.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale

class AresVoice(context: Context) : TextToSpeech.OnInitListener {
    companion object {
        @Volatile
        private var current: AresVoice? = null

        fun stop() {
            current?.stop()
        }
    }

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = TextToSpeech(appContext, this, "org.woheller69.ttsengine")
    private var isReady = false
    private var pendingText: String? = null
    private var triedFallback = false

    init {
        current = this
    }

    private fun showTip(msg: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            if (!triedFallback) {
                triedFallback = true
                tts?.shutdown()
                tts = TextToSpeech(appContext, this)
            } else {
                showTip("TTS ошибка запуска: $status")
            }
            return
        }

        val langResult = tts?.setLanguage(Locale("ru", "RU"))
        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
            langResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            showTip("TTS: русский язык не найден ($langResult)")
            return
        }

        tts?.setPitch(0.92f)
        tts?.setSpeechRate(0.92f)
        isReady = true
        pendingText?.let {
            speak(it)
            pendingText = null
        }
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!isReady) {
            pendingText = clean
            return
        }
        val res = tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ares_reply")
        if (res == TextToSpeech.ERROR) {
            showTip("TTS: не удалось озвучить фразу")
        }
    }

    fun stop() {
        pendingText = null
        tts?.stop()
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        isReady = false
        if (current === this) {
            current = null
        }
    }
}
