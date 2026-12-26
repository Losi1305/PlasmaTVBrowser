package com.plasmatv.browser.ui.windows

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.plasmatv.browser.PlasmaTVApp
import com.plasmatv.browser.R
import com.plasmatv.browser.data.OpenMode
import com.plasmatv.browser.data.ShortcutItem
import com.plasmatv.browser.util.UiUtils

@SuppressLint("ViewConstructor")
class HistoryWindowContent(
    private val context: Context,
    private val app: PlasmaTVApp,
    private val onOpenUrl: (String, Boolean) -> Unit
) : LinearLayout(context), WindowContentController {

    private val listContainer: LinearLayout
    private val searchInput: EditText

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setBackgroundColor(0xFF232629.toInt())
        setPadding(UiUtils.dp(context, 14), UiUtils.dp(context, 12), UiUtils.dp(context, 14), UiUtils.dp(context, 12))

        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiUtils.dp(context, 10)
            }
        }
        searchInput = EditText(context).apply {
            hint = "ابحث في السجل..."
            setHintTextColor(0xFF7F8C8D.toInt())
            setTextColor(0xFFEFF0F1.toInt())
            textSize = 12.5f
            isSingleLine = true
            background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 6f, 0xFF42474D.toInt(), 1f, context)
            setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 7), UiUtils.dp(context, 10), UiUtils.dp(context, 7))
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiUtils.dp(context, 8) }
        }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderList() }
            override fun afterTextChanged(s: Editable?) {}
        })
        topBar.addView(searchInput)

        val clearBtn = Button(context).apply {
            text = "مسح الكل"
            textSize = 12f
            isAllCaps = false
            setTextColor(0xFFEFF0F1.toInt())
            background = UiUtils.breezeButtonBg(context, 0xFF7D2A33.toInt(), 0xFFDA4453.toInt(), 0xFFDA4453.toInt(), 6f)
            setOnClickListener {
                app.historyStore.clearAll()
                renderList()
            }
        }
        topBar.addView(clearBtn)
        addView(topBar)

        val scroll = ScrollView(context).apply { layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f) }
        listContainer = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(listContainer)
        addView(scroll)

        renderList()
    }

    private fun renderList() {
        listContainer.removeAllViews()
        val entries = app.historyStore.search(searchInput.text.toString())
        if (entries.isEmpty()) {
            listContainer.addView(TextView(context).apply {
                text = "لا يوجد سجل تصفح حالياً"
                setTextColor(0xFF7F8C8D.toInt())
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, UiUtils.dp(context, 36), 0, 0)
            })
            return
        }
        entries.forEach { entry ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiUtils.breezeButtonBg(context, 0xFF2A2E32.toInt(), 0xFF353B42.toInt(), UiUtils.withAlpha(app.prefs.accentColor, 0.3f), 6f, 0xFF383C40.toInt())
                setPadding(UiUtils.dp(context, 12), UiUtils.dp(context, 8), UiUtils.dp(context, 8), UiUtils.dp(context, 8))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(context, 5)
                }
                setOnClickListener { onOpenUrl(entry.url, false) }
            }
            val meta = LinearLayout(context).apply {
                orientation = VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            meta.addView(TextView(context).apply {
                text = entry.title
                textSize = 12.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(0xFFEFF0F1.toInt())
            })
            meta.addView(TextView(context).apply {
                text = "${entry.url}  •  ${UiUtils.formatTimestamp(entry.timestamp)}"
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(0xFF8C969C.toInt())
            })
            row.addView(meta)

            val popBtn = ImageButton(context).apply {
                setImageResource(R.drawable.ic_popout)
                contentDescription = "فتح كتطبيق"
                layoutParams = LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 28))
                UiUtils.attachHoverHighlight(this, 0x33FFFFFF, Color.TRANSPARENT, 5f)
                setOnClickListener { onOpenUrl(entry.url, true) }
            }
            val delBtn = ImageButton(context).apply {
                setImageResource(R.drawable.ic_trash)
                contentDescription = "حذف"
                layoutParams = LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 28))
                UiUtils.attachHoverHighlight(this, 0x80DA4453.toInt(), Color.TRANSPARENT, 5f)
                setOnClickListener {
                    app.historyStore.delete(entry.id)
                    renderList()
                }
            }
            row.addView(popBtn)
            row.addView(delBtn)
            listContainer.addView(row)
        }
    }

    override fun onDestroy() {}
}

@SuppressLint("ViewConstructor")
class BookmarksWindowContent(
    private val context: Context,
    private val app: PlasmaTVApp,
    private val onLaunchShortcut: (ShortcutItem) -> Unit,
    private val onAddShortcut: () -> Unit,
    private val onEditShortcut: (ShortcutItem) -> Unit
) : LinearLayout(context), WindowContentController {

    private val listContainer: LinearLayout

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setBackgroundColor(0xFF232629.toInt())
        setPadding(UiUtils.dp(context, 14), UiUtils.dp(context, 12), UiUtils.dp(context, 14), UiUtils.dp(context, 12))

        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiUtils.dp(context, 10)
            }
        }
        topBar.addView(TextView(context).apply {
            text = "التطبيقات والاختصارات المحفوظة"
            textSize = 14f
            setTextColor(0xFFEFF0F1.toInt())
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(Button(context).apply {
            text = "+ إضافة تطبيق / اختصار"
            textSize = 12f
            isAllCaps = false
            setTextColor(0xFFEFF0F1.toInt())
            background = UiUtils.breezeButtonBg(context, app.prefs.accentColor, UiUtils.withAlpha(app.prefs.accentColor, 0.8f), app.prefs.accentColor, 6f)
            setPadding(UiUtils.dp(context, 12), UiUtils.dp(context, 6), UiUtils.dp(context, 12), UiUtils.dp(context, 6))
            setOnClickListener { onAddShortcut() }
        })
        addView(topBar)

        val scroll = ScrollView(context).apply { layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f) }
        listContainer = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(listContainer)
        addView(scroll)

        app.shortcutsStore.addListener { post { renderList() } }
        renderList()
    }

    private fun renderList() {
        listContainer.removeAllViews()
        val shortcuts = app.shortcutsStore.getAll()
        shortcuts.forEach { item ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiUtils.breezeButtonBg(context, 0xFF2A2E32.toInt(), 0xFF353B42.toInt(), UiUtils.withAlpha(app.prefs.accentColor, 0.3f), 6f, 0xFF383C40.toInt())
                setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 8), UiUtils.dp(context, 8), UiUtils.dp(context, 8))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(context, 6)
                }
                setOnClickListener { onLaunchShortcut(item) }
            }

            val badge = TextView(context).apply {
                text = if (item.isBuiltInBrowser) "🌐" else item.iconGlyph.ifBlank { item.title.take(1).uppercase() }
                gravity = Gravity.CENTER
                textSize = 14f
                setTextColor(Color.WHITE)
                background = UiUtils.roundedBox(UiUtils.safeColor(item.iconColor), 7f, Color.TRANSPARENT, 0f, context)
                layoutParams = LayoutParams(UiUtils.dp(context, 34), UiUtils.dp(context, 34)).apply { marginEnd = UiUtils.dp(context, 10) }
            }
            row.addView(badge)

            val meta = LinearLayout(context).apply {
                orientation = VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            meta.addView(TextView(context).apply {
                text = "${item.title}  •  ${if (item.openMode == OpenMode.APP) "نافذة تطبيق مستقلة" else "متصفح"}"
                textSize = 12.5f
                setTextColor(0xFFEFF0F1.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            meta.addView(TextView(context).apply {
                text = "${item.url}  ${if (item.pinnedToPanel) "[مثبّت بالشريط]" else ""}"
                textSize = 11f
                setTextColor(0xFF8C969C.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(meta)

            if (!item.isBuiltInBrowser) {
                row.addView(Button(context).apply {
                    text = if (item.pinnedToPanel) "إلغاء التثبيت" else "تثبيت بالشريط"
                    textSize = 11f
                    isAllCaps = false
                    setTextColor(0xFFEFF0F1.toInt())
                    background = UiUtils.breezeButtonBg(context, 0xFF34393E.toInt(), 0xFF454C54.toInt(), app.prefs.accentColor, 5f)
                    layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 28)).apply { marginEnd = UiUtils.dp(context, 6) }
                    setOnClickListener { app.shortcutsStore.togglePinned(item.id) }
                })
                row.addView(Button(context).apply {
                    text = "تعديل"
                    textSize = 11f
                    isAllCaps = false
                    setTextColor(0xFFEFF0F1.toInt())
                    background = UiUtils.breezeButtonBg(context, 0xFF34393E.toInt(), 0xFF454C54.toInt(), app.prefs.accentColor, 5f)
                    layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 28)).apply { marginEnd = UiUtils.dp(context, 6) }
                    setOnClickListener { onEditShortcut(item) }
                })
                row.addView(ImageButton(context).apply {
                    setImageResource(R.drawable.ic_trash)
                    layoutParams = LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 28))
                    UiUtils.attachHoverHighlight(this, 0x80DA4453.toInt(), Color.TRANSPARENT, 5f)
                    setOnClickListener { app.shortcutsStore.delete(item.id) }
                })
            }
            listContainer.addView(row)
        }
    }

    override fun onDestroy() {}
}

@SuppressLint("ViewConstructor")
class DownloadsWindowContent(
    private val context: Context,
    private val app: PlasmaTVApp
) : LinearLayout(context), WindowContentController {

    private val listContainer: LinearLayout

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setBackgroundColor(0xFF232629.toInt())
        setPadding(UiUtils.dp(context, 14), UiUtils.dp(context, 12), UiUtils.dp(context, 14), UiUtils.dp(context, 12))

        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiUtils.dp(context, 10)
            }
        }
        topBar.addView(TextView(context).apply {
            text = "إدارة التنزيلات"
            textSize = 14f
            setTextColor(0xFFEFF0F1.toInt())
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(Button(context).apply {
            text = "فتح مجلد التنزيلات"
            textSize = 11.5f
            isAllCaps = false
            setTextColor(0xFFEFF0F1.toInt())
            background = UiUtils.breezeButtonBg(context, 0xFF34393E.toInt(), 0xFF454C54.toInt(), app.prefs.accentColor, 6f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 30)).apply { marginEnd = UiUtils.dp(context, 6) }
            setOnClickListener {
                runCatching {
                    context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                    Toast.makeText(context, "لا يوجد تطبيق لعرض التنزيلات على هذا التلفاز", Toast.LENGTH_SHORT).show()
                }
            }
        })
        topBar.addView(Button(context).apply {
            text = "مسح القائمة"
            textSize = 11.5f
            isAllCaps = false
            setTextColor(0xFFEFF0F1.toInt())
            background = UiUtils.breezeButtonBg(context, 0xFF7D2A33.toInt(), 0xFFDA4453.toInt(), 0xFFDA4453.toInt(), 6f)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 30))
            setOnClickListener {
                app.downloadsStore.clearAll()
                renderList()
            }
        })
        addView(topBar)

        val scroll = ScrollView(context).apply { layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f) }
        listContainer = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(listContainer)
        addView(scroll)

        renderList()
    }

    private fun renderList() {
        listContainer.removeAllViews()
        val entries = app.downloadsStore.getAll()
        if (entries.isEmpty()) {
            listContainer.addView(TextView(context).apply {
                text = "لا توجد تنزيلات مسجلة بعد"
                setTextColor(0xFF7F8C8D.toInt())
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, UiUtils.dp(context, 36), 0, 0)
            })
            return
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        entries.forEach { entry ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiUtils.roundedBox(0xFF2A2E32.toInt(), 6f, 0xFF383C40.toInt(), 1f, context)
                setPadding(UiUtils.dp(context, 12), UiUtils.dp(context, 8), UiUtils.dp(context, 8), UiUtils.dp(context, 8))
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiUtils.dp(context, 6)
                }
            }
            val meta = LinearLayout(context).apply {
                orientation = VERTICAL
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
            meta.addView(TextView(context).apply {
                text = entry.filename
                textSize = 12.5f
                setTextColor(0xFFEFF0F1.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            meta.addView(TextView(context).apply {
                text = "${entry.status}  •  ${UiUtils.formatTimestamp(entry.timestamp)}"
                textSize = 11f
                setTextColor(0xFF8C969C.toInt())
            })
            row.addView(meta)

            row.addView(Button(context).apply {
                text = "فتح"
                textSize = 11f
                isAllCaps = false
                setTextColor(0xFFEFF0F1.toInt())
                background = UiUtils.breezeButtonBg(context, app.prefs.accentColor, UiUtils.withAlpha(app.prefs.accentColor, 0.8f), app.prefs.accentColor, 5f)
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, UiUtils.dp(context, 28)).apply { marginEnd = UiUtils.dp(context, 6) }
                setOnClickListener {
                    runCatching {
                        val uri = dm.getUriForDownloadedFile(entry.downloadManagerId)
                        if (uri != null) {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, entry.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } else {
                            Toast.makeText(context, "الملف غير مكتمل أو تم نقله", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        Toast.makeText(context, "لا يوجد تطبيق لفتح هذا النوع من الملفات", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            row.addView(ImageButton(context).apply {
                setImageResource(R.drawable.ic_trash)
                layoutParams = LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 28))
                UiUtils.attachHoverHighlight(this, 0x80DA4453.toInt(), Color.TRANSPARENT, 5f)
                setOnClickListener {
                    app.downloadsStore.delete(entry.id)
                    renderList()
                }
            })
            listContainer.addView(row)
        }
    }

    override fun onDestroy() {}
}
