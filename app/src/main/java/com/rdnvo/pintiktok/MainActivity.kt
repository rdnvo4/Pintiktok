package com.rdnvo.pintiktok

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.Gravity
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
import android.content.Intent
import android.net.Uri

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var dashboard: WebView
    private lateinit var live: WebView
    private lateinit var tabBar: LinearLayout
    private lateinit var liveUrl: EditText
    private var currentTab = "home"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        buildUi()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(13, 18, 27))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(Color.rgb(24, 33, 46))
        }
        header.addView(TextView(this).apply {
            text = "PINTIKTOK WEB PIN"
            textSize = 18f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "ANDROID"
            textSize = 11f
            setTextColor(Color.rgb(125, 211, 176))
        })
        root.addView(header)

        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(8, 6, 8, 6)
            setBackgroundColor(Color.rgb(19, 27, 38))
        }
        tabBar.addView(tabButton("ĐIỀU KHIỂN") { showTab("home") }, LinearLayout.LayoutParams(0, 46, 1f))
        tabBar.addView(tabButton("TIKTOK LIVE") { showTab("live") }, LinearLayout.LayoutParams(0, 46, 1f))
        root.addView(tabBar)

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
                    if (uri.scheme == "https" && (uri.host == "tiktok.com" || uri.host?.endsWith(".tiktok.com") == true)) {
                        return false
                    }
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        Toast.makeText(this@MainActivity, "Chỉ mở trang TikTok trong khung LIVE", Toast.LENGTH_SHORT).show()
                        return true
                    }
                    return true
                }
                override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                    handler.cancel()
                }
            }
        }

        val livePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            setBackgroundColor(Color.rgb(20, 29, 41))
        }
        liveUrl = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            hint = "Dán địa chỉ TikTok LIVE"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setText("https://www.tiktok.com/live")
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO) { openLiveUrl(); true } else false
            }
        }
        livePanel.addView(liveUrl)
        livePanel.addView(Button(this).apply {
            text = "MỞ TRANG LIVE"
            setOnClickListener { openLiveUrl() }
        })
        livePanel.addView(TextView(this).apply {
            text = "Đăng nhập trực tiếp trong trang TikTok. Nếu TikTok không hỗ trợ WebView trên thiết bị, hãy dùng trình duyệt chính thức."
            textSize = 11f
            setTextColor(Color.LTGRAY)
        })
        val liveContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(livePanel, LinearLayout.LayoutParams(-1, -2))
            addView(live, LinearLayout.LayoutParams(-1, 0, 1f))
        }

        root.addView(dashboard, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(liveContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        liveContainer.visibility = View.GONE
        setContentView(root)
    }

    private fun tabButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 12f
        setOnClickListener { action() }
    }

    private fun showTab(tab: String) {
        currentTab = tab
        dashboard.visibility = if (tab == "home") View.VISIBLE else View.GONE
        root.getChildAt(3)?.visibility = if (tab == "live") View.VISIBLE else View.GONE
    }

    private fun openLiveUrl() {
        val raw = liveUrl.text.toString().trim()
        val uri = try { Uri.parse(raw) } catch (_: Exception) { null }
        val host = uri?.host.orEmpty()
        if (uri?.scheme != "https" || !(host == "tiktok.com" || host.endsWith(".tiktok.com"))) {
            Toast.makeText(this, "Vui lòng nhập địa chỉ HTTPS thuộc tiktok.com", Toast.LENGTH_LONG).show()
            return
        }
        live.loadUrl(uri.toString())
        showTab("live")
    }

    override fun onBackPressed() {
        if (currentTab == "live" && live.canGoBack()) live.goBack()
        else if (currentTab == "live") showTab("home")
        else super.onBackPressed()
    }

    override fun onDestroy() {
        dashboard.destroy()
        live.destroy()
        super.onDestroy()
    }
}
