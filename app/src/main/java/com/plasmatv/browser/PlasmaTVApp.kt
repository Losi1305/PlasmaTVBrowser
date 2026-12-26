package com.plasmatv.browser

import android.app.Application
import com.plasmatv.browser.data.BrowserPrefs
import com.plasmatv.browser.data.DownloadsStore
import com.plasmatv.browser.data.HistoryStore
import com.plasmatv.browser.data.ShortcutsStore
import com.plasmatv.browser.engine.AdBlocker

class PlasmaTVApp : Application() {
    lateinit var prefs: BrowserPrefs
        private set
    lateinit var shortcutsStore: ShortcutsStore
        private set
    lateinit var historyStore: HistoryStore
        private set
    lateinit var downloadsStore: DownloadsStore
        private set
    lateinit var adBlocker: AdBlocker
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = BrowserPrefs(this)
        shortcutsStore = ShortcutsStore(this)
        historyStore = HistoryStore(this)
        downloadsStore = DownloadsStore(this)
        adBlocker = AdBlocker(prefs)
    }
}
