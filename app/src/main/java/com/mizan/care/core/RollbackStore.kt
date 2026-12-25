package com.mizan.care.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RollbackEntry(
    val id: String,
    val title: String,
    val undoCommand: String,
    val category: String,
    val timestamp: Long
)

class RollbackStore(context: Context) {
    private val prefs = context.getSharedPreferences("mizan_rollback", Context.MODE_PRIVATE)
    private val key = "entries_json"

    fun list(): List<RollbackEntry> {
        val raw = prefs.getString(key, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                RollbackEntry(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    undoCommand = obj.getString("undoCommand"),
                    category = obj.optString("category", "general"),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            }.sortedByDescending { it.timestamp }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun record(title: String, undoCommand: String, category: String): RollbackEntry {
        val entry = RollbackEntry(
            id = UUID.randomUUID().toString(),
            title = title,
            undoCommand = undoCommand,
            category = category,
            timestamp = System.currentTimeMillis()
        )
        val updated = list().toMutableList()
        updated.add(0, entry)
        save(updated.take(100))
        return entry
    }

    fun remove(id: String) {
        save(list().filterNot { it.id == id })
    }

    fun clear() {
        save(emptyList())
    }

    private fun save(entries: List<RollbackEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("undoCommand", e.undoCommand)
                    put("category", e.category)
                    put("timestamp", e.timestamp)
                }
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
