package pl.artsoft.jimi

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Mikrofon słuchawek Bluetooth: gdy są podłączone słuchawki z mikrofonem (profil rozmów), Jimi słucha przez nie,
 * a nie przez mikrofon telefonu. Cena: w czasie słuchania słuchawki grają jakością rozmowy.
 */
object Mikrofon {
    private var wlaczony = false

    /** Czeka (do 3 s) aż połączenie ze słuchawkami będzie gotowe, i dopiero wtedy woła [gotowe]. */
    fun uzyjPoczekaj(c: Context, gotowe: () -> Unit) {
        val ap = c.applicationContext
        val ui = android.os.Handler(android.os.Looper.getMainLooper())
        if (!Ustawienia.mikrofonSluchawek(c)) { gotowe(); return }
        var koniec = false
        var odb: android.content.BroadcastReceiver? = null
        val zrob = Runnable {
            if (koniec) return@Runnable
            koniec = true
            try { odb?.let { ap.unregisterReceiver(it) } } catch (e: Exception) { }
            gotowe()
        }
        odb = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: android.content.Intent?) {
                if (intent?.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1) == AudioManager.SCO_AUDIO_STATE_CONNECTED) {
                    ui.removeCallbacksAndMessages(null)
                    ui.postDelayed(zrob, 300)
                }
            }
        }
        try {
            ap.registerReceiver(odb, android.content.IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
        } catch (e: Exception) { }
        uzyj(c, true)
        if (!wlaczony) { zrob.run(); return }
        ui.postDelayed(zrob, 3000)
    }

    /** Mikrofon podłączonych słuchawek Bluetooth (jest na liście tylko wtedy, gdy słuchawki są połączone w trybie rozmów). */
    fun urzadzenie(c: Context): AudioDeviceInfo? {
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return a.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }

    fun aktywny(): Boolean = wlaczony

    /** Wołane przed każdym słuchaniem: włącza słuchawki, gdy się podłączyły, i wyłącza, gdy ich nie ma. */
    fun zadbaj(c: Context) {
        if (!Ustawienia.mikrofonSluchawek(c)) { if (wlaczony) uzyj(c, false); return }
        val jest = urzadzenie(c) != null
        if (jest && !wlaczony) uzyj(c, true) else if (!jest && wlaczony) uzyj(c, false)
    }

    fun uzyj(c: Context, wlacz: Boolean) {
        if (!Ustawienia.mikrofonSluchawek(c)) return
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (wlacz) {
                if (wlaczony) return
                var ok = false
                if (urzadzenie(c) == null) return
                if (Build.VERSION.SDK_INT >= 31) {
                    val d = a.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                    if (d != null) ok = a.setCommunicationDevice(d)
                }
                // starsza droga (SCO) działa też tam, gdzie nowa nie widzi słuchawek
                if (a.isBluetoothScoAvailableOffCall) {
                    @Suppress("DEPRECATION") a.startBluetoothSco()
                    @Suppress("DEPRECATION") a.isBluetoothScoOn = true
                    ok = true
                }
                wlaczony = ok
            } else if (wlaczony) {
                if (Build.VERSION.SDK_INT >= 31) a.clearCommunicationDevice()
                @Suppress("DEPRECATION") a.stopBluetoothSco()
                @Suppress("DEPRECATION") a.isBluetoothScoOn = false
                wlaczony = false
            }
        } catch (e: Exception) { wlaczony = false }
    }

    /** Diagnoza: co Android widzi jako urządzenia wejściowe i komunikacyjne. */
    fun opis(c: Context): String {
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sb = StringBuilder("Mikrofon słuchawek: ").append(if (Ustawienia.mikrofonSluchawek(c)) "włączony w ustawieniach" else "WYŁĄCZONY w ustawieniach")
        sb.append(", aktywny: ").append(wlaczony).append(", SCO dostępne: ").append(a.isBluetoothScoAvailableOffCall)
        val wej = a.getDevices(AudioManager.GET_DEVICES_INPUTS).joinToString(", ") { it.type.toString() + ":" + it.productName }
        sb.append("\nWejścia (typ:nazwa): ").append(wej.ifBlank { "brak" })
        if (Build.VERSION.SDK_INT >= 31) {
            sb.append("\nKomunikacyjne: ").append(a.availableCommunicationDevices.joinToString(", ") { it.type.toString() + ":" + it.productName }.ifBlank { "brak" })
            sb.append("\nWybrane: ").append(a.communicationDevice?.let { it.type.toString() + ":" + it.productName } ?: "brak")
        }
        return sb.toString()
    }
}
