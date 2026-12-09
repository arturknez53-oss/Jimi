package pl.artsoft.jimi

import android.content.Context
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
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

    /** Lista poleceń w menu zegarka, wiersz: „Etykieta|polecenie”. Pozycję „Mów” zegarek dodaje sam. */
    const val MENU_DOMYSLNE = "Stop|stop\nKtóra godzina|która jest godzina\nJaki dziś dzień|jaki jest dzisiaj dzień\nMinutnik 5 min|ustaw minutnik na 5 minut\nMinutnik 10 min|ustaw minutnik na 10 minut"

    private class Nagranie {
        val czesci = HashMap<Int, ByteArray>()
        var razem = -1            // ile kawałków ma całe nagranie (znane po sygnale końca)
        var ostatniCzesciowy = 0L // kiedy ostatnio wysłaliśmy rozpoznanie na żywo
        var zajety = false
        var koniec = false
        val start = System.currentTimeMillis()
        fun sklej(maks: Int): ByteArray? {
            var wynik = ByteArray(0)
            for (i in 0 until maks) wynik += (czesci[i] ?: return null)
            return wynik
        }
    }
    private val nagrania = HashMap<Long, Nagranie>()

    private var ciq: ConnectIQ? = null
    private var urzadzenie: IQDevice? = null
    @Volatile private var gotowy = false
    @Volatile var stan: String = "wyłączony"
    /** Ostatnie odebrane wiadomości z zegarka (do diagnostyki w Ustawieniach). */
    @Volatile var dziennik: String = "nic jeszcze nie odebrano"
    private var licznik = 0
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
            wyslijMenu(ctx)
        } catch (e: Exception) {
            stan = "błąd: " + e.javaClass.simpleName + " " + (e.message ?: "")
        }
    }

    private fun naWiadomosc(ctx: Context, dane: List<Any>?) {
        val pierwszy = dane?.firstOrNull()
        licznik++
        dziennik = (if (licznik > 1 && dziennik.length < 300) dziennik.substringBefore(" |") + " ; " else "") + "#" + licznik + " " + (if (pierwszy == null) "pusta" else pierwszy.javaClass.simpleName +
            (if (pierwszy is Map<*, *>) " klucze=" + pierwszy.keys.joinToString(",") + " d=" + (pierwszy["d"]?.javaClass?.simpleName ?: "-") else ""))
        if (pierwszy == null) return
        val mapa = pierwszy as? Map<*, *>
        if (mapa == null) {
            val t = pierwszy.toString().trim()
            if (t.isNotEmpty()) polecenie(ctx, t)
            return
        }
        when {
            mapa["c"]?.toString() == "menu" -> wyslijMenu(ctx)
            mapa["a"] != null -> naKawalekNagrania(ctx, mapa)
            mapa["t"] != null -> {
                val t = mapa["t"].toString().trim()
                if (t.isNotEmpty()) polecenie(ctx, t)
            }
        }
    }

    /** Polecenie z menu zegarka: wykonujemy jak wpisane, odpowiedź na ekran zegarka (i na głos z telefonu). */
    private fun polecenie(ctx: Context, tekst: String, zMowy: Boolean = false) {
        Thread {
            val odp = try { ZegarekModul.przetworz(ctx, tekst) } catch (e: Exception) { "Nie udało się uzyskać odpowiedzi." }
            wyslij(ctx, odp)
            if (czytajNaGlos(ctx)) try { ZegarekGlos.powiedz(ctx, odp) } catch (e: Exception) { }
        }.start()
    }

    fun czytajNaGlos(c: Context) = Ustawienia.pobierz(c, "zegarek_mow", "1") == "1"

    /** Odsyła zegarkowi listę poleceń ustawioną w Jimim. */
    fun wyslijMenu(c: Context) {
        val k = ciq
        val d = urzadzenie
        if (k == null || d == null || !gotowy) return
        val wiersze = ArrayList<String>()
        for (w in Ustawienia.pobierz(c, "zegarek_menu", MENU_DOMYSLNE).lines()) {
            val t = w.trim()
            if (t.isEmpty()) continue
            val i = t.indexOf('|')
            val et = (if (i > 0) t.substring(0, i) else t).trim().take(26)
            val pol = (if (i > 0) t.substring(i + 1) else t).trim()
            if (et.isNotEmpty() && pol.isNotEmpty()) wiersze.add("$et|$pol")
            if (wiersze.size >= 12) break
        }
        try {
            val ladunek = HashMap<String, Any>()
            ladunek["m"] = wiersze
            k.sendMessage(d, IQApp(ID_APLIKACJI), ladunek, ConnectIQ.IQSendMessageListener { _, _, _ -> })
        } catch (e: Exception) { }
    }

    /** Kawałki nagrania z zegarka: {"a": numer, "i": numer kawałka, "d": bajty Ogg/Opus} albo sygnał końca {"a", "i": ile kawałków, "e": 1}.
     *  Co ok. 5 s nagrywania odsyłamy zegarkowi rozpoznany do tej pory tekst („Słyszę: …”). */
    private fun naKawalekNagrania(ctx: Context, m: Map<*, *>) {
        val id = (m["a"] as? Number)?.toLong() ?: return
        val i = (m["i"] as? Number)?.toInt() ?: return
        if (i < 0 || i > 400) return
        val koniec = m["e"] != null
        val bajty = if (koniec) null else bajty(m["d"])
        if (!koniec && bajty == null) {
            dziennik += " | nie rozumiem pola d: " + (m["d"]?.javaClass?.name ?: "brak")
            return
        }
        var czesciowe: ByteArray? = null
        var pelne: ByteArray? = null
        var brak = false
        synchronized(nagrania) {
            val teraz = System.currentTimeMillis()
            nagrania.entries.removeAll { teraz - it.value.start > 90_000L }
            val nag = nagrania.getOrPut(id) { Nagranie().also { it.ostatniCzesciowy = teraz } }
            if (koniec) nag.razem = i else if (bajty != null) nag.czesci[i] = bajty
            if (nag.razem >= 0) {
                if (!nag.koniec) {
                    val s = nag.sklej(nag.razem)
                    if (s != null) { nag.koniec = true; pelne = s; nagrania.remove(id) }
                    else if (teraz - nag.start > 15_000L) { nag.koniec = true; nagrania.remove(id); brak = true }
                }
            } else if (!nag.zajety && teraz - nag.ostatniCzesciowy >= 5000L) {
                var n = 0
                while (nag.czesci.containsKey(n)) n++
                if (n > 0) {
                    czesciowe = nag.sklej(n)
                    nag.zajety = true
                    nag.ostatniCzesciowy = teraz
                }
            }
        }
        if (koniec) Thread {
            Thread.sleep(6000)
            val opis = synchronized(nagrania) {
                val n = nagrania[id]
                if (n != null && !n.koniec) {
                    nagrania.remove(id)
                    "doszło " + n.czesci.size + " z " + n.razem + " kawałków (numery: " + n.czesci.keys.sorted().joinToString(",") + ")"
                } else null
            }
            if (opis != null) {
                dziennik += " | " + opis
                wyslij(ctx, "Nagranie doszło niekompletne: " + opis + ".")
            }
        }.start()
        val cz = czesciowe
        if (cz != null) Thread {
            val t = try { rozpoznaj(ctx, cz) } catch (e: Exception) { null }
            val nag = synchronized(nagrania) { nagrania[id]?.also { it.zajety = false } }
            if (nag != null && !t.isNullOrBlank()) wyslij(ctx, "Słyszę: " + t.trim() + " …")
        }.start()
        if (brak) { wyslij(ctx, "Nagranie doszło niekompletne. Spróbuj jeszcze raz."); return }
        val pe = pelne ?: return
        Thread {
            val tekst = try { rozpoznaj(ctx, pe) } catch (e: Exception) { null }
            when {
                tekst == null -> wyslij(ctx, "Nie mogę rozpoznać mowy. Do mowy z zegarka potrzebny jest klucz Groq w Ustawieniach Jimiego i internet w telefonie.")
                tekst.isBlank() -> wyslij(ctx, "Nic nie usłyszałem. Spróbuj jeszcze raz, bliżej mikrofonu.")
                else -> {
                    wyslij(ctx, "Usłyszałem: " + tekst.trim() + "\n\nMyślę…")
                    val odp = try { ZegarekModul.przetworz(ctx, tekst.trim()) } catch (e: Exception) { "Nie udało się uzyskać odpowiedzi." }
                    wyslij(ctx, "Usłyszałem: " + tekst.trim() + "\n\n" + odp)
                    if (czytajNaGlos(ctx)) try { ZegarekGlos.powiedz(ctx, odp) } catch (e: Exception) { }
                }
            }
        }.start()
    }

    private fun bajty(o: Any?): ByteArray? = when (o) {
        is ByteArray -> o
        is String -> try { android.util.Base64.decode(o, android.util.Base64.DEFAULT) } catch (e: Exception) { null }
        is List<*> -> ByteArray(o.size) { (o[it] as Number).toByte() }
        is Array<*> -> ByteArray(o.size) { (o[it] as Number).toByte() }
        else -> null
    }

    /** Rozpoznawanie mowy w chmurze (Groq Whisper): nagranie Ogg/Opus z zegarka, język polski. Zwraca null przy braku klucza lub błędzie. */
    private fun rozpoznaj(c: Context, ogg: ByteArray): String? {
        val klucz = Ustawienia.pobierz(c, "klucz_groq")
        if (klucz.isBlank()) return null
        val granica = "----jimi" + System.currentTimeMillis()
        val pol = URL("https://api.groq.com/openai/v1/audio/transcriptions").openConnection() as HttpURLConnection
        try {
            pol.requestMethod = "POST"
            pol.doOutput = true
            pol.connectTimeout = 15000
            pol.readTimeout = 40000
            pol.setRequestProperty("Authorization", "Bearer $klucz")
            pol.setRequestProperty("Content-Type", "multipart/form-data; boundary=$granica")
            DataOutputStream(pol.outputStream).use { o ->
                fun pole(nazwa: String, wartosc: String) {
                    o.write(("--$granica\r\nContent-Disposition: form-data; name=\"$nazwa\"\r\n\r\n$wartosc\r\n").toByteArray())
                }
                pole("model", "whisper-large-v3-turbo")
                pole("language", "pl")
                pole("response_format", "text")
                pole("temperature", "0")
                o.write(("--$granica\r\nContent-Disposition: form-data; name=\"file\"; filename=\"mowa.ogg\"\r\nContent-Type: audio/ogg\r\n\r\n").toByteArray())
                o.write(ogg)
                o.write(("\r\n--$granica--\r\n").toByteArray())
            }
            if (pol.responseCode != 200) return null
            return pol.inputStream.bufferedReader().use { it.readText() }.trim()
        } finally {
            pol.disconnect()
        }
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
