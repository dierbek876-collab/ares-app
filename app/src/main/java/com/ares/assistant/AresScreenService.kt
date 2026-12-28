package com.ares.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AresScreenService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun readCurrentScreen(): String {
        val root = rootInActiveWindow ?: return ""
        val lines = mutableListOf<String>()
        collectText(root, lines)
        root.recycle()
        return lines.distinct().joinToString("\n").take(3500)
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        if (!text.isNullOrEmpty()) out.add(text)
        else if (!desc.isNullOrEmpty()) out.add(desc)
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            collectText(child, out)
            child?.recycle()
        }
    }

    companion object {
        @Volatile
        var instance: AresScreenService? = null

        fun getLiveScreenText(): String = instance?.readCurrentScreen().orEmpty()
    }
}
