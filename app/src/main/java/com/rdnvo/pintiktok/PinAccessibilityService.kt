package com.rdnvo.pintiktok

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import android.content.Context
import android.view.View
import android.view.WindowManager.LayoutParams
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PinAccessibilityService : AccessibilityService() {
    private val prefs by lazy { getSharedPreferences("pin_helper", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var window: View? = null
    private var logView: TextView? = null
    private var statusView: TextView? = null
    private var captchaWasVisible = false
    private var captchaAbsentSince = 0L
    private var lastCycle = 0L
    private var lastPinState: String? = null
    private val wm by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }

    private val monitor = object : Runnable {
        override fun run() {
            try { inspectLive() } finally { handler.postDelayed(this, 800) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (android.provider.Settings.canDrawOverlays(this)) showOverlay()
        handler.post(monitor)
        log("Dịch vụ giám sát đã kết nối")
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {
        // UI is polled at a controlled interval to avoid duplicate log entries.
    }

    override fun onInterrupt() {
        handler.removeCallbacks(monitor)
        log("Dịch vụ Trợ năng bị gián đoạn")
    }

    override fun onDestroy() {
        handler.removeCallbacks(monitor)
        removeOverlay()
        super.onDestroy()
    }

    private fun showOverlay() {
        if (window != null) return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            setBackgroundColor(0xEE20242B.toInt())
        }
        panel.addView(TextView(this).apply {
            text = "PINTIKTOK LIVE"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
        })
        statusView = TextView(this).apply {
            text = "Chờ TikTok LIVE..."
            setTextColor(0xFFFFD166.toInt())
            setPadding(0, 8, 0, 8)
        }
        panel.addView(statusView)
        panel.addView(TextView(this).apply {
            text = "Vị trí sản phẩm cần ghim (mặc định số 1) — chu kỳ 20 giây"
            setTextColor(0xFFFFFFFF.toInt())
        })
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this,
            android.R.layout.simple_spinner_dropdown_item,
            (1..20).map { "Sản phẩm số $it" })
        spinner.setSelection((prefs.getInt("product_position", 1) - 1).coerceIn(0, 19))
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putInt("product_position", position + 1).apply()
                log("Đã chọn vị trí sản phẩm số ${position + 1}")
            }
        }
        panel.addView(spinner)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(Button(this).apply {
            text = "START"
            setOnClickListener {
                prefs.edit().putBoolean("running", true).apply()
                log("Đã bật giám sát")
                updateStatus("ĐANG GIÁM SÁT")
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                prefs.edit().putBoolean("running", false).apply()
                log("Đã dừng theo yêu cầu")
                updateStatus("ĐÃ DỪNG")
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(controls)
        logView = TextView(this).apply {
            textSize = 10f
            setTextColor(0xFFE7EAF0.toInt())
            text = prefs.getString("logs", "Nhật ký sẽ hiển thị tại đây") ?: ""
            maxLines = 8
            setPadding(0, 8, 0, 0)
        }
        panel.addView(logView)
        val close = Button(this).apply {
            text = "Ẩn cửa sổ"
            setOnClickListener { removeOverlay() }
        }
        panel.addView(close)

        val type = if (android.os.Build.VERSION.SDK_INT >= 26)
            LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE
        val params = LayoutParams(
            (resources.displayMetrics.widthPixels * 0.78f).toInt(),
            LayoutParams.WRAP_CONTENT,
            type,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 100 }
        window = panel
        try { wm.addView(panel, params) } catch (e: Exception) {
            window = null
            log("Không thể mở cửa sổ nổi: ${e.message}")
        }
    }

    private fun removeOverlay() {
        window?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        window = null
    }

    private fun updateStatus(value: String) {
        statusView?.text = value
    }

    private var pinnedProductOne = false
    private var pinConfirmedAt = 0L
    private var lastAttemptAt = 0L

    private fun inspectLive() {
        if (!prefs.getBoolean("running", false)) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg !in setOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")) return

        val now = System.currentTimeMillis()
        if (containsCaptcha(root)) {
            captchaAbsentSince = 0L
            if (!captchaWasVisible) {
                captchaWasVisible = true
                prefs.edit().putBoolean("captcha_paused", true).apply()
                log("PHÁT HIỆN CAPTCHA — dừng thao tác ghim/bỏ ghim")
                updateStatus("CAPTCHA — TẠM DỪNG")
            }
            return
        }

        if (captchaWasVisible) {
            if (captchaAbsentSince == 0L) captchaAbsentSince = now
            if (now - captchaAbsentSince < 5000L) return
            captchaWasVisible = false
            prefs.edit().putBoolean("captcha_paused", false).apply()
            // Re-check current UI state after CAPTCHA; never assume pin state survived.
            pinnedProductOne = findAction(root, listOf("Bỏ ghim", "Unpin", "Unpin product")) != null
            pinConfirmedAt = if (pinnedProductOne) now else 0L
            log("CAPTCHA đã biến mất ổn định — tự tiếp tục")
        }

        updateStatus("ĐANG GIÁM SÁT TIKTOK")
        // Only operate while the LIVE product-management list is visibly open.
        if (!hasProductListContext(root)) {
            updateStatus("MỞ DANH SÁCH SẢN PHẨM LIVE")
            return
        }
        if (now - lastAttemptAt < 1200L) return

        val unpin = findAction(root, listOf("Bỏ ghim", "Unpin", "Unpin product"))
        val pin = findAction(root, listOf("Ghim", "Pin product", "Pin"))
        if (unpin != null) {
            if (!pinnedProductOne) {
                pinnedProductOne = true
                pinConfirmedAt = now
                log("Đã nhận diện trạng thái: sản phẩm đang được ghim")
            }
            if (now - pinConfirmedAt >= 20_000L) {
                lastAttemptAt = now
                if (clickAction(unpin)) {
                    pinnedProductOne = false
                    pinConfirmedAt = 0L
                    log("Đã yêu cầu BỎ GHIM sản phẩm đầu danh sách; sẽ ghim lại ngay sau khi giao diện cập nhật")
                } else {
                    log("Không bấm được Bỏ ghim — giữ nguyên trạng thái và thử lại")
                }
            }
            return
        }

        if (pin != null && !pinnedProductOne) {
            lastAttemptAt = now
            if (clickAction(pin)) {
                pinnedProductOne = true
                pinConfirmedAt = now
                log("Đã yêu cầu GHIM sản phẩm đầu danh sách; chu kỳ 20 giây bắt đầu")
            } else {
                log("Không bấm được Ghim — sẽ thử lại khi giao diện sẵn sàng")
            }
        } else if (pin == null) {
            updateStatus("CHƯA THẤY NÚT GHIM — KIỂM TRA DANH SÁCH")
        }
    }

    private fun hasProductListContext(root: AccessibilityNodeInfo): Boolean {
        val markers = listOf("sản phẩm", "product", "thêm sản phẩm", "quản lý sản phẩm")
        return containsAnyText(root, markers)
    }

    private fun containsAnyText(node: AccessibilityNodeInfo, terms: List<String>): Boolean {
        val value = ((node.text?.toString() ?: "") + " " +
            (node.contentDescription?.toString() ?: "")).lowercase(Locale.ROOT)
        if (terms.any { value.contains(it) }) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = containsAnyText(child, terms)
            child.recycle()
            if (found) return true
        }
        return false
    }

    private fun findAction(root: AccessibilityNodeInfo, labels: List<String>): AccessibilityNodeInfo? {
        val value = ((root.text?.toString() ?: "") + " " +
            (root.contentDescription?.toString() ?: "")).trim()
        if (root.isVisibleToUser && labels.any { it.equals(value, ignoreCase = true) }) {
            return AccessibilityNodeInfo.obtain(root)
        }
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findAction(child, labels)
            child.recycle()
            if (found != null) return found
        }
        return null
    }

    private fun clickAction(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(node)
        node.recycle()
        repeat(5) {
            val item = current ?: return false
            if (item.isClickable && item.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                item.recycle()
                return true
            }
            val parent = item.parent
            item.recycle()
            current = parent
        }
        current?.recycle()
        return false
    }

    private fun containsCaptcha(node: AccessibilityNodeInfo): Boolean {
        val text = ((node.text?.toString() ?: "") + " " +
            (node.contentDescription?.toString() ?: "")).lowercase(Locale.ROOT)
        val terms = listOf("captcha", "verify you are human", "security verification",
            "xác minh bạn", "xác nhận bạn", "kéo thanh trượt", "hoàn thành xác minh")
        if (terms.any { text.contains(it) }) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = containsCaptcha(child)
            child.recycle()
            if (found) return true
        }
        return false
    }

    private fun log(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val line = "$stamp — $message"
        val old = prefs.getString("logs", "") ?: ""
        val updated = (old.lines() + line).takeLast(40).joinToString("\n")
        prefs.edit().putString("logs", updated).apply()
        logView?.post { logView?.text = updated }
    }
}
