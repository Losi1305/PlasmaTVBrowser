package com.plasmatv.browser.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.plasmatv.browser.PlasmaTVApp
import com.plasmatv.browser.data.OpenMode
import com.plasmatv.browser.data.ShortcutItem
import com.plasmatv.browser.util.UiUtils

object ShortcutDialog {
    private val swatchColors = listOf(
        "#3DAEE9", "#2980B9", "#16A085", "#0F9D58",
        "#F4B400", "#E67E22", "#E53935", "#546E7A"
    )

    fun show(
        context: Context,
        app: PlasmaTVApp,
        existing: ShortcutItem? = null,
        prefillTitle: String = "",
        prefillUrl: String = "",
        onSaved: (ShortcutItem) -> Unit
    ) {
        val scroll = ScrollView(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xFF232629.toInt())
            setPadding(UiUtils.dp(context, 18), UiUtils.dp(context, 14), UiUtils.dp(context, 18), UiUtils.dp(context, 14))
        }
        scroll.addView(root)

        fun label(text: String) {
            root.addView(TextView(context).apply {
                this.text = text
                textSize = 12f
                setTextColor(0xFFBDC3C7.toInt())
                setPadding(0, UiUtils.dp(context, 8), 0, UiUtils.dp(context, 3))
            })
        }

        fun input(valText: String, hintText: String, ltr: Boolean = false): EditText = EditText(context).apply {
            setText(valText)
            hint = hintText
            textSize = 13f
            setTextColor(0xFFEFF0F1.toInt())
            setHintTextColor(0xFF7F8C8D.toInt())
            isSingleLine = true
            if (ltr) textDirection = View.TEXT_DIRECTION_LTR
            background = UiUtils.roundedBox(0xFF1B1E20.toInt(), 6f, 0xFF42474D.toInt(), 1f, context)
            setPadding(UiUtils.dp(context, 10), UiUtils.dp(context, 7), UiUtils.dp(context, 10), UiUtils.dp(context, 7))
        }

        label("اسم التطبيق / الاختصار")
        val titleInput = input(existing?.title ?: prefillTitle, "مثال: Google Keep أو Gemini")
        root.addView(titleInput)

        label("عنوان الموقع (URL)")
        val urlInput = input(existing?.url ?: prefillUrl.ifBlank { "https://" }, "https://example.com", ltr = true)
        root.addView(urlInput)

        label("حرف أو رمز الأيقونة (اختياري)")
        val glyphInput = input(existing?.iconGlyph ?: "", "مثال: K أو G أو ✦")
        root.addView(glyphInput)

        label("التصنيف في قائمة ابدأ")
        val categoryInput = input(existing?.category ?: "الويب", "الإنتاجية / الوسائط / الويب / الذكاء الاصطناعي")
        root.addView(categoryInput)

        label("لون الأيقونة")
        var selectedColor = existing?.iconColor ?: "#3DAEE9"
        val swatchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiUtils.dp(context, 4), 0, UiUtils.dp(context, 4))
        }
        val swatchViews = mutableListOf<Pair<String, View>>()
        fun updateSwatches() {
            swatchViews.forEach { (hex, v) ->
                val active = hex.equals(selectedColor, true)
                v.background = UiUtils.roundedBox(
                    Color.parseColor(hex),
                    14f,
                    if (active) Color.WHITE else Color.TRANSPARENT,
                    2f,
                    context
                )
            }
        }
        swatchColors.forEach { hex ->
            val v = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 28)).apply {
                    marginEnd = UiUtils.dp(context, 8)
                }
                setOnClickListener {
                    selectedColor = hex
                    updateSwatches()
                }
            }
            swatchViews.add(hex to v)
            swatchRow.addView(v)
        }
        updateSwatches()
        root.addView(swatchRow)

        label("طريقة الفتح")
        val rg = RadioGroup(context).apply { orientation = LinearLayout.HORIZONTAL }
        val rbApp = RadioButton(context).apply {
            text = "كتطبيق مستقل (بدون شريط تبويب)"
            setTextColor(0xFFEFF0F1.toInt())
            isChecked = (existing?.openMode ?: OpenMode.APP) == OpenMode.APP
        }
        val rbTab = RadioButton(context).apply {
            text = "داخل المتصفح"
            setTextColor(0xFFEFF0F1.toInt())
            isChecked = existing?.openMode == OpenMode.BROWSER_TAB
        }
        rg.addView(rbApp)
        rg.addView(rbTab)
        root.addView(rg)

        val chkDesktop = CheckBox(context).apply {
            text = "إظهار على سطح المكتب"
            setTextColor(0xFFEFF0F1.toInt())
            isChecked = existing?.showOnDesktop ?: true
        }
        val chkPanel = CheckBox(context).apply {
            text = "تثبيت في شريط المهام السفلي"
            setTextColor(0xFFEFF0F1.toInt())
            isChecked = existing?.pinnedToPanel ?: false
        }
        root.addView(chkDesktop)
        root.addView(chkPanel)

        label("تكبير مخصص لهذا التطبيق (0 = استخدام الافتراضي)")
        val zoomInput = input((existing?.customZoom ?: 0).toString(), "0 أو 110 أو 125", ltr = true)
        root.addView(zoomInput)

        label("User-Agent مخصص لهذا التطبيق (اختياري)")
        val uaInput = input(existing?.customUserAgent ?: "", "اتركه فارغاً لاستخدام وضع سطح المكتب العام", ltr = true)
        root.addView(uaInput)

        val dialog = AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (existing == null) "إضافة تطبيق / اختصار جديد" else "تعديل الاختصار")
            .setView(scroll)
            .setPositiveButton("حفظ", null)
            .setNegativeButton("إلغاء", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = titleInput.text.toString().trim()
                val rawUrl = urlInput.text.toString().trim()
                if (title.isEmpty() || rawUrl.isEmpty() || rawUrl == "https://") {
                    Toast.makeText(context, "يرجى إدخال الاسم والرابط الصحيح", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val finalUrl = UiUtils.resolveInputToUrl(rawUrl, app.prefs)
                val zoomVal = zoomInput.text.toString().trim().toIntOrNull()?.coerceIn(0, 200) ?: 0
                val mode = if (rbApp.isChecked) OpenMode.APP else OpenMode.BROWSER_TAB

                val saved = if (existing == null) {
                    app.shortcutsStore.createNew(
                        title = title,
                        url = finalUrl,
                        iconColor = selectedColor,
                        iconGlyph = glyphInput.text.toString().trim(),
                        category = categoryInput.text.toString().trim().ifEmpty { "الويب" },
                        openMode = mode,
                        showOnDesktop = chkDesktop.isChecked,
                        pinnedToPanel = chkPanel.isChecked,
                        customZoom = zoomVal,
                        customUserAgent = uaInput.text.toString().trim()
                    )
                } else {
                    existing.copy(
                        title = title,
                        url = finalUrl,
                        iconColor = selectedColor,
                        iconGlyph = glyphInput.text.toString().trim(),
                        category = categoryInput.text.toString().trim().ifEmpty { "الويب" },
                        openMode = mode,
                        showOnDesktop = chkDesktop.isChecked,
                        pinnedToPanel = chkPanel.isChecked,
                        customZoom = zoomVal,
                        customUserAgent = uaInput.text.toString().trim()
                    ).also { app.shortcutsStore.upsert(it) }
                }
                Toast.makeText(context, "تم حفظ ${saved.title}", Toast.LENGTH_SHORT).show()
                onSaved(saved)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}
