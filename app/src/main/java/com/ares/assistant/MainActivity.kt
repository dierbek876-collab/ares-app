import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

private var speechRecognizer: SpeechRecognizer? = null
private var spinAnimator: ObjectAnimator? = null
private var isListening = false

private fun setupAresVoiceButton(logoView: View, onTextReady: (String) -> Unit) {
    logoView.setOnClickListener {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return@setOnClickListener
        }

        if (isListening) {
            stopAresListening(logoView)
        } else {
            startAresListening(logoView, onTextReady)
        }
    }
}

private fun startAresListening(logoView: View, onTextReady: (String) -> Unit) {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) return

    if (speechRecognizer == null) {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
    }

    speechRecognizer?.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isListening = true
            startLogoAnimation(logoView)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            stopAresListening(logoView)
            if (!text.isNullOrBlank()) {
                onTextReady(text)
            }
        }

        override fun onError(error: Int) {
            stopAresListening(logoView)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    }
    speechRecognizer?.startListening(intent)
}

private fun startLogoAnimation(logoView: View) {
    logoView.animate()
        .scaleX(1.22f)
        .scaleY(1.22f)
        .setDuration(180)
        .start()

    spinAnimator?.cancel()
    spinAnimator = ObjectAnimator.ofFloat(logoView, View.ROTATION, logoView.rotation, logoView.rotation - 360f).apply {
        duration = 1400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        start()
    }
}

private fun stopAresListening(logoView: View) {
    isListening = false
    speechRecognizer?.stopListening()
    spinAnimator?.cancel()
    logoView.animate()
        .scaleX(1.0f)
        .scaleY(1.0f)
        .rotation(0f)
        .setDuration(200)
        .start()
}
