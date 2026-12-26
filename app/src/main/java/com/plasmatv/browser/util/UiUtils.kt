package com.plasmatv.browser.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.widget.ImageView
import com.plasmatv.browser.data.BrowserPrefs
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object UiUtils {
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun dpF(context: Context, value: Float): Float =
        value * context.resources.displayMetrics.density

    fun roundedBox(
        fillColor: Int,
        radiusDp: Float = 6f,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Float = 1f,
        context: Context
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpF(context, radiusDp)
        setColor(fillColor)
        if (strokeColor != Color.TRANSPARENT) {
            setStroke(dpF(context, strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    fun breezeButtonBg(
        context: Context,
        normalColor: Int = Color.TRANSPARENT,
        hoverColor: Int = Color.parseColor("#2AFFFFFF"),
        pressedColor: Int = Color.parseColor("#3D3DAEE9"),
        radiusDp: Float = 6f,
        strokeColor: Int = Color.TRANSPARENT
    ): StateListDrawable {
        val stateList = StateListDrawable()
        stateList.addState(
            intArrayOf(android.R.attr.state_pressed),
            roundedBox(pressedColor, radiusDp, strokeColor, 1f, context)
        )
        stateList.addState(
            intArrayOf(android.R.attr.state_focused),
            roundedBox(hoverColor, radiusDp, Color.parseColor("#3DAEE9"), 1.5f, context)
        )
        stateList.addState(
            intArrayOf(android.R.attr.state_hovered),
            roundedBox(hoverColor, radiusDp, strokeColor, 1f, context)
        )
        stateList.addState(
            intArrayOf(),
            roundedBox(normalColor, radiusDp, strokeColor, 1f, context)
        )
        return stateList
    }

    fun withAlpha(color: Int, alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun attachHoverHighlight(view: View, hoverColor: Int, normalColor: Int = Color.TRANSPARENT, radiusDp: Float = 6f) {
        view.background = roundedBox(normalColor, radiusDp, Color.TRANSPARENT, 1f, view.context)
        view.setOnHoverListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> {
                    v.background = roundedBox(hoverColor, radiusDp, Color.TRANSPARENT, 1f, v.context)
                }
                MotionEvent.ACTION_HOVER_EXIT -> {
                    v.background = roundedBox(normalColor, radiusDp, Color.TRANSPARENT, 1f, v.context)
                }
            }
            false
        }
    }

    fun setPointerIconCompat(view: View, type: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            view.pointerIcon = PointerIcon.getSystemIcon(view.context, type)
        }
    }

    fun resolveInputToUrl(raw: String, prefs: BrowserPrefs): String {
        val input = raw.trim()
        if (input.isEmpty()) return prefs.homeUrl
        if (input.startsWith("http://", true) || input.startsWith("https://", true) ||
            input.startsWith("about:", true) || input.startsWith("file://", true)
        ) {
            return input
        }
        val hasSpaces = input.contains(' ')
        val looksLikeIp = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$").matches(input)
        val looksLikeLocal = input.startsWith("localhost", true)
        val looksLikeDomain = !hasSpaces && input.contains('.') && !input.startsWith('.') && !input.endsWith('.')
        return when {
            looksLikeIp || looksLikeLocal -> "http://$input"
            looksLikeDomain -> "https://$input"
            else -> prefs.searchUrlFor(input)
        }
    }

    fun extractHost(url: String): String {
        return runCatching {
            val uri = URI(url)
            (uri.host ?: url).removePrefix("www.")
        }.getOrDefault(url)
    }

    fun formatTimestamp(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault())
        return sdf.format(Date(ms))
    }

    fun safeColor(hex: String, fallback: String = "#3DAEE9"): Int =
        runCatching { Color.parseColor(hex) }.getOrElse { Color.parseColor(fallback) }
}

object FaviconCache {
    private val memory = LruCache<String, Bitmap>(80)
    private val executor = Executors.newFixedThreadPool(3)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun load(context: Context, pageUrl: String, target: ImageView, onResult: ((Bitmap?) -> Unit)? = null) {
        val host = runCatching { URI(pageUrl).host }.getOrNull()?.lowercase() ?: run {
            onResult?.invoke(null)
            return
        }
        val cached = memory.get(host)
        if (cached != null) {
            target.setImageBitmap(cached)
            target.visibility = View.VISIBLE
            onResult?.invoke(cached)
            return
        }

        val cacheDir = File(context.cacheDir, "favicons").apply { mkdirs() }
        val file = File(cacheDir, md5(host) + ".png")

        executor.execute {
            var bmp: Bitmap? = null
            if (file.exists() && file.length() > 100) {
                bmp = BitmapFactory.decodeFile(file.absolutePath)
            }
            if (bmp == null) {
                runCatching {
                    val conn = URL("https://www.google.com/s2/favicons?sz=128&domain=$host")
                        .openConnection() as HttpURLConnection
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    conn.instanceFollowRedirects = true
                    if (conn.responseCode in 200..299) {
                        val decoded = BitmapFactory.decodeStream(conn.inputStream)
                        if (decoded != null && decoded.width >= 16) {
                            bmp = decoded
                            file.outputStream().use { out ->
                                decoded.compress(Bitmap.CompressFormat.PNG, 95, out)
                            }
                        }
                    }
                    conn.disconnect()
                }
            }
            if (bmp != null) {
                memory.put(host, bmp)
            }
            val result = bmp
            mainHandler.post {
                if (result != null) {
                    target.setImageBitmap(result)
                    target.visibility = View.VISIBLE
                }
                onResult?.invoke(result)
            }
        }
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
