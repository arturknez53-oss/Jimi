package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Gry: warcaby polskie z komputerem (port z CM5-Jimi). © Artur Knez */
object WarcabyModul : Modul {
    override val id = "warcaby"
    override val grupa = "Gry"
    override val nazwa = "Warcaby"
    override val ikona = "⛀"
    override val przyklady = listOf(
        "zagraj w warcaby / otwórz warcaby",
        "w grze: dotknij swojej bierki, potem pola; bicie jest obowiązkowe",
        "poziomy: łatwy, średni, trudny; można grać białymi albo czarnymi"
    )
    override fun otworz(a: Activity) { a.startActivity(Intent(a, WarcabyActivity::class.java)) }
    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:zagraj|pograj|gramy|wlacz|uruchom|otworz|pokaz)\\b.*\\bwarcab\\w*|^(?:jimi )?warcaby$")) { c, _ ->
            c.startActivity(Intent(c, WarcabyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram warcaby."
        }
    )
}
