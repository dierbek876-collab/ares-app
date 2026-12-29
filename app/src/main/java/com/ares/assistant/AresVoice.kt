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

                val ruVoices = engine.voices?.filter { it.locale.language == "ru" }.orEmpty()
                val isMale: (android.speech.tts.Voice) -> Boolean = { voice ->
                    voice.name.contains("male", ignoreCase = true) ||
                        voice.name.contains("ru-ru-x-ruf", ignoreCase = true) ||
                        voice.name.contains("ru-ru-x-rud", ignoreCase = true)
                }
                val maleVoice = ruVoices.firstOrNull { !it.isNetworkConnectionRequired && isMale(it) }
                    ?: ruVoices.firstOrNull(isMale)

                if (maleVoice != null) {
                    engine.voice = maleVoice
                }

                // Спокойный низкий тембр и собранный темп в духе Джарвиса
                engine.setPitch(0.88f)
                engine.setSpeechRate(1.05f)
                ready = true

                pendingText?.let { queued ->
                    pendingText = null
                    speak(appContext, queued)
                }
            }
        }
    }

    fun speak(context: Context, rawText: String) {
        val clean = AresBrain.cleanForSpeech(rawText)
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
