package com.yazan.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.yazan.core.safety.PasswordRedactor
import com.yazan.core.state.YazanStateBus

/**
 * Built-in native AccessibilityService for Yazan so the user sees "يزن" directly
 * in Android Accessibility settings without installing any separate helper APK.
 */
class YazanAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        YazanStateBus.setAccessibilityActive(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Event-driven updates stay lightweight; screen reads happen only on demand.
    }

    override fun onInterrupt() {
        // No persistent loop to interrupt.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            YazanStateBus.setAccessibilityActive(false)
        }
        super.onDestroy()
    }

    fun isCurrentScreenSensitive(): Boolean =
        PasswordRedactor.containsSensitiveField(rootInActiveWindow)

    fun dumpScreenSummary(maxNodes: Int = 60): String {
        val root = rootInActiveWindow ?: return "(لا يمكن قراءة الشاشة الحالية)"
        if (PasswordRedactor.containsSensitiveField(root)) {
            return "(تم حجب قراءة الشاشة لأنها تحتوي حقل كلمة مرور أو رمز سري)"
        }
        val lines = mutableListOf<String>()
        collectNodes(root, lines, maxNodes, depth = 0)
        return if (lines.isEmpty()) "(الشاشة لا تحتوي عناصر نصية مرئية)" else lines.joinToString("\n")
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxNodes: Int,
        depth: Int,
    ) {
        if (node == null || out.size >= maxNodes || depth > 18) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = text.ifEmpty { desc }
        if (label.isNotEmpty()) {
            val clickable = if (node.isClickable) " [زر]" else ""
            out.add("${label.take(80)}$clickable")
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out, maxNodes, depth + 1)
            if (out.size >= maxNodes) break
        }
    }

    fun clickByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(query)
        val target = matches?.firstOrNull { it.isClickable } ?: matches?.firstOrNull()
        var current: AccessibilityNodeInfo? = target
        while (current != null) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
        }
        return false
    }

    fun inputTextIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun tapAt(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(20L, 400L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    companion object {
        @Volatile
        var instance: YazanAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null
    }
}
