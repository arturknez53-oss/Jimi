package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.Context

/** Dane przekazywane do obsługi polecenia: dopasowanie w tekście znormalizowanym i dostęp do oryginału. */
class Dane(
    val m: MatchResult,
    val n: String,
    private val oryg: String,
    private val mapa: IntArray
) {
    fun grupa(i: Int): String = m.groupValues.getOrElse(i) { "" }

    /** Tekst z oryginału (z polskimi znakami) od początku grupy [i] do końca wypowiedzi. */
    fun reszta(i: Int): String {
        val g = m.groups[i] ?: return ""
        if (g.value.isEmpty()) return ""
        val od = mapa[g.range.first]
        if (od >= oryg.length) return ""
        return oryg.substring(od).trim().trim('.', ',', '!', '?', ' ')
    }
}

/** Polecenie: wzorzec (na tekście znormalizowanym) i obsługa. Zwrócenie null = "to nie moje", szukaj dalej. */
class Polecenie(val wzorzec: Regex, val wykonaj: (Context, Dane) -> String?)

/** Moduł (program) Jimiego. Nowy program dodajesz jednym wpisem w [Moduly.wszystkie]. */
interface Modul {
    val id: String
    val nazwa: String
    val ikona: String
    val przyklady: List<String>
    val polecenia: List<Polecenie>

    /** Grupa na ekranie „Programy” (np. "Gry"). Pusta = osobny przycisk na liście. */
    val grupa: String get() = ""

    /** false = moduł działa tylko głosem lub w czacie albo jest w Ustawieniach, więc nie ma przycisku na ekranie „Programy”. */
    val naLiscieProgramow: Boolean get() = true

    /** Co się dzieje po dotknięciu modułu na ekranie „Programy”. Domyślnie lista poleceń. */
    fun otworz(a: Activity) {
        Moduly.pokazPrzyklady(a, this)
    }
}

object Moduly {

    /** Kolejność ma znaczenie: pierwsze trafienie wygrywa. */
    val wszystkie: List<Modul> = listOf(
        MuzykaModul,
        TelewizjaModul,
        RadioModul,
        DowcipyModul,
        NoweModul,
        GlosModul,
        AutostartModul,
        ZegarekModul,
        ObrazModul,
        YtModul,
        Mp3Modul,
        PobraneModul,
        PrzegladarkaModul,
        OdtwarzaczMediaModul,
        PlynyModul,
        NawigacjaModul,
        TlumaczModul,
        AngielskiModul,
        RozmowkiModul,
        BiblioteczkaModul,
        PrzepisyModul,
        DaneModul,
        CzasModul,
        WalutaModul,
        LebaraModul,
        TelewizorModul,
        PogodaModul,
        WiadomosciModul,
        SterowanieModul,
        WifiModul,
        TelefonModul,
        KalendarzModul,
        WiedzaProjektyModul,
        WiedzaModul,
        DiagnozaModul,
        ObdModul,
        GarminModul,
        WarcabyModul,
        OsadaModul,
        PasjansModul,
        SzachyModul,
        KrzyzowkaModul
    )

    /** Próbuje wykonać polecenie lokalnie (bez AI). Zwraca odpowiedź albo null, gdy nic nie pasuje. Wątek tła. */
    fun sprobuj(c: Context, tekst: String): String? {
        val nm = Tekst.normMap(tekst)
        if (nm.n.isEmpty()) return null
        for (modul in wszystkie) {
            for (p in modul.polecenia) {
                val r = p.wzorzec.find(nm.n) ?: continue
                val odp = try {
                    p.wykonaj(c, Dane(r, nm.n, tekst, nm.mapa))
                } catch (e: Exception) {
                    "Nie udało się (" + modul.nazwa + "): " + (e.message ?: "błąd")
                }
                if (odp != null) return odp
            }
        }
        return null
    }

    fun pokazPrzyklady(a: Activity, m: Modul) {
        AlertDialog.Builder(a)
            .setTitle(m.ikona + " " + m.nazwa)
            .setMessage("Polecenia głosowe i tekstowe:\n\n" + m.przyklady.joinToString("\n") { "• $it" })
            .setPositiveButton("OK", null)
            .show()
    }
}
