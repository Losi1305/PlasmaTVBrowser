package com.plasmatv.browser.ui.windows

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.plasmatv.browser.BuildConfig
import com.plasmatv.browser.PlasmaTVApp
import com.plasmatv.browser.util.UiUtils

@SuppressLint("ViewConstructor")
class SettingsWindowContent(
    private val context: Context,
    private val app: PlasmaTVApp,
    private val onSettingsUpdated: () -> Unit,
    private val onClearCacheRequested: () -> Unit,
    private val onShowShortcutsRef: () -> Unit
) : LinearLayout(context), WindowContentController {

    private val categories = listOf(
        "general" to "عام والصفحة الرئيسية",
        "desktop" to "وضع سطح المكتب",
        "privacy" to "الخصوصية والحظر",
        "appearance" to "المظهر والشريط",
        "shortcuts" to "النسخ الاحتياطي والاختصارات",
        "about" to "حول المتصفح"
    )

    private var selectedCategory = "general"
    private val sidebar: LinearLayout
    private val contentPane: LinearLayout

    init {
        orientation = HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setBackgroundColor(0xFF232629.toInt())

        sidebar = LinearLayout(context).apply {
            orientation = VERTICAL
            setBackgroundColor(0xFF1E2124.toInt())
            setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 12), UiUtils.dp(context, 10), UiUtils.dp(context, 12))
            layoutParams = LayoutParams(UiUtils.dp(context, 210), LayoutParams.MATCH_PARENT)
        }
        addView(sidebar)

        val divider = View(context).apply {
            layoutParams = LayoutParams(UiUtils.dp(context, 1), LayoutParams.MATCH_PARENT)
            setBackgroundColor(0xFF383C40.toInt())
        }
        addView(divider)

        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setBackgroundColor(0xFF232629.toInt())
        }
        contentPane = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(UiUtils.dp(context, 22), UiUtils.dp(context, 18), UiUtils.dp(context, 22), UiUtils.dp(context, 24))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        scroll.addView(contentPane)
        addView(scroll)

        renderSidebar()
        renderCategory(selectedCategory)
    }

    private fun renderSidebar() {
        sidebar.removeAllViews()
        val header = TextView(context).apply {
            text = "إعدادات المتصفح"
            setTextColor(0xFFEFF0F1.toInt())
            textSize = 14f
            setPadding(UiUtils.dp(context, 8), UiUtils.dp(context, 4), UiUtils.dp(context, 8), UiUtils.dp(context, 12))
        }
        sidebar.addView(header)

        val accent = app.prefs.accentColor
        categories.forEach { (id, title) ->
            val active = id == selectedCategory
            val item = TextView(context).apply {
                text = title
                textSize = 12.5f
                setTextColor(if (active) 0xFFEFF0F1.toInt() else 0xFFBDC3C7.toInt())
                setPadding(UiUtils.dp(context, 12), UiUtils.dp(context, 9), UiUtils.dp(context, 12), UiUtils.dp(context, 9))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(context, 4)
                }
                background = UiUtils.roundedBox(
                    if (active) UiUtils.withAlpha(accent, 0.28f) else Color.TRANSPARENT,
                    6f,
                    if (active) UiUtils.withAlpha(accent, 0.65f) else Color.TRANSPARENT,
                    1f,
                    context
                )
                setOnClickListener {
                    selectedCategory = id
                    renderSidebar()
                    renderCategory(id)
                }
            }
            sidebar.addView(item)
        }
    }

    private fun renderCategory(id: String) {
        contentPane.removeAllViews()
        when (id) {
            "general" -> buildGeneral()
            "desktop" -> buildDesktopMode()
            "privacy" -> buildPrivacy()
            "appearance" -> buildAppearance()
            "shortcuts" -> buildBackupAndShortcuts()
            "about" -> buildAbout()
        }
    }

    private fun sectionTitle(text: String) {
        contentPane.addView(TextView(context).apply {
            this.text = text
            textSize = 16f
            setTextColor(0xFFEFF0F1.toInt())
            setPadding(0, 0, 0, UiUtils.dp(context, 12))
        })
    }

    private fun subLabel(text: String) {
        contentPane.addView(TextView(context).apply {
            this.text = text
            textSize = 12f
            setTextColor(0xFF9AA3A8.toInt())
            setPadding(0, UiUtils.dp(context, 10), 0, UiUtils.dp(context, 4))
        })
    }

    private fun addCard(block: LinearLayout.() -> Unit) {
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = UiUtils.roundedBox(0xFF2A2E32.toInt(), 8f, 0xFF3C4147.toInt(), 1f, context)
            setPadding(UiUtils.dp(context, 14), UiUtils.dp(context, 12), UiUtils.dp(context, 14), UiUtils.dp(context, 12))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiUtils.dp(context, 12)
            }
            block()
        }
        contentPane.addView(card)
    }

    private fun LinearLayout.addSwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiUtils.dp(context, 6), 0, UiUtils.dp(context, 6))
        }
        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(context).apply {
            text = title
            textSize = 13f
            setTextColor(0xFFEFF0F1.toInt())
        })
        if (subtitle.isNotBlank()) {
            texts.addView(TextView(context).apply {
                text = subtitle
                textSize = 11f
                setTextColor(0xFF9AA3A8.toInt())
            })
        }
        row.addView(texts)
        val sw = Switch(context).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked ->
                onChange(isChecked)
                onSettingsUpdated()
            }
        }
        row.addView(sw)
        addView(row)
    }

    private fun styledInput(initial: String, hintText: String): EditText = EditText(context).apply {
        setText(initial)
        hint = hintText
        textSize = 12.5f
        setTextColor(0xFFEFF0F1.toInt())
        setHintTextColor(0xFF7F8C8D.toInt())
        isSingleLine = true
        textDirection = View.TEXT_DIRECTION_LTR
        background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 6f, 0xFF42474D.toInt(), 1f, context)
        setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 7), UiUtils.dp(context, 10), UiUtils.dp(context, 7))
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = UiUtils.dp(context, 8)
        }
    }

    private fun actionButton(label: String, bgColor: Int = 0xFF34393E.toInt(), onClick: () -> Unit): Button =
        Button(context).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setTextColor(0xFFEFF0F1.toInt())
            background = UiUtils.breezeButtonBg(context, bgColor, UiUtils.withAlpha(app.prefs.accentColor, 0.35f), app.prefs.accentColor, 6f, 0xFF4A5056.toInt())
            setPadding(UiUtils.dp(context, 14), UiUtils.dp(context, 6), UiUtils.dp(context, 14), UiUtils.dp(context, 6))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 34)).apply {
                marginEnd = UiUtils.dp(context, 8)
                topMargin = UiUtils.dp(context, 4)
            }
            setOnClickListener { onClick() }
        }

    private fun buildGeneral() {
        sectionTitle("عام والصفحة الرئيسية")
        addCard {
            addView(TextView(context).apply {
                text = "الصفحة الرئيسية"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
            })
            val homeInput = styledInput(app.prefs.homeUrl, "https://www.google.com")
            addView(homeInput)
            addView(actionButton("حفظ الصفحة الرئيسية", app.prefs.accentColor) {
                app.prefs.homeUrl = homeInput.text.toString()
                Toast.makeText(context, "تم حفظ الصفحة الرئيسية", Toast.LENGTH_SHORT).show()
                onSettingsUpdated()
            })
        }

        addCard {
            addView(TextView(context).apply {
                text = "محرك البحث الافتراضي"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 6))
            })
            val rg = RadioGroup(context).apply { orientation = VERTICAL }
            listOf(
                "google" to "Google",
                "duckduckgo" to "DuckDuckGo",
                "bing" to "Bing",
                "brave" to "Brave Search"
            ).forEach { (id, label) ->
                val rb = RadioButton(context).apply {
                    text = label
                    setTextColor(0xFFEFF0F1.toInt())
                    isChecked = app.prefs.searchEngine == id
                    setOnClickListener {
                        app.prefs.searchEngine = id
                        onSettingsUpdated()
                    }
                }
                rg.addView(rb)
            }
            addView(rg)
        }

        addCard {
            addSwitchRow(
                "فتح أيقونات سطح المكتب بنقرة واحدة",
                "مفيد مع الماوس الهوائي أو الريموت بدلاً من النقر المزدوج",
                app.prefs.singleClickDesktopIcons
            ) { app.prefs.singleClickDesktopIcons = it }

            addSwitchRow(
                "فتح الروابط الجديدة في نوافذ مستقلة",
                "عند النقر على رابط يفتح نافذة جديدة بدلاً من تبويب داخل المتصفح",
                app.prefs.openLinksInNewWindow
            ) { app.prefs.openLinksInNewWindow = it }
        }
    }

    private fun buildDesktopMode() {
        sectionTitle("وضع سطح المكتب القسري")
        addCard {
            addSwitchRow(
                "إجبار جميع المواقع على نسخة سطح المكتب",
                "يستخدم User-Agent حقيقي لـ Linux Chrome بدون علامة Android WebView",
                app.prefs.forceDesktopMode
            ) { app.prefs.forceDesktopMode = it }

            addSwitchRow(
                "محاكاة خصائص متصفح سطح المكتب (JavaScript)",
                "يُظهر للمواقع navigator.platform كـ Linux x86_64 ويمنع التحويل لنسخة الهاتف",
                app.prefs.spoofDesktopNavigator
            ) { app.prefs.spoofDesktopNavigator = it }
        }

        addCard {
            addView(TextView(context).apply {
                text = "هوية المتصفح (User-Agent)"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 6))
            })
            val customUaInput = styledInput(app.prefs.customUserAgent, "User-Agent مخصص (اختياري)")
            val rg = RadioGroup(context).apply { orientation = VERTICAL }
            listOf(
                "chrome_linux" to "Chrome على Linux x86_64 (موصى به)",
                "firefox_linux" to "Firefox على Linux x86_64",
                "chrome_windows" to "Chrome على Windows 11",
                "custom" to "مخصص"
            ).forEach { (id, label) ->
                val rb = RadioButton(context).apply {
                    text = label
                    setTextColor(0xFFEFF0F1.toInt())
                    isChecked = app.prefs.userAgentPreset == id
                    setOnClickListener {
                        app.prefs.userAgentPreset = id
                        onSettingsUpdated()
                    }
                }
                rg.addView(rb)
            }
            addView(rg)
            addView(customUaInput)
            addView(actionButton("حفظ User-Agent المخصص", app.prefs.accentColor) {
                app.prefs.customUserAgent = customUaInput.text.toString().trim()
                if (app.prefs.customUserAgent.isNotBlank()) app.prefs.userAgentPreset = "custom"
                onSettingsUpdated()
                Toast.makeText(context, "تم التحديث — أعد تحميل الصفحات المفتوحة", Toast.LENGTH_SHORT).show()
            })
        }

        addCard {
            val vwLabel = TextView(context).apply {
                text = "العرض الافتراضي لصفحة سطح المكتب: ${app.prefs.desktopViewportWidth}px"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
            }
            addView(vwLabel)
            val widthRow = LinearLayout(context).apply { orientation = HORIZONTAL }
            listOf(1280, 1366, 1440, 1920).forEach { w ->
                widthRow.addView(actionButton("${w}px", if (app.prefs.desktopViewportWidth == w) app.prefs.accentColor else 0xFF34393E.toInt()) {
                    app.prefs.desktopViewportWidth = w
                    vwLabel.text = "العرض الافتراضي لصفحة سطح المكتب: ${w}px"
                    onSettingsUpdated()
                    renderCategory("desktop")
                })
            }
            addView(widthRow)

            val zoomLabel = TextView(context).apply {
                text = "التكبير الافتراضي للتلفاز: ${app.prefs.defaultZoomPercent}%"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, UiUtils.dp(context, 12), 0, UiUtils.dp(context, 4))
            }
            addView(zoomLabel)
            addView(SeekBar(context).apply {
                max = 120 // 60..180
                progress = (app.prefs.defaultZoomPercent - 60).coerceIn(0, 120)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        val valPct = progress + 60
                        zoomLabel.text = "التكبير الافتراضي للتلفاز: ${valPct}%"
                        if (fromUser) app.prefs.defaultZoomPercent = valPct
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) { onSettingsUpdated() }
                })
            })
        }
    }

    private fun buildPrivacy() {
        sectionTitle("الخصوصية وحظر الإعلانات")
        addCard {
            addSwitchRow(
                "حظر الإعلانات والمتتبعات المدمج",
                "تم حظر ${app.adBlocker.totalBlocked()} طلب إعلاني أو تتبعي",
                app.prefs.adBlockEnabled
            ) { app.prefs.adBlockEnabled = it }

            addSwitchRow(
                "حظر النوافذ المنبثقة (Pop-ups)",
                "يمنع المواقع من فتح نوافذ تلقائية بدون نقر المستخدم",
                app.prefs.blockPopups
            ) { app.prefs.blockPopups = it }

            addSwitchRow(
                "تفعيل JavaScript",
                "مطلوب لتطبيقات Keep و Gemini و YouTube والمواقع الحديثة",
                app.prefs.javaScriptEnabled
            ) { app.prefs.javaScriptEnabled = it }

            addSwitchRow(
                "قبول ملفات تعريف الارتباط (Cookies)",
                "ضروري للبقاء مسجل الدخول في المواقع",
                app.prefs.acceptCookies
            ) { app.prefs.acceptCookies = it }

            addSwitchRow(
                "قبول ملفات الطرف الثالث (لـ Google Login)",
                "يساعد في عمل تسجيل دخول Google و Gemini و Keep",
                app.prefs.acceptThirdPartyCookies
            ) { app.prefs.acceptThirdPartyCookies = it }
        }

        addCard {
            addView(TextView(context).apply {
                text = "مسح بيانات التصفح"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 6))
            })
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            row.addView(actionButton("مسح الكاش") {
                onClearCacheRequested()
                Toast.makeText(context, "تم مسح ذاكرة التخزين المؤقت", Toast.LENGTH_SHORT).show()
            })
            row.addView(actionButton("مسح الكوكيز") {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                Toast.makeText(context, "تم مسح الكوكيز", Toast.LENGTH_SHORT).show()
            })
            row.addView(actionButton("مسح السجل", 0xFF8C2D36.toInt()) {
                app.historyStore.clearAll()
                Toast.makeText(context, "تم مسح سجل التصفح", Toast.LENGTH_SHORT).show()
            })
            row.addView(actionButton("مسح بيانات المواقع", 0xFF8C2D36.toInt()) {
                WebStorage.getInstance().deleteAllData()
                Toast.makeText(context, "تم مسح بيانات المواقع", Toast.LENGTH_SHORT).show()
            })
            addView(row)
        }
    }

    private fun buildAppearance() {
        sectionTitle("المظهر وشريط المهام")
        addCard {
            addView(TextView(context).apply {
                text = "خلفية سطح المكتب (KDE Plasma)"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 6))
            })
            val wpRow = LinearLayout(context).apply { orientation = HORIZONTAL }
            listOf(
                "flow" to "Plasma Flow",
                "peaks" to "Plasma Peaks",
                "solid" to "لون داكن هادئ"
            ).forEach { (id, label) ->
                wpRow.addView(actionButton(label, if (app.prefs.wallpaperId == id) app.prefs.accentColor else 0xFF34393E.toInt()) {
                    app.prefs.wallpaperId = id
                    onSettingsUpdated()
                    renderCategory("appearance")
                })
            }
            addView(wpRow)
        }

        addCard {
            addView(TextView(context).apply {
                text = "لون التمييز (Breeze Accent)"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 8))
            })
            val colorsRow = LinearLayout(context).apply { orientation = HORIZONTAL }
            listOf(
                "#3DAEE9" to "أزرق KDE",
                "#16A085" to "تركواز",
                "#27AE60" to "أخضر",
                "#F39C12" to "كهرماني",
                "#E74C3C" to "مرجاني"
            ).forEach { (hex, label) ->
                val c = Color.parseColor(hex)
                colorsRow.addView(actionButton(label, if (app.prefs.accentColorHex.equals(hex, true)) c else 0xFF34393E.toInt()) {
                    app.prefs.accentColorHex = hex
                    renderSidebar()
                    onSettingsUpdated()
                    renderCategory("appearance")
                })
            }
            addView(colorsRow)
        }

        addCard {
            val hLabel = TextView(context).apply {
                text = "ارتفاع شريط المهام: ${app.prefs.panelHeightDp}dp"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 4))
            }
            addView(hLabel)
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            listOf(44 to "مضغوط", 48 to "افتراضي", 54 to "مريح").forEach { (h, label) ->
                row.addView(actionButton("$label ($h)", if (app.prefs.panelHeightDp == h) app.prefs.accentColor else 0xFF34393E.toInt()) {
                    app.prefs.panelHeightDp = h
                    onSettingsUpdated()
                    renderCategory("appearance")
                })
            }
            addView(row)
        }
    }

    private fun buildBackupAndShortcuts() {
        sectionTitle("النسخ الاحتياطي والاختصارات")
        addCard {
            addView(TextView(context).apply {
                text = "تصدير / استيراد اختصارات التطبيقات والإشارات (JSON)"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 8))
            })
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            row.addView(actionButton("نسخ JSON للحافظة", app.prefs.accentColor) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("shortcuts", app.shortcutsStore.exportJson()))
                Toast.makeText(context, "تم نسخ الاختصارات كـ JSON", Toast.LENGTH_SHORT).show()
            })
            row.addView(actionButton("استيراد JSON") {
                val input = EditText(context).apply {
                    hint = "الصق JSON هنا..."
                    setTextColor(0xFFEFF0F1.toInt())
                    setHintTextColor(0xFF7F8C8D.toInt())
                    minLines = 5
                    background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 6f, 0xFF42474D.toInt(), 1f, context)
                    setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 8), UiUtils.dp(context, 10), UiUtils.dp(context, 8))
                }
                AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("استيراد الاختصارات")
                    .setView(input)
                    .setPositiveButton("استيراد") { _, _ ->
                        runCatching {
                            val count = app.shortcutsStore.importJson(input.text.toString())
                            Toast.makeText(context, "تم استيراد $count اختصار", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, "صيغة JSON غير صالحة", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            })
            row.addView(actionButton("استعادة الافتراضيات", 0xFF8C2D36.toInt()) {
                app.shortcutsStore.resetToDefaults()
                Toast.makeText(context, "تمت استعادة التطبيقات الافتراضية", Toast.LENGTH_SHORT).show()
            })
            addView(row)
        }

        addCard {
            addView(TextView(context).apply {
                text = "مرجع اختصارات لوحة المفاتيح"
                textSize = 13f
                setTextColor(0xFFEFF0F1.toInt())
                setPadding(0, 0, 0, UiUtils.dp(context, 6))
            })
            addView(actionButton("عرض جميع الاختصارات") { onShowShortcutsRef() })
        }
    }

    private fun buildAbout() {
        sectionTitle("حول متصفح بلازما للتلفاز")
        val webViewPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WebView.getCurrentWebViewPackage()?.let { "${it.packageName} (${it.versionName})" } ?: "Android WebView"
        } else {
            "Android System WebView"
        }
        addCard {
            addView(TextView(context).apply {
                text = "PlasmaTV Browser — متصفح بلازما للتلفاز"
                textSize = 15f
                setTextColor(app.prefs.accentColor)
            })
            addView(TextView(context).apply {
                text = "الإصدار: ${BuildConfig.VERSION_NAME}\n" +
                    "محرك التصفح: $webViewPkg\n" +
                    "النظام: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n" +
                    "وضع سطح المكتب القسري: ${if (app.prefs.forceDesktopMode) "مفعّل" else "معطّل"}\n\n" +
                    "واجهة سطح مكتب مستوحاة من KDE Plasma Breeze Dark مصممة خصيصاً لتلفازات Android TV مع دعم كامل للماوس والكيبورد وتشغيل المواقع كتطبيقات مستقلة."
                textSize = 12.5f
                setLineSpacing(UiUtils.dpF(context, 4f), 1.1f)
                setTextColor(0xFFBDC3C7.toInt())
                setPadding(0, UiUtils.dp(context, 8), 0, 0)
            })
        }
    }

    override fun onDestroy() {}
}
