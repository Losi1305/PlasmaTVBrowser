package com.plasmatv.browser.data

import android.content.Context
import org.json.JSONArray
import java.util.UUID

class HistoryStore(context: Context) {
    private val sp = context.getSharedPreferences("plasmatv_history", Context.MODE_PRIVATE)
    private val key = "history_json"
    private val maxEntries = 500
    private val items = mutableListOf<HistoryEntry>()

    init {
        load()
    }

    private fun load() {
        items.clear()
        val raw = sp.getString(key, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                items.add(HistoryEntry.fromJson(arr.getJSONObject(i)))
            }
        }
    }

    private fun persist() {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    fun record(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:") || url.startsWith("data:")) return
        val cleanTitle = title.ifBlank { url }
        // Avoid duplicating consecutive identical visits
        val first = items.firstOrNull()
        if (first != null && first.url == url && (System.currentTimeMillis() - first.timestamp) < 15_000) {
            items[0] = first.copy(title = cleanTitle, timestamp = System.currentTimeMillis())
        } else {
            items.add(0, HistoryEntry(UUID.randomUUID().toString(), cleanTitle, url, System.currentTimeMillis()))
            if (items.size > maxEntries) {
                items.subList(maxEntries, items.size).clear()
            }
        }
        persist()
    }

    fun getAll(): List<HistoryEntry> = items.toList()

    fun search(query: String): List<HistoryEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return getAll()
        return items.filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
    }

    fun delete(id: String) {
        items.removeAll { it.id == id }
        persist()
    }

    fun clearAll() {
        items.clear()
        persist()
    }
}
