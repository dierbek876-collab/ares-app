package com.ares.assistant

import android.content.Context
import android.content.Intent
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
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var dictating = false
    private val buffer = StringBuilder()

    private val wakeRegex = Regex("\\b(?:арес|арис|алекс)\\b[,.:!?\\s]*", RegexOption.IGNORE_CASE)
    private val stopRegex = Regex("[,.:!?\\s]*\\bхорошо\\b[.!?\\s]*$", RegexOption.IGNORE_CASE)

    fun start() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        running = true
        mainHandler.post {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(listener)
            }
            listenNext()
        }
    }

    fun beginDictationNow() {
        dictating = true
        buffer.clear()
        onStateChanged(true, "")
        if (!running) {
            start()
        }
    }

    fun stop() {
        running = false
        dictating = false
        buffer.clear()
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun listenNext() {
        if (!running) return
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
            scheduleRestart(500L)
        }
    }

    private fun scheduleRestart(delayMs: Long = 200L) {
        if (!running) return
        mainHandler.postDelayed({ listenNext() }, delayMs)
    }

    private fun handleChunk(raw: String, isFinal: Boolean) {
        val text = raw.trim()
        if (text.isEmpty()) return

        if (!dictating) {
            val wakeMatch = wakeRegex.find(text) ?: return
            AresVoice.stop()
            dictating = true
            buffer.clear()
            val tail = text.substring(wakeMatch.range.last + 1).trim()
            if (tail.isNotEmpty()) {
                processDictationTail(tail, isFinal)
            } else {
                onStateChanged(true, "")
            }
            return
        }

        processDictationTail(text, isFinal)
    }

    private fun processDictationTail(chunk: String, isFinal: Boolean) {
        val hasStopWord = stopRegex.containsMatchIn(chunk)
        val cleanedChunk = chunk.replace(stopRegex, "").trim()

        val combined = buildString {
            if (buffer.isNotEmpty()) append(buffer.toString().trim())
            if (cleanedChunk.isNotEmpty()) {
                if (isNotEmpty()) append(' ')
                append(cleanedChunk)
            }
        }.trim()

        if (hasStopWord) {
            dictating = false
            buffer.clear()
            onStateChanged(false, "")
            if (combined.isNotEmpty()) {
                onCommandReady(combined)
            }
            return
        }

        if (isFinal && cleanedChunk.isNotEmpty()) {
            if (buffer.isNotEmpty()) buffer.append(' ')
            buffer.append(cleanedChunk)
        }
        onStateChanged(true, combined)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull().orEmpty()
            handleChunk(text, isFinal = false)
        }

        override fun onResults(results: Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull().orEmpty()
            handleChunk(text, isFinal = true)
            scheduleRestart(150L)
        }

        override fun onError(error: Int) {
            scheduleRestart(350L)
        }
    }
}
