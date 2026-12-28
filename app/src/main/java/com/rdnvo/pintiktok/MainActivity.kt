package com.rdnvo.pintiktok

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }
        root.addView(TextView(this).apply {
            text = "PINTIKTOK LIVE ASSISTANT"
            textSize = 23f
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Cửa sổ nổi điều khiển LIVE • Chọn sản phẩm theo vị trí • Nhật ký • Tự tạm dừng khi CAPTCHA"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
        })
        root.addView(Button(this).apply {
            text = "1. Cấp quyền cửa sổ nổi"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")))
                }
            }
        })
        root.addView(Button(this).apply {
            text = "2. Bật quyền Trợ năng"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "3. Mở TikTok"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage("com.ss.android.ugc.trill")
                    ?: packageManager.getLaunchIntentForPackage("com.zhiliaoapp.musically")
                if (launch != null) startActivity(launch)
            }
        })
        root.addView(TextView(this).apply {
            text = "Sau khi cấp hai quyền, mở TikTok LIVE. Cửa sổ Pintiktok sẽ xuất hiện khi dịch vụ Trợ năng được bật."
            textSize = 13f
            setPadding(0, 18, 0, 0)
        })
        setContentView(root)
    }
}
