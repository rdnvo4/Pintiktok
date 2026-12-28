package com.rdnvo.pintiktok

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.graphics.Color
import android.view.inputmethod.EditorInfo
import android.text.InputType
import android.net.Uri

class MainActivity : Activity() {
    private lateinit var dashboard: WebView
    private lateinit var live: WebView
    private lateinit var liveContainer: LinearLayout
    private lateinit var dashboardTab: Button
    private lateinit var liveTab: Button
    private lateinit var liveUrl: EditText
    private var currentTab = TAB_HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        buildUi()
        if (savedInstanceState != null) {
            liveUrl.setText(savedInstanceState.getString(KEY_URL, DEFAULT_LIVE_URL))
            if (savedInstanceState.getString(KEY_TAB) == TAB_LIVE) showTab(TAB_LIVE)
        }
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
            text = "ANDROID"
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

        live = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val host = uri.host.orEmpty().lowercase()
                    val isTikTok = host == "tiktok.com" || host.endsWith(".tiktok.com")
                    if (uri.scheme == "https" && isTikTok) return false
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        Toast.makeText(this@MainActivity, "Chỉ cho phép trang HTTPS thuộc tiktok.com", Toast.LENGTH_SHORT).show()
                    }
                    return true
                }
                override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                    handler.cancel()
                }
            }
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
            setText(DEFAULT_LIVE_URL)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { openLiveUrl(); true } else false
            }
        }
        livePanel.addView(liveUrl, LinearLayout.LayoutParams(-1, dp(48)))
        livePanel.addView(Button(this).apply {
            text = "MỞ LIVE MANAGER"
            setOnClickListener { openLiveUrl() }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        livePanel.addView(TextView(this).apply {
            text = "Đăng nhập TikTok Shop để mở LIVE Manager. Nếu trang không tương thích WebView, hãy dùng trình duyệt TikTok được hỗ trợ. CAPTCHA cần được bạn tự giải."
            textSize = 11f
            setTextColor(Color.LTGRAY)
        })
        liveContainer.addView(livePanel, LinearLayout.LayoutParams(-1, -2))
        liveContainer.addView(live, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(dashboard, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(liveContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        showTab(TAB_HOME)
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
        dashboardTab.alpha = if (tab == TAB_HOME) 1f else 0.65f
        liveTab.alpha = if (tab == TAB_LIVE) 1f else 0.65f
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
        live.loadUrl(uri.toString())
        showTab(TAB_LIVE)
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

    override fun onDestroy() {
        dashboard.destroy()
        live.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAB_HOME = "home"
        private const val TAB_LIVE = "live"
        private const val DEFAULT_LIVE_URL = "https://shop.tiktok.com/streamer/welcome"
        private const val KEY_TAB = "current_tab"
        private const val KEY_URL = "live_url"
    }
}
