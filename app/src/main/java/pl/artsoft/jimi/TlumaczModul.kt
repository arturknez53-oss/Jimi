package pl.artsoft.jimi

import android.content.Context
import java.util.Locale

/** Tłumacz: tłumaczy przez AI (to samo połączenie co czat) i czyta wynik w języku docelowym. */
object TlumaczModul : Modul {
    override val id = "tlumacz"
    override val nazwa = "Tłumacz"
    override val ikona = "🌍"
    override val przyklady = listOf(
        "przetłumacz na angielski dzień dobry, poproszę kawę",
        "jak powiedzieć gdzie jest dworzec po niemiecku",
        "przetłumacz na holenderski chciałbym zapłacić kartą",
        "języki: angielski, niemiecki, holenderski, łotewski, francuski, hiszpański, włoski, rosyjski, ukraiński, czeski"
    )

    private class Jezyk(val rdzen: String, val nazwa: String, val kod: String)

    private val jezyki = listOf(
        Jezyk("angiel", "angielski", "en-GB"),
        Jezyk("niemie", "niemiecki", "de-DE"),
        Jezyk("holend", "holenderski", "nl-NL"),
        Jezyk("niderl", "holenderski", "nl-NL"),
        Jezyk("lotew", "łotewski", "lv-LV"),
        Jezyk("francu", "francuski", "fr-FR"),
        Jezyk("hiszpa", "hiszpański", "es-ES"),
        Jezyk("wlosk", "włoski", "it-IT"),
        Jezyk("rosyjs", "rosyjski", "ru-RU"),
        Jezyk("ukrain", "ukraiński", "uk-UA"),
        Jezyk("czesk", "czeski", "cs-CZ")
    )

    private fun znajdz(slowo: String): Jezyk? = jezyki.firstOrNull { slowo.startsWith(it.rdzen) }

    private fun tlumacz(c: Context, tekst: String, j: Jezyk): String {
        val dostawcy = Ustawienia.dostawcy(c)
        if (dostawcy.isEmpty()) return "Do tłumaczenia potrzebny jest klucz API (⚙)."
        val polecenie = "Przetłumacz na język " + j.nazwa + " ten tekst i odpowiedz wyłącznie tłumaczeniem, " +
            "bez komentarza, bez cudzysłowów i bez znaczników: " + tekst
        val o = Ai.zapytaj(dostawcy, listOf(Wiad("user", polecenie)))
        val wynik = Akcje.wyodrebnij(o.tekst).tekst.trim().trim('"', '„', '”')
        if (wynik.isEmpty()) return "Nie udało się przetłumaczyć."
        Mowa.powiedz(c, wynik, Locale.forLanguageTag(j.kod))
        return j.nazwa.replaceFirstChar { it.uppercase() } + ": " + wynik
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:przetlumacz|przeloz)\\s+(?:mi\\s+)?(?:na|po)\\s+([a-z]+)\\s+(.+)$")) { c, d ->
            val j = znajdz(d.grupa(1)) ?: return@Polecenie null
            val tekst = d.reszta(2)
            if (tekst.isEmpty()) "Co mam przetłumaczyć?" else tlumacz(c, tekst, j)
        },
        Polecenie(Regex("^(?:jimi )?jak (?:sie )?(?:powiedziec|mowi|napisac|bedzie)\\s+(.+)\\s+po\\s+([a-z]+)$")) { c, d ->
            val j = znajdz(d.grupa(2)) ?: return@Polecenie null
            val tekst = d.reszta(1).replace(Regex("\\s+po\\s+\\S+$", RegexOption.IGNORE_CASE), "").trim()
            if (tekst.isEmpty()) "Co mam przetłumaczyć?" else tlumacz(c, tekst, j)
        }
    )
}
