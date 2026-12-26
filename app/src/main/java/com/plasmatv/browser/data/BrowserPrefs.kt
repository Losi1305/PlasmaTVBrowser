package com.plasmatv.browser.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

class BrowserPrefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("plasmatv_browser_prefs", Context.MODE_PRIVATE)

    companion object {
        const val UA_CHROME_LINUX =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val UA_FIREFOX_LINUX =
            "Mozilla/5.0 (X11; Linux x86_64; rv:132.0) Gecko/20100101 Firefox/132.0"
        const val UA_CHROME_WINDOWS =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    var forceDesktopMode: Boolean
        get() = sp.getBoolean("force_desktop_mode", true)
        set(value) = sp.edit().putBoolean("force_desktop_mode", value).apply()

    var spoofDesktopNavigator: Boolean
        get() = sp.getBoolean("spoof_desktop_nav", true)
        set(value) = sp.edit().putBoolean("spoof_desktop_nav", value).apply()

    var desktopViewportWidth: Int
        get() = sp.getInt("desktop_viewport_width", 1280)
        set(value) = sp.edit().putInt("desktop_viewport_width", value.coerceIn(1024, 1920)).apply()

    var userAgentPreset: String
        get() = sp.getString("ua_preset", "chrome_linux") ?: "chrome_linux"
        set(value) = sp.edit().putString("ua_preset", value).apply()

    var customUserAgent: String
        get() = sp.getString("custom_ua", "") ?: ""
        set(value) = sp.edit().putString("custom_ua", value).apply()

    fun effectiveUserAgent(overrideUa: String = ""): String {
        if (overrideUa.isNotBlank()) return overrideUa
        if (!forceDesktopMode) return ""
        return when (userAgentPreset) {
            "firefox_linux" -> UA_FIREFOX_LINUX
            "chrome_windows" -> UA_CHROME_WINDOWS
            "custom" -> customUserAgent.ifBlank { UA_CHROME_LINUX }
            else -> UA_CHROME_LINUX
        }
    }

    var defaultZoomPercent: Int
        get() = sp.getInt("default_zoom", 100)
        set(value) = sp.edit().putInt("default_zoom", value.coerceIn(60, 200)).apply()

    var searchEngine: String
        get() = sp.getString("search_engine", "google") ?: "google"
        set(value) = sp.edit().putString("search_engine", value).apply()

    fun searchUrlFor(query: String): String {
        val encoded = android.net.Uri.encode(query)
        return when (searchEngine) {
            "duckduckgo" -> "https://duckduckgo.com/?q=$encoded"
            "bing" -> "https://www.bing.com/search?q=$encoded"
            "brave" -> "https://search.brave.com/search?q=$encoded"
            else -> "https://www.google.com/search?q=$encoded"
        }
    }

    var homeUrl: String
        get() = sp.getString("home_url", "https://www.google.com") ?: "https://www.google.com"
        set(value) = sp.edit().putString("home_url", value.trim().ifEmpty { "https://www.google.com" }).apply()

    var singleClickDesktopIcons: Boolean
        get() = sp.getBoolean("single_click_icons", false)
        set(value) = sp.edit().putBoolean("single_click_icons", value).apply()

    var adBlockEnabled: Boolean
        get() = sp.getBoolean("adblock_enabled", true)
        set(value) = sp.edit().putBoolean("adblock_enabled", value).apply()

    var blockedAdsCount: Int
        get() = sp.getInt("blocked_ads_count", 0)
        set(value) = sp.edit().putInt("blocked_ads_count", value).apply()

    var blockPopups: Boolean
        get() = sp.getBoolean("block_popups", true)
        set(value) = sp.edit().putBoolean("block_popups", value).apply()

    var javaScriptEnabled: Boolean
        get() = sp.getBoolean("js_enabled", true)
        set(value) = sp.edit().putBoolean("js_enabled", value).apply()

    var acceptCookies: Boolean
        get() = sp.getBoolean("accept_cookies", true)
        set(value) = sp.edit().putBoolean("accept_cookies", value).apply()

    var acceptThirdPartyCookies: Boolean
        get() = sp.getBoolean("accept_3p_cookies", true)
        set(value) = sp.edit().putBoolean("accept_3p_cookies", value).apply()

    var wallpaperId: String
        get() = sp.getString("wallpaper_id", "flow") ?: "flow"
        set(value) = sp.edit().putString("wallpaper_id", value).apply()

    var accentColorHex: String
        get() = sp.getString("accent_color", "#3DAEE9") ?: "#3DAEE9"
        set(value) = sp.edit().putString("accent_color", value).apply()

    val accentColor: Int
        get() = runCatching { Color.parseColor(accentColorHex) }.getOrDefault(Color.parseColor("#3DAEE9"))

    var panelHeightDp: Int
        get() = sp.getInt("panel_height_dp", 48)
        set(value) = sp.edit().putInt("panel_height_dp", value.coerceIn(42, 60)).apply()

    var autoHidePanel: Boolean
        get() = sp.getBoolean("auto_hide_panel", false)
        set(value) = sp.edit().putBoolean("auto_hide_panel", value).apply()

    var openLinksInNewWindow: Boolean
        get() = sp.getBoolean("open_links_new_window", false)
        set(value) = sp.edit().putBoolean("open_links_new_window", value).apply()
}
