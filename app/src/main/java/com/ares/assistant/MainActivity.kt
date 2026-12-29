package com.ares.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private var wakeListener: AresWakeListener? = null
    private val isListening = mutableStateOf(false)
    private val voiceText = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        wakeListener = AresWakeListener(
            context = this,
            onStateChanged = { isDictating, _ ->
                runOnUiThread {
                    isListening.value = isDictating
                }
            },
            onCommandReady = { finalText ->
                runOnUiThread {
                    isListening.value = false
                    if (finalText.isNotBlank()) {
                        voiceText.value = finalText
                    }
                }
            }
        )

        if (hasAudioPermission()) {
            wakeListener?.start()
        }

        setContent {
            MaterialTheme {
                AresChatScreen(
                    isListening = isListening.value,
                    voiceText = voiceText.value,
                    onVoiceTextConsumed = { voiceText.value = "" },
                    onVoiceClick = { toggleVoiceInput() }
                )
            }
        }
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun toggleVoiceInput() {
        if (!hasAudioPermission()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                101
            )
            return
        }

        if (isListening.value) {
            isListening.value = false
            wakeListener?.stop()
            wakeListener?.start()
            return
        }

        AresVoice.stop()
        wakeListener?.beginDictationNow()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            wakeListener?.beginDictationNow()
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasAudioPermission()) {
            wakeListener?.start()
        }
    }

    override fun onPause() {
        wakeListener?.stop()
        isListening.value = false
        super.onPause()
    }

    override fun onDestroy() {
        wakeListener?.stop()
        wakeListener = null
        super.onDestroy()
    }
}
