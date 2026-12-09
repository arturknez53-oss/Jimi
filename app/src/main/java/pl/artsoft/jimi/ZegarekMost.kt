package pl.artsoft.jimi

import android.content.Context
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQApp
import com.garmin.android.connectiq.IQDevice

/**
 * Most do aplikacji „Jimi” na zegarku Garmin (Connect IQ), przez Garmin Connect na telefonie.
 * Z zegarka przychodzi polecenie (słownik {"t": "tekst"}), Jimi wykonuje je jak wpisane i odsyła odpowiedź na ekran zegarka.
 * Działa, gdy proces Jimiego żyje (aplikacja otwarta lub Czuwanie) i działa Garmin Connect. © Artur Knez
 */
object ZegarekMost {
    /** Ten sam identyfikator co w zegarek/manifest.xml (tam bez kresek). */
    const val ID_APLIKACJI = "b86187ae-0cba-4d95-bdcd-c6e07aac579a"

    private var ciq: ConnectIQ? = null
    private var urzadzenie: IQDevice? = null
    @Volatile private var gotowy = false
    @Volatile var stan: String = "wyłączony"
        private set

    fun wlaczony(c: Context) = Ustawienia.pobierz(c, "zegarek_ciq", "0") == "1"

    fun start(c: Context) {
        if (!wlaczony(c) || ciq != null) return
        val ctx = c.applicationContext
        try {
            val k = ConnectIQ.getInstance(ctx, ConnectIQ.IQConnectType.WIRELESS)
            ciq = k
            stan = "łączenie z Garmin Connect…"
            k.initialize(ctx, false, object : ConnectIQ.ConnectIQListener {
                override fun onSdkReady() {
                    gotowy = true
                    podlacz(ctx)
                }
                override fun onInitializeError(blad: ConnectIQ.IQSdkErrorStatus?) {
                    gotowy = false
                    ciq = null
                    stan = "Garmin Connect niedostępny (" + blad + ")"
                }
                override fun onSdkShutDown() {
                    gotowy = false
                    stan = "Garmin Connect wyłączony"
                }
            })
        } catch (e: Exception) {
            ciq = null
            stan = "błąd: " + e.javaClass.simpleName
        }
    }

    fun stop(c: Context) {
        val k = ciq ?: return
        try { k.unregisterAllForEvents() } catch (e: Exception) { }
        try { k.shutdown(c.applicationContext) } catch (e: Exception) { }
        ciq = null
        urzadzenie = null
        gotowy = false
        stan = if (wlaczony(c)) "zatrzymany" else "wyłączony"
    }

    private fun podlacz(ctx: Context) {
        val k = ciq ?: return
        try {
            val lista = k.knownDevices ?: emptyList<IQDevice>()
            if (lista.isEmpty()) { stan = "w Garmin Connect nie ma sparowanego zegarka"; return }
            val d = lista.firstOrNull { k.getDeviceStatus(it) == IQDevice.IQDeviceStatus.CONNECTED } ?: lista.first()
            urzadzenie = d
            stan = "zegarek " + d.friendlyName + ": " + k.getDeviceStatus(d)
            k.registerForDeviceEvents(d, ConnectIQ.IQDeviceEventListener { dev, status ->
                stan = "zegarek " + dev.friendlyName + ": " + status
            })
            k.registerForAppEvents(d, IQApp(ID_APLIKACJI), ConnectIQ.IQApplicationEventListener { _, _, wiadomosc, _ ->
                naWiadomosc(ctx, wiadomosc)
            })
        } catch (e: Exception) {
            stan = "błąd: " + e.javaClass.simpleName + " " + (e.message ?: "")
        }
    }

    private fun naWiadomosc(ctx: Context, dane: List<Any>?) {
        val pierwszy = dane?.firstOrNull() ?: return
        val tekst = (if (pierwszy is Map<*, *>) pierwszy["t"]?.toString() else pierwszy.toString())?.trim().orEmpty()
        if (tekst.isEmpty()) return
        Thread {
            val odp = try { ZegarekModul.przetworz(ctx, tekst) } catch (e: Exception) { "Nie udało się uzyskać odpowiedzi." }
            wyslij(ctx, odp)
        }.start()
    }

    /** Odsyła tekst na ekran aplikacji w zegarku; gdy się nie da, idzie zwykłe powiadomienie (lustrzane na zegarek). */
    fun wyslij(c: Context, tekst: String) {
        val ctx = c.applicationContext
        val k = ciq
        val d = urzadzenie
        if (k == null || d == null || !gotowy) { ZegarekModul.wyslij(ctx, tekst, true); return }
        try {
            val ladunek = HashMap<String, Any>()
            ladunek["t"] = tekst.take(500)
            k.sendMessage(d, IQApp(ID_APLIKACJI), ladunek, ConnectIQ.IQSendMessageListener { _, _, status ->
                if (status != ConnectIQ.IQMessageStatus.SUCCESS) ZegarekModul.wyslij(ctx, tekst, true)
            })
        } catch (e: Exception) {
            ZegarekModul.wyslij(ctx, tekst, true)
        }
    }
}
