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

    private val MARKI = Regex("\\b(?:volkswagen\\w*|vw\\w*|golf\\w*|passat\\w*|polo\\w*|tiguan\\w*|touran\\w*|caddy\\w*|troc\\w*|skoda\\w*|octavi\\w*|fabi\\w*|superb\\w*|kodiaq\\w*|kamiq\\w*|karoq\\w*|rapid\\w*|audi\\w*|bmw\\w*|mercedes\\w*|sprinter\\w*|opel\\w*|astr\\w*|corsa\\w*|corsy\\w*|insignia\\w*|mokka\\w*|zafir\\w*|ford\\w*|focus\\w*|fiest\\w*|kug\\w*|mondeo\\w*|transit\\w*|renault\\w*|clio\\w*|megane\\w*|captur\\w*|kadjar\\w*|scenic\\w*|trafic\\w*|master\\w*|peugeot\\w*|partner\\w*|boxer\\w*|citroen\\w*|berlingo\\w*|jumper\\w*|toyota\\w*|corolla\\w*|yaris\\w*|rav\\w*|auris\\w*|avensis\\w*|hilux\\w*|aygo\\w*|hyundai\\w*|tucson\\w*|kona\\w*|kia\\w*|sportage\\w*|ceed\\w*|sorento\\w*|picanto\\w*|fiat\\w*|seicento\\w*|cinquecento\\w*|panda\\w*|punto\\w*|tipo\\w*|ducato\\w*|doblo\\w*|qubo\\w*|fiorino\\w*|stilo\\w*|bravo\\w*|brava\\w*|multipla\\w*|dacia\\w*|duster\\w*|sandero\\w*|logan\\w*|lodgy\\w*|dokker\\w*|seat\\w*|leon\\w*|ibiza\\w*|ateca\\w*|arona\\w*|volvo\\w*|suzuki\\w*|swift\\w*|vitar\\w*|sx4\\w*|jimny\\w*|honda\\w*|civic\\w*|jazz\\w*|mazda\\w*|nissan\\w*|qashqai\\w*|juke\\w*|micra\\w*|mitsubishi\\w*|outlander\\w*|jeep\\w*|land\\w*|range\\w*|discovery\\w*|defender\\w*|mini\\w*|smart\\w*|alfa\\w*|giulietta\\w*|lancia\\w*|chevrolet\\w*|cruze\\w*|subaru\\w*|forester\\w*|porsche\\w*|cayenne\\w*|macan\\w*|tesla\\w*|lexus\\w*|saab\\w*|lada\\w*|niva\\w*|ssangyong\\w*|iveco\\w*|daily\\w*)\\b|\\b(?:a[1-8]|q[2-8]|x[1-6]|c[1-5]|i[1-4]0|xc[469]0|v[46]0|500|126|uno|208|308|2008|3008|508|cr-?v|x-trail|seri\\w* [1-8]|klas\\w* [abcesgv]|mx-?5)\\b")
    private val CO = Regex("\\b(olej\\w*|plyn\\w*|chlodnic\\w*|wspomagan\\w*|sprzegl\\w*|hamulc\\w*)\\b")
    private val CZASOWNIK = Regex("\\b(?:jaki|jakie|jaka|jakiego|jakim|dobierz|podaj|czym zalac|co wlac|co zalac|ile oleju|ile plynu|czym uzupelnic)\\b")

    private var oczekuje: String? = null
    private var oczekujeT = 0L
    private var rundy = 0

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
            "ZASADY: korzystaj z wyszukiwania (instrukcje producentów, katalogi producentów olejów). Nie wymyślaj i nie zgaduj. Gdy rocznik, silnik lub skrzynia zmieniają wynik, a pytanie ich nie podaje, zadaj JEDNO krótkie pytanie doprecyzowujące, w którym zapytasz naraz o wszystkie brakujące dane (pojemność i typ silnika, moc w KM, rocznik, paliwo, skrzynia, napęd), zamiast odpowiadać; pytanie zakończ znakiem zapytania. Gdy użytkownik już odpowiedział na takie pytanie, nie pytaj ponownie, tylko podaj wynik (przy braku danych podaj najczęstszą wersję i zaznacz to). " +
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
            val pyt = oczekuje
            if (pyt != null && System.currentTimeMillis() - oczekujeT < 10 * 60_000L && rundy < 3) {
                // odpowiedź na pytanie doprecyzowujące Jimiego (silnik, moc, rocznik)
                if (Regex("^(?:jimi )?(?:anuluj|nie|dosc|nic|zostaw)$").containsMatchIn(n)) { oczekuje = null; return@Polecenie "Dobrze, anulowałem." }
                val razem = pyt + "\nDoprecyzowanie użytkownika: " + d.reszta(0).ifEmpty { d.n }
                rundy++
                val w = zapytaj(c, razem)
                if (w.trimEnd().endsWith("?")) { oczekuje = razem; oczekujeT = System.currentTimeMillis() } else { oczekuje = null; rundy = 0 }
                return@Polecenie w
            }
            if (n.contains("vitar") || n.contains("moj")) return@Polecenie null   // własne auto Artura: instrukcja serwisowa (Podrecznik)
            if (!CZASOWNIK.containsMatchIn(n) || !CO.containsMatchIn(n) || !MARKI.containsMatchIn(n)) return@Polecenie null
            val tekst = d.reszta(0).ifEmpty { d.n }
            rundy = 0
            val w = zapytaj(c, tekst)
            if (w.trimEnd().endsWith("?")) { oczekuje = tekst; oczekujeT = System.currentTimeMillis() } else oczekuje = null
            w
        }
    )
}
