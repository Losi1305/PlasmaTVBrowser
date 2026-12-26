package com.plasmatv.browser.ui.windows

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.plasmatv.browser.PlasmaTVApp
import com.plasmatv.browser.R
import com.plasmatv.browser.engine.DesktopWebViewEngine
import com.plasmatv.browser.engine.WebTabCallbacks
import com.plasmatv.browser.util.FaviconCache
import com.plasmatv.browser.util.UiUtils
import java.util.UUID

interface BrowserWindowActions {
    fun onOpenUrlInNewAppWindow(title: String, url: String)
    fun onRequestAddShortcut(title: String, url: String)
    fun onEnterHtmlFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitHtmlFullscreen()
    fun onRequestFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams)
    fun onOpenHistory()
    fun onOpenDownloads()
    fun onOpenBookmarks()
    fun onOpenSettings()
    fun onToggleAppFullscreen()
    fun onDesktopModeToggled()
}

@SuppressLint("ViewConstructor")
class BrowserWindowContent(
    private val context: Context,
    private val app: PlasmaTVApp,
    private val plasmaWindow: PlasmaWindow,
    private val isAppModeInitial: Boolean,
    private val initialUrl: String,
    private val customUserAgent: String = "",
    private val customZoom: Int = 0,
    private val actions: BrowserWindowActions
) : LinearLayout(context), WindowContentController {

    private class BrowserTab(
        val id: String,
        val webView: WebView,
        var title: String,
        var url: String,
        var icon: Bitmap? = null,
        var loading: Boolean = false,
        var progress: Int = 0,
        var zoomPercent: Int = 100
    )

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTab: BrowserTab? = null
    private var isAppMode: Boolean = isAppModeInitial
    private var showAppToolbar: Boolean = false

    private val tabStripRow: LinearLayout
    private val tabListContainer: LinearLayout
    private val navToolbar: LinearLayout
    private val urlInput: EditText
    private val lockIcon: ImageView
    private val backBtn: ImageButton
    private val fwdBtn: ImageButton
    private val reloadBtn: ImageButton
    private val desktopBadge: TextView
    private val zoomBadge: TextView
    private val starBtn: ImageButton
    private val progressBar: ProgressBar
    private val findBar: LinearLayout
    private val findInput: EditText
    private val findCountLabel: TextView
    private val webHost: FrameLayout

    init {
        orientation = VERTICAL
        setBackgroundColor(0xFF232629.toInt())

        // Tab Strip (hidden in pure App Mode)
        tabStripRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF1F2225.toInt())
            setPadding(UiUtils.dp(context, 4), UiUtils.dp(context, 3), UiUtils.dp(context, 4), 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 34))
        }

        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        tabListContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        }
        tabScroll.addView(tabListContainer)
        tabStripRow.addView(tabScroll)

        val newTabBtn = ImageButton(context).apply {
            setImageResource(R.drawable.ic_plus)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6))
            contentDescription = "تبويب جديد (Ctrl+T)"
            layoutParams = LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 26)).apply {
                marginStart = UiUtils.dp(context, 4)
            }
            UiUtils.attachHoverHighlight(this, 0x33FFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener { addTab(app.prefs.homeUrl) }
        }
        tabStripRow.addView(newTabBtn)
        addView(tabStripRow)

        // Navigation Toolbar
        navToolbar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF2A2E32.toInt())
            setPadding(UiUtils.dp(context, 6), UiUtils.dp(context, 5), UiUtils.dp(context, 6), UiUtils.dp(context, 5))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 40))
        }

        backBtn = makeToolBtn(R.drawable.ic_back, "رجوع (Alt+Left)") {
            activeTab?.webView?.let { if (it.canGoBack()) it.goBack() }
        }
        fwdBtn = makeToolBtn(R.drawable.ic_forward, "تقدم (Alt+Right)") {
            activeTab?.webView?.let { if (it.canGoForward()) it.goForward() }
        }
        reloadBtn = makeToolBtn(R.drawable.ic_reload, "إعادة تحميل (Ctrl+R)") {
            val tab = activeTab ?: return@makeToolBtn
            if (tab.loading) tab.webView.stopLoading() else tab.webView.reload()
        }
        val homeBtn = makeToolBtn(R.drawable.ic_home, "الصفحة الرئيسية") {
            navigateTo(if (isAppMode) initialUrl else app.prefs.homeUrl)
        }

        navToolbar.addView(backBtn)
        navToolbar.addView(fwdBtn)
        navToolbar.addView(reloadBtn)
        navToolbar.addView(homeBtn)

        // Omnibox URL/Search bar
        val omniboxWrap = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 6f, 0xFF42474D.toInt(), 1f, context)
            setPadding(UiUtils.dp(context, 8), 0, UiUtils.dp(context, 6), 0)
            layoutParams = LayoutParams(0, UiUtils.dp(context, 28), 1f).apply {
                marginStart = UiUtils.dp(context, 6)
                marginEnd = UiUtils.dp(context, 6)
            }
        }

        lockIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_lock)
            setColorFilter(0xFF27AE60.toInt())
            layoutParams = LayoutParams(UiUtils.dp(context, 14), UiUtils.dp(context, 14)).apply {
                marginEnd = UiUtils.dp(context, 6)
            }
        }
        omniboxWrap.addView(lockIcon)

        urlInput = EditText(context).apply {
            background = null
            setTextColor(0xFFEFF0F1.toInt())
            setHintTextColor(0xFF7F8C8D.toInt())
            hint = "أدخل عنوان موقع أو ابحث..."
            textSize = 12.5f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    navigateTo(text.toString())
                    hideKeyboard(this)
                    true
                } else false
            }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                    navigateTo(text.toString())
                    hideKeyboard(this)
                    true
                } else false
            }
            setOnFocusChangeListener { _, hasFocus ->
                omniboxWrap.background = UiUtils.roundedBox(
                    0xFF1B1E20.toInt(),
                    6f,
                    if (hasFocus) app.prefs.accentColor else 0xFF42474D.toInt(),
                    1f,
                    context
                )
                if (hasFocus) selectAll()
            }
        }
        omniboxWrap.addView(urlInput)
        navToolbar.addView(omniboxWrap)

        // Desktop Mode badge chip
        desktopBadge = TextView(context).apply {
            textSize = 11f
            setPadding(UiUtils.dp(context, 8), UiUtils.dp(context, 4), UiUtils.dp(context, 8), UiUtils.dp(context, 4))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = UiUtils.dp(context, 4)
            }
            setOnClickListener {
                app.prefs.forceDesktopMode = !app.prefs.forceDesktopMode
                updateDesktopBadge()
                refreshSettings()
                activeTab?.webView?.reload()
                actions.onDesktopModeToggled()
                val msg = if (app.prefs.forceDesktopMode) "تم تفعيل وضع سطح المكتب القسري" else "تم تعطيل فرض سطح المكتب"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
        updateDesktopBadge()
        navToolbar.addView(desktopBadge)

        // Zoom badge
        zoomBadge = TextView(context).apply {
            text = "${if (customZoom > 0) customZoom else app.prefs.defaultZoomPercent}%"
            textSize = 11f
            setTextColor(0xFFBDC3C7.toInt())
            setPadding(UiUtils.dp(context, 6), UiUtils.dp(context, 4), UiUtils.dp(context, 6), UiUtils.dp(context, 4))
            UiUtils.attachHoverHighlight(this, 0x33FFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener { showZoomPopup(this) }
        }
        navToolbar.addView(zoomBadge)

        starBtn = makeToolBtn(R.drawable.ic_star, "حفظ كاختصار / تطبيق (Ctrl+D)") {
            onBookmarkCurrent()
        }
        val findBtn = makeToolBtn(R.drawable.ic_search, "بحث في الصفحة (Ctrl+F)") {
            onToggleFind()
        }
        val moreBtn = makeToolBtn(R.drawable.ic_menu_more, "قائمة المتصفح") { anchor ->
            showBrowserOverflowMenu(anchor)
        }
        navToolbar.addView(starBtn)
        navToolbar.addView(findBtn)
        navToolbar.addView(moreBtn)

        addView(navToolbar)

        // Loading Progress Bar
        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.INVISIBLE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 2))
            progressDrawable.setColorFilter(app.prefs.accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        }
        addView(progressBar)

        // Find-in-page bar
        findBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF2D3136.toInt())
            setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 4), UiUtils.dp(context, 10), UiUtils.dp(context, 4))
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 36))
        }
        findInput = EditText(context).apply {
            hint = "بحث في الصفحة..."
            setHintTextColor(0xFF7F8C8D.toInt())
            setTextColor(0xFFEFF0F1.toInt())
            textSize = 12f
            isSingleLine = true
            background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 5f, 0xFF42474D.toInt(), 1f, context)
            setPadding(UiUtils.dp(context, 8), UiUtils.dp(context, 3), UiUtils.dp(context, 8), UiUtils.dp(context, 3))
            layoutParams = LayoutParams(UiUtils.dp(context, 240), UiUtils.dp(context, 26))
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                    activeTab?.webView?.findAllAsync(text.toString())
                    true
                } else false
            }
        }
        findCountLabel = TextView(context).apply {
            text = ""
            setTextColor(0xFFBDC3C7.toInt())
            textSize = 11f
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = UiUtils.dp(context, 8)
                marginEnd = UiUtils.dp(context, 8)
            }
        }
        val prevMatch = makeToolBtn(R.drawable.ic_back, "السابق") { activeTab?.webView?.findNext(false) }
        val nextMatch = makeToolBtn(R.drawable.ic_forward, "التالي") { activeTab?.webView?.findNext(true) }
        val closeFind = makeToolBtn(R.drawable.ic_close, "إغلاق البحث") {
            findBar.visibility = View.GONE
            activeTab?.webView?.clearMatches()
        }
        findBar.addView(findInput)
        findBar.addView(findCountLabel)
        findBar.addView(prevMatch)
        findBar.addView(nextMatch)
        findBar.addView(closeFind)
        addView(findBar)

        // WebView Host Container
        webHost = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(0xFF1F2225.toInt())
        }
        addView(webHost)

        // Add subtle titlebar buttons appropriate to window mode
        if (isAppMode) {
            plasmaWindow.addTitleActionButton(R.drawable.ic_back, "رجوع") {
                activeTab?.webView?.let { if (it.canGoBack()) it.goBack() }
            }
            plasmaWindow.addTitleActionButton(R.drawable.ic_reload, "إعادة تحميل") {
                activeTab?.webView?.reload()
            }
            plasmaWindow.addTitleActionButton(R.drawable.ic_search, "إظهار/إخفاء شريط العنوان") {
                showAppToolbar = !showAppToolbar
                applyChromeVisibility()
            }
            plasmaWindow.addTitleActionButton(R.drawable.ic_popout, "تحويل إلى متصفح كامل") {
                isAppMode = false
                applyChromeVisibility()
                renderTabStrip()
            }
        }

        applyChromeVisibility()
        addTab(initialUrl)
    }

    private fun makeToolBtn(iconRes: Int, tooltip: String, onClick: (View) -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6))
            contentDescription = tooltip
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                tooltipText = tooltip
            }
            layoutParams = LayoutParams(UiUtils.dp(context, 30), UiUtils.dp(context, 28)).apply {
                marginEnd = UiUtils.dp(context, 2)
            }
            UiUtils.attachHoverHighlight(this, 0x2BFFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener { onClick(it) }
        }
    }

    private fun applyChromeVisibility() {
        tabStripRow.visibility = if (!isAppMode) View.VISIBLE else View.GONE
        navToolbar.visibility = if (!isAppMode || showAppToolbar) View.VISIBLE else View.GONE
    }

    private fun updateDesktopBadge() {
        val active = app.prefs.forceDesktopMode
        desktopBadge.text = if (active) "سطح مكتب ✓" else "تلقائي"
        desktopBadge.setTextColor(if (active) 0xFFEFF0F1.toInt() else 0xFF9AA3A8.toInt())
        desktopBadge.background = UiUtils.roundedBox(
            if (active) UiUtils.withAlpha(app.prefs.accentColor, 0.35f) else 0x22FFFFFF,
            5f,
            if (active) UiUtils.withAlpha(app.prefs.accentColor, 0.8f) else 0xFF4A5056.toInt(),
            1f,
            context
        )
    }

    private fun addTab(url: String) {
        val webView = WebView(context)
        val tabId = UUID.randomUUID().toString()
        val initialZoom = if (customZoom > 0) customZoom else app.prefs.defaultZoomPercent
        val tab = BrowserTab(
            id = tabId,
            webView = webView,
            title = if (isAppMode) plasmaWindow.windowTitle else "تبويب جديد",
            url = url,
            zoomPercent = initialZoom
        )

        DesktopWebViewEngine.configure(
            webView = webView,
            prefs = app.prefs,
            adBlocker = app.adBlocker,
            historyStore = app.historyStore,
            downloadsStore = app.downloadsStore,
            customUserAgent = customUserAgent,
            customZoom = customZoom,
            callbacks = object : WebTabCallbacks {
                override fun onPageTitle(title: String) {
                    tab.title = title
                    if (tab === activeTab) {
                        if (!isAppMode) plasmaWindow.windowTitle = title
                        else if (plasmaWindow.windowTitle.isBlank()) plasmaWindow.windowTitle = title
                    }
                    renderTabStrip()
                }

                override fun onPageUrl(url: String) {
                    tab.url = url
                    if (tab === activeTab) {
                        syncToolbarToTab(tab)
                    }
                }

                override fun onPageProgress(progress: Int) {
                    tab.progress = progress
                    if (tab === activeTab) {
                        progressBar.progress = progress
                        progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.INVISIBLE
                    }
                }

                override fun onPageIcon(icon: Bitmap?) {
                    if (icon != null) {
                        tab.icon = icon
                        if (tab === activeTab) {
                            plasmaWindow.iconView.setImageBitmap(icon)
                            plasmaWindow.iconView.visibility = View.VISIBLE
                            plasmaWindow.titleBadge.visibility = View.GONE
                        }
                        renderTabStrip()
                    }
                }

                override fun onPageLoadingState(loading: Boolean) {
                    tab.loading = loading
                    if (tab === activeTab) {
                        reloadBtn.setImageResource(if (loading) R.drawable.ic_close else R.drawable.ic_reload)
                        progressBar.visibility = if (loading) View.VISIBLE else View.INVISIBLE
                        updateNavButtons(tab)
                    }
                }

                override fun onOpenNewUrl(url: String, asNewWindow: Boolean) {
                    if (asNewWindow || isAppMode) {
                        actions.onOpenUrlInNewAppWindow(UiUtils.extractHost(url), url)
                    } else {
                        addTab(url)
                    }
                }

                override fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
                    actions.onEnterHtmlFullscreen(view, callback)
                }

                override fun onExitFullscreen() {
                    actions.onExitHtmlFullscreen()
                }

                override fun onFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams) {
                    actions.onRequestFileChooser(callback, params)
                }

                override fun onContextMenuHit(hitType: Int, extra: String) {
                    if (hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                        hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                        hitType == WebView.HitTestResult.IMAGE_TYPE
                    ) {
                        showWebLinkContextMenu(extra)
                    }
                }
            }
        )

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            findCountLabel.text = if (numberOfMatches == 0) "لا نتائج" else "${activeMatchOrdinal + 1}/$numberOfMatches"
        }

        tabs.add(tab)
        webHost.addView(webView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        switchToTab(tab)
        webView.loadUrl(UiUtils.resolveInputToUrl(url, app.prefs))
    }

    private fun switchToTab(tab: BrowserTab) {
        activeTab = tab
        tabs.forEach { it.webView.visibility = if (it === tab) View.VISIBLE else View.GONE }
        syncToolbarToTab(tab)
        if (!isAppMode) plasmaWindow.windowTitle = tab.title
        tab.icon?.let {
            plasmaWindow.iconView.setImageBitmap(it)
            plasmaWindow.iconView.visibility = View.VISIBLE
            plasmaWindow.titleBadge.visibility = View.GONE
        }
        renderTabStrip()
    }

    private fun closeTab(tab: BrowserTab) {
        if (tabs.size <= 1) {
            plasmaWindow.close()
            return
        }
        val idx = tabs.indexOf(tab)
        tabs.remove(tab)
        webHost.removeView(tab.webView)
        tab.webView.destroy()
        if (tab === activeTab) {
            val next = tabs[idx.coerceAtMost(tabs.lastIndex)]
            switchToTab(next)
        } else {
            renderTabStrip()
        }
    }

    private fun syncToolbarToTab(tab: BrowserTab) {
        if (!urlInput.hasFocus()) {
            urlInput.setText(tab.url)
        }
        val isHttps = tab.url.startsWith("https://", true)
        lockIcon.setColorFilter(if (isHttps) 0xFF27AE60.toInt() else 0xFFFDBC4B.toInt())
        zoomBadge.text = "${tab.zoomPercent}%"
        val bookmarked = app.shortcutsStore.findByUrl(tab.url) != null
        starBtn.setImageResource(if (bookmarked) R.drawable.ic_star_filled else R.drawable.ic_star)
        updateNavButtons(tab)
    }

    private fun updateNavButtons(tab: BrowserTab) {
        backBtn.alpha = if (tab.webView.canGoBack()) 1f else 0.4f
        fwdBtn.alpha = if (tab.webView.canGoForward()) 1f else 0.4f
    }

    private fun renderTabStrip() {
        tabListContainer.removeAllViews()
        val accent = app.prefs.accentColor
        tabs.forEach { tab ->
            val selected = tab === activeTab
            val tabView = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 4), UiUtils.dp(context, 6), UiUtils.dp(context, 4))
                layoutParams = LayoutParams(UiUtils.dp(context, 175), UiUtils.dp(context, 30)).apply {
                    marginEnd = UiUtils.dp(context, 2)
                }
                background = UiUtils.roundedBox(
                    if (selected) 0xFF2A2E32.toInt() else 0xFF232629.toInt(),
                    6f,
                    if (selected) UiUtils.withAlpha(accent, 0.7f) else 0xFF33383D.toInt(),
                    1f,
                    context
                )
                setOnClickListener { switchToTab(tab) }
                setOnLongClickListener {
                    showTabContextMenu(it, tab)
                    true
                }
            }

            val fav = ImageView(context).apply {
                layoutParams = LayoutParams(UiUtils.dp(context, 14), UiUtils.dp(context, 14)).apply {
                    marginEnd = UiUtils.dp(context, 6)
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                if (tab.icon != null) {
                    setImageBitmap(tab.icon)
                } else {
                    setImageResource(R.drawable.ic_globe)
                    FaviconCache.load(context, tab.url, this)
                }
            }
            tabView.addView(fav)

            val label = TextView(context).apply {
                text = tab.title.ifBlank { UiUtils.extractHost(tab.url) }
                setTextColor(if (selected) 0xFFEFF0F1.toInt() else 0xFF9AA3A8.toInt())
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            tabView.addView(label)

            val close = ImageButton(context).apply {
                setImageResource(R.drawable.ic_close)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(UiUtils.dp(context, 3), UiUtils.dp(context, 3), UiUtils.dp(context, 3), UiUtils.dp(context, 3))
                layoutParams = LayoutParams(UiUtils.dp(context, 18), UiUtils.dp(context, 18)).apply {
                    marginStart = UiUtils.dp(context, 4)
                }
                UiUtils.attachHoverHighlight(this, 0xFFD93025.toInt(), Color.TRANSPARENT, 4f)
                setOnClickListener { closeTab(tab) }
            }
            tabView.addView(close)

            tabListContainer.addView(tabView)
        }
    }

    private fun showTabContextMenu(anchor: View, tab: BrowserTab) {
        val pm = PopupMenu(context, anchor)
        pm.menu.add(0, 1, 0, "فتح في نافذة تطبيق مستقلة")
        pm.menu.add(0, 2, 1, "تثبيت كاختصار على سطح المكتب")
        pm.menu.add(0, 3, 2, "تكرار التبويب")
        pm.menu.add(0, 4, 3, "إغلاق التبويب")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> actions.onOpenUrlInNewAppWindow(tab.title, tab.url)
                2 -> actions.onRequestAddShortcut(tab.title, tab.url)
                3 -> addTab(tab.url)
                4 -> closeTab(tab)
            }
            true
        }
        pm.show()
    }

    private fun showWebLinkContextMenu(url: String) {
        val pm = PopupMenu(context, webHost)
        pm.menu.add(0, 1, 0, "فتح في تبويب جديد")
        pm.menu.add(0, 2, 1, "فتح كنافذة تطبيق مستقلة")
        pm.menu.add(0, 3, 2, "إضافة كاختصار على سطح المكتب")
        pm.menu.add(0, 4, 3, "نسخ الرابط")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> if (isAppMode) actions.onOpenUrlInNewAppWindow(UiUtils.extractHost(url), url) else addTab(url)
                2 -> actions.onOpenUrlInNewAppWindow(UiUtils.extractHost(url), url)
                3 -> actions.onRequestAddShortcut(UiUtils.extractHost(url), url)
                4 -> copyToClipboard(url)
            }
            true
        }
        pm.show()
    }

    private fun showZoomPopup(anchor: View) {
        val pm = PopupMenu(context, anchor)
        listOf(80, 90, 100, 110, 125, 140, 150, 175).forEach { pct ->
            pm.menu.add(0, pct, pct, "$pct%")
        }
        pm.setOnMenuItemClickListener { item ->
            val tab = activeTab ?: return@setOnMenuItemClickListener true
            tab.zoomPercent = item.itemId
            DesktopWebViewEngine.applyZoom(tab.webView, tab.zoomPercent)
            zoomBadge.text = "${tab.zoomPercent}%"
            true
        }
        pm.show()
    }

    private fun showBrowserOverflowMenu(anchor: View) {
        val pm = PopupMenu(context, anchor)
        pm.menu.add(0, 1, 0, "تبويب جديد (Ctrl+T)")
        pm.menu.add(0, 2, 1, "فتح هذه الصفحة كنافذة تطبيق مستقلة")
        pm.menu.add(0, 3, 2, "إضافة كاختصار على سطح المكتب (Ctrl+D)")
        pm.menu.add(0, 4, 3, "نسخ الرابط")
        pm.menu.add(0, 5, 4, "بحث في الصفحة (Ctrl+F)")
        pm.menu.add(0, 6, 5, "السجل (Ctrl+H)")
        pm.menu.add(0, 7, 6, "الإشارات والاختصارات (Ctrl+B)")
        pm.menu.add(0, 8, 7, "التنزيلات (Ctrl+J)")
        pm.menu.add(0, 9, 8, "ملء الشاشة (F11)")
        pm.menu.add(0, 10, 9, "إعدادات المتصفح (Ctrl+,)")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> onNewTab()
                2 -> activeTab?.let { actions.onOpenUrlInNewAppWindow(it.title, it.url) }
                3 -> onBookmarkCurrent()
                4 -> activeTab?.let { copyToClipboard(it.url) }
                5 -> onToggleFind()
                6 -> actions.onOpenHistory()
                7 -> actions.onOpenBookmarks()
                8 -> actions.onOpenDownloads()
                9 -> actions.onToggleAppFullscreen()
                10 -> actions.onOpenSettings()
            }
            true
        }
        pm.show()
    }

    private fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("url", text))
        Toast.makeText(context, "تم نسخ الرابط", Toast.LENGTH_SHORT).show()
    }

    private fun navigateTo(raw: String) {
        val url = UiUtils.resolveInputToUrl(raw, app.prefs)
        activeTab?.webView?.loadUrl(url)
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    // WindowContentController overrides
    override fun onDestroy() {
        tabs.forEach { it.webView.destroy() }
        tabs.clear()
    }

    override fun onBackPressed(): Boolean {
        if (findBar.visibility == View.VISIBLE) {
            findBar.visibility = View.GONE
            activeTab?.webView?.clearMatches()
            return true
        }
        val wv = activeTab?.webView ?: return false
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    override fun onReload() {
        activeTab?.webView?.reload()
    }

    override fun onFocusAddressBar() {
        if (isAppMode && !showAppToolbar) {
            showAppToolbar = true
            applyChromeVisibility()
        }
        urlInput.requestFocus()
        urlInput.selectAll()
    }

    override fun onNewTab() {
        if (isAppMode) {
            isAppMode = false
            applyChromeVisibility()
        }
        addTab(app.prefs.homeUrl)
    }

    override fun onCloseTab(): Boolean {
        val tab = activeTab ?: return false
        if (tabs.size > 1) {
            closeTab(tab)
            return true
        }
        return false
    }

    override fun onToggleFind() {
        if (findBar.visibility == View.VISIBLE) {
            findBar.visibility = View.GONE
            activeTab?.webView?.clearMatches()
        } else {
            findBar.visibility = View.VISIBLE
            findInput.requestFocus()
            findInput.selectAll()
        }
    }

    override fun onZoomDelta(delta: Int) {
        val tab = activeTab ?: return
        tab.zoomPercent = (tab.zoomPercent + delta).coerceIn(60, 200)
        DesktopWebViewEngine.applyZoom(tab.webView, tab.zoomPercent)
        zoomBadge.text = "${tab.zoomPercent}%"
        Toast.makeText(context, "التكبير: ${tab.zoomPercent}%", Toast.LENGTH_SHORT).show()
    }

    override fun onZoomReset() {
        val tab = activeTab ?: return
        tab.zoomPercent = app.prefs.defaultZoomPercent
        DesktopWebViewEngine.applyZoom(tab.webView, tab.zoomPercent)
        zoomBadge.text = "${tab.zoomPercent}%"
    }

    override fun onBookmarkCurrent() {
        val tab = activeTab ?: return
        actions.onRequestAddShortcut(tab.title, tab.url)
    }

    override fun refreshSettings() {
        updateDesktopBadge()
        progressBar.progressDrawable.setColorFilter(app.prefs.accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        tabs.forEach { tab ->
            DesktopWebViewEngine.refreshDesktopSettings(tab.webView, app.prefs, customUserAgent)
            val z = if (customZoom > 0) customZoom else tab.zoomPercent
            DesktopWebViewEngine.applyZoom(tab.webView, z)
        }
        renderTabStrip()
    }

    override fun getCurrentUrl(): String? = activeTab?.url
    override fun getCurrentTitle(): String? = activeTab?.title
}
