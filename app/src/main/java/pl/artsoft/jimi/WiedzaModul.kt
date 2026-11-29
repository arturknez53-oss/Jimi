package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lokalna wiedza Jimiego: uczy się z polskiej Wikipedii i zapisuje hasła w telefonie (filesDir/wiedza.json).
 * Najpierw szuka u siebie (działa bez internetu), dopiero potem w Wikipedii i zapisuje wynik.
 */
object WiedzaModul : Modul {
    override val id = "wiedza"
    override val nazwa = "Wiedza (uczenie się)"
    override val ikona = "🧠"
    override val przyklady = listOf(
        "co to jest tomato / kto to był Kopernik",
        "co wiesz o Lublinie / opowiedz o Maasdijk",
        "naucz się o fotosyntezie",
        "czego się nauczyłeś",
        "zapomnij wiedzę o Lublinie"
    )

    private fun plik(c: Context) = File(c.filesDir, "wiedza.json")

    private fun wczytaj(c: Context): JSONObject =
        try { JSONObject(plik(c).readText()) } catch (e: Exception) { JSONObject() }

    private fun zapisz(c: Context, j: JSONObject) { plik(c).writeText(j.toString()) }

    private fun pobierz(adres: String): String {
        val u = URL(adres).openConnection() as HttpURLConnection
        u.connectTimeout = 8000
        u.readTimeout = 10000
        u.setRequestProperty("User-Agent", "Jimi-Android (Artur Knez)")
        return u.inputStream.bufferedReader().readText()
    }

    private fun zgodne(a: String, b: String): Boolean {
        val l = Math.min(a.length, b.length)
        if (l < 3) return a == b
        val need = Math.max(3, l - 2)
        var i = 0
        while (i < l && a[i] == b[i]) i++
        return i >= need
    }

    /** Czy wszystkie słowa hasła [haslo] występują (z odmianą) w zapytaniu [zapytanie]. */
    private fun pasuje(zapytanie: String, haslo: String): Boolean {
        val q = Tekst.slowa(zapytanie)
        val h = Tekst.slowa(haslo)
        return h.isNotEmpty() && h.all { x -> q.any { y -> zgodne(x, y) } }
    }

    private fun znajdzLokalnie(c: Context, zapytanie: String): JSONObject? {
        val j = wczytaj(c)
        var najlepsze: JSONObject? = null
        for (k in j.keys()) {
            val o = j.getJSONObject(k)
            if (pasuje(zapytanie, o.getString("tytul"))) {
                if (najlepsze == null || o.getString("tytul").length > najlepsze.getString("tytul").length) najlepsze = o
            }
        }
        return najlepsze
    }

    private fun skroc(t: String, max: Int = 450): String {
        if (t.length <= max) return t
        val k = t.lastIndexOf(". ", max)
        return if (k > 100) t.substring(0, k + 1) else t.substring(0, max).trimEnd() + "…"
    }

    /** Szuka w Wikipedii; [scisle] = tytuł musi pasować do zapytania (żeby nie podawać przypadkowych haseł). */
    private fun zWikipedii(c: Context, zapytanie: String, scisle: Boolean): JSONObject? {
        val szukaj = JSONObject(pobierz("https://pl.wikipedia.org/w/api.php?action=query&list=search&srsearch=" +
            URLEncoder.encode(zapytanie, "UTF-8") + "&srlimit=3&format=json"))
        val wyniki = szukaj.getJSONObject("query").getJSONArray("search")
        for (i in 0 until wyniki.length()) {
            val tytul = wyniki.getJSONObject(i).getString("title")
            if (scisle && !pasuje(zapytanie, tytul)) continue
            val s = JSONObject(pobierz("https://pl.wikipedia.org/api/rest_v1/page/summary/" +
                URLEncoder.encode(tytul.replace(' ', '_'), "UTF-8").replace("+", "%20")))
            if (s.optString("type") == "disambiguation") continue
            val tekst = s.optString("extract").trim()
            if (tekst.isEmpty()) continue
            val o = JSONObject()
            o.put("tytul", s.optString("title", tytul))
            o.put("tekst", tekst.take(1500))
            o.put("zrodlo", "pl.wikipedia.org")
            o.put("data", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            val j = wczytaj(c)
            j.put(Tekst.norm(o.getString("tytul")), o)
            zapisz(c, j)
            return o
        }
        return null
    }

    private fun odpowiedz(c: Context, zapytanie: String, uczSie: Boolean): String? {
        val lok = znajdzLokalnie(c, zapytanie)
        if (lok != null && !uczSie) return skroc(lok.getString("tekst"))
        return try {
            val o = zWikipedii(c, zapytanie, !uczSie)
            when {
                o != null && uczSie -> "Nauczyłem się: " + o.getString("tytul") + ". " + skroc(o.getString("tekst"), 250)
                o != null -> skroc(o.getString("tekst"))
                lok != null -> skroc(lok.getString("tekst"))
                uczSie -> "Nie znalazłem nic o: $zapytanie."
                else -> null
            }
        } catch (e: Exception) {
            if (lok != null) skroc(lok.getString("tekst"))
            else if (uczSie) "Nie mogę się teraz uczyć. Sprawdź internet." else null
        }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?naucz sie (?:o |czegos o )?(.+)$")) { c, d -> odpowiedz(c, d.reszta(1), true) },
        Polecenie(Regex("^(?:jimi )?(?:czego sie nauczyles|co juz wiesz|czego sie uczyles|pokaz swoja wiedze)$")) { c, _ ->
            val j = wczytaj(c)
            if (j.length() == 0) "Jeszcze niczego się nie nauczyłem. Powiedz: naucz się o Lublinie."
            else "Znam " + j.length() + " haseł: " + j.keys().asSequence().map { j.getJSONObject(it).getString("tytul") }.sorted().take(30).joinToString(", ") + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:zapomnij wiedze o|zapomnij haslo|usun z wiedzy|usun wiedze o) (.+)$")) { c, d ->
            val j = wczytaj(c)
            val q = d.reszta(1)
            val usun = j.keys().asSequence().filter { pasuje(q, j.getJSONObject(it).getString("tytul")) }.toList()
            if (usun.isEmpty()) "Nie mam wiedzy o: $q." else { usun.forEach { j.remove(it) }; zapisz(c, j); "Usunąłem z wiedzy: " + usun.size + " haseł." }
        },
        Polecenie(Regex("^(?:jimi )?(?:co to (?:jest|sa|znaczy)|kto to (?:jest|byl|byla)?|co wiesz o|opowiedz (?:mi )?o|powiedz (?:mi )?o|czym jest|kim byl|kim jest) (.+)$")) { c, d ->
            odpowiedz(c, d.reszta(1), false)
        }
    )
}
