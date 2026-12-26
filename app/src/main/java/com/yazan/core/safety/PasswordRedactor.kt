package com.yazan.core.safety

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Prevents sending screenshots containing password fields or sensitive credential inputs to cloud Vision models.
 */
object PasswordRedactor {
    private val sensitiveHints = listOf(
        "password", "passcode", "pin", "otp", "cvv", "secret", "كلمة المرور", "كلمة السر", "رمز التحقق"
    )

    fun containsSensitiveField(root: AccessibilityNodeInfo?): Boolean {
        root ?: return false
        return scanNode(root, depth = 0)
    }

    private fun scanNode(node: AccessibilityNodeInfo, depth: Int): Boolean {
        if (depth > 25) return false
        if (node.isPassword) return true

        val hint = node.hintText?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (sensitiveHints.any { hint.contains(it) || desc.contains(it) }) {
            return true
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val sensitive = scanNode(child, depth + 1)
            if (sensitive) return true
        }
        return false
    }
}
