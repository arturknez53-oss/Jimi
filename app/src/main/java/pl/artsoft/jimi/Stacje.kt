package pl.artsoft.jimi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class Stacja(val nazwa: String, val url: String, val kraj: String, val wlasna: Boolean)

class WynikTestu(val ok: Boolean, val opis: String, val url: String, val nazwa: String)

/** Lista stacji: start z assets/stacje.json, potem kopia w prywatnej pamięci (można dodawać i usuwać). */
object Stacje {
    private const val PLIK = "stacje.json"
    private const val ZET_URL = "https://r.dcs.redcdn.pl/sc/o2/Eurozet/live/audio.livx?audio=5"

    @Synchronized
    fun lista(c: Context): List<Stacja> {
        val f = File(c.filesDir, PLIK)
        val tekst = if (f.exists()) f.readText() else c.assets.open(PLIK).bufferedReader().use { it.readText() }
        val a = JSONArray(tekst)
        val wynik = ArrayList<Stacja>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            var adres = o.getString("url")
            // stary adres Radia Zet już nie działa (także w zapisanej wcześniej liście)
            if (o.getString("nazwa") == "Radio Zet" && adres.contains("zet-net")) adres = ZET_URL
            wynik.add(Stacja(o.getString("nazwa"), adres, o.optString("kraj", "PL"), o.optBoolean("wlasna", false)))
        }
        return wynik
    }

    @Synchronized
    private fun zapisz(c: Context, l: List<Stacja>) {
        val a = JSONArray()
        for (s in l) {
            a.put(JSONObject().put("nazwa", s.nazwa).put("url", s.url).put("kraj", s.kraj).put("wlasna", s.wlasna))
        }
        File(c.filesDir, PLIK).writeText(a.toString(1))
    }

    fun dodaj(c: Context, nazwa: String, url: String, kraj: String) {
        val l = ArrayList(lista(c))
        l.add(Stacja(nazwa.trim(), url.trim(), kraj, true))
        zapisz(c, l)
    }

    fun usun(c: Context, s: Stacja) {
        val l = lista(c).filter { !(it.nazwa == s.nazwa && it.url == s.url) }
        zapisz(c, l)
    }

    /** Najlepsza stacja, której nazwa zawiera wszystkie podane słowa (znormalizowane). Przy remisie krótsza nazwa. */
    fun znajdz(c: Context, slowa: List<String>): Stacja? {
        if (slowa.isEmpty()) return null
        var najlepsza: Stacja? = null
        var dlugosc = Int.MAX_VALUE
        for (s in lista(c)) {
            val n = Tekst.norm(s.nazwa)
            if (slowa.all { n.contains(it) } && n.length < dlugosc) {
                najlepsza = s
                dlugosc = n.length
            }
        }
        return najlepsza
    }

    fun ostatnia(c: Context): Stacja? {
        val l = lista(c)
        val n = Ustawienia.pobierz(c, "radio_ostatnia", "")
        return l.firstOrNull { it.nazwa == n } ?: l.firstOrNull()
    }

    /** Sprawdza adres strumienia (wątek tła): przekierowania, typ, czy płyną dane. */
    fun testuj(adres: String, glebokosc: Int = 0): WynikTestu {
        var url = adres.trim()
        if (url.isEmpty()) return WynikTestu(false, "pusty adres", "", "")
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
        var nazwaIcy = ""
        try {
            for (krok in 0 until 6) {
                val p = URL(url).openConnection() as HttpURLConnection
                try {
                    p.instanceFollowRedirects = false
                    p.connectTimeout = 7000
                    p.readTimeout = 7000
                    p.setRequestProperty("Icy-MetaData", "1")
                    p.setRequestProperty("User-Agent", "Jimi/1.0 (Android)")
                    val kod = p.responseCode
                    if (kod in 300..399) {
                        val loc = p.getHeaderField("Location") ?: return WynikTestu(false, "przekierowanie bez adresu", url, "")
                        url = URL(URL(url), loc).toString()
                        continue
                    }
                    if (kod !in 200..299) return WynikTestu(false, "serwer odpowiedział HTTP $kod", url, "")
                    nazwaIcy = p.getHeaderField("icy-name") ?: ""
                    val typ = (p.contentType ?: "").lowercase()
                    val maPlaylisty = typ.contains("mpegurl") || typ.contains("scpls") || url.lowercase().let { it.endsWith(".pls") || it.endsWith(".m3u") }
                    if (maPlaylisty && glebokosc < 2) {
                        val tekst = p.inputStream.bufferedReader().use { it.readText().take(4000) }
                        val pierwszy = tekst.lines().map { it.trim() }.firstOrNull { it.startsWith("http") || it.startsWith("File1=http") }
                            ?: return WynikTestu(false, "pusta playlista", url, "")
                        return testuj(pierwszy.removePrefix("File1="), glebokosc + 1)
                    }
                    if (typ.contains("text/html")) return WynikTestu(false, "to strona www, nie strumień audio", url, "")
                    if (typ.contains("mpegurl") || url.lowercase().contains(".m3u8")) {
                        return WynikTestu(false, "strumień HLS (.m3u8) nie jest obsługiwany", url, "")
                    }
                    val bufor = ByteArray(2048)
                    var razem = 0
                    val start = System.currentTimeMillis()
                    p.inputStream.use { w ->
                        while (razem < 8000 && System.currentTimeMillis() - start < 6000) {
                            val n = w.read(bufor)
                            if (n < 0) break
                            razem += n
                        }
                    }
                    return if (razem >= 8000) WynikTestu(true, "działa (" + typ.ifBlank { "audio" } + ")", url, nazwaIcy)
                    else WynikTestu(false, "dane nie płyną (odebrano $razem B)", url, nazwaIcy)
                } finally {
                    p.disconnect()
                }
            }
            return WynikTestu(false, "za dużo przekierowań", url, "")
        } catch (e: Exception) {
            return WynikTestu(false, "błąd połączenia: " + (e.message ?: "sieć"), url, "")
        }
    }
}
