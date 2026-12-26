package com.plasmatv.browser.ui.windows

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.plasmatv.browser.R
import com.plasmatv.browser.util.UiUtils
import kotlin.math.max
import kotlin.math.min

interface WindowHostCallbacks {
    fun onWindowFocused(window: PlasmaWindow)
    fun onWindowMinimized(window: PlasmaWindow)
    fun onWindowClosed(window: PlasmaWindow)
    fun onWindowStateChanged(window: PlasmaWindow)
    fun onSnapPreview(rect: SnapZone?)
    fun getAccentColor(): Int
    fun getWorkspaceSize(): Pair<Int, Int>
}

enum class SnapZone {
    LEFT_HALF,
    RIGHT_HALF,
    MAXIMIZE
}

@SuppressLint("ViewConstructor")
class PlasmaWindow(
    context: Context,
    val windowId: String,
    initialTitle: String,
    val kind: WindowKind,
    val host: WindowHostCallbacks
) : FrameLayout(context) {

    enum class WindowKind {
        BROWSER,
        APP,
        SETTINGS,
        HISTORY,
        BOOKMARKS,
        DOWNLOADS
    }

    var windowTitle: String = initialTitle
        set(value) {
            field = value
            titleText.text = value
            host.onWindowStateChanged(this)
        }

    var isMaximized: Boolean = false
        private set
    var isMinimized: Boolean = false
        private set
    var isActive: Boolean = false
        private set

    // Saved geometry before maximize/snap
    private var savedX = 0f
    private var savedY = 0f
    private var savedW = 0
    private var savedH = 0
    private var hasSavedGeometry = false

    val titleBar: LinearLayout
    private val accentBar: View
    val iconView: ImageView
    val titleBadge: TextView
    val titleText: TextView
    val extraActionsContainer: LinearLayout
    val contentContainer: FrameLayout
    private val maxButton: ImageButton
    private val borderDrawable: GradientDrawable

    var contentController: WindowContentController? = null

    private val resizeHandlePx = UiUtils.dp(context, 7)
    private val minWidthPx = UiUtils.dp(context, 380)
    private val minHeightPx = UiUtils.dp(context, 240)

    private var lastTitleTapTime = 0L

    init {
        borderDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = UiUtils.dpF(context, 8f)
            setColor(0xFF232629.toInt())
            setStroke(UiUtils.dp(context, 1), 0xFF42474D.toInt())
        }
        background = borderDrawable
        clipToOutline = true
        elevation = UiUtils.dpF(context, 10f)

        val rootCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        // Top Breeze active indicator hairline
        accentBar = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 2))
            setBackgroundColor(Color.TRANSPARENT)
        }
        rootCol.addView(accentBar)

        // KDE Plasma Titlebar (LTR desktop chrome convention: icon + title left, actions + min/max/close right)
        titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF31363B.toInt())
            setPadding(UiUtils.dp(context, 10), 0, UiUtils.dp(context, 6), 0)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 34))
        }

        iconView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(context, 18), UiUtils.dp(context, 18)).apply {
                marginEnd = UiUtils.dp(context, 8)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageResource(R.drawable.ic_plasma_logo)
        }
        titleBar.addView(iconView)

        titleBadge = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(context, 18), UiUtils.dp(context, 18)).apply {
                marginEnd = UiUtils.dp(context, 8)
            }
            gravity = Gravity.CENTER
            textSize = 10f
            setTextColor(Color.WHITE)
            visibility = View.GONE
        }
        titleBar.addView(titleBadge)

        titleText = TextView(context).apply {
            text = initialTitle
            setTextColor(0xFFEFF0F1.toInt())
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            textDirection = View.TEXT_DIRECTION_ANY_RTL
        }
        titleBar.addView(titleText)

        extraActionsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginEnd = UiUtils.dp(context, 4)
            }
        }
        titleBar.addView(extraActionsContainer)

        val minButton = makeWindowControl(R.drawable.ic_minimize, "تصغير", 0x33FFFFFF) {
            minimize()
        }
        maxButton = makeWindowControl(R.drawable.ic_maximize, "تكبير / استعادة", 0x33FFFFFF) {
            toggleMaximize()
        }
        val closeButton = makeWindowControl(R.drawable.ic_close, "إغلاق", 0xFFD93025.toInt()) {
            close()
        }

        titleBar.addView(minButton)
        titleBar.addView(maxButton)
        titleBar.addView(closeButton)

        rootCol.addView(titleBar)

        // Subtle divider under titlebar
        val divider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, UiUtils.dp(context, 1))
            setBackgroundColor(0xFF1B1E20.toInt())
        }
        rootCol.addView(divider)

        // Content container
        contentContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(0xFF232629.toInt())
        }
        rootCol.addView(contentContainer)

        addView(rootCol)

        setupTitleBarDrag()
        setupEdgeResize()
    }

    private fun makeWindowControl(iconRes: Int, contentDesc: String, hoverColor: Int, onClick: () -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6), UiUtils.dp(context, 6))
            contentDescription = contentDesc
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(context, 28), UiUtils.dp(context, 24)).apply {
                marginStart = UiUtils.dp(context, 2)
            }
            UiUtils.attachHoverHighlight(this, hoverColor, Color.TRANSPARENT, 5f)
            setOnClickListener { onClick() }
        }
    }

    fun addTitleActionButton(iconRes: Int, tooltip: String, onClick: () -> Unit): ImageButton {
        val btn = ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(UiUtils.dp(context, 5), UiUtils.dp(context, 5), UiUtils.dp(context, 5), UiUtils.dp(context, 5))
            contentDescription = tooltip
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                tooltipText = tooltip
            }
            layoutParams = LinearLayout.LayoutParams(UiUtils.dp(context, 26), UiUtils.dp(context, 24)).apply {
                marginStart = UiUtils.dp(context, 2)
            }
            UiUtils.attachHoverHighlight(this, 0x33FFFFFF, Color.TRANSPARENT, 5f)
            setOnClickListener { onClick() }
        }
        extraActionsContainer.addView(btn)
        return btn
    }

    fun setWindowContent(view: View, controller: WindowContentController? = null) {
        contentContainer.removeAllViews()
        contentContainer.addView(
            view,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        contentController = controller
    }

    fun setActiveState(active: Boolean) {
        isActive = active
        val accent = host.getAccentColor()
        accentBar.setBackgroundColor(if (active) accent else Color.TRANSPARENT)
        titleBar.setBackgroundColor(if (active) 0xFF31363B.toInt() else 0xFF25282C.toInt())
        titleText.setTextColor(if (active) 0xFFEFF0F1.toInt() else 0xFF9AA3A8.toInt())
        borderDrawable.setStroke(
            UiUtils.dp(context, 1),
            if (active) UiUtils.withAlpha(accent, 0.55f) else 0xFF3B4046.toInt()
        )
        elevation = UiUtils.dpF(context, if (active) 14f else 6f)
    }

    fun setFullscreenChrome(fullscreen: Boolean) {
        titleBar.visibility = if (fullscreen) View.GONE else View.VISIBLE
        accentBar.visibility = if (fullscreen) View.GONE else View.VISIBLE
        borderDrawable.cornerRadius = if (fullscreen) 0f else UiUtils.dpF(context, 8f)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!isActive) host.onWindowFocused(this)
        }
        return super.onInterceptTouchEvent(ev)
    }

    fun minimize() {
        isMinimized = true
        visibility = View.GONE
        host.onWindowMinimized(this)
        host.onWindowStateChanged(this)
    }

    fun restoreFromMinimize() {
        isMinimized = false
        visibility = View.VISIBLE
        host.onWindowFocused(this)
        host.onWindowStateChanged(this)
    }

    fun toggleMaximize() {
        val (wsW, wsH) = host.getWorkspaceSize()
        if (wsW <= 0 || wsH <= 0) return

        if (!isMaximized) {
            saveCurrentGeometry()
            isMaximized = true
            x = 0f
            y = 0f
            setWindowSize(wsW, wsH)
            borderDrawable.cornerRadius = 0f
            borderDrawable.setStroke(0, Color.TRANSPARENT)
        } else {
            isMaximized = false
            borderDrawable.cornerRadius = UiUtils.dpF(context, 8f)
            if (hasSavedGeometry) {
                x = savedX.coerceIn(0f, max(0f, (wsW - savedW).toFloat()))
                y = savedY.coerceIn(0f, max(0f, (wsH - UiUtils.dp(context, 40)).toFloat()))
                setWindowSize(savedW, savedH)
            } else {
                val dw = (wsW * 0.78f).toInt()
                val dh = (wsH * 0.80f).toInt()
                x = ((wsW - dw) / 2f)
                y = ((wsH - dh) / 2f)
                setWindowSize(dw, dh)
            }
            setActiveState(isActive)
        }
        host.onWindowStateChanged(this)
    }

    fun applySnap(zone: SnapZone) {
        val (wsW, wsH) = host.getWorkspaceSize()
        if (wsW <= 0 || wsH <= 0) return
        if (!isMaximized) saveCurrentGeometry()
        when (zone) {
            SnapZone.MAXIMIZE -> {
                isMaximized = true
                x = 0f
                y = 0f
                setWindowSize(wsW, wsH)
                borderDrawable.cornerRadius = 0f
            }
            SnapZone.LEFT_HALF -> {
                isMaximized = false
                x = 0f
                y = 0f
                setWindowSize(wsW / 2, wsH)
                borderDrawable.cornerRadius = UiUtils.dpF(context, 4f)
            }
            SnapZone.RIGHT_HALF -> {
                isMaximized = false
                x = (wsW / 2).toFloat()
                y = 0f
                setWindowSize(wsW / 2, wsH)
                borderDrawable.cornerRadius = UiUtils.dpF(context, 4f)
            }
        }
        setActiveState(isActive)
        host.onWindowStateChanged(this)
    }

    fun updateForWorkspaceResize(wsW: Int, wsH: Int) {
        if (isMaximized) {
            x = 0f
            y = 0f
            setWindowSize(wsW, wsH)
        } else {
            val lp = layoutParams as? LayoutParams ?: return
            val clampedW = lp.width.coerceIn(minWidthPx, wsW)
            val clampedH = lp.height.coerceIn(minHeightPx, wsH)
            setWindowSize(clampedW, clampedH)
            x = x.coerceIn(0f, max(0f, (wsW - clampedW).toFloat()))
            y = y.coerceIn(0f, max(0f, (wsH - UiUtils.dp(context, 40)).toFloat()))
        }
    }

    private fun saveCurrentGeometry() {
        val lp = layoutParams as? LayoutParams ?: return
        savedX = x
        savedY = y
        savedW = if (lp.width > 0) lp.width else width
        savedH = if (lp.height > 0) lp.height else height
        hasSavedGeometry = savedW > 0 && savedH > 0
    }

    fun setWindowSize(w: Int, h: Int) {
        val lp = (layoutParams as? LayoutParams) ?: LayoutParams(w, h)
        lp.width = w
        lp.height = h
        layoutParams = lp
    }

    fun close() {
        contentController?.onDestroy()
        host.onWindowClosed(this)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTitleBarDrag() {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0f
        var startY = 0f
        var dragging = false
        var activeSnap: SnapZone? = null

        titleBar.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    host.onWindowFocused(this)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = x
                    startY = y
                    dragging = false
                    activeSnap = null
                    val now = System.currentTimeMillis()
                    if (now - lastTitleTapTime < 280L) {
                        toggleMaximize()
                        lastTitleTapTime = 0L
                        return@setOnTouchListener true
                    }
                    lastTitleTapTime = now
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (kotlin.math.abs(dx) > 6 || kotlin.math.abs(dy) > 6)) {
                        dragging = true
                        if (isMaximized) {
                            val (wsW, wsH) = host.getWorkspaceSize()
                            val restoreW = if (hasSavedGeometry) savedW else (wsW * 0.72f).toInt()
                            val restoreH = if (hasSavedGeometry) savedH else (wsH * 0.75f).toInt()
                            isMaximized = false
                            borderDrawable.cornerRadius = UiUtils.dpF(context, 8f)
                            setWindowSize(restoreW, restoreH)
                            startX = (event.rawX - restoreW / 2f).coerceIn(0f, max(0f, (wsW - restoreW).toFloat()))
                            startY = 0f
                            downRawX = event.rawX
                            downRawY = event.rawY
                        }
                    }
                    if (dragging) {
                        val (wsW, wsH) = host.getWorkspaceSize()
                        val newX = (startX + (event.rawX - downRawX)).coerceIn(-width + 120f, (wsW - 120).toFloat())
                        val newY = (startY + (event.rawY - downRawY)).coerceIn(0f, (wsH - UiUtils.dp(context, 36)).toFloat())
                        x = newX
                        y = newY

                        val edgeThreshold = UiUtils.dp(context, 18)
                        val newSnap = when {
                            event.rawY <= edgeThreshold -> SnapZone.MAXIMIZE
                            event.rawX <= edgeThreshold -> SnapZone.LEFT_HALF
                            event.rawX >= wsW - edgeThreshold -> SnapZone.RIGHT_HALF
                            else -> null
                        }
                        if (newSnap != activeSnap) {
                            activeSnap = newSnap
                            host.onSnapPreview(activeSnap)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    host.onSnapPreview(null)
                    if (dragging && activeSnap != null) {
                        applySnap(activeSnap!!)
                    }
                    dragging = false
                    activeSnap = null
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupEdgeResize() {
        var resizeEdge = 0
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0f
        var startY = 0f
        var startW = 0
        var startH = 0

        val EDGE_LEFT = 1
        val EDGE_RIGHT = 2
        val EDGE_TOP = 4
        val EDGE_BOTTOM = 8

        fun detectEdge(lx: Float, ly: Float): Int {
            if (isMaximized) return 0
            var edge = 0
            if (lx <= resizeHandlePx) edge = edge or EDGE_LEFT
            if (lx >= width - resizeHandlePx) edge = edge or EDGE_RIGHT
            if (ly <= resizeHandlePx) edge = edge or EDGE_TOP
            if (ly >= height - resizeHandlePx) edge = edge or EDGE_BOTTOM
            return edge
        }

        setOnHoverListener { _, event ->
            val edge = detectEdge(event.x, event.y)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                pointerIcon = when (edge) {
                    EDGE_LEFT, EDGE_RIGHT -> PointerIcon.getSystemIcon(context, PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)
                    EDGE_TOP, EDGE_BOTTOM -> PointerIcon.getSystemIcon(context, PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW)
                    EDGE_LEFT or EDGE_TOP, EDGE_RIGHT or EDGE_BOTTOM -> PointerIcon.getSystemIcon(context, PointerIcon.TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW)
                    EDGE_RIGHT or EDGE_TOP, EDGE_LEFT or EDGE_BOTTOM -> PointerIcon.getSystemIcon(context, PointerIcon.TYPE_TOP_RIGHT_DIAGONAL_DOUBLE_ARROW)
                    else -> PointerIcon.getSystemIcon(context, PointerIcon.TYPE_ARROW)
                }
            }
            false
        }

        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val edge = detectEdge(event.x, event.y)
                    if (edge != 0) {
                        host.onWindowFocused(this)
                        resizeEdge = edge
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = x
                        startY = y
                        startW = width
                        startH = height
                        return@setOnTouchListener true
                    }
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (resizeEdge == 0) return@setOnTouchListener false
                    val (wsW, wsH) = host.getWorkspaceSize()
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    var newX = startX
                    var newY = startY
                    var newW = startW
                    var newH = startH

                    if (resizeEdge and EDGE_RIGHT != 0) {
                        newW = (startW + dx.toInt()).coerceIn(minWidthPx, max(minWidthPx, wsW - startX.toInt()))
                    }
                    if (resizeEdge and EDGE_BOTTOM != 0) {
                        newH = (startH + dy.toInt()).coerceIn(minHeightPx, max(minHeightPx, wsH - startY.toInt()))
                    }
                    if (resizeEdge and EDGE_LEFT != 0) {
                        val candidateW = (startW - dx.toInt()).coerceAtLeast(minWidthPx)
                        val appliedDx = startW - candidateW
                        newX = max(0f, startX + appliedDx)
                        newW = (startW + (startX - newX).toInt()).coerceAtLeast(minWidthPx)
                    }
                    if (resizeEdge and EDGE_TOP != 0) {
                        val candidateH = (startH - dy.toInt()).coerceAtLeast(minHeightPx)
                        val appliedDy = startH - candidateH
                        newY = max(0f, startY + appliedDy)
                        newH = (startH + (startY - newY).toInt()).coerceAtLeast(minHeightPx)
                    }

                    x = newX
                    y = min(newY, (wsH - UiUtils.dp(context, 40)).toFloat())
                    setWindowSize(newW, newH)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resizeEdge = 0
                    false
                }
                else -> false
            }
        }
    }
}

interface WindowContentController {
    fun onDestroy()
    fun onBackPressed(): Boolean = false
    fun onReload() {}
    fun onFocusAddressBar() {}
    fun onNewTab() {}
    fun onCloseTab(): Boolean = false
    fun onToggleFind() {}
    fun onZoomDelta(delta: Int) {}
    fun onZoomReset() {}
    fun onBookmarkCurrent() {}
    fun refreshSettings() {}
    fun getCurrentUrl(): String? = null
    fun getCurrentTitle(): String? = null
}
