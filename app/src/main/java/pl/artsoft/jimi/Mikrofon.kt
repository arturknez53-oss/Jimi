package pl.artsoft.jimi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Mikrofon słuchawek Bluetooth: gdy są podłączone słuchawki z mikrofonem (profil rozmów), Jimi słucha przez nie
 * zamiast przez mikrofon telefonu - ale TYLKO, gdy Jimi jest już obudzony (patrz Nasluch.czuwa), nie podczas
 * ciągłego nasłuchiwania hasła "Jimi". Dwa powody:
 *  1) Włączenie trybu rozmów Bluetooth (SCO) przełącza słuchawki z dobrej jakości (A2DP) na jakość rozmowy
 *     telefonicznej (słabszą, mono) - trzymanie go cały czas psułoby muzykę graną ze słuchawek przez cały czas,
 *     gdy Jimi tylko czeka na hasło w tle.
 *  2) Połączenie SCO bywa chwilowo niegotowe (np. zaraz po restarcie telefonu, zanim słuchawki się na nowo
 *     połączą) - [wlaczony] odzwierciedla POTWIERDZONE połączenie (przez komunikat systemu), a nie samo
 *     żądanie połączenia, żeby Jimi nie próbował słuchać przez martwe łącze (słychać wtedy tylko piknięcia
 *     łączenia, a mikrofon nic nie odbiera).
 */
object Mikrofon {
    private const val ODSTEP_PROB_MS = 4000L

    @Volatile private var wlaczony = false
    @Volatile private var laczenie = false
    @Volatile private var ostatniaProba = 0L
    @Volatile private var odbiornikGotowy = false

    private fun zarejestrujOdbiornik(c: Context) {
        if (odbiornikGotowy) return
        odbiornikGotowy = true
        try {
            c.applicationContext.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)) {
                        AudioManager.SCO_AUDIO_STATE_CONNECTED -> { wlaczony = true; laczenie = false }
                        AudioManager.SCO_AUDIO_STATE_DISCONNECTED, AudioManager.SCO_AUDIO_STATE_ERROR -> { wlaczony = false; laczenie = false }
                    }
                }
            }, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
        } catch (e: Exception) { odbiornikGotowy = false }
    }

    /** Mikrofon podłączonych słuchawek Bluetooth (jest na liście tylko wtedy, gdy słuchawki są połączone w trybie rozmów). */
    fun urzadzenie(c: Context): AudioDeviceInfo? {
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return a.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }

    /** Potwierdzone połączenie (gotowe do słuchania), nie samo żądanie połączenia. */
    fun aktywny(): Boolean = wlaczony

    /** Wołane przed słuchaniem na jawie: włącza słuchawki, gdy się podłączyły, i wyłącza, gdy ich nie ma. */
    fun zadbaj(c: Context) {
        if (!Ustawienia.mikrofonSluchawek(c)) { if (wlaczony || laczenie) uzyj(c, false); return }
        val jest = urzadzenie(c) != null
        if (jest && !wlaczony && !laczenie) uzyj(c, true)
        else if (!jest && (wlaczony || laczenie)) uzyj(c, false)
    }

    /** Wołane, gdy odczyt z mikrofonu BT faktycznie zawiódł (np. AudioRecord się nie zainicjował), mimo że [aktywny] zwracał true: nie udajemy, że słuchawki działają. */
    fun zglosBlad(c: Context) {
        if (!wlaczony && !laczenie) return
        uzyj(c, false)
    }

    fun uzyj(c: Context, wlacz: Boolean) {
        if (!Ustawienia.mikrofonSluchawek(c)) return
        zarejestrujOdbiornik(c)
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (wlacz) {
                if (wlaczony || laczenie) return
                if (urzadzenie(c) == null) return
                if (Build.VERSION.SDK_INT >= 31) {
                    val d = a.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                    if (d != null && a.setCommunicationDevice(d)) { wlaczony = true; return }
                }
                // starsza droga (SCO): połączenie jest asynchroniczne i potwierdza się komunikatem systemu,
                // więc NIE zakładamy sukcesu od razu - inaczej przy niestabilnym Bluetooth Jimi próbowałby
                // słuchać przez jeszcze martwe łącze. Ograniczamy też częstość prób, żeby przy chwiejnym
                // połączeniu nie powtarzać piknięć łączenia co ułamek sekundy.
                if (System.currentTimeMillis() - ostatniaProba < ODSTEP_PROB_MS) return
                if (a.isBluetoothScoAvailableOffCall) {
                    ostatniaProba = System.currentTimeMillis()
                    laczenie = true
                    @Suppress("DEPRECATION") a.startBluetoothSco()
                    @Suppress("DEPRECATION") a.isBluetoothScoOn = true
                }
            } else if (wlaczony || laczenie) {
                if (Build.VERSION.SDK_INT >= 31) a.clearCommunicationDevice()
                @Suppress("DEPRECATION") a.stopBluetoothSco()
                @Suppress("DEPRECATION") a.isBluetoothScoOn = false
                wlaczony = false
                laczenie = false
            }
        } catch (e: Exception) { wlaczony = false; laczenie = false }
    }

    /** Diagnoza: co Android widzi jako urządzenia wejściowe i komunikacyjne. */
    fun opis(c: Context): String {
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sb = StringBuilder("Mikrofon słuchawek: ").append(if (Ustawienia.mikrofonSluchawek(c)) "włączony w ustawieniach" else "WYŁĄCZONY w ustawieniach")
        sb.append(", aktywny: ").append(wlaczony).append(", łączy się: ").append(laczenie).append(", SCO dostępne: ").append(a.isBluetoothScoAvailableOffCall)
        val wej = a.getDevices(AudioManager.GET_DEVICES_INPUTS).joinToString(", ") { it.type.toString() + ":" + it.productName }
        sb.append("\nWejścia (typ:nazwa): ").append(wej.ifBlank { "brak" })
        if (Build.VERSION.SDK_INT >= 31) {
            sb.append("\nKomunikacyjne: ").append(a.availableCommunicationDevices.joinToString(", ") { it.type.toString() + ":" + it.productName }.ifBlank { "brak" })
            sb.append("\nWybrane: ").append(a.communicationDevice?.let { it.type.toString() + ":" + it.productName } ?: "brak")
        }
        return sb.toString()
    }
}
