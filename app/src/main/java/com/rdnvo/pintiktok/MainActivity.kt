package com.rdnvo.pintiktok
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("pin_helper", MODE_PRIVATE) }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val box=LinearLayout(this).apply { orientation=1; gravity=Gravity.CENTER; setPadding(28,32,28,32) }
  box.addView(TextView(this).apply { text="TikTok LIVE Pin Helper"; textSize=23f; gravity=Gravity.CENTER })
  box.addView(TextView(this).apply { text="Bật Trợ năng, mở TikTok LIVE và mở danh sách sản phẩm trước khi START. Công cụ tìm nút Ghim/Bỏ ghim có nhãn rõ ràng. CAPTCHA sẽ làm công cụ tạm dừng để bạn tự xử lý."; textSize=15f; setPadding(0,24,0,24) })
  box.addView(Button(this).apply { text="1. Bật quyền Trợ năng"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
  box.addView(Button(this).apply { text="START – Bắt đầu"; setOnClickListener { prefs.edit().putBoolean("running",true).putBoolean("paused",false).apply() } })
  box.addView(Button(this).apply { text="STOP – Dừng"; setOnClickListener { prefs.edit().putBoolean("running",false).putBoolean("paused",false).apply() } })
  box.addView(Button(this).apply { text="Tiếp tục sau khi tự xử lý CAPTCHA"; setOnClickListener { prefs.edit().putBoolean("paused",false).putBoolean("running",true).apply() } })
  setContentView(box)
 }
}
