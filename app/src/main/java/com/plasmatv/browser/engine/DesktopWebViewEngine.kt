package com.plasmatv.browser.engine

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.plasmatv.browser.data.BrowserPrefs
import com.plasmatv.browser.data.DownloadsStore
import com.plasmatv.browser.data.HistoryStore

interface WebTabCallbacks {
    fun onPageTitle(title: String)
    fun onPageUrl(url: String)
    fun onPageProgress(progress: Int)
    fun onPageIcon(icon: Bitmap?)
    fun onPageLoadingState(loading: Boolean)
    fun onOpenNewUrl(url: String, asNewWindow: Boolean)
    fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitFullscreen()
    fun onFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams)
    fun onContextMenuHit(hitType: Int, extra: String)
}

object DesktopWebViewEngine {

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(
        webView: WebView,
        prefs: BrowserPrefs,
        adBlocker: AdBlocker,
        historyStore: HistoryStore,
        downloadsStore: DownloadsStore,
        customUserAgent: String = "",
        customZoom: Int = 0,
        callbacks: WebTabCallbacks
    ) {
        val context = webView.context
        val settings = webView.settings

        settings.javaScriptEnabled = prefs.javaScriptEnabled
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.javaScriptCanOpenWindowsAutomatically = !prefs.blockPopups
        settings.setSupportMultipleWindows(true)
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
        settings.textZoom = if (customZoom > 0) customZoom else prefs.defaultZoomPercent

        val ua = prefs.effectiveUserAgent(customUserAgent)
        if (ua.isNotBlank()) {
            settings.userAgentString = ua
        } else {
            // Strip "; wv" marker even in non-forced mode for better compatibility
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = false
        }

        // Cookies (critical for Google / Gemini / Keep login)
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(prefs.acceptCookies)
        cookieManager.setAcceptThirdPartyCookies(webView, prefs.acceptThirdPartyCookies)

        // Smooth scrollbars & dark surface background
        webView.setBackgroundColor(0xFF1F2225.toInt())
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY

        webView.setOnLongClickListener {
            val hit = webView.hitTestResult
            val extra = hit.extra ?: return@setOnLongClickListener false
            callbacks.onContextMenuHit(hit.type, extra)
            true
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val uri = request?.url
                if (adBlocker.shouldBlock(uri)) {
                    return adBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                    return false
                }
                // Ignore intent:// / market:// junk from hijacking TV browser
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                callbacks.onPageLoadingState(true)
                url?.let { callbacks.onPageUrl(it) }
                if (prefs.forceDesktopMode && view != null) {
                    injectDesktopEnforcement(view, prefs, customUserAgent)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                callbacks.onPageLoadingState(false)
                if (url != null) {
                    callbacks.onPageUrl(url)
                    val title = view?.title ?: url
                    callbacks.onPageTitle(title)
                    historyStore.record(title, url)
                }
                if (prefs.forceDesktopMode && view != null) {
                    injectDesktopEnforcement(view, prefs, customUserAgent)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onPageProgress(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) callbacks.onPageTitle(title)
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                callbacks.onPageIcon(icon)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (!isUserGesture && prefs.blockPopups) return false
                val hit = view?.hitTestResult
                val url = hit?.extra
                if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                    callbacks.onOpenNewUrl(url, isDialog || prefs.openLinksInNewWindow)
                    return true
                }
                // Handle JS window.open() via temporary transport WebView
                val tempWebView = WebView(context)
                tempWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                        val target = request?.url?.toString()
                        if (!target.isNullOrBlank()) {
                            callbacks.onOpenNewUrl(target, isDialog || prefs.openLinksInNewWindow)
                        }
                        tempWebView.destroy()
                        return true
                    }
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    callbacks.onEnterFullscreen(view, callback)
                }
            }

            override fun onHideCustomView() {
                callbacks.onExitFullscreen()
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback != null && fileChooserParams != null) {
                    callbacks.onFileChooser(filePathCallback, fileChooserParams)
                    return true
                }
                return false
            }
        }

        webView.setDownloadListener(
            DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                startDownload(context, downloadsStore, url, userAgent, contentDisposition, mimetype)
            }
        )
    }

    fun applyZoom(webView: WebView, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(60, 200)
        webView.settings.textZoom = clamped
    }

    fun refreshDesktopSettings(webView: WebView, prefs: BrowserPrefs, customUserAgent: String = "") {
        val settings = webView.settings
        settings.javaScriptEnabled = prefs.javaScriptEnabled
        settings.javaScriptCanOpenWindowsAutomatically = !prefs.blockPopups
        val ua = prefs.effectiveUserAgent(customUserAgent)
        if (ua.isNotBlank()) {
            settings.userAgentString = ua
        }
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(prefs.acceptCookies)
        cm.setAcceptThirdPartyCookies(webView, prefs.acceptThirdPartyCookies)
        if (prefs.forceDesktopMode) {
            injectDesktopEnforcement(webView, prefs, customUserAgent)
        }
    }

    private fun injectDesktopEnforcement(webView: WebView, prefs: BrowserPrefs, customUa: String) {
        val vw = prefs.desktopViewportWidth
        val spoofNav = prefs.spoofDesktopNavigator && customUa.isBlank()
        val js = """
            (function() {
              try {
                var vp = document.querySelector('meta[name="viewport"]');
                if (!vp) {
                  vp = document.createElement('meta');
                  vp.setAttribute('name', 'viewport');
                  if (document.head) document.head.appendChild(vp);
                }
                if (vp) {
                  vp.setAttribute('content', 'width=$vw, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes');
                }
                if ($spoofNav) {
                  try {
                    Object.defineProperty(navigator, 'platform', { get: function() { return 'Linux x86_64'; }, configurable: true });
                    Object.defineProperty(navigator, 'maxTouchPoints', { get: function() { return 0; }, configurable: true });
                    if (navigator.userAgentData) {
                      Object.defineProperty(navigator, 'userAgentData', {
                        get: function() {
                          return {
                            brands: [
                              { brand: 'Chromium', version: '131' },
                              { brand: 'Google Chrome', version: '131' },
                              { brand: 'Not_A Brand', version: '24' }
                            ],
                            mobile: false,
                            platform: 'Linux',
                            getHighEntropyValues: function() {
                              return Promise.resolve({
                                architecture: 'x86',
                                bitness: '64',
                                mobile: false,
                                model: '',
                                platform: 'Linux',
                                platformVersion: '6.8.0',
                                fullVersionList: [
                                  { brand: 'Chromium', version: '131.0.6778.85' },
                                  { brand: 'Google Chrome', version: '131.0.6778.85' }
                                ]
                              });
                            }
                          };
                        },
                        configurable: true
                      });
                    }
                  } catch (e) {}
                }
                var styleId = '__plasmatv_scrollbar_css';
                if (!document.getElementById(styleId) && document.head) {
                  var st = document.createElement('style');
                  st.id = styleId;
                  st.textContent = 'html, body { scroll-behavior: smooth; } ::-webkit-scrollbar { width: 10px; height: 10px; } ::-webkit-scrollbar-track { background: #1f2225; } ::-webkit-scrollbar-thumb { background: #4a525a; border-radius: 5px; } ::-webkit-scrollbar-thumb:hover { background: #3daee9; }';
                  document.head.appendChild(st);
                }
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun startDownload(
        context: Context,
        downloadsStore: DownloadsStore,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        runCatching {
            val filename = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(filename)
                setDescription("متصفح بلازما للتلفاز")
                setMimeType(mimeType)
                addRequestHeader("cookie", CookieManager.getInstance().getCookie(url))
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, filename)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = dm.enqueue(request)
            downloadsStore.add(id, filename, url, mimeType ?: "application/octet-stream")
            Toast.makeText(context, "بدأ التنزيل: $filename", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "تعذر بدء التنزيل: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }
}
