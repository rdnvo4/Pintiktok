package com.rdnvo.pintiktok

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.MotionEvent
import android.widget.Toast
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.content.Intent
import org.json.JSONObject
import org.json.JSONArray



























import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pintiktok monitor v4.
 * Safety principle: fail closed. If product row #1 or its action cannot be
 * identified unambiguously, no pin/unpin action is issued.
 */
class PinAccessibilityService : AccessibilityService() {
    private val prefs by lazy { getSharedPreferences("pin_helper", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }

    private var panel: View? = null
    private var bubble: TextView? = null
    private var pinSeconds = 20L
    private var unpinSeconds = 2L
    private var productIndex = 1
    private var awaitingPinVerify = false
    private var awaitingUnpinVerify = false
    private var verifySince = 0L
    private var dryRun = true
    private var currentProductIdentity = ""
    private var lastUiSignature = ""
    private var lastServiceHealthLog = 0L
    private var interruptionRecovered = false
    private var pinSuccessCount = 0
    private var unpinSuccessCount = 0
    private var errorCount = 0
    private var lastError = ""
    private var uiChangeCandidate = ""
    private var uiChangeRepeats = 0
    private var statsView: TextView? = null
    private var lastVerifiedLabel = ""
    private var marker: TextView? = null
    private var markerParams: WindowManager.LayoutParams? = null
    private var actionMarker: TextView? = null
    private var actionMarkerParams: WindowManager.LayoutParams? = null
    private var actionBounds = Rect()
    private var actionConfirmed = false
    private var actionSignature = ""
    private var statusView: TextView? = null
    private var logView: TextView? = null

    private enum class State { STOPPED, WAITING_LIVE, SCANNING, CAPTCHA_PAUSED, TARGET_UNCONFIRMED, PINNED, WAITING_UNPIN, WAITING_REPIN, ERROR }
    private var state = State.STOPPED
    private var captchaFirstSeenAt = 0L
    private var captchaClearSince = 0L
    private var pinnedSince = 0L
    private var lastActionAt = 0L
    private var lastScanLogAt = 0L
    private var targetBounds = Rect()
    private var targetSignature = ""
    private var targetConfirmed = false
    private var lastScreenPackage = ""

    private data class Target(val row: AccessibilityNodeInfo, val action: AccessibilityNodeInfo, val bounds: Rect, val label: String, val identity: String)

    private val monitor = object : Runnable {
        override fun run() {
            try { tick() } catch (e: Exception) {
                setState(State.ERROR, "Lỗi giám sát: ${e.javaClass.simpleName}")
            } finally { handler.postDelayed(this, 650L) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        pinSeconds = prefs.getLong("pin_seconds", 20L).coerceIn(3L, 3600L)
        unpinSeconds = prefs.getLong("unpin_seconds", 2L).coerceIn(1L, 300L)
        productIndex = prefs.getInt("product_index", 1).coerceIn(1, 50)
        dryRun = prefs.getBoolean("dry_run", true)
        interruptionRecovered = prefs.getBoolean("resume_pending", false)
        pinSuccessCount = prefs.getInt("pin_success_count", 0)
        unpinSuccessCount = prefs.getInt("unpin_success_count", 0)
        errorCount = prefs.getInt("error_count", 0)
        lastError = prefs.getString("last_error", "") ?: ""
        prefs.edit().putBoolean("running", false).putBoolean("resume_pending", false).apply()
        targetConfirmed = prefs.getBoolean("row_confirmed", false)
        actionConfirmed = prefs.getBoolean("action_confirmed", false)
        if (Settings.canDrawOverlays(this)) showControls()
        handler.post(monitor)
        log("Pintiktok Monitor v9 đã kết nối")
        if (interruptionRecovered) log("Đã khôi phục cấu hình sau gián đoạn; yêu cầu kiểm tra LIVE rồi START lại")
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { if (it != lastScreenPackage) {
            lastScreenPackage = it
            if (it in TIKTOK_PACKAGES) log("Đã chuyển sang TikTok")
        } }
    }
    override fun onInterrupt() {
        val wasRunning = prefs.getBoolean("running", false)
        prefs.edit().putBoolean("resume_pending", wasRunning).putBoolean("running", false).apply()
        handler.removeCallbacks(monitor)
        log("Accessibility bị gián đoạn; đã lưu trạng thái để phục hồi an toàn")
    }
    override fun onDestroy() {
        val wasRunning = prefs.getBoolean("running", false)
        prefs.edit().putBoolean("resume_pending", wasRunning).putBoolean("running", false).apply()
        handler.removeCallbacks(monitor)
        removeOverlays()
        super.onDestroy()
    }

    private fun showControls() {
        if (panel != null || !Settings.canDrawOverlays(this)) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(0xEF20242B.toInt())
        }
        box.addView(TextView(this).apply {
            text = "PINTIKTOK LIVE v9"; textSize = 16f; setTextColor(0xFFFFFFFF.toInt())
        })
        statusView = TextView(this).apply {
            text = "Đang chờ TikTok LIVE"; setTextColor(0xFFFFD166.toInt()); setPadding(0, 6, 0, 8)
        }
        box.addView(statusView)
        box.addView(TextView(this).apply {
            text = "Mục tiêu: sản phẩm theo thứ tự #$productIndex"
            setTextColor(0xFFFFFFFF.toInt()); textSize = 12f
        })
        box.addView(TextView(this).apply {
            text = "Chấm xanh = hàng sản phẩm. Số 1 màu cam = nút Ghim. Chạm CẢ HAI để xác nhận."
            setTextColor(0xFFCFD8E3.toInt()); textSize = 10f
        })
        val settingsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun settingField(hint: String, value: String): EditText = EditText(this).apply {
            this.hint = hint; setText(value); textSize = 12f; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFB0BEC5.toInt())
        }
        val pinField = settingField("Ghim (giây)", pinSeconds.toString())
        val unpinField = settingField("Nghỉ (giây)", unpinSeconds.toString())
        val indexField = settingField("Sản phẩm #", productIndex.toString())
        listOf(pinField, unpinField, indexField).forEach { settingsRow.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        box.addView(settingsRow)
        val configButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        configButtons.addView(Button(this).apply {
            text = "LƯU CÀI ĐẶT"
            setOnClickListener {
                pinSeconds = (pinField.text.toString().toLongOrNull() ?: 20L).coerceIn(3L, 3600L)
                unpinSeconds = (unpinField.text.toString().toLongOrNull() ?: 2L).coerceIn(1L, 300L)
                val newIndex = (indexField.text.toString().toIntOrNull() ?: 1).coerceIn(1, 50)
                if (newIndex != productIndex) {
                    productIndex = newIndex
                    invalidateSetup("Đã đổi sản phẩm mục tiêu sang vị trí $productIndex")
                }
                prefs.edit().putLong("pin_seconds", pinSeconds).putLong("unpin_seconds", unpinSeconds)
                    .putInt("product_index", productIndex).apply()
                log("Đã lưu: ghim ${pinSeconds}s, nghỉ ${unpinSeconds}s, sản phẩm #$productIndex")
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        configButtons.addView(Button(this).apply {
            text = "THU NHỎ"
            setOnClickListener { minimizePanel() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(configButtons)
        box.addView(Button(this).apply {
            text = "KIỂM TRA HỆ THỐNG"
            setOnClickListener { runDiagnostics() }
        })
        box.addView(CheckBox(this).apply {
            text = "CHẾ ĐỘ CHẠY THỬ (không bấm Ghim/Bỏ ghim)"
            isChecked = dryRun
            setTextColor(0xFFFFFFFF.toInt())
            setOnCheckedChangeListener { button, checked ->
                if (!checked && dryRun) {
                    android.app.AlertDialog.Builder(this@PinAccessibilityService)
                        .setTitle("Tắt chế độ chạy thử?")
                        .setMessage("Ứng dụng có thể gửi thao tác Ghim/Bỏ ghim khi nhận diện đúng. Hãy kiểm tra sản phẩm và xác nhận bạn muốn tiếp tục.")
                        .setNegativeButton("Giữ chạy thử") { _, _ -> button.isChecked = true }
                        .setPositiveButton("Tôi xác nhận") { _, _ ->
                            dryRun = false
                            prefs.edit().putBoolean("dry_run", false).apply()
                            log("Đã tắt chạy thử theo xác nhận của người dùng")
                        }.setOnCancelListener { button.isChecked = true }.show()
                } else if (checked) {
                    dryRun = true
                    prefs.edit().putBoolean("dry_run", true).apply()
                    log("Bật chạy thử: không gửi thao tác")
                }
            }
        })
        box.addView(TextView(this).apply {
            text = "Khóa sản phẩm: ${prefs.getString("product_identity", "Chưa khóa")}"
            textSize = 10f; setTextColor(0xFFCFD8E3.toInt())
        })
        statsView = TextView(this).apply {
            textSize = 10f; setTextColor(0xFFB8D7CE.toInt()); setPadding(0, 5, 0, 7)
            text = statsSummary()
        }
        box.addView(statsView)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "START"
            setOnClickListener {
                if (!targetConfirmed || !actionConfirmed || !isSetupComplete() || targetBounds.isEmpty) {
                    setState(State.TARGET_UNCONFIRMED, "Chưa xác nhận hàng mục tiêu bằng chấm tròn")
                } else {
                    prefs.edit().putBoolean("running", true).apply()
                    awaitingPinVerify = false; awaitingUnpinVerify = false
                setState(State.WAITING_LIVE, "Đã bật giám sát")
                }
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                prefs.edit().putBoolean("running", false).apply()
                setState(State.STOPPED, "Đã dừng theo yêu cầu")
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(buttons)
        box.addView(Button(this).apply {
            text = "DỪNG KHẨN CẤP" 
            setBackgroundColor(0xFFB3261E.toInt()); setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener {
                prefs.edit().putBoolean("running", false).apply()
                awaitingPinVerify = false; awaitingUnpinVerify = false
                pinnedSince = 0L; lastActionAt = System.currentTimeMillis()
                setState(State.STOPPED, "ĐÃ DỪNG KHẨN CẤP")
                log("Dừng khẩn cấp được kích hoạt")
            }
        }) 
        box.addView(Button(this).apply {
    text = "CHIA SẺ LOG THỬ NGHIỆM"
    setOnClickListener { shareLogs() }
})
        logView = TextView(this).apply {
            textSize = 10f; maxLines = 8; setTextColor(0xFFFFFFFF.toInt())
            text = prefs.getString("logs", "") ?: ""
        }
        box.addView(logView)
        val type = overlayType()
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * .84f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 8; y = 90 }
        panel = box
        try { wm.addView(box, params) } catch (e: Exception) {
            panel = null; log("Không thể mở bảng nổi: ${e.message}")
        }
        if (!isSetupComplete()) {
            showTargetDot()
            showActionMarker()
        } else {
            log("Đã tải cấu hình xác nhận đã lưu; dấu xác nhận được ẩn")
        }
    }

    private fun showTargetDot() {
        if (marker != null) return
        val dot = TextView(this).apply {
            text = "●"; textSize = 30f; setTextColor(0xFFFFC247.toInt())
            setPadding(8, 4, 8, 4)
            setOnClickListener {
                if (targetBounds.isEmpty) {
                    setState(State.TARGET_UNCONFIRMED, "Chưa tìm được hàng sản phẩm đầu tiên")
                } else {
                    targetConfirmed = !targetConfirmed
                    if (!targetConfirmed) actionConfirmed = false
                    prefs.edit().putBoolean("row_confirmed", targetConfirmed).apply()
                    if (!targetConfirmed) prefs.edit().putBoolean("action_confirmed", false).putBoolean("setup_complete", false).apply()
                    setTextColor(if (targetConfirmed) 0xFF20D67A.toInt() else 0xFFFFC247.toInt())
                    log(if (targetConfirmed) "Người dùng xác nhận hàng mục tiêu" else "Đã hủy xác nhận hàng mục tiêu")
                    if (!targetConfirmed && prefs.getBoolean("running", false)) {
                        prefs.edit().putBoolean("running", false).apply()
                        setState(State.STOPPED, "Đã dừng vì hủy xác nhận mục tiêu")
                    }
                }
            }
        }
        markerParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = 8; y = 260 }
        marker = dot
        try { wm.addView(dot, markerParams) } catch (e: Exception) {
            marker = null; log("Không thể hiển thị chấm mục tiêu: ${e.message}")
        }
    }

    private fun showActionMarker() {
        if (actionMarker != null) return
        val badge = TextView(this).apply {
            text = "1"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFFE87524.toInt())
            setPadding(12, 5, 12, 5)
            setOnClickListener {
                if (actionBounds.isEmpty || !targetConfirmed) {
                    setState(State.TARGET_UNCONFIRMED, "Xác nhận hàng xanh trước, sau đó xác nhận nút số 1")
                } else {
                    actionConfirmed = !actionConfirmed
                    prefs.edit().putBoolean("action_confirmed", actionConfirmed).apply()
                    if (actionConfirmed && targetConfirmed) completeSetup()
                    setTextColor(0xFFFFFFFF.toInt())
                    setBackgroundColor(if (actionConfirmed) 0xFF168B54.toInt() else 0xFFE87524.toInt())
                    log(if (actionConfirmed) "Đã xác nhận chính xác nút thao tác số 1" else "Đã hủy xác nhận nút thao tác")
                    if (!actionConfirmed && prefs.getBoolean("running", false)) {
                        prefs.edit().putBoolean("running", false).apply()
                        setState(State.STOPPED, "Đã dừng vì hủy xác nhận nút")
                    }
                }
            }
        }
        actionMarkerParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = 20; y = 320 }
        actionMarker = badge
        try { wm.addView(badge, actionMarkerParams) } catch (e: Exception) {
            actionMarker = null
            log("Không thể hiển thị dấu số 1: ${e.message}")
        }
    }

    private fun minimizePanel() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        if (bubble == null) {
            val b = TextView(this).apply {
                text = "PT"
                textSize = 14f; gravity = Gravity.CENTER
                setTextColor(0xFFFFFFFF.toInt()); setBackgroundColor(0xFF176B55.toInt())
                setPadding(14, 12, 14, 12)
                setOnClickListener { restorePanel() }
                setOnLongClickListener {
                    prefs.edit().putBoolean("running", false).apply()
                    setState(State.STOPPED, "Đã dừng khẩn cấp từ bong bóng")
                    true
                }
            }
            bubble = b
            val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 180 }
            try { wm.addView(b, p) } catch (_: Exception) { bubble = null }
        }
    }

    private fun restorePanel() {
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble = null
        showControls()
    }

    private fun overlayType() =
        if (android.os.Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

    private fun removeOverlays() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        marker?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        actionMarker?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null; bubble = null; marker = null; actionMarker = null
    }

    private fun tick() {
        if (!prefs.getBoolean("running", false)) {
            if (state != State.STOPPED && state != State.TARGET_UNCONFIRMED) setState(State.STOPPED, "Đang dừng")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            prefs.edit().putBoolean("running", false).apply()
            setState(State.ERROR, "Mất quyền cửa sổ nổi — đã tự dừng")
            recordError("OVERLAY_PERMISSION_LOST", "SYSTEM_ALERT_WINDOW không còn được cấp")
            return
        }
        if (System.currentTimeMillis() - lastServiceHealthLog > 60_000L) {
            lastServiceHealthLog = System.currentTimeMillis()
            log("Kiểm tra dịch vụ: Accessibility đang hoạt động; quyền cửa sổ nổi hợp lệ")
        }
        val root = rootInActiveWindow ?: run {
            setState(State.WAITING_LIVE, "Chưa đọc được cửa sổ TikTok")
            return
        }
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg !in TIKTOK_PACKAGES) {
            setState(State.WAITING_LIVE, "Đang chờ TikTok LIVE ở phía trước")
            return
        }

        val now = System.currentTimeMillis()
        val captcha = detectCaptchaSignals(root)
        if (captcha) {
            captchaClearSince = 0L
            if (state != State.CAPTCHA_PAUSED) {
                captchaFirstSeenAt = now
                setState(State.CAPTCHA_PAUSED, "Đã phát hiện dấu hiệu xác minh — tạm dừng thao tác")
            }
            return
        }
        if (state == State.CAPTCHA_PAUSED) {
            if (captchaClearSince == 0L) captchaClearSince = now
            if (now - captchaClearSince < CAPTCHA_CLEAR_STABLE_MS) return
            // Resume only when TikTok remains foreground and LIVE/product UI is visible.
            if (!hasProductManagementContext(root)) return
            awaitingPinVerify = false; awaitingUnpinVerify = false
            pinnedSince = 0L
            setState(State.SCANNING, "Xác minh đã hết; đang đối chiếu lại cấu hình đã lưu")
        }

        val target = locateFirstProductAction(root)
        if (target == null) {
            setState(State.SCANNING, "Chưa xác định được hàng đầu tiên — không thao tác")
            return
        }
        targetBounds = target.bounds
        currentProductIdentity = target.identity
        val savedIdentity = prefs.getString("product_identity", "") ?: ""
        if (isSetupComplete() && savedIdentity.isNotBlank() && !identityMatches(savedIdentity, currentProductIdentity)) {
            target.action.recycle(); target.row.recycle()
            invalidateSetup("Danh tính sản phẩm không khớp cấu hình đã khóa")
            prefs.edit().putBoolean("running", false).apply()
            setState(State.ERROR, "Sản phẩm thay đổi — đã dừng để tránh ghim nhầm")
            return
        }
        val uiSignature = buildUiSignature(root, target)
        if (lastUiSignature.isNotBlank() && uiSignature != lastUiSignature) {
            if (uiChangeCandidate == uiSignature) uiChangeRepeats++ else {
                uiChangeCandidate = uiSignature
                uiChangeRepeats = 1
            }
            if (uiChangeRepeats == 1) log("Phát hiện thay đổi cấu trúc giao diện — đang xác minh lại")
            if (uiChangeRepeats >= 3 && isSetupComplete()) {
                target.action.recycle(); target.row.recycle()
                invalidateSetup("Giao diện TikTok thay đổi ổn định qua 3 lần quét")
                prefs.edit().putBoolean("running", false).apply()
                setState(State.ERROR, "Giao diện thay đổi — đã khóa thao tác")
                recordError("UI_CHANGED", "Giao diện TikTok thay đổi")
                return
            }
        } else {
            uiChangeCandidate = ""
            uiChangeRepeats = 0
        }
        lastUiSignature = uiSignature
        val signature = "${target.bounds.left}:${target.bounds.top}:${target.bounds.right}:${target.bounds.bottom}"
        if (signature != targetSignature) {
            targetSignature = signature
            if (!isSetupComplete()) {
                targetConfirmed = false
                actionConfirmed = false
                actionSignature = ""
                prefs.edit().putBoolean("row_confirmed", false)
                    .putBoolean("action_confirmed", false).apply()
                log("Vùng hàng mục tiêu thay đổi — yêu cầu xác nhận lại hàng và nút")
            }
        }
        if (marker != null) moveDot(target.bounds)
        val currentActionBounds = Rect()
        target.action.getBoundsInScreen(currentActionBounds)
        actionBounds = currentActionBounds
        val currentActionSignature = if (ACTION_LABELS.any { it.equals(target.label.trim(), true) }) {
            "pin_toggle"
        } else target.label.trim().lowercase(Locale.ROOT)
        if (currentActionSignature != actionSignature) {
            val hadSavedSetup = isSetupComplete()
            actionSignature = currentActionSignature
            if (hadSavedSetup && prefs.getString("saved_action_label", "") != currentActionSignature) {
                invalidateSetup("Nhãn nút thao tác thay đổi; cần xác nhận lại")
            } else if (!hadSavedSetup) {
                actionConfirmed = false
                prefs.edit().putBoolean("action_confirmed", false).apply()
                log("Nhãn nút thao tác thay đổi — cần xác nhận lại dấu số 1")
            }
        }
        if (actionMarker != null) moveActionMarker(currentActionBounds)

        if (!targetConfirmed) {
            target.action.recycle(); target.row.recycle()
            setState(State.TARGET_UNCONFIRMED, "Chạm chấm xanh để xác nhận đúng hàng đầu tiên")
            return
        }
        if (!actionConfirmed) {
            target.action.recycle(); target.row.recycle()
            setState(State.TARGET_UNCONFIRMED, "Chạm dấu số 1 màu cam để xác nhận đúng nút Ghim")
            return
        }
        if (now - lastActionAt < ACTION_GUARD_MS) {
            target.action.recycle(); target.row.recycle(); return
        }

        val label = target.label.lowercase(Locale.ROOT)
        val isUnpin = label in UNPIN_LABELS
        if (awaitingPinVerify) {
            if (isUnpin) {
                awaitingPinVerify = false
                pinnedSince = now
                pinSuccessCount++
                prefs.edit().putInt("pin_success_count", pinSuccessCount).apply()
                lastVerifiedLabel = "Đã ghim"
                refreshStats()
                log("Xác nhận ghim thành công: nút chuyển sang Bỏ ghim")
                setState(State.PINNED, "Đã xác nhận ghim sản phẩm #$productIndex")
            } else if (now - verifySince > 7_000L) {
                awaitingPinVerify = false
                setState(State.ERROR, "Chưa xác nhận được ghim — đã dừng để tránh bấm lặp")
                recordError("PIN_VERIFY_TIMEOUT", "Không xác minh được trạng thái ghim")
                prefs.edit().putBoolean("running", false).apply()
            } else {
                target.action.recycle(); target.row.recycle()
                setState(State.SCANNING, "Đang chờ xác nhận trạng thái ghim")
                return
            }
        }
        if (awaitingUnpinVerify) {
            if (!isUnpin) {
                awaitingUnpinVerify = false
                pinnedSince = 0L
                verifySince = now
                unpinSuccessCount++
                prefs.edit().putInt("unpin_success_count", unpinSuccessCount).apply()
                lastVerifiedLabel = "Đã bỏ ghim"
                refreshStats()
                log("Xác nhận bỏ ghim thành công")
            } else if (now - verifySince > 7_000L) {
                awaitingUnpinVerify = false
                prefs.edit().putBoolean("running", false).apply()
                setState(State.ERROR, "Chưa xác nhận được bỏ ghim — đã dừng")
                recordError("UNPIN_VERIFY_TIMEOUT", "Không xác minh được trạng thái bỏ ghim")
            } else {
                target.action.recycle(); target.row.recycle()
                setState(State.WAITING_UNPIN, "Đang chờ xác nhận bỏ ghim")
                return
            }
        }
        if (isUnpin) {
            if (pinnedSince == 0L) pinnedSince = now
            val elapsed = now - pinnedSince
            if (elapsed >= pinSeconds * 1000L) {
                lastActionAt = now; verifySince = now
                if (dryRun) {
                    log("CHẠY THỬ: sẽ bỏ ghim sản phẩm #$productIndex; không gửi thao tác")
                    target.action.recycle(); target.row.recycle()
                    setState(State.WAITING_UNPIN, "Chạy thử: mô phỏng bỏ ghim")
                    return
                }
                if (performClickWithinRow(target.action, target.row)) {
                    awaitingUnpinVerify = true
                    setState(State.WAITING_UNPIN, "Đã gửi lệnh bỏ ghim; đang kiểm tra kết quả")
                } else setState(State.ERROR, "Không bấm được Bỏ ghim")
            } else {
                setState(State.PINNED, "Đang ghim — còn ${((pinSeconds * 1000L - elapsed) / 1000L)}s")
                target.action.recycle(); target.row.recycle()
            }
        } else {
            if (pinnedSince == 0L && lastActionAt > 0L && now - lastActionAt < unpinSeconds * 1000L) {
                target.action.recycle(); target.row.recycle()
                setState(State.WAITING_REPIN, "Đang nghỉ ${unpinSeconds}s trước lần ghim tiếp theo")
                return
            }
            lastActionAt = now; verifySince = now
            if (dryRun) {
                log("CHẠY THỬ: sẽ ghim sản phẩm #$productIndex; không gửi thao tác")
                target.action.recycle(); target.row.recycle()
                setState(State.SCANNING, "Chạy thử: mô phỏng ghim, chưa thay đổi TikTok")
                return
            }
            if (performClickWithinRow(target.action, target.row)) {
                awaitingPinVerify = true
                setState(State.SCANNING, "Đã gửi lệnh ghim; đang kiểm tra trạng thái")
            } else setState(State.ERROR, "Không bấm được Ghim")
        }
        // performClickWithinRow owns/recycles the nodes.
    }

    private fun locateFirstProductAction(root: AccessibilityNodeInfo): Target? {
        val candidates = mutableListOf<Target>()
        collectActionCandidates(root, candidates)
        if (candidates.isEmpty()) return null
        // Select configured ordinal among visible rows exposing a pin/unpin action.
        val sorted = candidates.sortedWith(compareBy<Target> { it.bounds.top }.thenBy { it.bounds.left })
        val wanted = (productIndex - 1).coerceAtMost(sorted.lastIndex)
        val chosen = sorted[wanted]
        sorted.filterIndexed { index, _ -> index != wanted }.forEach { it.action.recycle(); it.row.recycle() }
        return chosen
    }

    private fun collectActionCandidates(node: AccessibilityNodeInfo, out: MutableList<Target>) {
        val label = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").trim()
        if (node.isVisibleToUser && ACTION_LABELS.any { it.equals(label, true) }) {
            val action = AccessibilityNodeInfo.obtain(node)
            val row = findRowContainer(node)
            if (row != null) {
                val rect = Rect(); row.getBoundsInScreen(rect)
                if (!rect.isEmpty && rect.width() >= (resources.displayMetrics.widthPixels * 0.45f).toInt()) {
                    out.add(Target(row, action, rect, label, extractIdentity(row)))
                } else { row.recycle(); action.recycle() }
            } else action.recycle()
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectActionCandidates(child, out)
            child.recycle()
        }
    }

    private fun findRowContainer(action: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(action)
        val minWidth = (resources.displayMetrics.widthPixels * 0.45f).toInt()
        repeat(7) {
            val n = current ?: return null
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.width() >= minWidth && r.height() in 55..650 && hasProductText(n)) return n
            val parent = n.parent
            n.recycle()
            current = parent
        }
        current?.recycle()
        return null
    }

    private fun extractIdentity(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 5 || parts.size >= 24) return
            n.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
                c.recycle()
            }
        }
        walk(node, 0)
        return parts.distinct().joinToString(" | ").lowercase(Locale.ROOT).take(700)
    }

    private fun identityMatches(saved: String, current: String): Boolean {
        if (saved.isBlank() || current.isBlank()) return false
        val savedTokens = saved.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()
        val currentTokens = current.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()
        if (savedTokens.isEmpty() || currentTokens.isEmpty()) return false
        val overlap = savedTokens.intersect(currentTokens).size.toFloat() / savedTokens.size.toFloat()
        return overlap >= 0.72f
    }

    private fun buildUiSignature(root: AccessibilityNodeInfo, target: Target): String {
        val actionRect = Rect()
        target.action.getBoundsInScreen(actionRect)
        val rowRect = target.bounds
        val structural = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 6 || structural.size >= 120 || !n.isVisibleToUser) return
            val cls = n.className?.toString()?.substringAfterLast('.') ?: ""
            val id = n.viewIdResourceName?.substringAfterLast('/') ?: ""
            if (n.isClickable || id.isNotBlank()) structural.add("$cls:$id:${n.isClickable}")
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
                c.recycle()
            }
        }
        walk(root, 0)
        val w = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val h = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        return listOf(
            root.packageName?.toString().orEmpty(),
            structural.joinToString("|"),
            "${rowRect.width() * 100 / w}:${rowRect.height() * 100 / h}",
            "${actionRect.centerX() * 100 / w}:${actionRect.centerY() * 100 / h}"
        ).joinToString("#").hashCode().toString()
    }

    private fun statsSummary(): String =
        "Ghim xác nhận: $pinSuccessCount  •  Bỏ ghim: $unpinSuccessCount  •  Lỗi: $errorCount\n" +
            "Chế độ: ${if (dryRun) "CHẠY THỬ" else "THAO TÁC"}  •  Kết quả: ${lastVerifiedLabel.ifBlank { "Chưa có" }}"

    private fun refreshStats() {
        statsView?.post { statsView?.text = statsSummary() }
    }

    private fun recordError(code: String, detail: String) {
        errorCount++
        lastError = "$code: $detail"
        prefs.edit().putInt("error_count", errorCount).putString("last_error", lastError).apply()
        refreshStats()
        log("LỖI [$code] $detail")
    }

    private fun runDiagnostics() {
        val overlay = Settings.canDrawOverlays(this)
        val accessibilityEnabled = try {
            val enabled = android.provider.Settings.Secure.getString(
                contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            enabled.contains(packageName, true) && enabled.contains(PinAccessibilityService::class.java.simpleName, true)
        } catch (_: Exception) { false }
        log("CHẨN ĐOÁN: Accessibility=${if (accessibilityEnabled) "OK" else "CHƯA XÁC NHẬN"}; Overlay=${if (overlay) "OK" else "THIẾU"}; DryRun=$dryRun")
        if (!overlay || !accessibilityEnabled) {
            prefs.edit().putBoolean("running", false).apply()
            setState(State.ERROR, "Thiếu quyền hệ thống — đã dừng")
            recordError("PERMISSION_CHECK", "Thiếu Accessibility hoặc cửa sổ nổi")
        } else {
            setState(State.STOPPED, "Kiểm tra hệ thống hoàn tất")
        }
    }

    private fun hasProductText(node: AccessibilityNodeInfo): Boolean {
        val own = ((node.text?.toString() ?: "") + " " +
            (node.contentDescription?.toString() ?: "")).lowercase(Locale.ROOT)
        if (own.isNotBlank() && PRODUCT_HINTS.any { own.contains(it) }) return true
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val found = hasProductText(c)
            c.recycle()
            if (found) return true
        }
        return false
    }

    private fun hasProductManagementContext(root: AccessibilityNodeInfo): Boolean =
        containsAny(root, PRODUCT_CONTEXT_HINTS)

    /**
     * CAPTCHA monitor uses multiple accessibility signals, not OCR/image solving.
     * Conservative modal + verification phrase matching reduces false positives.
     */
    private fun detectCaptchaSignals(root: AccessibilityNodeInfo): Boolean {
        val all = collectVisibleText(root).joinToString(" ").lowercase(Locale.ROOT)
        val explicit = CAPTCHA_EXPLICIT.any { all.contains(it) }
        val challenge = CAPTCHA_CHALLENGE_HINTS.count { all.contains(it) } >= 2
        val modal = containsDialogLikeNode(root)
        return explicit || (challenge && modal)
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo): List<String> {
        val out = mutableListOf<String>()
        if (node.isVisibleToUser) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            out.addAll(collectVisibleText(c))
            c.recycle()
        }
        return out
    }

    private fun containsDialogLikeNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isVisibleToUser && (node.className?.toString()?.contains("Dialog", true) == true ||
                    node.isClickable && node.childCount > 1)) return true
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            val found = containsDialogLikeNode(c)
            c.recycle()
            if (found) return true
        }
        return false
    }

    private fun containsAny(root: AccessibilityNodeInfo, hints: List<String>): Boolean {
        val text = collectVisibleText(root).joinToString(" ").lowercase(Locale.ROOT)
        return hints.any { text.contains(it) }
    }

    private fun performClickWithinRow(action: AccessibilityNodeInfo, row: AccessibilityNodeInfo): Boolean {
        val rowBounds = Rect(); row.getBoundsInScreen(rowBounds)
        var current: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(action)
        var success = false
        repeat(6) {
            val n = current ?: return@repeat
            val nodeBounds = Rect(); n.getBoundsInScreen(nodeBounds)
            val withinRow = rowBounds.contains(nodeBounds.centerX(), nodeBounds.centerY())
            if (withinRow && n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                success = true
                n.recycle()
                current = null
                return@repeat
            }
            val parent = n.parent
            n.recycle()
            current = parent
        }
        current?.recycle()
        action.recycle()
        row.recycle()
        return success
    }

    private fun isSetupComplete(): Boolean =
        prefs.getBoolean("setup_complete", false) &&
            prefs.getBoolean("row_confirmed", false) &&
            prefs.getBoolean("action_confirmed", false)

    private fun completeSetup() {
        val label = actionSignature.ifBlank { prefs.getString("saved_action_label", "") ?: "" }
        prefs.edit()
            .putBoolean("row_confirmed", true)
            .putBoolean("action_confirmed", true)
            .putBoolean("setup_complete", true)
            .putString("saved_action_label", label)
            .putString("product_identity", currentProductIdentity)
            .apply()
        hideConfirmationMarkers()
        log("Đã lưu cấu hình xác nhận; hai dấu đã ẩn")
        setState(State.STOPPED, "Đã lưu cấu hình. Có thể START khi sẵn sàng.")
    }

    private fun hideConfirmationMarkers() {
        marker?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        actionMarker?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        marker = null
        actionMarker = null
        markerParams = null
        actionMarkerParams = null
    }

    private fun invalidateSetup(reason: String) {
        targetConfirmed = false
        actionConfirmed = false
        prefs.edit().putBoolean("row_confirmed", false)
            .putBoolean("action_confirmed", false)
            .putBoolean("setup_complete", false)
            .remove("saved_action_label").apply()
        hideConfirmationMarkers()
        showTargetDot()
        showActionMarker()
        log("$reason — cấu hình đã khóa, cần xác nhận lại")
        if (prefs.getBoolean("running", false)) {
            prefs.edit().putBoolean("running", false).apply()
            setState(State.STOPPED, "Đã dừng để xác nhận lại mục tiêu")
        }
    }

        private fun moveDot(bounds: Rect) {
        val p = markerParams ?: return
        p.x = bounds.left.coerceAtLeast(0)
        p.y = (bounds.centerY() - 24).coerceAtLeast(0)
        try {
            marker?.let { wm.updateViewLayout(it, p) }
        } catch (_: Exception) {}
    }

    private fun moveActionMarker(bounds: Rect) {
        val p = actionMarkerParams ?: return
        if (bounds.isEmpty) return
        p.x = bounds.left.coerceAtLeast(0)
        p.y = (bounds.centerY() - 24).coerceAtLeast(0)
        try {
            actionMarker?.let { wm.updateViewLayout(it, p) }
        } catch (_: Exception) {}
    }

    private fun shareLogs() {
    val logs = prefs.getString("logs", "") ?: ""

    val diagnostics = JSONObject().apply {
        put("app", "Pintiktok")
        put("version", "v9")
        put("time_ms", System.currentTimeMillis())
        put("package", lastScreenPackage)
        put("state", state.name)
        put("running", prefs.getBoolean("running", false))
        put("dry_run", dryRun)
        put("product_index", productIndex)
        put("target_confirmed", targetConfirmed)
        put("action_confirmed", actionConfirmed)
        put("setup_complete", isSetupComplete())
        put("product_identity", currentProductIdentity)
        put("action_signature", actionSignature)
        put("row_bounds", JSONObject().apply {
            put("left", targetBounds.left)
            put("top", targetBounds.top)
            put("right", targetBounds.right)
            put("bottom", targetBounds.bottom)
        })
        put("action_bounds", JSONObject().apply {
            put("left", actionBounds.left)
            put("top", actionBounds.top)
            put("right", actionBounds.right)
            put("bottom", actionBounds.bottom)
        })
        put("pin_success_count", pinSuccessCount)
        put("unpin_success_count", unpinSuccessCount)
        put("error_count", errorCount)
        put("last_error", lastError)
        put("overlay_permission", Settings.canDrawOverlays(this@PinAccessibilityService))
    }

    val events = try {
        JSONArray(prefs.getString("logs_json", "[]") ?: "[]")
    } catch (_: Exception) {
        JSONArray()
    }

    val content = """
========== PINTIKTOK TEST LOG ==========
$logs

========== DIAGNOSTICS JSON ==========
${diagnostics.toString(2)}

========== EVENT HISTORY JSON ==========
${events.toString(2)}
""".trimIndent()

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Pintiktok test log")
        putExtra(Intent.EXTRA_TEXT, content)
    }

    startActivity(Intent.createChooser(intent, "Chia sẻ log thử nghiệm"))
    }
    private fun setState(newState: State, message: String) {
        val changed = state != newState
        state = newState
        statusView?.post { statusView?.text = message }
        if (changed || message.startsWith("Đã") || message.startsWith("PHÁT HIỆN")) log(message)
    }

    private fun log(message: String) {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val updated = ((prefs.getString("logs", "") ?: "").lines() + "$time — $message")
            .filter { it.isNotBlank() }.takeLast(300).joinToString("\n")
        prefs.edit().putString("logs", updated).apply()
        logView?.post { logView?.text = updated }
    }

    companion object {
        private val TIKTOK_PACKAGES = setOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")
        private val ACTION_LABELS = listOf("Ghim", "Pin", "Pin product", "Bỏ ghim", "Unpin", "Unpin product")
        private val UNPIN_LABELS = setOf("bỏ ghim", "unpin", "unpin product")
        private val PRODUCT_HINTS = listOf("sản phẩm", "product", "₫", "đ", "vnd")
        private val PRODUCT_CONTEXT_HINTS = listOf("sản phẩm", "product", "quản lý sản phẩm", "thêm sản phẩm")
        private val CAPTCHA_EXPLICIT = listOf(
            "captcha", "verify you are human", "verify that you are human",
            "security verification", "complete the verification", "xác minh bạn",
            "xác nhận bạn", "xác minh bảo mật", "hoàn thành xác minh",
            "kéo thanh trượt", "thử lại xác minh"
        )
        private val CAPTCHA_CHALLENGE_HINTS = listOf(
            "drag", "slider", "puzzle", "rotate", "select", "match",
            "kéo", "xoay", "chọn hình", "mảnh ghép", "xác minh"
        )
        private const val ACTION_GUARD_MS = 1_300L
        private const val CAPTCHA_CLEAR_STABLE_MS = 5_000L
    }
}



