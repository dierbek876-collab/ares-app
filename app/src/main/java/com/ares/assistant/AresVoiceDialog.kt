package com.ares.assistant

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.ViewGroup
import android.view.Window
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.RotateAnimation
import android.widget.ImageView
import android.widget.TextView

class AresVoiceDialog(
    private val context: Context,
    private val autoStart: Boolean = false,
    private val onResultText: (String) -> Unit
) {
    private var dialog: Dialog? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun show() {
        val dlg = Dialog(context)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.setContentView(R.layout.dialog_ares_voice)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        dlg.window?.setLayout(
            (context.resources.displayMetrics.widthPixels * 0.9f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val coreView = dlg.findViewById<ImageView>(R.id.ivAresCore)
        val textView = dlg.findViewById<TextView>(R.id.tvAresPartial)
        textView.text = "Нажмите на ядро и говорите"

        val spin = RotateAnimation(
            360f,
            0f,
            Animation.RELATIVE_TO_SELF,
            0.5f,
            Animation.RELATIVE_TO_SELF,
            0.5f
        ).apply {
            duration = 2200L
            repeatCount = Animation.INFINITE
            interpolator = LinearInterpolator()
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer

        fun startVoice() {
            if (isListening) {
                recognizer.stopListening()
                isListening = false
                coreView.clearAnimation()
                coreView.scaleX = 1f
                coreView.scaleY = 1f
                textView.text = "Пауза. Нажмите на ядро"
                return
            }

            isListening = true
            coreView.startAnimation(spin)
            textView.text = "Слушаю..."

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_SPEECH
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            recognizer.startListening(intent)
        }

        coreView.setOnClickListener {
            startVoice()
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                textView.text = "Слушаю..."
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val scale = 1f + (rmsdB.coerceIn(0f, 10f) * 0.02f)
                coreView.scaleX = scale
                coreView.scaleY = scale
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening = false
                coreView.scaleX = 1f
                coreView.scaleY = 1f
            }

            override fun onError(error: Int) {
                isListening = false
                coreView.clearAnimation()
                coreView.scaleX = 1f
                coreView.scaleY = 1f
                textView.text = "Нажмите на ядро ещё раз"
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val words = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!words.isNullOrBlank()) {
                    textView.text = words
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                coreView.clearAnimation()
                val finalText = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (finalText.isNotBlank()) {
                    textView.text = finalText
                    onResultText(finalText)
                }
                dlg.dismiss()
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        dlg.setOnDismissListener {
            isListening = false
            coreView.clearAnimation()
            speechRecognizer?.destroy()
            speechRecognizer = null
        }

        dialog = dlg
        dlg.show()

        if (autoStart) {
            startVoice()
        }
    }
}
