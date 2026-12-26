package com.yazan.core.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/**
 * On-demand clipboard access so the user can copy code/links/text anywhere
 * and say "يزن، لخص/أصلح المنسوخ" without needing a screenshot.
 */
object ClipboardTool {
    fun readText(context: Context): String? {
        val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
    }

    fun writeText(context: Context, text: String, label: String = "Yazan") {
        val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
