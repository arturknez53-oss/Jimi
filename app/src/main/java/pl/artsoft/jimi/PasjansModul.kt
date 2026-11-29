package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Gry: pasjans Klondike (port z CM5-Jimi). © Artur Knez */
object PasjansModul : Modul {
    override val id = "pasjans"
    override val grupa = "Gry"
    override val nazwa = "Pasjans"
    override val ikona = "🃏"
    override val przyklady = listOf(
        "zagraj w pasjansa / otwórz pasjans",
        "w grze: dotknij karty, potem miejsca docelowego; dotknij talii, by dobrać",
        "przyciski: Nowe, Cofnij, Podpowiedź, Na bazy, Dobór 1/3"
    )
    override fun otworz(a: Activity) { a.startActivity(Intent(a, PasjansActivity::class.java)) }
    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:zagraj|pograj|gramy|wlacz|uruchom|otworz|pokaz)\\b.*\\bpasjans\\w*|^(?:jimi )?pasjans\\w*$")) { c, _ ->
            c.startActivity(Intent(c, PasjansActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram pasjansa."
        }
    )
}
