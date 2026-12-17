package com.tia.assistant
import android.content.*
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) { c.startForegroundService(Intent(c, TiaService::class.java)) }
}
