package com.tia.assistant
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.webkit.*
class MainActivity : android.app.Activity() {
  lateinit var web: WebView
  private val h = Handler(Looper.getMainLooper())
  @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    web = WebView(this).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true
      setBackgroundColor(0xFF041219.toInt()); addJavascriptInterface(Bridge(), "Android"); loadUrl("file:///android_asset/index.html") }
    setContentView(web)
    TiaBus.ui = { js -> h.post { web.evaluateJavascript(js, null) } }
    askAll()
  }
  private fun askAll() {
    val p = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS,
      Manifest.permission.SEND_SMS, Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
    if (Build.VERSION.SDK_INT >= 31) p += Manifest.permission.BLUETOOTH_CONNECT
    requestPermissions(p.toTypedArray(), 1)
  }
  override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
    if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    val pm = getSystemService(POWER_SERVICE) as PowerManager
    if (!pm.isIgnoringBatteryOptimizations(packageName)) startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    startService()
  }
  fun startService() { startForegroundService(Intent(this, TiaService::class.java)) }
  inner class Bridge {
    @JavascriptInterface fun toggle() { TiaBus.wake?.invoke() }
    @JavascriptInterface fun onTheme(i: Int) {}
    @JavascriptInterface fun getStandby(): Boolean = getSharedPreferences("tia", MODE_PRIVATE).getBoolean("standby", false)
    @JavascriptInterface fun setStandby(on: Boolean) { TiaBus.standby?.invoke(on) }
  }
  override fun onDestroy() { TiaBus.ui = null; super.onDestroy() }
}
object TiaBus { var ui: ((String) -> Unit)? = null; var wake: (() -> Unit)? = null; var standby: ((Boolean) -> Unit)? = null }
