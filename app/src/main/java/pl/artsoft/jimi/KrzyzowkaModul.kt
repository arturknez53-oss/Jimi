package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Gry: krzyzowka z opisami (port z CM5-Jimi). © Artur Knez */
object KrzyzowkaModul : Modul {
    override val id = "krzyzowka"
    override val grupa = "Gry"
    override val nazwa = "Krzyżówka"
    override val ikona = "🔤"
    override val przyklady = listOf(
        "zagraj w krzyżówkę / otwórz krzyżówkę",
        "w grze: dotknij pola, wpisz litery klawiaturą na ekranie; dotknij ponownie na skrzyżowaniu, by zmienić kierunek",
        "Więcej…: wybór krzyżówki (wielkość, kategoria, poziom), lista opisów, rozwiązanie"
    )
    override fun otworz(a: Activity) { a.startActivity(Intent(a, KrzyzowkaActivity::class.java)) }
    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:zagraj|pograj|gramy|wlacz|uruchom|otworz|pokaz|rozwiaz)\\b.*\\bkrzyzowk\\w*|^(?:jimi )?krzyzowk\\w*$")) { c, _ ->
            c.startActivity(Intent(c, KrzyzowkaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram krzyżówkę."
        }
    )
}
