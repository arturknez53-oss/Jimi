package pl.artsoft.jimi

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Filmy z YouTube w czacie (oficjalny odtwarzacz osadzony). „Pokaż film z YouTube o koniach” albo „pokaż film” + wklejony link.
 * Adres szuka AI z wyszukiwaniem (Gemini), a każdy kandydat jest sprawdzany w YouTube (oEmbed), czy istnieje i można go osadzić. © Artur Knez
 */
object YtModul : Modul {
    override val id = "youtube"
    override val nazwa = "YouTube w czacie"
    override val ikona = "▶"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf("pokaż film z YouTube o remoncie silnika", "pokaż teledysk Perfect", "pokaż film https://youtu.be/…")

    class Film(val id: String, val tytul: String)
    @Volatile var oczekujacy: Film? = null

    private val ID = Regex("(?:youtube\\.com/(?:watch\\?[^\\s]*v=|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})")

    private fun get(adres: String): String {
        val u = URL(adres).openConnection() as HttpURLConnection
        u.connectTimeout = 10000; u.readTimeout = 12000
        u.setRequestProperty("User-Agent", "Jimi/1.0 (Android)")
        return u.inputStream.bufferedReader().use { it.readText() }
    }

    /** Tytuł filmu, gdy istnieje i można go osadzić; null w przeciwnym razie. */
    private fun sprawdz(id: String): String? = try {
        JSONObject(get("https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8"))).optString("title").ifEmpty { "Film" }
    } catch (e: Exception) { null }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:pokaz|wlacz|pusc|odtworz|wyswietl|znajdz) (?:mi )?(?:film|filmik|wideo|video|teledysk|klip|nagranie)(?: z youtube\\w*| na youtube\\w*| z yt)? (.{2,})$")) { c, d ->
            val reszta = d.reszta(1).trim()
            Postep.start("yt", "Szukam filmu na YouTube")
            try {
                val bezposredni = ID.find(reszta)?.groupValues?.get(1)
                val kandydaci = ArrayList<String>()
                if (bezposredni != null) kandydaci.add(bezposredni)
                else {
                    val dost = Ustawienia.dostawcy(c).sortedBy { if (it.typ == Dostawca.Typ.GEMINI) 0 else 1 }
                    if (dost.isEmpty()) return@Polecenie "Do szukania filmów potrzebny jest klucz API (⚙)."
                    val pol = "Znajdź na YouTube film pasujący do: \"$reszta\". Użyj wyszukiwania w internecie. Podaj do 3 prawdziwych adresów (pełne linki https://www.youtube.com/watch?v=...), po jednym w linii, bez opisów i bez komentarza. Nie wymyślaj adresów."
                    val tekst = Ai.zapytaj(dost, listOf(Wiad("user", pol))).tekst
                    ID.findAll(tekst).forEach { if (it.groupValues[1] !in kandydaci) kandydaci.add(it.groupValues[1]) }
                }
                for (k in kandydaci.take(4)) {
                    val t = sprawdz(k) ?: continue
                    oczekujacy = Film(k, t)
                    return@Polecenie "Oto film: $t"
                }
                "Nie znalazłem filmu, który da się odtworzyć w czacie: $reszta. Spróbuj wkleić link do filmu."
            } finally { Postep.koniec("yt") }
        }
    )
}
