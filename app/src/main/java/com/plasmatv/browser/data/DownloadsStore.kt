package com.plasmatv.browser.data

import android.content.Context
import org.json.JSONArray
import java.util.UUID

class DownloadsStore(context: Context) {
    private val sp = context.getSharedPreferences("plasmatv_downloads", Context.MODE_PRIVATE)
    private val key = "downloads_json"
    private val items = mutableListOf<DownloadEntry>()

    init {
        load()
    }

    private fun load() {
        items.clear()
        val raw = sp.getString(key, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                items.add(DownloadEntry.fromJson(arr.getJSONObject(i)))
            }
        }
    }

    private fun persist() {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    fun add(downloadManagerId: Long, filename: String, url: String, mimeType: String) {
        items.add(
            0,
            DownloadEntry(
                id = UUID.randomUUID().toString(),
                downloadManagerId = downloadManagerId,
                filename = filename,
                url = url,
                mimeType = mimeType,
                timestamp = System.currentTimeMillis(),
                status = "مُرسل للتنزيل"
            )
        )
        if (items.size > 200) items.subList(200, items.size).clear()
        persist()
    }

    fun getAll(): List<DownloadEntry> = items.toList()

    fun delete(id: String) {
        items.removeAll { it.id == id }
        persist()
    }

    fun clearAll() {
        items.clear()
        persist()
    }
}
