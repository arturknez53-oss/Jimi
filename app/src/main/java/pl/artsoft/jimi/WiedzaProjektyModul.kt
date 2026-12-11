package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Baza wiedzy: Projekty. Odpowiada z lokalnych wpisów o Jimim, nawigacji, serwerze map, OBD i Misiu (bez internetu).
 * Stoi przed modułem „Wiedza (uczenie się)”, żeby pytania o nasze projekty nie szły do Wikipedii. © Artur Knez
 */
object WiedzaProjektyModul : Modul {
    override val id = "wiedza_projekty"
    override val nazwa = "Baza wiedzy: Projekty"
    override val ikona = "📘"
    override val przyklady = listOf(
        "otwórz bazę wiedzy o projektach",
        "w projektach: do czego jest Valhalla",
        "do czego służy Vosk w naszym projekcie",
        "z bazy projektów: jak powstaje graf tras"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, WiedzaProjektyActivity::class.java))
    }

    private fun otworzZTla(c: Context): String {
        val i = Intent(c, WiedzaProjektyActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Otwieram bazę wiedzy o projektach."
    }

    private fun odpowiedz(c: Context, pytanie: String): String {
        val w = WiedzaProjektyBaza.szukaj(c, pytanie, 1)
        if (w.isEmpty()) return "Nie mam tego w bazie wiedzy o projektach."
        return w[0].tytul + ". " + WiedzaProjektyBaza.krotka(w[0])
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |pokaz )?(?:baz\\w* wiedzy o projekt\\w*|baz\\w* projekt\\w*|wiedz\\w* o projekt\\w*)$")) { c, _ ->
            otworzZTla(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:w projektach|w bazie (?:wiedzy )?(?:o )?projekt\\w*|z bazy (?:wiedzy )?(?:o )?projekt\\w*)\\s+(.+)$")) { c, d ->
            odpowiedz(c, d.reszta(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:do czego|po co) (?:jest|sluzy|sa|sluza) (.+) w (?:naszym |moim |naszych |moich )?projekt\\w*$")) { c, d ->
            val o = WiedzaProjektyBaza.szukaj(c, d.grupa(1), 1)
            if (o.isEmpty()) null else o[0].tytul + ". " + WiedzaProjektyBaza.krotka(o[0])
        }
    )
}
