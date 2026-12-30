package com.ares.assistant

import android.content.Context

enum class AresMode(val title: String) {
    FAST("Быстрый"),
    SMART("Умный"),
    CREATIVE("Творческий")
}

object AresModeManager {
    private const val PREFS_NAME = "ares_mode_prefs"
    private const val KEY_MODE = "selected_mode"

    @Volatile
    private var cachedMode: AresMode? = null

    fun getMode(context: Context): AresMode {
        cachedMode?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_MODE, AresMode.FAST.name)
        val mode = AresMode.entries.firstOrNull { it.name == saved } ?: AresMode.FAST
        cachedMode = mode
        return mode
    }

    fun setMode(context: Context, mode: AresMode) {
        cachedMode = mode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.name)
            .apply()
    }
}

data class AresMessage(
    val text: String,
    val fromUser: Boolean = true,
    val role: String = if (fromUser) "user" else "assistant",
    val timestamp: Long = System.currentTimeMillis()
)
