package com.tia.assistant
import android.app.SearchManager
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.*
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.*

class Commands(private val c: Context) {
  private var torch = false
  private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private fun go(i: Intent): Boolean = try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); true } catch (e: Exception) { false }
  private fun has(t: String, vararg k: String) = k.any { t.contains(it) }

  private fun number(name: String): String? {
    val r = c.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
      "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null)
    return r?.use { if (it.moveToFirst()) it.getString(0) else null }
  }
  private fun media(k: Int) { am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k)) }
  private fun app(name: String): Boolean {
    val pm = c.packageManager
    val a = pm.getInstalledApplications(0).firstOrNull { pm.getApplicationLabel(it).toString().lowercase().contains(name) } ?: return false
    val i = pm.getLaunchIntentForPackage(a.packageName) ?: return false
    return go(i)
  }

  fun run(t: String): String {
    when {
      has(t, "lampe", "torche", "lumière") -> {
        torch = !has(t, "éteins", "eteins", "coupe") ; val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try { cm.setTorchMode(cm.cameraIdList[0], torch); if (torch) "Lampe allumée" else "Lampe éteinte" } catch (e: Exception) { "Lampe indisponible" } }
      has(t, "appelle", "appeler", "téléphone à") -> {
        val n = t.substringAfter("appelle").substringAfter("appeler").substringAfter("à ").trim()
        val num = if (n.any { it.isDigit() }) n.replace(" ", "") else number(n)
        return if (num != null && go(Intent(Intent.ACTION_CALL, Uri.parse("tel:$num")))) "J'appelle $n" else "Contact introuvable" }
      has(t, "sms", "message à", "envoie un message") -> {
        val n = t.substringAfter(" à ").substringBefore(" que ").trim(); val body = t.substringAfter(" que ", "")
        val num = number(n) ?: return "Contact introuvable"
        go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")).putExtra("sms_body", body)); return "Message prêt pour $n" }
      has(t, "volume") -> { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (has(t, "baisse", "moins", "diminue")) AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); return "Volume réglé" }
      has(t, "muet", "silence") -> { am.ringerMode = AudioManager.RINGER_MODE_SILENT; return "Mode silencieux" }
      has(t, "vibreur") -> { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE; return "Mode vibreur" }
      has(t, "wifi", "wi-fi") -> { go(Intent(Settings.Panel.ACTION_WIFI)); return "Panneau Wi-Fi ouvert" }
      has(t, "bluetooth") -> { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return "Réglages Bluetooth" }
      has(t, "données mobiles", "internet") -> { go(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)); return "Connexion ouverte" }
      has(t, "luminosité") -> { go(Intent(Settings.ACTION_DISPLAY_SETTINGS)); return "Réglages d'affichage" }
      has(t, "paramètres", "réglages") -> { go(Intent(Settings.ACTION_SETTINGS)); return "Paramètres ouverts" }
      has(t, "batterie") -> { val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); return "Batterie à ${b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)} pour cent" }
      has(t, "heure") -> return "Il est " + SimpleDateFormat("HH 'heures' mm", Locale.FRANCE).format(Date())
      has(t, "date", "quel jour") -> return "Nous sommes le " + SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRANCE).format(Date())
      has(t, "réveil", "alarme") -> {
        val m = Regex("(\\d{1,2})\\s*(?:h|heures?|:)\\s*(\\d{0,2})").find(t) ?: return "Précisez l'heure"
        go(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, m.groupValues[1].toInt()).putExtra(AlarmClock.EXTRA_MINUTES, m.groupValues[2].ifEmpty { "0" }.toInt())); return "Alarme programmée" }
      has(t, "minuteur", "chrono") -> { val m = Regex("(\\d+)").find(t)?.value?.toInt() ?: 1; go(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, m * 60)); return "Minuteur de $m minutes" }
      has(t, "photo", "caméra", "appareil photo") -> { go(Intent(MediaStore.ACTION_IMAGE_CAPTURE)); return "Caméra ouverte" }
      has(t, "navigue", "itinéraire", "emmène-moi") -> { val d = t.substringAfter(" à ").substringAfter(" vers "); go(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)))); return "Navigation vers $d" }
      has(t, "pause", "arrête la musique") -> { media(KeyEvent.KEYCODE_MEDIA_PAUSE); return "Musique en pause" }
      has(t, "lecture", "joue la musique") -> { media(KeyEvent.KEYCODE_MEDIA_PLAY); return "Lecture" }
      has(t, "suivant", "prochain") -> { media(KeyEvent.KEYCODE_MEDIA_NEXT); return "Titre suivant" }
      has(t, "précédent") -> { media(KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "Titre précédent" }
      has(t, "cherche", "recherche", "google") -> { val q = t.substringAfter("cherche").substringAfter("recherche").trim(); go(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q)); return "Je cherche $q" }
      has(t, "contacts") -> { go(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)); return "Contacts ouverts" }
      has(t, "ouvre", "lance", "démarre") -> {
        val n = t.substringAfter("ouvre").substringAfter("lance").substringAfter("démarre").replace("l'application", "").trim()
        return if (app(n)) "J'ouvre $n" else "Application $n introuvable" }
      has(t, "accueil") -> { go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); return "Écran d'accueil" }
    }
    return "Je n'ai pas compris"
  }
}
