package com.ares.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class AresWakeListener(
    private val context: Context,
    private val onStateChanged: (isDictating: Boolean, draftText: String) -> Unit,
    private val onCommandReady: (finalText: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var dictating = false
    private var beepMuted = false
    private val buffer = StringBuilder()

    private val stopRegex = Regex(
        "[\\s,.:;!?]*хорошо[.!?\\s]*$",
        RegexOption.IGNORE_CASE
    )

    fun start() {}

    fun beginDictationNow() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        dictating = true
        buffer.clear()
        onStateChanged(true, "")
        mainHandler.post {
            ensureRecognizer()
            listenOnce()
        }
    }

    fun stop() {
        dictating = false
        buffer.clear()
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            setBeepMuted(false)
        }
        onStateChanged(false, "")
    }

    private fun setBeepMuted(mute: Boolean) {
        if (mute && !AresSettings.isMuteBeepEnabled(context)) return
        val am = audioManager ?: return
        if (beepMuted == mute) return
        beepMuted = mute
        val direction = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, direction, 0)
                am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, direction, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun ensureRecognizer() {
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(listener)
            }
        }
    }

    private fun listenOnce() {
        if (!dictating) return
        setBeepMuted(true)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            setBeepMuted(false)
            dictating = false
            onStateChanged(false, "")
        }
    }

    private fun processChunk(raw: String, isFinal: Boolean) {
        if (!dictating) return
        val chunk = raw.trim()
        if (chunk.isEmpty()) return

        val hasStopWord = stopRegex.containsMatchIn(chunk)
        val cleaned = chunk.replace(stopRegex, "").trim()

        val combined = buildString {
            if (buffer.isNotEmpty()) append(buffer.toString().trim())
            if (cleaned.isNotEmpty()) {
                if (isNotEmpty()) append(' ')
                append(cleaned)
            }
        }.trim()

        if (hasStopWord || isFinal) {
            dictating = false
            buffer.clear()
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
            onStateChanged(false, "")
            if (combined.isNotEmpty()) {
                onCommandReady(combined)
            }
            return
        }

        onStateChanged(true, combined)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            mainHandler.postDelayed({ setBeepMuted(false) }, 200L)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            setBeepMuted(true)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            processChunk(text, isFinal = false)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            processChunk(text, isFinal = true)
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
        }

        override fun onError(error: Int) {
            val leftover = buffer.toString().trim()
            dictating = false
            buffer.clear()
            mainHandler.postDelayed({ setBeepMuted(false) }, 250L)
            onStateChanged(false, "")
            if (leftover.isNotEmpty()) {
                onCommandReady(leftover)
            }
        }
    }
}
