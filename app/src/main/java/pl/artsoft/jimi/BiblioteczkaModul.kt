package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Biblioteczka: książki (Wolne Lektury, własne pliki, czytanie na głos) i filmy z telefonu. */
object BiblioteczkaModul : Modul {
    override val id = "biblioteczka"
    override val nazwa = "Biblioteczka"
    override val ikona = "📚"
    override val przyklady = listOf(
        "otwórz biblioteczkę / pokaż książki / pokaż filmy",
        "w biblioteczce: pobierz lekturę, czytaj na głos, dodaj książkę z pliku"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, BiblioteczkaActivity::class.java))
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |pokaz )?(?:biblioteczk\\w*|ksiazki|moje ksiazki|filmy|moje filmy|e ?booki)$")) { c, d ->
            val i = Intent(c, BiblioteczkaActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Otwieram biblioteczkę."
        }
    )
}
