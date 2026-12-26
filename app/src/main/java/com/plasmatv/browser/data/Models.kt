package com.plasmatv.browser.data

import org.json.JSONObject

enum class OpenMode {
    APP,
    BROWSER_TAB
}

data class ShortcutItem(
    val id: String,
    val title: String,
    val url: String,
    val iconColor: String = "#3DAEE9",
    val iconGlyph: String = "",
    val category: String = "الويب",
    val openMode: OpenMode = OpenMode.APP,
    val showOnDesktop: Boolean = true,
    val pinnedToPanel: Boolean = false,
    val desktopCol: Int = -1,
    val desktopRow: Int = -1,
    val customZoom: Int = 0,
    val customUserAgent: String = "",
    val isBuiltInBrowser: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("url", url)
        put("iconColor", iconColor)
        put("iconGlyph", iconGlyph)
        put("category", category)
        put("openMode", openMode.name)
        put("showOnDesktop", showOnDesktop)
        put("pinnedToPanel", pinnedToPanel)
        put("desktopCol", desktopCol)
        put("desktopRow", desktopRow)
        put("customZoom", customZoom)
        put("customUserAgent", customUserAgent)
        put("isBuiltInBrowser", isBuiltInBrowser)
    }

    companion object {
        fun fromJson(obj: JSONObject): ShortcutItem {
            return ShortcutItem(
                id = obj.optString("id"),
                title = obj.optString("title"),
                url = obj.optString("url"),
                iconColor = obj.optString("iconColor", "#3DAEE9"),
                iconGlyph = obj.optString("iconGlyph", ""),
                category = obj.optString("category", "الويب"),
                openMode = runCatching { OpenMode.valueOf(obj.optString("openMode", "APP")) }.getOrDefault(OpenMode.APP),
                showOnDesktop = obj.optBoolean("showOnDesktop", true),
                pinnedToPanel = obj.optBoolean("pinnedToPanel", false),
                desktopCol = obj.optInt("desktopCol", -1),
                desktopRow = obj.optInt("desktopRow", -1),
                customZoom = obj.optInt("customZoom", 0),
                customUserAgent = obj.optString("customUserAgent", ""),
                isBuiltInBrowser = obj.optBoolean("isBuiltInBrowser", false)
            )
        }
    }
}

data class HistoryEntry(
    val id: String,
    val title: String,
    val url: String,
    val timestamp: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("url", url)
        put("timestamp", timestamp)
    }

    companion object {
        fun fromJson(obj: JSONObject): HistoryEntry = HistoryEntry(
            id = obj.optString("id"),
            title = obj.optString("title"),
            url = obj.optString("url"),
            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
        )
    }
}

data class DownloadEntry(
    val id: String,
    val downloadManagerId: Long,
    val filename: String,
    val url: String,
    val mimeType: String,
    val timestamp: Long,
    val status: String = "قيد التنزيل"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("downloadManagerId", downloadManagerId)
        put("filename", filename)
        put("url", url)
        put("mimeType", mimeType)
        put("timestamp", timestamp)
        put("status", status)
    }

    companion object {
        fun fromJson(obj: JSONObject): DownloadEntry = DownloadEntry(
            id = obj.optString("id"),
            downloadManagerId = obj.optLong("downloadManagerId", -1L),
            filename = obj.optString("filename"),
            url = obj.optString("url"),
            mimeType = obj.optString("mimeType"),
            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            status = obj.optString("status", "مكتمل")
        )
    }
}
