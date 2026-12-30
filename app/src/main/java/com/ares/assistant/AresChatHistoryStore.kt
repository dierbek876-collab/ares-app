package com.ares.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AresHistoryEntry(
    val role: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

object AresChatHistoryStore {
    private const val PREFS_NAME = "ares_chat_history"
    private const val KEY_MESSAGES = "messages_json"
    private const val MAX_ITEMS = 100

    fun load(context: Context): List<AresHistoryEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MESSAGES, null) ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        AresHistoryEntry(
                            role = obj.optString("role", "user"),
                            text = obj.optString("text", ""),
                            timestamp = obj.optLong("timestamp", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, items: List<AresHistoryEntry>) {
        val trimmed = items.takeLast(MAX_ITEMS)
        val array = JSONArray()
        for (item in trimmed) {
            array.put(
                JSONObject()
                    .put("role", item.role)
                    .put("text", item.text)
                    .put("timestamp", item.timestamp)
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MESSAGES, array.toString())
            .apply()
    }

    fun append(context: Context, role: String, text: String) {
        val current = load(context).toMutableList()
        current.add(AresHistoryEntry(role = role, text = text))
        save(context, current)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MESSAGES)
            .apply()
    }
}
