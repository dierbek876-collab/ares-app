package com.ares.assistant

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import java.util.Locale

object AresVoice {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null

    fun init(context: Context) {
        if (tts != null) return
        val appContext = context.applicationContext
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val ru = Locale("ru", "RU")
                engine.language = ru

                val maleVoice = engine.voices?.firstOrNull { voice ->
                    voice.locale.language == "ru" &&
                        !voice.isNetworkConnectionRequired &&
                        (voice.name.contains("male", ignoreCase = true) ||
                            voice.name.contains("ru-ru-x-ruf", ignoreCase = true) ||
                            voice.name.contains("ru-ru-x-rud", ignoreCase = true))
                }
                if (maleVoice != null) {
                    engine.voice = maleVoice
                }

                // Низкий тон и неспешная подача: сухой, слегка фаталистичный тембр
                engine.setPitch(0.78f)
                engine.setSpeechRate(0.90f)
                ready = true

                pendingText?.let { queued ->
                    pendingText = null
                    speak(appContext, queued)
                }
            }
        }
    }

    fun speak(context: Context, rawText: String) {
        val clean = rawText
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }

        if (!ready || tts == null) {
            pendingText = clean
            init(context)
            return
        }

        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ares_reply")
    }

    fun stop() {
        tts?.stop()
    }
}
