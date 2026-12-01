package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Dobór olejów i płynów do aut popularnych w Europie: silnik, skrzynia, mosty i reduktory, chłodzenie, hamulce, wspomaganie, sprzęgło.
 * Dane szuka AI z wyszukiwaniem w internecie (Gemini pierwszy), bez zgadywania. Odpowiedzi zapamiętuje w telefonie. © Artur Knez
 */
object PlynyModul : Modul {
    override val id = "plyny"
    override val nazwa = "Oleje i płyny do aut"
    override val ikona = "🛢"
    override val przyklady = listOf(
        "jaki olej do Golfa 7 1.6 TDI 2015",
        "jaki płyn chłodniczy do Octavii III 1.4 TSI",
        "jaki olej do skrzyni biegów Toyota RAV4 2.0 2012",
        "jakie płyny do Dacii Duster 4x4 (silnik, skrzynia, most, reduktor)",
        "podaj płyn hamulcowy do Forda Focusa mk3"
    )

    private val MARKI = Regex("\\b(volkswagen|vw|golf|passat|polo|tiguan|touran|caddy|t-?roc|skoda|octavi\\w*|fabi\\w*|superb\\w*|kodiaq|kamiq|karoq|rapid|audi|a[1-8]|q[2-8]|bmw|seri\\w* [1-8]|x[1-6]|mercedes|klas\\w* [abcesgv]|sprinter|opel|astr\\w*|corsa|corsy|insignia|mokka|zafir\\w*|ford|focus\\w*|fiest\\w*|kug\\w*|mondeo|transit|renault|clio|megane|captur|kadjar|scenic|trafic|master|peugeot|2008|208|308|3008|508|partner|boxer|citroen|c[1-5]|berlingo|jumper|toyota|corolla|yaris|rav4?|auris|avensis|hilux|aygo|hyundai|tucson|i[1-4]0|kona|santa fe|kia|sportage|ceed|sorento|rio|picanto|fiat|panda|500|punto|tipo|ducato|doblo|dacia|duster|sandero|logan|lodgy|dokker|seat|leon|ibiza|ateca|arona|volvo|xc[469]0|v[46]0|suzuki|swift|vitara|sx4|jimny|honda|civic|cr-?v|jazz|mazda|nissan|qashqai|juke|micra|x-trail|mitsubishi|outlander|asx|jeep|land rover|range rover|discovery|defender|mini|smart|alfa romeo|giulietta|lancia|chevrolet|cruze|subaru|forester|porsche|cayenne|macan|tesla|lexus|infiniti|saab|lada|niva|ssangyong|iveco|daily)\\b")
    private val CO = Regex("\\b(olej\\w*|plyn\\w*|chlodnic\\w*|wspomagan\\w*|sprzegl\\w*|hamulc\\w*)\\b")
    private val CZASOWNIK = Regex("^(?:jimi )?(?:jaki|jakie|jaka|jakiego|jakim|dobierz|dobierz mi|podaj|czym zalac|co wlac|co zalac|ile oleju|ile plynu|czym uzupelnic)\\b")

    private fun plik(c: Context) = File(c.filesDir, "oleje_plyny.json")
    private fun cache(c: Context): JSONObject = try { JSONObject(plik(c).readText()) } catch (e: Exception) { JSONObject() }

    private fun zapytaj(c: Context, tekst: String): String {
        val klucz = Tekst.norm(tekst)
        val zapisane = cache(c).optString(klucz)
        if (zapisane.isNotEmpty()) return zapisane
        val dost = Ustawienia.dostawcy(c).sortedBy { if (it.typ == Dostawca.Typ.GEMINI) 0 else 1 }
        if (dost.isEmpty()) return "Do doboru płynów potrzebny jest klucz API (⚙)."
        val polecenie = "Dobierz oleje i płyny eksploatacyjne według pytania użytkownika: \"" + tekst + "\".\n" +
            "ZAKRES: jeśli pytanie dotyczy jednej pozycji, podaj tylko ją; jeśli ogólnie płynów lub nie wskazano pozycji, podaj wszystkie: olej silnikowy (lepkość, norma ACEA lub API, dopuszczenie producenta np. VW 504 00 lub MB 229.51, ilość z filtrem), " +
            "olej skrzyni biegów (manualna, automatyczna lub DSG: typ i norma, ilość), przekładnia rozdzielcza, most i dyferencjał, reduktor (jeśli auto ma napęd 4x4; norma np. API GL-5 i lepkość), " +
            "płyn chłodniczy (typ lub norma np. G12evo, mieszanie z wodą), płyn hamulcowy (DOT), płyn wspomagania kierownicy (ATF, CHF, Pentosin, albo informacja, że wspomaganie jest elektryczne i płynu nie ma), płyn układu sterowania sprzęgła (zwykle ten sam co hamulcowy, albo inny).\n" +
            "ZASADY: korzystaj z wyszukiwania (instrukcje producentów, katalogi producentów olejów). Nie wymyślaj i nie zgaduj. Gdy rocznik, silnik lub skrzynia zmieniają wynik, a pytanie ich nie podaje, zadaj JEDNO krótkie pytanie doprecyzowujące zamiast odpowiadać. " +
            "Przy pozycji, której nie jesteś pewien, napisz: do sprawdzenia w instrukcji obsługi. Odpowiedz po polsku, zwykłymi zdaniami, jedna krótka linia na pozycję, bez markdown i bez gwiazdek (odpowiedź jest czytana na głos). " +
            "Na końcu jedno zdanie z przypomnieniem, że dopuszczenie producenta jest na korku wlewu i w instrukcji auta."
        val o = Ai.zapytaj(dost, listOf(Wiad("user", polecenie)))
        val wynik = Akcje.wyodrebnij(o.tekst).tekst.trim()
        if (wynik.isEmpty()) return "Nie udało się dobrać. Spróbuj podać markę, model, rocznik i silnik."
        // zapamiętujemy tylko pełne odpowiedzi, nie pytania doprecyzowujące
        if (!wynik.trimEnd().endsWith("?")) try { val ca = cache(c); ca.put(klucz, wynik); plik(c).writeText(ca.toString()) } catch (e: Exception) { }
        return wynik
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wyczysc|zapomnij) (?:zapisane )?(?:oleje|plyny)$")) { c, _ ->
            try { plik(c).delete() } catch (e: Exception) { }
            "Wyczyściłem zapisane dobory olejów i płynów."
        },
        Polecenie(Regex("^.+$")) { c, d ->
            val n = d.n
            if (n.contains("vitar") || n.contains("moj")) return@Polecenie null   // własne auto Artura: instrukcja serwisowa (Podrecznik)
            if (!CZASOWNIK.containsMatchIn(n) || !CO.containsMatchIn(n) || !MARKI.containsMatchIn(n)) return@Polecenie null
            zapytaj(c, d.reszta(0).ifEmpty { d.n })
        }
    )
}
