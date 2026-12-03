package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * „Pokaż zdjęcie konia”: szuka obrazu w Wikipedii i Wikimedia Commons (wolne licencje) i pokazuje go w czacie.
 * Podpis zawiera źródło, autora i licencję. © Artur Knez
 */
object ObrazModul : Modul {
    override val id = "obraz"
    override val nazwa = "Zdjęcia w czacie"
    override val ikona = "🖼"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf("pokaż zdjęcie konia", "pokaż obrazek Wieży Eiffla", "pokaż zdjęcie silnika Suzuki")

    class Wynik(val url: String, val plikStrony: String, val opis: String)

    /** Obraz do pokazania w czacie po odpowiedzi lokalnej (czyta MainActivity). */
    @Volatile var oczekujacy: Wynik? = null

    /** Ostatnio pokazane zdjęcie (zostaje po wyświetleniu) - do "wyślij obraz na telewizor". */
    @Volatile var ostatni: Wynik? = null

    private fun get(adres: String): String {
        val u = URL(adres).openConnection() as HttpURLConnection
        u.connectTimeout = 12000; u.readTimeout = 15000
        u.setRequestProperty("User-Agent", "Jimi/1.0 (asystent Artura Knez; Android)")
        return u.inputStream.bufferedReader().use { it.readText() }
    }

    /**
     * Czy tytuł znalezionej strony w ogóle pasuje do szukanego tematu? Zapytania bywają pisane bez polskich
     * znaków i w różnych formach (np. "zolwia" zamiast "żółw"), więc porównujemy pierwsze litery słów
     * (prosty "rdzeń") zamiast dokładnego dopasowania - ale gdy nic nie pasuje, lepiej powiedzieć
     * "nie znalazłem" niż pokazać przypadkowe, niepowiązane zdjęcie (np. kościół zamiast żółwia).
     */
    private fun pasuje(temat: String, tytul: String): Boolean {
        val slowaTematu = Tekst.norm(temat).split(" ").filter { it.length >= 3 }
        if (slowaTematu.isEmpty()) return true
        val slowaTytulu = Tekst.norm(tytul).split(" ").filter { it.length >= 3 }
        return slowaTematu.any { st -> slowaTytulu.any { ti -> ti.take(4) == st.take(4) } }
    }

    private fun szukaj(jezyk: String, temat: String): Pair<String, String>? {   // (url miniatury, nazwa pliku)
        val q = URLEncoder.encode(temat, "UTF-8")
        val j = JSONObject(get("https://$jezyk.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$q&gsrlimit=6&prop=pageimages&piprop=thumbnail|name&pithumbsize=1000&format=json&redirects=1"))
        val strony = j.optJSONObject("query")?.optJSONObject("pages") ?: return null
        var najl: JSONObject? = null; var idx = 99
        for (k in strony.keys()) {
            val s = strony.getJSONObject(k)
            if (s.optJSONObject("thumbnail") == null) continue
            if (!pasuje(temat, s.optString("title"))) continue
            val i = s.optInt("index", 50)
            if (i < idx) { idx = i; najl = s }
        }
        najl ?: return null
        return Pair(najl.getJSONObject("thumbnail").getString("source"), najl.optString("pageimage"))
    }

    private fun licencja(plik: String): String {
        if (plik.isEmpty()) return "Wikipedia"
        return try {
            val f = URLEncoder.encode("File:$plik", "UTF-8")
            val j = JSONObject(get("https://commons.wikimedia.org/w/api.php?action=query&titles=$f&prop=imageinfo&iiprop=extmetadata&format=json"))
            val st = j.getJSONObject("query").getJSONObject("pages"); val p = st.getJSONObject(st.keys().next())
            val m = p.getJSONArray("imageinfo").getJSONObject(0).getJSONObject("extmetadata")
            val lic = m.optJSONObject("LicenseShortName")?.optString("value") ?: ""
            val aut = (m.optJSONObject("Artist")?.optString("value") ?: "").replace(Regex("<[^>]*>"), "").trim().take(60)
            "Wikimedia Commons" + (if (aut.isNotEmpty()) ", autor: $aut" else "") + (if (lic.isNotEmpty()) ", licencja: $lic" else "")
        } catch (e: Exception) { "Wikimedia Commons" }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:pokaz|wyswietl|znajdz|wyszukaj|daj|wstaw) (?:mi )?(?:zdjecie|zdjecia|obraz|obrazek|fotke|fotografie|grafike|rysunek|foto) (?!z telefonu|z galerii|https?)(.{2,})$")) { _, d ->
            val temat = d.reszta(1).trim()
            val r = try { szukaj("pl", temat) ?: szukaj("en", temat) } catch (e: Exception) { null }
                ?: return@Polecenie "Nie znalazłem zdjęcia: $temat."
            val w = Wynik(r.first, r.second, temat + "\n" + licencja(r.second))
            oczekujacy = w
            ostatni = w
            "Oto: $temat."
        }
    )
}
