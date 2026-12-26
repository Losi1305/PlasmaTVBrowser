package com.plasmatv.browser.data

import android.content.Context
import org.json.JSONArray
import java.util.UUID

class ShortcutsStore(context: Context) {
    private val sp = context.getSharedPreferences("plasmatv_shortcuts", Context.MODE_PRIVATE)
    private val key = "shortcuts_json"
    private val listeners = mutableListOf<() -> Unit>()

    private val items = mutableListOf<ShortcutItem>()

    init {
        load()
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    private fun notifyListeners() {
        listeners.forEach { it() }
    }

    private fun load() {
        items.clear()
        val raw = sp.getString(key, null)
        if (raw.isNullOrBlank()) {
            items.addAll(defaultShortcuts())
            persist()
            return
        }
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                items.add(ShortcutItem.fromJson(arr.getJSONObject(i)))
            }
        }.onFailure {
            items.clear()
            items.addAll(defaultShortcuts())
            persist()
        }
        if (items.none { it.isBuiltInBrowser }) {
            items.add(0, defaultShortcuts().first())
            persist()
        }
    }

    private fun persist() {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    fun getAll(): List<ShortcutItem> = items.toList()

    fun getDesktopItems(): List<ShortcutItem> = items.filter { it.showOnDesktop }

    fun getPinnedItems(): List<ShortcutItem> = items.filter { it.pinnedToPanel }

    fun findByUrl(url: String): ShortcutItem? {
        val normalized = url.trimEnd('/').lowercase()
        return items.firstOrNull { !it.isBuiltInBrowser && it.url.trimEnd('/').lowercase() == normalized }
    }

    fun upsert(item: ShortcutItem) {
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            items[idx] = item
        } else {
            items.add(item)
        }
        persist()
        notifyListeners()
    }

    fun createNew(
        title: String,
        url: String,
        iconColor: String = "#3DAEE9",
        iconGlyph: String = "",
        category: String = "الويب",
        openMode: OpenMode = OpenMode.APP,
        showOnDesktop: Boolean = true,
        pinnedToPanel: Boolean = false,
        customZoom: Int = 0,
        customUserAgent: String = ""
    ): ShortcutItem {
        val item = ShortcutItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            url = url.trim(),
            iconColor = iconColor,
            iconGlyph = iconGlyph,
            category = category,
            openMode = openMode,
            showOnDesktop = showOnDesktop,
            pinnedToPanel = pinnedToPanel,
            customZoom = customZoom,
            customUserAgent = customUserAgent
        )
        upsert(item)
        return item
    }

    fun updatePosition(id: String, col: Int, row: Int) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) {
            items[idx] = items[idx].copy(desktopCol = col, desktopRow = row)
            persist()
        }
    }

    fun clearPositions() {
        for (i in items.indices) {
            items[i] = items[i].copy(desktopCol = -1, desktopRow = -1)
        }
        persist()
        notifyListeners()
    }

    fun togglePinned(id: String) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) {
            items[idx] = items[idx].copy(pinnedToPanel = !items[idx].pinnedToPanel)
            persist()
            notifyListeners()
        }
    }

    fun delete(id: String) {
        val target = items.firstOrNull { it.id == id } ?: return
        if (target.isBuiltInBrowser) return
        items.removeAll { it.id == id }
        persist()
        notifyListeners()
    }

    fun exportJson(): String {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        return arr.toString(2)
    }

    fun importJson(json: String): Int {
        val arr = JSONArray(json)
        val imported = mutableListOf<ShortcutItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            imported.add(ShortcutItem.fromJson(obj))
        }
        if (imported.isNotEmpty()) {
            items.clear()
            items.addAll(imported)
            if (items.none { it.isBuiltInBrowser }) {
                items.add(0, defaultShortcuts().first())
            }
            persist()
            notifyListeners()
        }
        return imported.size
    }

    fun resetToDefaults() {
        items.clear()
        items.addAll(defaultShortcuts())
        persist()
        notifyListeners()
    }

    private fun defaultShortcuts(): List<ShortcutItem> = listOf(
        ShortcutItem(
            id = "builtin_browser",
            title = "المتصفح",
            url = "https://www.google.com",
            iconColor = "#3DAEE9",
            iconGlyph = "browser",
            category = "الرئيسية",
            openMode = OpenMode.BROWSER_TAB,
            showOnDesktop = true,
            pinnedToPanel = true,
            desktopCol = 0,
            desktopRow = 0,
            isBuiltInBrowser = true
        ),
        ShortcutItem(
            id = "app_keep",
            title = "Google Keep",
            url = "https://keep.google.com",
            iconColor = "#F4B400",
            iconGlyph = "K",
            category = "الإنتاجية",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = true,
            desktopCol = 0,
            desktopRow = 1
        ),
        ShortcutItem(
            id = "app_gemini",
            title = "Gemini",
            url = "https://gemini.google.com",
            iconColor = "#2980B9",
            iconGlyph = "✦",
            category = "الذكاء الاصطناعي",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = true,
            desktopCol = 0,
            desktopRow = 2
        ),
        ShortcutItem(
            id = "app_google",
            title = "Google",
            url = "https://www.google.com",
            iconColor = "#4285F4",
            iconGlyph = "G",
            category = "الويب",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = false,
            desktopCol = 0,
            desktopRow = 3
        ),
        ShortcutItem(
            id = "app_youtube",
            title = "YouTube",
            url = "https://www.youtube.com",
            iconColor = "#E53935",
            iconGlyph = "▶",
            category = "الوسائط",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = true,
            desktopCol = 0,
            desktopRow = 4
        ),
        ShortcutItem(
            id = "app_gmail",
            title = "Gmail",
            url = "https://mail.google.com",
            iconColor = "#D93025",
            iconGlyph = "M",
            category = "الإنتاجية",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = false,
            desktopCol = 1,
            desktopRow = 0
        ),
        ShortcutItem(
            id = "app_drive",
            title = "Google Drive",
            url = "https://drive.google.com",
            iconColor = "#0F9D58",
            iconGlyph = "▲",
            category = "الإنتاجية",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = false,
            desktopCol = 1,
            desktopRow = 1
        ),
        ShortcutItem(
            id = "app_github",
            title = "GitHub",
            url = "https://github.com",
            iconColor = "#455A64",
            iconGlyph = "</>",
            category = "الويب",
            openMode = OpenMode.APP,
            showOnDesktop = true,
            pinnedToPanel = false,
            desktopCol = 1,
            desktopRow = 2
        )
    )
}
