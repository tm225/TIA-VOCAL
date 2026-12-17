package com.tia.assistant
import android.app.*
import android.content.*
import android.os.*
import android.speech.*
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.os.BatteryManager

class TiaService : Service(), TextToSpeech.OnInitListener {
  private val h = Handler(Looper.getMainLooper())
  private var sr: SpeechRecognizer? = null
  private lateinit var tts: TextToSpeech
  private lateinit var cmd: Commands
  private var awake = false
  private var ttsReady = false

  override fun onBind(i: Intent?): IBinder? = null
  override fun onCreate() {
    super.onCreate()
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("tia", "TIA", NotificationManager.IMPORTANCE_LOW))
    val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val n = Notification.Builder(this, "tia").setContentTitle("TIA en veille").setContentText("Dites « Téléphone TIA »")
      .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).setOngoing(true).build()
    startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    tts = TextToSpeech(this, this); cmd = Commands(this)
    TiaBus.wake = { h.post { wakeUp() } }
    h.post { listen() }
    h.post(object : Runnable { override fun run() { pushStats(); h.postDelayed(this, 15000) } })
  }
  override fun onStartCommand(i: Intent?, f: Int, s: Int) = START_STICKY
  override fun onInit(s: Int) { tts.language = Locale.FRANCE; ttsReady = true }

  private fun pushStats() {
    val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val p = (b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0)
    TiaBus.ui?.invoke("setBattery($p)")
  }
  private fun ui(js: String) { TiaBus.ui?.invoke(js) }
  private fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'")

  fun say(t: String, then: (() -> Unit)? = null) {
    ui("setState('speak','${esc(t)}')")
    if (!ttsReady) { then?.invoke(); return }
    tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
      override fun onStart(u: String?) {}
      override fun onError(u: String?) { h.post { then?.invoke() } }
      override fun onDone(u: String?) { h.post { then?.invoke() } }
    })
    tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "u")
  }

  private fun wakeUp() { awake = true; sr?.cancel(); say("Oui ?") { listen() } ; ui("setState('wake','Oui, je vous écoute…')") }

  private fun listen() {
    sr?.destroy()
    if (!SpeechRecognizer.isRecognitionAvailable(this)) return
    sr = SpeechRecognizer.createSpeechRecognizer(this).apply {
      setRecognitionListener(object : RecognitionListener {
        override fun onResults(r: Bundle?) {
          val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.lowercase() ?: ""
          handle(t)
        }
        override fun onError(e: Int) { h.postDelayed({ listen() }, 500) }
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(b: Bundle?) {}
        override fun onEvent(t: Int, b: Bundle?) {}
      })
      startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
      })
    }
  }

  private fun handle(t: String) {
    val w = t.replace("é", "e").replace("è", "e")
    val wake = w.contains("telephone tia") || w.contains("telephone t i a") || w.contains("telephone thia")
    if (!awake && !wake) { listen(); return }
    var c = t
    if (wake) { c = t.substringAfter("tia", "").trim().ifEmpty { t.substringAfter("t i a", "").trim() } }
    if (c.isBlank()) { wakeUp(); return }
    awake = false
    ui("setState('busy','${esc(c)}')")
    val reply = cmd.run(c)
    say(reply) { ui("setState('idle')"); listen() }
  }

  override fun onDestroy() { sr?.destroy(); tts.shutdown(); TiaBus.wake = null; super.onDestroy() }
}
