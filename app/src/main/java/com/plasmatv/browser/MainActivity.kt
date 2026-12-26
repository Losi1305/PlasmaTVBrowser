package com.plasmatv.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.plasmatv.browser.data.OpenMode
import com.plasmatv.browser.data.ShortcutItem
import com.plasmatv.browser.ui.ShortcutDialog
import com.plasmatv.browser.ui.windows.BookmarksWindowContent
import com.plasmatv.browser.ui.windows.BrowserWindowActions
import com.plasmatv.browser.ui.windows.BrowserWindowContent
import com.plasmatv.browser.ui.windows.DownloadsWindowContent
import com.plasmatv.browser.ui.windows.HistoryWindowContent
import com.plasmatv.browser.ui.windows.PlasmaWindow
import com.plasmatv.browser.ui.windows.SettingsWindowContent
import com.plasmatv.browser.ui.windows.SnapZone
import com.plasmatv.browser.ui.windows.WindowHostCallbacks
import com.plasmatv.browser.util.FaviconCache
import com.plasmatv.browser.util.UiUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), WindowHostCallbacks, BrowserWindowActions {

    private lateinit var app: PlasmaTVApp
    private lateinit var rootFrame: FrameLayout
    private lateinit var wallpaperView: ImageView
    private lateinit var desktopIconsLayer: FrameLayout
    private lateinit var windowsLayer: FrameLayout
    private lateinit var snapOverlay: View
    private lateinit var bottomPanel: LinearLayout
    private lateinit var pinnedContainer: LinearLayout
    private lateinit var taskListContainer: LinearLayout
    private lateinit var trayDesktopBtn: ImageButton
    private lateinit var trayAdBlockBtn: ImageButton
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var kickoffOverlay: FrameLayout
    private lateinit var kickoffSearch: EditText
    private lateinit var kickoffCatList: LinearLayout
    private lateinit var kickoffAppList: LinearLayout
    private lateinit var fullscreenVideoContainer: FrameLayout
    private lateinit var altTabHud: LinearLayout

    private val openWindows = mutableListOf<PlasmaWindow>()
    private var activeWindow: PlasmaWindow? = null
    private var windowCascadeOffset = 0
    private var isAppFullscreen = false

    private var htmlFullscreenView: View? = null
    private var htmlFullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private val FILE_CHOOSER_REQ = 1042

    private var selectedKickoffCategory = "الكل"
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 15_000)
        }
    }

    private var lastIconClickId: String? = null
    private var lastIconClickTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as PlasmaTVApp

        buildDesktopShell()
        hideSystemBars()

        app.shortcutsStore.addListener {
            runOnUiThread {
                renderDesktopIcons()
                renderTaskbar()
                if (kickoffOverlay.visibility == View.VISIBLE) renderKickoffApps()
            }
        }

        rootFrame.post {
            renderDesktopIcons()
            renderTaskbar()
            val incomingUrl = intent?.data?.toString()
            if (!incomingUrl.isNullOrBlank()) {
                openBrowserWindow(incomingUrl)
            } else {
                // Start cleanly with the desktop visible and one friendly welcome browser window?
                // Let's keep desktop icons crisp and ready, OR launch Browser neatly if preferred.
                // Showing the Plasma desktop with all apps ready feels like booting an independent TV OS!
                updateClock()
            }
        }
        clockHandler.post(clockRunnable)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.data?.toString()
        if (!url.isNullOrBlank()) {
            openBrowserWindow(url)
        }
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockRunnable)
        openWindows.toList().forEach { it.contentController?.onDestroy() }
        super.onDestroy()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { c ->
                c.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildDesktopShell() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(0xFF1B1E20.toInt())
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Wallpaper layer
        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        applyWallpaper()
        rootFrame.addView(wallpaperView)

        // Subtle vignette overlay for crisp icon legibility
        rootFrame.addView(View(this).apply {
            setBackgroundColor(0x28000000)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        })

        // Desktop Icons layer (supports right-click context menu on empty area)
        desktopIconsLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setOnClickListener { hideKickoff() }
            setOnLongClickListener {
                showDesktopContextMenu(this)
                true
            }
            setOnGenericMotionListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
                    event.actionButton == MotionEvent.BUTTON_SECONDARY
                ) {
                    showDesktopContextMenu(v)
                    true
                } else false
            }
        }
        rootFrame.addView(desktopIconsLayer)

        // Snap Preview Overlay
        snapOverlay = View(this).apply {
            visibility = View.GONE
            background = UiUtils.roundedBox(UiUtils.withAlpha(app.prefs.accentColor, 0.22f), 8f, app.prefs.accentColor, 2f, this@MainActivity)
        }
        rootFrame.addView(snapOverlay)

        // Floating Windows layer
        windowsLayer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(windowsLayer)

        // Kickoff Application Launcher popup
        kickoffOverlay = buildKickoffLauncher()
        rootFrame.addView(kickoffOverlay)

        // Bottom KDE Plasma Panel
        bottomPanel = buildBottomPanel()
        rootFrame.addView(bottomPanel)

        // Alt+Tab Switcher HUD
        altTabHud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            background = UiUtils.roundedBox(0xE81E2124.toInt(), 10f, 0xFF42474D.toInt(), 1f, this@MainActivity)
            setPadding(UiUtils.dp(this@MainActivity, 14), UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 14), UiUtils.dp(this@MainActivity, 12))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            elevation = UiUtils.dpF(this@MainActivity, 24f)
        }
        rootFrame.addView(altTabHud)

        // HTML5 Fullscreen video layer
        fullscreenVideoContainer = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            elevation = UiUtils.dpF(this@MainActivity, 30f)
        }
        rootFrame.addView(fullscreenVideoContainer)

        setContentView(rootFrame)
    }

    private fun applyWallpaper() {
        when (app.prefs.wallpaperId) {
            "peaks" -> {
                wallpaperView.setImageResource(R.drawable.wallpaper_plasma_peaks)
                wallpaperView.visibility = View.VISIBLE
            }
            "solid" -> {
                wallpaperView.setImageDrawable(null)
                wallpaperView.setBackgroundColor(0xFF1A1E22.toInt())
            }
            else -> {
                wallpaperView.setImageResource(R.drawable.wallpaper_plasma_flow)
                wallpaperView.visibility = View.VISIBLE
            }
        }
    }

    private fun buildBottomPanel(): LinearLayout {
        val heightPx = UiUtils.dp(this, app.prefs.panelHeightDp)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xEE1B1E20.toInt())
            setPadding(UiUtils.dp(this@MainActivity, 8), 0, UiUtils.dp(this@MainActivity, 10), 0)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, heightPx, Gravity.BOTTOM)
            elevation = UiUtils.dpF(this@MainActivity, 20f)
        }

        // Top hairline divider drawn via background layer
        val borderDrawable = android.graphics.drawable.LayerDrawable(
            arrayOf(
                android.graphics.drawable.ColorDrawable(0xFF383C40.toInt()),
                android.graphics.drawable.ColorDrawable(0xEE1B1E20.toInt())
            )
        ).apply {
            setLayerInset(1, 0, UiUtils.dp(this@MainActivity, 1), 0, 0)
        }
        panel.background = borderDrawable

        // Plasma Start / Kickoff Button
        val startBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 4), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, heightPx - UiUtils.dp(this@MainActivity, 8)).apply {
                marginEnd = UiUtils.dp(this@MainActivity, 6)
            }
            background = UiUtils.breezeButtonBg(this@MainActivity, Color.TRANSPARENT, 0x28FFFFFF, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), 6f)
            setOnClickListener { toggleKickoff() }
        }
        startBtn.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plasma_logo)
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 24), UiUtils.dp(this@MainActivity, 24)).apply {
                marginEnd = UiUtils.dp(this@MainActivity, 6)
            }
        })
        startBtn.addView(TextView(this).apply {
            text = "التطبيقات"
            textSize = 12f
            setTextColor(0xFFEFF0F1.toInt())
        })
        panel.addView(startBtn)

        // Subtle separator
        panel.addView(View(this).apply {
            setBackgroundColor(0xFF3C4147.toInt())
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 1), UiUtils.dp(this@MainActivity, 22)).apply {
                marginEnd = UiUtils.dp(this@MainActivity, 8)
            }
        })

        // Pinned Quick Launchers
        pinnedContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        panel.addView(pinnedContainer)

        // Running Window Task Buttons
        taskListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = UiUtils.dp(this@MainActivity, 8)
                marginEnd = UiUtils.dp(this@MainActivity, 8)
            }
        }
        panel.addView(taskListContainer)

        // Browser System Tray (Strictly browser-focused utilities!)
        val tray = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
        }

        trayDesktopBtn = makeTrayBtn(R.drawable.ic_desktop, "وضع سطح المكتب") {
            app.prefs.forceDesktopMode = !app.prefs.forceDesktopMode
            updateTrayIcons()
            openWindows.forEach { it.contentController?.refreshSettings() }
            Toast.makeText(
                this,
                if (app.prefs.forceDesktopMode) "وضع سطح المكتب القسري: مفعّل" else "وضع سطح المكتب القسري: معطّل",
                Toast.LENGTH_SHORT
            ).show()
        }
        trayAdBlockBtn = makeTrayBtn(R.drawable.ic_shield, "حظر الإعلانات") {
            app.prefs.adBlockEnabled = !app.prefs.adBlockEnabled
            updateTrayIcons()
            val status = if (app.prefs.adBlockEnabled) "مفعّل" else "معطّل"
            Toast.makeText(this, "حظر الإعلانات: $status (تم حظر ${app.adBlocker.totalBlocked()} طلب)", Toast.LENGTH_SHORT).show()
        }
        val trayDownloadsBtn = makeTrayBtn(R.drawable.ic_download, "التنزيلات (Ctrl+J)") { onOpenDownloads() }
        val trayKeysBtn = makeTrayBtn(R.drawable.ic_keyboard, "اختصارات الكيبورد") { showKeyboardShortcutsDialog() }
        val trayFullscreenBtn = makeTrayBtn(R.drawable.ic_fullscreen, "ملء الشاشة (F11)") { onToggleAppFullscreen() }
        val traySettingsBtn = makeTrayBtn(R.drawable.ic_settings, "إعدادات المتصفح (Ctrl+,)") { onOpenSettings() }

        tray.addView(trayDesktopBtn)
        tray.addView(trayAdBlockBtn)
        tray.addView(trayDownloadsBtn)
        tray.addView(trayKeysBtn)
        tray.addView(trayFullscreenBtn)
        tray.addView(traySettingsBtn)

        // Clock separator
        tray.addView(View(this).apply {
            setBackgroundColor(0xFF3C4147.toInt())
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 1), UiUtils.dp(this@MainActivity, 22)).apply {
                marginStart = UiUtils.dp(this@MainActivity, 6)
                marginEnd = UiUtils.dp(this@MainActivity, 8)
            }
        })

        // Clock + Date
        val clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 2), UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 2))
            UiUtils.attachHoverHighlight(this, 0x26FFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener {
                val full = SimpleDateFormat("EEEE، d MMMM yyyy — HH:mm", Locale("ar")).format(Date())
                Toast.makeText(this@MainActivity, full, Toast.LENGTH_LONG).show()
            }
        }
        clockText = TextView(this).apply {
            textSize = 12.5f
            setTextColor(0xFFEFF0F1.toInt())
            gravity = Gravity.CENTER
        }
        dateText = TextView(this).apply {
            textSize = 9.5f
            setTextColor(0xFF9AA3A8.toInt())
            gravity = Gravity.CENTER
        }
        clockBox.addView(clockText)
        clockBox.addView(dateText)
        tray.addView(clockBox)

        panel.addView(tray)
        updateTrayIcons()
        updateClock()
        return panel
    }

    private fun makeTrayBtn(iconRes: Int, tooltip: String, onClick: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 6))
            contentDescription = tooltip
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) tooltipText = tooltip
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 32), UiUtils.dp(this@MainActivity, 32)).apply {
                marginStart = UiUtils.dp(this@MainActivity, 1)
            }
            UiUtils.attachHoverHighlight(this, 0x28FFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener { onClick() }
        }

    private fun updateTrayIcons() {
        trayDesktopBtn.setColorFilter(if (app.prefs.forceDesktopMode) app.prefs.accentColor else 0xFF7F8C8D.toInt())
        trayAdBlockBtn.setColorFilter(if (app.prefs.adBlockEnabled) 0xFF27AE60.toInt() else 0xFF7F8C8D.toInt())
    }

    private fun updateClock() {
        val now = Date()
        clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        dateText.text = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(now)
    }

    private fun buildKickoffLauncher(): FrameLayout {
        val backdrop = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(0x33000000)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            elevation = UiUtils.dpF(this@MainActivity, 22f)
            setOnClickListener { hideKickoff() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiUtils.roundedBox(0xF5232629.toInt(), 10f, 0xFF42474D.toInt(), 1f, this@MainActivity)
            layoutParams = FrameLayout.LayoutParams(UiUtils.dp(this@MainActivity, 620), UiUtils.dp(this@MainActivity, 460), Gravity.BOTTOM or Gravity.START).apply {
                marginStart = UiUtils.dp(this@MainActivity, 10)
                bottomMargin = UiUtils.dp(this@MainActivity, app.prefs.panelHeightDp + 8)
            }
            isClickable = true
        }

        // Top Search Bar
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF1E2124.toInt())
            setPadding(UiUtils.dp(this@MainActivity, 14), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 14), UiUtils.dp(this@MainActivity, 10))
        }
        searchRow.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plasma_logo)
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 24), UiUtils.dp(this@MainActivity, 24)).apply {
                marginEnd = UiUtils.dp(this@MainActivity, 10)
            }
        })
        kickoffSearch = EditText(this).apply {
            hint = "ابحث عن تطبيق، اختصار، أو أدخل رابطاً مباشرة..."
            setHintTextColor(0xFF7F8C8D.toInt())
            setTextColor(0xFFEFF0F1.toInt())
            textSize = 13f
            isSingleLine = true
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            background = UiUtils.roundedBox(0xFF2A2E32.toInt(), 6f, 0xFF42474D.toInt(), 1f, this@MainActivity)
            setPadding(UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 7), UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                    val q = text.toString().trim()
                    if (q.isNotEmpty()) {
                        hideKickoff()
                        openBrowserWindow(UiUtils.resolveInputToUrl(q, app.prefs))
                        setText("")
                    }
                    true
                } else false
            }
        }
        kickoffSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderKickoffApps() }
            override fun afterTextChanged(s: Editable?) {}
        })
        searchRow.addView(kickoffSearch)
        card.addView(searchRow)

        card.addView(View(this).apply {
            setBackgroundColor(0xFF383C40.toInt())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiUtils.dp(this@MainActivity, 1))
        })

        // Two-column Kickoff Body
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        kickoffCatList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1E2124.toInt())
            setPadding(UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 10))
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 165), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        body.addView(kickoffCatList)

        body.addView(View(this).apply {
            setBackgroundColor(0xFF383C40.toInt())
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 1), LinearLayout.LayoutParams.MATCH_PARENT)
        })

        val appScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        kickoffAppList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 10))
        }
        appScroll.addView(kickoffAppList)
        body.addView(appScroll)
        card.addView(body)

        // Footer quick actions bar
        card.addView(View(this).apply {
            setBackgroundColor(0xFF383C40.toInt())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiUtils.dp(this@MainActivity, 1))
        })
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF1E2124.toInt())
            setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 7), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 7))
        }

        fun footBtn(label: String, accent: Boolean = false, onClick: () -> Unit) = TextView(this).apply {
            text = label
            textSize = 11.5f
            setTextColor(0xFFEFF0F1.toInt())
            setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 5), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 5))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = UiUtils.dp(this@MainActivity, 6)
            }
            background = UiUtils.breezeButtonBg(
                this@MainActivity,
                if (accent) app.prefs.accentColor else 0xFF2D3136.toInt(),
                UiUtils.withAlpha(app.prefs.accentColor, 0.45f),
                app.prefs.accentColor,
                5f
            )
            setOnClickListener {
                hideKickoff()
                onClick()
            }
        }

        footer.addView(footBtn("+ تطبيق جديد", accent = true) { ShortcutDialog.show(this, app) {} })
        footer.addView(footBtn("السجل") { onOpenHistory() })
        footer.addView(footBtn("الإشارات") { onOpenBookmarks() })
        footer.addView(footBtn("التنزيلات") { onOpenDownloads() })
        footer.addView(footBtn("الإعدادات") { onOpenSettings() })
        footer.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        footer.addView(footBtn("ملء الشاشة") { onToggleAppFullscreen() })
        card.addView(footer)

        backdrop.addView(card)
        return backdrop
    }

    private fun toggleKickoff() {
        if (kickoffOverlay.visibility == View.VISIBLE) hideKickoff() else showKickoff()
    }

    private fun showKickoff() {
        renderKickoffCategories()
        renderKickoffApps()
        kickoffOverlay.visibility = View.VISIBLE
        kickoffOverlay.bringToFront()
        bottomPanel.bringToFront()
        kickoffSearch.requestFocus()
    }

    private fun hideKickoff() {
        kickoffOverlay.visibility = View.GONE
    }

    private fun renderKickoffCategories() {
        kickoffCatList.removeAllViews()
        val dynamicCats = app.shortcutsStore.getAll().map { it.category }.distinct().filter { it.isNotBlank() && it != "الرئيسية" }
        val cats = (listOf("الكل", "أدوات المتصفح") + dynamicCats).distinct()
        val accent = app.prefs.accentColor
        cats.forEach { cat ->
            val active = cat == selectedKickoffCategory
            kickoffCatList.addView(TextView(this).apply {
                text = cat
                textSize = 12.5f
                setTextColor(if (active) 0xFFEFF0F1.toInt() else 0xFFBDC3C7.toInt())
                setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 8))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(this@MainActivity, 3)
                }
                background = UiUtils.roundedBox(
                    if (active) UiUtils.withAlpha(accent, 0.28f) else Color.TRANSPARENT,
                    6f,
                    if (active) UiUtils.withAlpha(accent, 0.6f) else Color.TRANSPARENT,
                    1f,
                    this@MainActivity
                )
                setOnClickListener {
                    selectedKickoffCategory = cat
                    renderKickoffCategories()
                    renderKickoffApps()
                }
            })
        }
    }

    private fun renderKickoffApps() {
        kickoffAppList.removeAllViews()
        val query = kickoffSearch.text.toString().trim().lowercase()

        if (selectedKickoffCategory == "أدوات المتصفح" && query.isEmpty()) {
            data class KickoffTool(val title: String, val desc: String, val color: String, val action: () -> Unit)
            val tools = listOf(
                KickoffTool("إضافة تطبيق / اختصار جديد", "أضف أي موقع كتطبيق مستقل على سطح المكتب", "#3DAEE9") { ShortcutDialog.show(this, app) {} },
                KickoffTool("سجل التصفح", "استعراض والبحث في الصفحات التي زرتها", "#16A085") { onOpenHistory() },
                KickoffTool("مدير الإشارات والاختصارات", "تنظيم وتعديل وتثبيت تطبيقات الويب", "#F39C12") { onOpenBookmarks() },
                KickoffTool("مدير التنزيلات", "عرض الملفات التي تم تنزيلها وفتحها", "#2980B9") { onOpenDownloads() },
                KickoffTool("إعدادات المتصفح", "وضع سطح المكتب القسري، User-Agent، الحظر والمظهر", "#546E7A") { onOpenSettings() },
                KickoffTool("اختصارات لوحة المفاتيح", "عرض جميع اختصارات الكيبورد والماوس", "#27AE60") { showKeyboardShortcutsDialog() }
            )
            tools.forEach { (title, desc, color, action) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 8))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = UiUtils.dp(this@MainActivity, 4)
                    }
                    background = UiUtils.breezeButtonBg(this@MainActivity, Color.TRANSPARENT, 0x22FFFFFF, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), 6f)
                    setOnClickListener {
                        hideKickoff()
                        action()
                    }
                }
                row.addView(View(this).apply {
                    background = UiUtils.roundedBox(Color.parseColor(color), 6f, Color.TRANSPARENT, 0f, this@MainActivity)
                    layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 28)).apply {
                        marginEnd = UiUtils.dp(this@MainActivity, 12)
                    }
                })
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                col.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(0xFFEFF0F1.toInt()) })
                col.addView(TextView(this).apply { text = desc; textSize = 11f; setTextColor(0xFF9AA3A8.toInt()) })
                row.addView(col)
                kickoffAppList.addView(row)
            }
            return
        }

        val items = app.shortcutsStore.getAll().filter { item ->
            val catMatch = selectedKickoffCategory == "الكل" || item.category == selectedKickoffCategory || query.isNotEmpty()
            val qMatch = query.isEmpty() || item.title.lowercase().contains(query) || item.url.lowercase().contains(query)
            catMatch && qMatch
        }

        if (items.isEmpty() && query.isNotEmpty()) {
            kickoffAppList.addView(TextView(this).apply {
                text = "اضغط Enter لفتح «$query» في المتصفح"
                textSize = 13f
                setTextColor(app.prefs.accentColor)
                setPadding(UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 24), UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 12))
                setOnClickListener {
                    hideKickoff()
                    openBrowserWindow(UiUtils.resolveInputToUrl(query, app.prefs))
                    kickoffSearch.setText("")
                }
            })
            return
        }

        items.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 7), UiUtils.dp(this@MainActivity, 10), UiUtils.dp(this@MainActivity, 7))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(this@MainActivity, 3)
                }
                background = UiUtils.breezeButtonBg(this@MainActivity, Color.TRANSPARENT, 0x22FFFFFF, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), 6f)
                setOnClickListener {
                    hideKickoff()
                    kickoffSearch.setText("")
                    launchShortcut(item)
                }
                setOnLongClickListener {
                    showShortcutContextMenu(it, item)
                    true
                }
            }

            row.addView(createShortcutIconBadge(item, 34))

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = UiUtils.dp(this@MainActivity, 10)
                }
            }
            col.addView(TextView(this).apply {
                text = item.title
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(this).apply {
                text = if (item.isBuiltInBrowser) "متصفح سطح المكتب متعدد التبويبات" else UiUtils.extractHost(item.url)
                textSize = 11f
                setTextColor(0xFF8C969C.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(col)

            kickoffAppList.addView(row)
        }
    }

    private fun createShortcutIconBadge(item: ShortcutItem, sizeDp: Int): FrameLayout {
        val sizePx = UiUtils.dp(this, sizeDp)
        val box = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = UiUtils.roundedBox(UiUtils.safeColor(item.iconColor), (sizeDp * 0.24f), 0x22FFFFFF, 1f, this@MainActivity)
            elevation = UiUtils.dpF(this@MainActivity, 3f)
        }
        if (item.isBuiltInBrowser) {
            box.background = null
            box.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_plasma_logo)
                layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
            })
            return box
        }

        val letter = TextView(this).apply {
            text = item.iconGlyph.ifBlank { item.title.take(1).uppercase() }
            textSize = sizeDp * 0.42f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        box.addView(letter)

        val favicon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = UiUtils.dp(this@MainActivity, (sizeDp * 0.16f).toInt())
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        box.addView(favicon)

        FaviconCache.load(this, item.url, favicon) { bmp ->
            if (bmp != null) {
                letter.visibility = View.GONE
                box.background = UiUtils.roundedBox(0xFF262A2F.toInt(), (sizeDp * 0.24f), 0x33FFFFFF, 1f, this@MainActivity)
            }
        }
        return box
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderDesktopIcons() {
        desktopIconsLayer.removeAllViews()
        val (wsW, wsH) = getWorkspaceSize()
        if (wsW <= 0 || wsH <= 0) return

        val cellW = UiUtils.dp(this, 102)
        val cellH = UiUtils.dp(this, 98)
        val padStart = UiUtils.dp(this, 18)
        val padTop = UiUtils.dp(this, 18)
        val maxRows = max(1, (wsH - padTop) / cellH)
        val maxCols = max(1, (wsW - padStart) / cellW)

        val occupied = mutableSetOf<Pair<Int, Int>>()
        val desktopItems = app.shortcutsStore.getDesktopItems()

        // Reserve explicitly positioned icons
        desktopItems.forEach { item ->
            if (item.desktopCol in 0 until maxCols && item.desktopRow in 0 until maxRows) {
                occupied.add(item.desktopCol to item.desktopRow)
            }
        }

        fun findFreeCell(): Pair<Int, Int> {
            for (c in 0 until maxCols) {
                for (r in 0 until maxRows) {
                    if (!occupied.contains(c to r)) {
                        occupied.add(c to r)
                        return c to r
                    }
                }
            }
            return 0 to 0
        }

        desktopItems.forEach { item ->
            val (col, row) = if (item.desktopCol in 0 until maxCols && item.desktopRow in 0 until maxRows) {
                item.desktopCol to item.desktopRow
            } else {
                findFreeCell().also { app.shortcutsStore.updatePosition(item.id, it.first, it.second) }
            }

            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 6))
                layoutParams = FrameLayout.LayoutParams(cellW - UiUtils.dp(this@MainActivity, 8), cellH - UiUtils.dp(this@MainActivity, 6))
                x = (padStart + col * cellW).toFloat()
                y = (padTop + row * cellH).toFloat()
                background = UiUtils.breezeButtonBg(this@MainActivity, Color.TRANSPARENT, 0x26FFFFFF, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), 8f)
                isFocusable = true
            }

            tile.addView(createShortcutIconBadge(item, 44))
            tile.addView(TextView(this).apply {
                text = item.title
                textSize = 11.5f
                setTextColor(0xFFEFF0F1.toInt())
                setShadowLayer(4f, 0f, 1.5f, 0xCC000000.toInt())
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, UiUtils.dp(this@MainActivity, 5), 0, 0)
            })

            // Drag + click + double-click + right-click handling
            var downRawX = 0f
            var downRawY = 0f
            var startX = 0f
            var startY = 0f
            var dragged = false

            tile.setOnGenericMotionListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
                    event.actionButton == MotionEvent.BUTTON_SECONDARY
                ) {
                    showShortcutContextMenu(v, item)
                    true
                } else false
            }

            tile.setOnLongClickListener { v ->
                if (!dragged) showShortcutContextMenu(v, item)
                true
            }

            tile.setOnTouchListener { v, event ->
                if (event.buttonState == MotionEvent.BUTTON_SECONDARY) return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = v.x
                        startY = v.y
                        dragged = false
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (abs(dx) > 14 || abs(dy) > 14) {
                            dragged = true
                            v.x = (startX + dx).coerceIn(0f, (wsW - cellW).toFloat())
                            v.y = (startY + dy).coerceIn(0f, (wsH - cellH).toFloat())
                        }
                        dragged
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragged) {
                            val newCol = ((v.x - padStart) / cellW).roundToInt().coerceIn(0, maxCols - 1)
                            val newRow = ((v.y - padTop) / cellH).roundToInt().coerceIn(0, maxRows - 1)
                            v.x = (padStart + newCol * cellW).toFloat()
                            v.y = (padTop + newRow * cellH).toFloat()
                            app.shortcutsStore.updatePosition(item.id, newCol, newRow)
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }

            tile.setOnClickListener {
                hideKickoff()
                if (app.prefs.singleClickDesktopIcons) {
                    launchShortcut(item)
                } else {
                    val now = System.currentTimeMillis()
                    if (lastIconClickId == item.id && now - lastIconClickTime < 450L) {
                        lastIconClickId = null
                        launchShortcut(item)
                    } else {
                        lastIconClickId = item.id
                        lastIconClickTime = now
                    }
                }
            }

            desktopIconsLayer.addView(tile)
        }

        // Add "+ إضافة تطبيق" convenience tile on desktop
        val (addCol, addRow) = findFreeCell()
        val addTile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 6), UiUtils.dp(this@MainActivity, 6))
            layoutParams = FrameLayout.LayoutParams(cellW - UiUtils.dp(this@MainActivity, 8), cellH - UiUtils.dp(this@MainActivity, 6))
            x = (padStart + addCol * cellW).toFloat()
            y = (padTop + addRow * cellH).toFloat()
            background = UiUtils.breezeButtonBg(this@MainActivity, Color.TRANSPARENT, 0x26FFFFFF, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), 8f)
            setOnClickListener { ShortcutDialog.show(this@MainActivity, app) {} }
        }
        val plusBadge = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(this@MainActivity, 44), UiUtils.dp(this@MainActivity, 44))
            background = UiUtils.roundedBox(0x331B1E20, 11f, 0x77EFF0F1, 1f, this@MainActivity)
        }
        plusBadge.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_plus)
            layoutParams = FrameLayout.LayoutParams(UiUtils.dp(this@MainActivity, 24), UiUtils.dp(this@MainActivity, 24), Gravity.CENTER)
        })
        addTile.addView(plusBadge)
        addTile.addView(TextView(this).apply {
            text = "إضافة تطبيق"
            textSize = 11.5f
            setTextColor(0xFFEFF0F1.toInt())
            setShadowLayer(4f, 0f, 1.5f, 0xCC000000.toInt())
            gravity = Gravity.CENTER
            setPadding(0, UiUtils.dp(this@MainActivity, 5), 0, 0)
        })
        desktopIconsLayer.addView(addTile)
    }

    private fun renderTaskbar() {
        pinnedContainer.removeAllViews()
        taskListContainer.removeAllViews()
        val accent = app.prefs.accentColor
        val h = UiUtils.dp(this, app.prefs.panelHeightDp) - UiUtils.dp(this, 10)

        app.shortcutsStore.getPinnedItems().forEach { item ->
            val runningWindow = openWindows.firstOrNull {
                (item.isBuiltInBrowser && it.kind == PlasmaWindow.WindowKind.BROWSER) ||
                    (!item.isBuiltInBrowser && it.windowId == "app_${item.id}")
            }
            val btn = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(h + UiUtils.dp(this@MainActivity, 6), h).apply {
                    marginEnd = UiUtils.dp(this@MainActivity, 4)
                }
                background = UiUtils.breezeButtonBg(
                    this@MainActivity,
                    if (runningWindow?.isActive == true) 0x26FFFFFF else Color.TRANSPARENT,
                    0x26FFFFFF,
                    UiUtils.withAlpha(accent, 0.35f),
                    6f
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) tooltipText = item.title
                setOnClickListener {
                    hideKickoff()
                    if (runningWindow != null) {
                        if (runningWindow.isMinimized) runningWindow.restoreFromMinimize()
                        else if (runningWindow.isActive) runningWindow.minimize()
                        else onWindowFocused(runningWindow)
                    } else {
                        launchShortcut(item)
                    }
                }
                setOnLongClickListener {
                    showShortcutContextMenu(it, item)
                    true
                }
            }
            val icon = createShortcutIconBadge(item, 24)
            btn.addView(icon, FrameLayout.LayoutParams(UiUtils.dp(this, 24), UiUtils.dp(this, 24), Gravity.CENTER))

            if (runningWindow != null) {
                btn.addView(View(this).apply {
                    setBackgroundColor(if (runningWindow.isActive) accent else 0xAA9AA3A8.toInt())
                    layoutParams = FrameLayout.LayoutParams(
                        UiUtils.dp(this@MainActivity, if (runningWindow.isActive) 22 else 12),
                        UiUtils.dp(this@MainActivity, 2),
                        Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    )
                })
            }
            pinnedContainer.addView(btn)
        }

        // All open windows shown as KDE Plasma task pills
        openWindows.forEach { win ->
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(UiUtils.dp(this@MainActivity, 10), 0, UiUtils.dp(this@MainActivity, 10), 0)
                layoutParams = LinearLayout.LayoutParams(0, h, 1f).apply {
                    marginEnd = UiUtils.dp(this@MainActivity, 4)
                    // Cap width smoothly
                }
                background = UiUtils.breezeButtonBg(
                    this@MainActivity,
                    if (win.isActive && !win.isMinimized) 0xFF2D3339.toInt() else 0x222A2E32,
                    0xFF3A4148.toInt(),
                    UiUtils.withAlpha(accent, 0.4f),
                    5f,
                    if (win.isActive && !win.isMinimized) UiUtils.withAlpha(accent, 0.65f) else 0x3342474D
                )
                setOnClickListener {
                    hideKickoff()
                    if (win.isMinimized) win.restoreFromMinimize()
                    else if (win.isActive) win.minimize()
                    else onWindowFocused(win)
                }
                setOnLongClickListener {
                    showTaskContextMenu(it, win)
                    true
                }
            }
            pill.addView(TextView(this).apply {
                text = win.windowTitle
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (win.isActive && !win.isMinimized) 0xFFEFF0F1.toInt() else 0xFF9AA3A8.toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            taskListContainer.addView(pill)
        }
    }

    private fun showDesktopContextMenu(anchor: View) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, "+ إضافة تطبيق / اختصار جديد")
        pm.menu.add(0, 2, 1, "فتح متصفح جديد")
        pm.menu.add(0, 3, 2, "ترتيب الأيقونات تلقائياً")
        pm.menu.add(0, 4, 3, "تبديل ملء الشاشة (F11)")
        pm.menu.add(0, 5, 4, "إعدادات المتصفح")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> ShortcutDialog.show(this, app) {}
                2 -> openBrowserWindow(app.prefs.homeUrl)
                3 -> {
                    app.shortcutsStore.clearPositions()
                    Toast.makeText(this, "تم ترتيب الأيقونات", Toast.LENGTH_SHORT).show()
                }
                4 -> onToggleAppFullscreen()
                5 -> onOpenSettings()
            }
            true
        }
        pm.show()
    }

    private fun showShortcutContextMenu(anchor: View, item: ShortcutItem) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, "فتح")
        if (!item.isBuiltInBrowser) {
            pm.menu.add(0, 2, 1, "فتح داخل المتصفح الكامل")
            pm.menu.add(0, 3, 2, if (item.pinnedToPanel) "إلغاء التثبيت من الشريط" else "تثبيت في الشريط السفلي")
            pm.menu.add(0, 4, 3, "تعديل الاختصار")
            pm.menu.add(0, 5, 4, "حذف الاختصار")
        }
        pm.setOnMenuItemClickListener { m ->
            when (m.itemId) {
                1 -> launchShortcut(item)
                2 -> openBrowserWindow(item.url)
                3 -> app.shortcutsStore.togglePinned(item.id)
                4 -> ShortcutDialog.show(this, app, existing = item) {}
                5 -> app.shortcutsStore.delete(item.id)
            }
            true
        }
        pm.show()
    }

    private fun showTaskContextMenu(anchor: View, win: PlasmaWindow) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, if (win.isMinimized) "استعادة" else "تصغير")
        pm.menu.add(0, 2, 1, if (win.isMaximized) "استعادة الحجم" else "تكبير")
        pm.menu.add(0, 3, 2, "إغلاق النافذة")
        pm.setOnMenuItemClickListener { m ->
            when (m.itemId) {
                1 -> if (win.isMinimized) win.restoreFromMinimize() else win.minimize()
                2 -> win.toggleMaximize()
                3 -> win.close()
            }
            true
        }
        pm.show()
    }

    private fun launchShortcut(item: ShortcutItem) {
        if (item.isBuiltInBrowser || item.openMode == OpenMode.BROWSER_TAB) {
            openBrowserWindow(item.url)
            return
        }
        val existingId = "app_${item.id}"
        val existingWin = openWindows.firstOrNull { it.windowId == existingId }
        if (existingWin != null) {
            if (existingWin.isMinimized) existingWin.restoreFromMinimize()
            else onWindowFocused(existingWin)
            return
        }
        val win = createFloatingWindow(
            id = existingId,
            title = item.title,
            kind = PlasmaWindow.WindowKind.APP,
            widthRatio = 0.80f,
            heightRatio = 0.84f
        )
        win.titleBadge.visibility = View.VISIBLE
        win.iconView.visibility = View.GONE
        win.titleBadge.text = item.iconGlyph.ifBlank { item.title.take(1).uppercase() }
        win.titleBadge.background = UiUtils.roundedBox(UiUtils.safeColor(item.iconColor), 4f, Color.TRANSPARENT, 0f, this)

        val content = BrowserWindowContent(
            context = this,
            app = app,
            plasmaWindow = win,
            isAppModeInitial = true,
            initialUrl = item.url,
            customUserAgent = item.customUserAgent,
            customZoom = item.customZoom,
            actions = this
        )
        win.setWindowContent(content, content)
    }

    private fun openBrowserWindow(url: String) {
        val id = "browser_${UUID.randomUUID()}"
        val win = createFloatingWindow(
            id = id,
            title = "المتصفح",
            kind = PlasmaWindow.WindowKind.BROWSER,
            widthRatio = 0.86f,
            heightRatio = 0.88f
        )
        val content = BrowserWindowContent(
            context = this,
            app = app,
            plasmaWindow = win,
            isAppModeInitial = false,
            initialUrl = url,
            actions = this
        )
        win.setWindowContent(content, content)
    }

    private fun createFloatingWindow(
        id: String,
        title: String,
        kind: PlasmaWindow.WindowKind,
        widthRatio: Float,
        heightRatio: Float
    ): PlasmaWindow {
        val (wsW, wsH) = getWorkspaceSize()
        val w = (wsW * widthRatio).toInt().coerceAtLeast(UiUtils.dp(this, 420))
        val h = (wsH * heightRatio).toInt().coerceAtLeast(UiUtils.dp(this, 300))

        val win = PlasmaWindow(this, id, title, kind, this)
        val offset = (windowCascadeOffset % 5) * UiUtils.dp(this, 24)
        windowCascadeOffset++
        win.setWindowSize(w, h)
        win.x = (((wsW - w) / 2f) + offset).coerceIn(0f, max(0f, (wsW - w).toFloat()))
        win.y = (((wsH - h) / 2f) + offset).coerceIn(0f, max(0f, (wsH - h).toFloat()))
        if (isAppFullscreen) win.setFullscreenChrome(true)

        openWindows.add(win)
        windowsLayer.addView(win)
        onWindowFocused(win)
        renderTaskbar()
        return win
    }

    // WindowHostCallbacks
    override fun onWindowFocused(window: PlasmaWindow) {
        activeWindow = window
        openWindows.forEach { it.setActiveState(it === window) }
        window.bringToFront()
        kickoffOverlay.bringToFront()
        bottomPanel.bringToFront()
        altTabHud.bringToFront()
        renderTaskbar()
    }

    override fun onWindowMinimized(window: PlasmaWindow) {
        if (activeWindow === window) {
            activeWindow = openWindows.lastOrNull { !it.isMinimized && it !== window }
            activeWindow?.let { onWindowFocused(it) }
        }
        renderTaskbar()
    }

    override fun onWindowClosed(window: PlasmaWindow) {
        openWindows.remove(window)
        windowsLayer.removeView(window)
        if (activeWindow === window) {
            activeWindow = openWindows.lastOrNull { !it.isMinimized }
            activeWindow?.setActiveState(true)
        }
        renderTaskbar()
    }

    override fun onWindowStateChanged(window: PlasmaWindow) {
        renderTaskbar()
    }

    override fun onSnapPreview(rect: SnapZone?) {
        if (rect == null) {
            snapOverlay.visibility = View.GONE
            return
        }
        val (wsW, wsH) = getWorkspaceSize()
        val lp = (snapOverlay.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(wsW, wsH)
        when (rect) {
            SnapZone.MAXIMIZE -> {
                lp.width = wsW; lp.height = wsH; snapOverlay.x = 0f; snapOverlay.y = 0f
            }
            SnapZone.LEFT_HALF -> {
                lp.width = wsW / 2; lp.height = wsH; snapOverlay.x = 0f; snapOverlay.y = 0f
            }
            SnapZone.RIGHT_HALF -> {
                lp.width = wsW / 2; lp.height = wsH; snapOverlay.x = (wsW / 2).toFloat(); snapOverlay.y = 0f
            }
        }
        snapOverlay.layoutParams = lp
        snapOverlay.visibility = View.VISIBLE
        snapOverlay.bringToFront()
    }

    override fun getAccentColor(): Int = app.prefs.accentColor

    override fun getWorkspaceSize(): Pair<Int, Int> {
        val w = rootFrame.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val totalH = rootFrame.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val panelH = if (isAppFullscreen) 0 else UiUtils.dp(this, app.prefs.panelHeightDp)
        return w to (totalH - panelH).coerceAtLeast(240)
    }

    // BrowserWindowActions
    override fun onOpenUrlInNewAppWindow(title: String, url: String) {
        val win = createFloatingWindow(
            id = "popup_${UUID.randomUUID()}",
            title = title.ifBlank { UiUtils.extractHost(url) },
            kind = PlasmaWindow.WindowKind.APP,
            widthRatio = 0.78f,
            heightRatio = 0.82f
        )
        val content = BrowserWindowContent(this, app, win, true, url, actions = this)
        win.setWindowContent(content, content)
    }

    override fun onRequestAddShortcut(title: String, url: String) {
        ShortcutDialog.show(this, app, prefillTitle = title, prefillUrl = url) {}
    }

    override fun onEnterHtmlFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        htmlFullscreenView = view
        htmlFullscreenCallback = callback
        fullscreenVideoContainer.removeAllViews()
        fullscreenVideoContainer.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fullscreenVideoContainer.visibility = View.VISIBLE
        fullscreenVideoContainer.bringToFront()
        hideSystemBars()
    }

    override fun onExitHtmlFullscreen() {
        fullscreenVideoContainer.removeAllViews()
        fullscreenVideoContainer.visibility = View.GONE
        htmlFullscreenView = null
        htmlFullscreenCallback?.onCustomViewHidden()
        htmlFullscreenCallback = null
        hideSystemBars()
    }

    override fun onRequestFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams) {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = callback
        runCatching {
            startActivityForResult(params.createIntent(), FILE_CHOOSER_REQ)
        }.onFailure {
            fileChooserCallback = null
            Toast.makeText(this, "تعذر فتح منتقي الملفات", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_CHOOSER_REQ) {
            val cb = fileChooserCallback ?: return
            fileChooserCallback = null
            if (resultCode == Activity.RESULT_OK && data != null) {
                val uri = data.data
                cb.onReceiveValue(if (uri != null) arrayOf(uri) else null)
            } else {
                cb.onReceiveValue(null)
            }
        }
    }

    override fun onOpenHistory() {
        val existing = openWindows.firstOrNull { it.windowId == "win_history" }
        if (existing != null) { existing.restoreFromMinimize(); return }
        val win = createFloatingWindow("win_history", "سجل التصفح", PlasmaWindow.WindowKind.HISTORY, 0.68f, 0.72f)
        win.iconView.setImageResource(R.drawable.ic_history)
        val content = HistoryWindowContent(this, app) { url, asApp ->
            if (asApp) onOpenUrlInNewAppWindow(UiUtils.extractHost(url), url) else openBrowserWindow(url)
        }
        win.setWindowContent(content, content)
    }

    override fun onOpenDownloads() {
        val existing = openWindows.firstOrNull { it.windowId == "win_downloads" }
        if (existing != null) { existing.restoreFromMinimize(); return }
        val win = createFloatingWindow("win_downloads", "مدير التنزيلات", PlasmaWindow.WindowKind.DOWNLOADS, 0.62f, 0.64f)
        win.iconView.setImageResource(R.drawable.ic_download)
        val content = DownloadsWindowContent(this, app)
        win.setWindowContent(content, content)
    }

    override fun onOpenBookmarks() {
        val existing = openWindows.firstOrNull { it.windowId == "win_bookmarks" }
        if (existing != null) { existing.restoreFromMinimize(); return }
        val win = createFloatingWindow("win_bookmarks", "الإشارات والتطبيقات", PlasmaWindow.WindowKind.BOOKMARKS, 0.70f, 0.74f)
        win.iconView.setImageResource(R.drawable.ic_bookmark)
        val content = BookmarksWindowContent(
            context = this,
            app = app,
            onLaunchShortcut = { launchShortcut(it) },
            onAddShortcut = { ShortcutDialog.show(this, app) {} },
            onEditShortcut = { ShortcutDialog.show(this, app, existing = it) {} }
        )
        win.setWindowContent(content, content)
    }

    override fun onOpenSettings() {
        val existing = openWindows.firstOrNull { it.windowId == "win_settings" }
        if (existing != null) { existing.restoreFromMinimize(); return }
        val win = createFloatingWindow("win_settings", "إعدادات المتصفح", PlasmaWindow.WindowKind.SETTINGS, 0.74f, 0.78f)
        win.iconView.setImageResource(R.drawable.ic_settings)
        val content = SettingsWindowContent(
            context = this,
            app = app,
            onSettingsUpdated = {
                applyWallpaper()
                val newH = UiUtils.dp(this, app.prefs.panelHeightDp)
                bottomPanel.layoutParams = (bottomPanel.layoutParams as FrameLayout.LayoutParams).apply { height = newH }
                updateTrayIcons()
                val (wsW, wsH) = getWorkspaceSize()
                openWindows.forEach {
                    it.updateForWorkspaceResize(wsW, wsH)
                    it.setActiveState(it.isActive)
                    it.contentController?.refreshSettings()
                }
                renderDesktopIcons()
                renderTaskbar()
            },
            onClearCacheRequested = {
                WebView(this).apply {
                    clearCache(true)
                    destroy()
                }
            },
            onShowShortcutsRef = { showKeyboardShortcutsDialog() }
        )
        win.setWindowContent(content, content)
    }

    override fun onToggleAppFullscreen() {
        isAppFullscreen = !isAppFullscreen
        bottomPanel.visibility = if (isAppFullscreen) View.GONE else View.VISIBLE
        val (wsW, wsH) = getWorkspaceSize()
        activeWindow?.let { w ->
            w.setFullscreenChrome(isAppFullscreen)
            if (isAppFullscreen) {
                w.applySnap(SnapZone.MAXIMIZE)
            } else {
                w.updateForWorkspaceResize(wsW, wsH)
            }
        }
        hideSystemBars()
        if (isAppFullscreen) {
            Toast.makeText(this, "وضع ملء الشاشة — اضغط F11 أو Esc للخروج", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDesktopModeToggled() {
        updateTrayIcons()
    }

    private fun showKeyboardShortcutsDialog() {
        val text = """
            Ctrl + T  ←  تبويب جديد
            Ctrl + W  ←  إغلاق التبويب / النافذة الحالية
            Ctrl + L أو Alt + D  ←  التركيز على شريط العنوان
            Ctrl + R أو F5  ←  إعادة تحميل الصفحة
            Ctrl + F  ←  بحث داخل الصفحة
            Ctrl + D  ←  حفظ الصفحة كاختصار تطبيق
            Ctrl + Shift + N  ←  إضافة اختصار / تطبيق جديد
            Ctrl + H  ←  سجل التصفح
            Ctrl + B  ←  مدير الإشارات والاختصارات
            Ctrl + J  ←  مدير التنزيلات
            Ctrl + ,  ←  إعدادات المتصفح
            Ctrl + (+) / (-) / 0  ←  تكبير / تصغير / إعادة تعيين
            Alt + Tab  ←  التبديل بين النوافذ المفتوحة
            Alt + F4  ←  إغلاق النافذة النشطة
            Alt + Left / Right  ←  رجوع / تقدم
            F11  ←  تبديل وضع ملء الشاشة
            Ctrl + Esc  ←  فتح قائمة التطبيقات
            Esc  ←  إغلاق القائمة أو الخروج من ملء الشاشة
        """.trimIndent()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("اختصارات الكيبورد والماوس")
            .setMessage(text)
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun cycleAltTab() {
        if (openWindows.isEmpty()) return
        val currentIdx = openWindows.indexOf(activeWindow)
        val nextIdx = if (currentIdx == -1) 0 else (currentIdx + 1) % openWindows.size
        val target = openWindows[nextIdx]
        if (target.isMinimized) target.restoreFromMinimize() else onWindowFocused(target)

        altTabHud.removeAllViews()
        openWindows.forEach { w ->
            val pill = TextView(this).apply {
                text = w.windowTitle.take(18)
                textSize = 12f
                setTextColor(if (w === target) Color.WHITE else 0xFF9AA3A8.toInt())
                setPadding(UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 8), UiUtils.dp(this@MainActivity, 12), UiUtils.dp(this@MainActivity, 8))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = UiUtils.dp(this@MainActivity, 6)
                }
                background = UiUtils.roundedBox(
                    if (w === target) UiUtils.withAlpha(app.prefs.accentColor, 0.4f) else 0xFF2A2E32.toInt(),
                    6f,
                    if (w === target) app.prefs.accentColor else Color.TRANSPARENT,
                    1.5f,
                    this@MainActivity
                )
            }
            altTabHud.addView(pill)
        }
        altTabHud.visibility = View.VISIBLE
        altTabHud.bringToFront()
        clockHandler.removeCallbacks(hideAltTabRunnable)
        clockHandler.postDelayed(hideAltTabRunnable, 900)
    }

    private val hideAltTabRunnable = Runnable { altTabHud.visibility = View.GONE }

    // Full TV Keyboard Shortcuts
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val ctrl = event.isCtrlPressed
            val alt = event.isAltPressed
            val shift = event.isShiftPressed
            val key = event.keyCode

            if (key == KeyEvent.KEYCODE_F11) {
                onToggleAppFullscreen(); return true
            }
            if (key == KeyEvent.KEYCODE_F5 || (ctrl && key == KeyEvent.KEYCODE_R)) {
                activeWindow?.contentController?.onReload(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_T) {
                val aw = activeWindow
                if (aw?.kind == PlasmaWindow.WindowKind.BROWSER || aw?.kind == PlasmaWindow.WindowKind.APP) {
                    aw.contentController?.onNewTab()
                } else openBrowserWindow(app.prefs.homeUrl)
                return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_W) {
                val aw = activeWindow
                if (aw != null) {
                    if (aw.contentController?.onCloseTab() != true) aw.close()
                }
                return true
            }
            if ((ctrl && key == KeyEvent.KEYCODE_L) || (alt && key == KeyEvent.KEYCODE_D)) {
                activeWindow?.contentController?.onFocusAddressBar(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_F) {
                activeWindow?.contentController?.onToggleFind(); return true
            }
            if (ctrl && shift && key == KeyEvent.KEYCODE_N) {
                ShortcutDialog.show(this, app) {}; return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_D) {
                activeWindow?.contentController?.onBookmarkCurrent(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_H) {
                onOpenHistory(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_J) {
                onOpenDownloads(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_B) {
                onOpenBookmarks(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_COMMA) {
                onOpenSettings(); return true
            }
            if (ctrl && (key == KeyEvent.KEYCODE_EQUALS || key == KeyEvent.KEYCODE_PLUS || key == KeyEvent.KEYCODE_NUMPAD_ADD)) {
                activeWindow?.contentController?.onZoomDelta(10); return true
            }
            if (ctrl && (key == KeyEvent.KEYCODE_MINUS || key == KeyEvent.KEYCODE_NUMPAD_SUBTRACT)) {
                activeWindow?.contentController?.onZoomDelta(-10); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_0) {
                activeWindow?.contentController?.onZoomReset(); return true
            }
            if (alt && key == KeyEvent.KEYCODE_TAB) {
                cycleAltTab(); return true
            }
            if (alt && key == KeyEvent.KEYCODE_F4) {
                activeWindow?.close(); return true
            }
            if (alt && key == KeyEvent.KEYCODE_DPAD_LEFT) {
                activeWindow?.contentController?.onBackPressed(); return true
            }
            if (ctrl && key == KeyEvent.KEYCODE_ESCAPE) {
                toggleKickoff(); return true
            }
            if (key == KeyEvent.KEYCODE_META_LEFT || key == KeyEvent.KEYCODE_META_RIGHT) {
                toggleKickoff(); return true
            }
            if (key == KeyEvent.KEYCODE_ESCAPE) {
                when {
                    htmlFullscreenView != null -> onExitHtmlFullscreen()
                    kickoffOverlay.visibility == View.VISIBLE -> hideKickoff()
                    isAppFullscreen -> onToggleAppFullscreen()
                    else -> activeWindow?.contentController?.onBackPressed()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            htmlFullscreenView != null -> onExitHtmlFullscreen()
            kickoffOverlay.visibility == View.VISIBLE -> hideKickoff()
            isAppFullscreen -> onToggleAppFullscreen()
            activeWindow?.contentController?.onBackPressed() == true -> {}
            else -> super.onBackPressed()
        }
    }
}
