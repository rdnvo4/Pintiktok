package com.rdnvo.pintiktok
import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class PinAccessibilityService : AccessibilityService() {
 private val handler=Handler(Looper.getMainLooper())
 private val prefs by lazy { getSharedPreferences("pin_helper",MODE_PRIVATE) }
 private var lastAction=0L
 private var pinned=false
 private var captchaToast=false
 private val worker=object:Runnable { override fun run(){ try { tick() } finally { handler.postDelayed(this,700) } } }
 override fun onServiceConnected(){ super.onServiceConnected(); handler.post(worker) }
 override fun onAccessibilityEvent(event:AccessibilityEvent?) {}
 override fun onInterrupt(){ handler.removeCallbacks(worker) }
 override fun onDestroy(){ handler.removeCallbacks(worker); super.onDestroy() }

 private fun tick(){
  if(!prefs.getBoolean("running",false) || prefs.getBoolean("paused",false)) return
  val root=rootInActiveWindow ?: return
  val pkg=root.packageName?.toString() ?: return
  if(pkg!="com.ss.android.ugc.trill" && pkg!="com.zhiliaoapp.musically") return
  if(hasCaptcha(root)){
   prefs.edit().putBoolean("paused",true).apply()
   if(!captchaToast){ Toast.makeText(this,"Phát hiện CAPTCHA. Đã tạm dừng; tự xử lý rồi nhấn Tiếp tục.",Toast.LENGTH_LONG).show(); captchaToast=true }
   return
  }
  captchaToast=false
  val now=System.currentTimeMillis()
  if(now-lastAction<1000) return
  if(!pinned){
   val node=findLabel(root,listOf("Ghim","Pin"))
   if(node!=null && clickSelfOrParent(node)){ pinned=true; lastAction=now }
  } else if(now-lastAction>=20000){
   val node=findLabel(root,listOf("Bỏ ghim","Unpin","Unpin product"))
   if(node!=null && clickSelfOrParent(node)){ pinned=false; lastAction=now }
  }
 }
 private fun hasCaptcha(n:AccessibilityNodeInfo):Boolean{
  val s=((n.text?.toString()?:"")+" "+(n.contentDescription?.toString()?:"")).lowercase()
  if(listOf("captcha","verify you are human","xác minh bạn","xác nhận bạn","security verification").any{s.contains(it)}) return true
  for(i in 0 until n.childCount){ val c=n.getChild(i)?:continue; val yes=hasCaptcha(c); c.recycle(); if(yes)return true }
  return false
 }
 private fun findLabel(n:AccessibilityNodeInfo,labels:List<String>):AccessibilityNodeInfo?{
  val a=n.text?.toString()?.trim().orEmpty()
  val b=n.contentDescription?.toString()?.trim().orEmpty()
  if(n.isVisibleToUser && labels.any{it.equals(a,true)||it.equals(b,true)}) return n
  for(i in 0 until n.childCount){ val c=n.getChild(i)?:continue; val found=findLabel(c,labels); if(found!=null)return found; c.recycle() }
  return null
 }
 private fun clickSelfOrParent(node:AccessibilityNodeInfo):Boolean{
  var current:AccessibilityNodeInfo?=node
  repeat(5){
   val n=current ?: return false
   if(n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
   current=n.parent
  }
  return false
 }
}
