package com.rdnvo.pintiktok

import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.os.Debug
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.graphics.Color
import android.view.inputmethod.EditorInfo
import android.text.InputType
import android.net.Uri
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var dashboard: WebView
    private lateinit var live: WebView
    private lateinit var liveContainer: LinearLayout
    private lateinit var dashboardTab: Button
    private lateinit var liveTab: Button
    private lateinit var liveUrl: EditText
    private lateinit var liveStatus: TextView
    private var currentTab = TAB_HOME
    private var lastLiveUrl = DEFAULT_LIVE_URL
    private var rendererRecoveryCount = 0
    private val maxRendererRecoveries = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        lastLiveUrl = savedInstanceState?.getString(KEY_URL) ?: DEFAULT_LIVE_URL
        buildUi()
        if (savedInstanceState?.getString(KEY_TAB) == TAB_LIVE) showTab(TAB_LIVE)
        logDiagnostic("APP_START", "Pintiktok started; Android ${Build.VERSION.RELEASE}; SDK ${Build.VERSION.SDK_INT}")
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(13, 18, 27))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(Color.rgb(24, 33, 46))
        }
        header.addView(TextView(this).apply {
            text = "PINTIKTOK WEB PIN"
            textSize = 18f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, dp(34), 1f))
        header.addView(TextView(this).apply {
            text = "SMART MONITOR"
            textSize = 11f
            setTextColor(Color.rgb(125, 211, 176))
        })
        root.addView(header, LinearLayout.LayoutParams(-1, dp(58)))

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setBackgroundColor(Color.rgb(19, 27, 38))
        }
        dashboardTab = tabButton("ĐIỀU KHIỂN") { showTab(TAB_HOME) }
        liveTab = tabButton("TIKTOK LIVE") { showTab(TAB_LIVE) }
        tabs.addView(dashboardTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        tabs.addView(liveTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(tabs, LinearLayout.LayoutParams(-1, dp(60)))

        dashboard = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            webViewClient = WebViewClient()
            loadUrl("file:///android_asset/pintiktok/index.html")
        }

        liveContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(20, 29, 41))
        }
        val livePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.rgb(20, 29, 41))
        }
        liveUrl = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            hint = "Địa chỉ TikTok LIVE Manager"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setText(lastLiveUrl)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { openLiveUrl(); true } else false
            }
        }
        livePanel.addView(liveUrl, LinearLayout.LayoutParams(-1, dp(46)))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "MỞ LIVE MANAGER"
            setOnClickListener { openLiveUrl() }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(Button(this).apply {
            text = "TẢI LẠI"
            setOnClickListener { reloadLive() }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        livePanel.addView(actions)
        val diagActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        diagActions.addView(Button(this).apply {
            text = "XUẤT BÁO CÁO"
            setOnClickListener { shareDiagnostics() }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        diagActions.addView(Button(this).apply {
            text = "MỞ TRANG CHÍNH THỨC"
            setOnClickListener { openExternalTikTok() }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        livePanel.addView(diagActions)
        liveStatus = TextView(this).apply {
            text = "Trạng thái: sẵn sàng"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }
        livePanel.addView(liveStatus)
        livePanel.addView(TextView(this).apply {
            text = "Nếu WebView bị dừng, dùng TẢI LẠI hoặc xuất báo cáo. CAPTCHA cần được bạn tự giải."
            textSize = 10f
            setTextColor(Color.LTGRAY)
        })
        liveContainer.addView(livePanel, LinearLayout.LayoutParams(-1, -2))
        live = createLiveWebView()
        liveContainer.addView(live, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(dashboard, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(liveContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        showTab(TAB_HOME)
    }

    private fun createLiveWebView(): WebView {
        return WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportZoom(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    if (::liveStatus.isInitialized) {
                        liveStatus.text = if (newProgress < 100) "Đang tải trang LIVE: $newProgress%" else "Trang đã tải xong"
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val host = uri.host.orEmpty().lowercase()
                    val isTikTok = host == "tiktok.com" || host.endsWith(".tiktok.com")
                    if (uri.scheme == "https" && isTikTok) return false
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        logDiagnostic("NAV_BLOCKED", "Blocked non-TikTok URL: $uri")
                        Toast.makeText(this@MainActivity, "Chỉ cho phép trang HTTPS thuộc tiktok.com", Toast.LENGTH_SHORT).show()
                    }
                    return true
                }
                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    lastLiveUrl = url
                    logDiagnostic("PAGE_START", url)
                    if (::liveStatus.isInitialized) liveStatus.text = "Đang tải trang LIVE…"
                }
                override fun onPageFinished(view: WebView, url: String) {
                    lastLiveUrl = url
                    logDiagnostic("PAGE_FINISH", url)
                    if (::liveStatus.isInitialized) liveStatus.text = "Đã tải trang: $url"
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                    if (request.isForMainFrame) {
                        val message = "Web error ${error.errorCode}: ${error.description}"
                        logDiagnostic("PAGE_ERROR", message)
                        if (::liveStatus.isInitialized) liveStatus.text = message
                    }
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                    if (request.isForMainFrame) {
                        val message = "HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase}"
                        logDiagnostic("HTTP_ERROR", message)
                        if (::liveStatus.isInitialized) liveStatus.text = message
                    }
                }
                override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                    logDiagnostic("SSL_ERROR", "SSL error: ${error.primaryError}; cancelled")
                    handler.cancel()
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    logDiagnostic("RENDERER_GONE", "didCrash=${detail.didCrash()}, priority=${detail.rendererPriorityAtExit()}")
                    recoverLiveWebView()
                    return true
                }
            }
        }
    }

    private fun recoverLiveWebView() {
        rendererRecoveryCount++
        val old = live
        try { liveContainer.removeView(old) } catch (_: Exception) {}
        try { old.stopLoading(); old.loadUrl("about:blank"); old.destroy() } catch (_: Exception) {}
        live = createLiveWebView()
        liveContainer.addView(live, 1, LinearLayout.LayoutParams(-1, 0, 1f))
        if (rendererRecoveryCount <= maxRendererRecoveries) {
            liveStatus.text = "WebView vừa gặp lỗi. Đã khôi phục khung; bấm TẢI LẠI để thử lại."
            logDiagnostic("RENDERER_RECOVERED", "Recovery count=$rendererRecoveryCount; manual reload required")
        } else {
            liveStatus.text = "WebView lỗi lặp lại. Tạm dừng tải trang để tránh văng tiếp. Xuất báo cáo."
            logDiagnostic("RECOVERY_LIMIT", "Exceeded renderer recovery limit")
        }
        showTab(TAB_LIVE)
    }

    private fun reloadLive() {
        if (rendererRecoveryCount > maxRendererRecoveries) {
            rendererRecoveryCount = 0
            logDiagnostic("RECOVERY_RESET", "User reset renderer recovery counter")
        }
        val url = lastLiveUrl.takeIf { it.startsWith("https://") } ?: DEFAULT_LIVE_URL
        liveStatus.text = "Đang tải lại…"
        logDiagnostic("USER_RELOAD", url)
        live.loadUrl(url)
    }

    private fun openLiveUrl() {
        val raw = liveUrl.text.toString().trim()
        val uri = try { Uri.parse(raw) } catch (_: Exception) { null }
        val host = uri?.host.orEmpty().lowercase()
        val valid = uri?.scheme == "https" && (host == "tiktok.com" || host.endsWith(".tiktok.com"))
        if (!valid) {
            Toast.makeText(this, "Nhập địa chỉ HTTPS thuộc tiktok.com", Toast.LENGTH_LONG).show()
            return
        }
        lastLiveUrl = uri.toString()
        rendererRecoveryCount = 0
        logDiagnostic("OPEN_LIVE", lastLiveUrl)
        liveStatus.text = "Đang mở LIVE Manager…"
        live.loadUrl(lastLiveUrl)
        showTab(TAB_LIVE)
    }

    private fun openExternalTikTok() {
        val uri = Uri.parse(lastLiveUrl)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: Exception) {
            logDiagnostic("EXTERNAL_OPEN_ERROR", e.toString())
            Toast.makeText(this, "Không tìm thấy trình duyệt phù hợp", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareDiagnostics() {
        val report = buildString {
            appendLine("Pintiktok Smart Monitor diagnostic report")
            appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("WebView package: ${try { WebView.getCurrentWebViewPackage()?.versionName ?: "unknown" } catch (_: Exception) { "unknown" }}")
            appendLine("Current tab: $currentTab")
            appendLine("Last LIVE URL: $lastLiveUrl")
            appendLine("Renderer recoveries: $rendererRecoveryCount")
            val mi = android.app.ActivityManager.MemoryInfo()
            (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(mi)
            appendLine("Memory available MB: ${mi.availMem / 1024 / 1024}")
            appendLine("Low memory: ${mi.lowMemory}")
            appendLine("App PSS KB: ${Debug.getPss()}")
            appendLine()
            appendLine("Recent app events:")
            append(readDiagnosticLog())
        }
        logDiagnostic("REPORT_EXPORTED", "User shared diagnostic report")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pintiktok diagnostic report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        startActivity(Intent.createChooser(send, "Gửi báo cáo cho ChatGPT hoặc lưu"))
    }

    private fun logDiagnostic(event: String, message: String) {
        try {
            val line = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())} [$event] $message\n"
            File(filesDir, LOG_FILE).appendText(line)
        } catch (_: Exception) {}
    }

    private fun readDiagnosticLog(): String {
        return try {
            val file = File(filesDir, LOG_FILE)
            val lines = if (file.exists()) file.readLines() else emptyList()
            lines.takeLast(120).joinToString("\n")
        } catch (_: Exception) { "Unable to read diagnostic log" }
    }

    private fun tabButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 12f
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun showTab(tab: String) {
        currentTab = tab
        dashboard.visibility = if (tab == TAB_HOME) View.VISIBLE else View.GONE
        liveContainer.visibility = if (tab == TAB_LIVE) View.VISIBLE else View.GONE
        if (tab == TAB_LIVE) live.onResume() else live.onPause()
        dashboardTab.alpha = if (tab == TAB_HOME) 1f else 0.65f
        liveTab.alpha = if (tab == TAB_LIVE) 1f else 0.65f
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_TAB, currentTab)
        outState.putString(KEY_URL, liveUrl.text.toString())
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (currentTab == TAB_LIVE && live.canGoBack()) live.goBack()
        else if (currentTab == TAB_LIVE) showTab(TAB_HOME)
        else super.onBackPressed()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        logDiagnostic("LOW_MEMORY", "Android reported low memory")
        try { live.clearCache(false) } catch (_: Exception) {}
        try { dashboard.clearCache(false) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        try { dashboard.stopLoading(); dashboard.destroy() } catch (_: Exception) {}
        try { live.stopLoading(); live.destroy() } catch (_: Exception) {}
        logDiagnostic("APP_DESTROY", "Activity destroyed")
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAB_HOME = "home"
        private const val TAB_LIVE = "live"
        private const val DEFAULT_LIVE_URL = "https://shop.tiktok.com/streamer/welcome"
        private const val KEY_TAB = "current_tab"
        private const val KEY_URL = "live_url"
        private const val LOG_FILE = "pintiktok_diagnostics.log"
    }
}
