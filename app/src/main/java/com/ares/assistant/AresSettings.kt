package com.ares.assistant

import android.content.Context

object AresSettings {
    private const val PREFS_NAME = "ares_prefs"
    private const val KEY_PITCH = "voice_pitch"
    private const val KEY_RATE = "voice_rate"
    private const val KEY_SPEAK_ENABLED = "speak_enabled"
    private const val KEY_MUTE_BEEP = "mute_beep"

    fun getPitch(context: Context): Float =
        prefs(context).getFloat(KEY_PITCH, 0.88f).coerceIn(0.65f, 1.25f)

    fun setPitch(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_PITCH, value.coerceIn(0.65f, 1.25f)).apply()
    }

    fun getSpeechRate(context: Context): Float =
        prefs(context).getFloat(KEY_RATE, 1.05f).coerceIn(0.75f, 1.35f)

    fun setSpeechRate(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_RATE, value.coerceIn(0.75f, 1.35f)).apply()
    }

    fun isSpeakEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPEAK_ENABLED, true)

    fun setSpeakEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPEAK_ENABLED, enabled).apply()
    }

    fun isMuteBeepEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MUTE_BEEP, true)

    fun setMuteBeepEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MUTE_BEEP, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
