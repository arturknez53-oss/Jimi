package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Gry: szachy z komputerem (port z CM5-Jimi). © Artur Knez */
object SzachyModul : Modul {
    override val id = "szachy"
    override val grupa = "Gry"
    override val nazwa = "Szachy"
    override val ikona = "♞"
    override val przyklady = listOf(
        "zagraj w szachy / otwórz szachy",
        "w grze: dotknij bierki, potem pola; poziomy łatwy, średni, trudny; podpowiedź, cofnij, obróć planszę"
    )
    override fun otworz(a: Activity) { a.startActivity(Intent(a, SzachyActivity::class.java)) }
    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:zagraj|pograj|gramy|wlacz|uruchom|otworz|pokaz)\\b.*\\bszach\\w*|^(?:jimi )?szachy$")) { c, _ ->
            c.startActivity(Intent(c, SzachyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram szachy."
        }
    )
}
