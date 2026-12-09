package pl.artsoft.jimi

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Czyta odpowiedź na głośniku zegarka (Bluetooth, jak przy rozmowie). Gdy zegarek nie jest dostępny jako urządzenie audio,
 *  czyta zwykłym głosem na telefonie. © Artur Knez */
object ZegarekGlos {
    private var tts: TextToSpeech? = null
    private var gotowy = false
    private var czeka: String? = null
    private var poprzedniTryb = AudioManager.MODE_NORMAL
    @Volatile var opis = "jeszcze nie czytano"

    @Synchronized
    fun powiedz(c: Context, tekst: String) {
        val app = c.applicationContext
        if (!wlaczBluetooth(app)) { Mowa.powiedz(app, tekst); return }
        val t = tts
        if (t != null && gotowy) { czytaj(app, t, tekst); return }
        czeka = tekst
        if (t == null) {
            tts = TextToSpeech(app) { st ->
                synchronized(this) {
                    gotowy = st == TextToSpeech.SUCCESS
                    val x = czeka; czeka = null
                    val tt = tts
                    if (gotowy && x != null && tt != null) czytaj(app, tt, x)
                    else if (x != null) { wylaczBluetooth(app); Mowa.powiedz(app, x) }
                }
            }
        }
    }

    private fun czytaj(app: Context, t: TextToSpeech, tekst: String) {
        t.language = Locale("pl", "PL")
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { wylaczBluetooth(app) }
            @Deprecated("") override fun onError(id: String?) { wylaczBluetooth(app) }
        })
        val p = Bundle()
        p.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_VOICE_CALL)
        t.speak(tekst, TextToSpeech.QUEUE_FLUSH, p, "jimi-zegarek")
    }

    /** Kieruje dźwięk rozmowy na zegarek. Zwraca false, gdy zegarka nie ma wśród urządzeń audio. */
    private fun wlaczBluetooth(app: Context): Boolean {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            poprzedniTryb = am.mode
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= 31) {
                opis = "urządzenia do rozmów: " + (am.availableCommunicationDevices.joinToString { it.productName.toString() + "/typ" + it.type }.ifEmpty { "brak" })
                val d = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (d == null || !am.setCommunicationDevice(d)) { am.mode = poprzedniTryb; return false }
            } else {
                @Suppress("DEPRECATION")
                if (!am.isBluetoothScoAvailableOffCall) { am.mode = poprzedniTryb; return false }
                @Suppress("DEPRECATION") am.startBluetoothSco()
                @Suppress("DEPRECATION") am.isBluetoothScoOn = true
            }
            true
        } catch (e: Exception) { opis = "błąd: " + e.javaClass.simpleName + " " + (e.message ?: ""); false }
    }

    private fun wylaczBluetooth(app: Context) {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
            else {
                @Suppress("DEPRECATION") am.stopBluetoothSco()
                @Suppress("DEPRECATION") am.isBluetoothScoOn = false
            }
            am.mode = poprzedniTryb
        } catch (e: Exception) { }
    }
}
