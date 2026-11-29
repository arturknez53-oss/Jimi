package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Gry: Osada - strategia czasu rzeczywistego (zwarta wersja CM5-Jimi). © Artur Knez */
object OsadaModul : Modul {
    override val id = "osada"
    override val grupa = "Gry"
    override val nazwa = "Osada"
    override val ikona = "🏰"
    override val przyklady = listOf(
        "zagraj w osadę / otwórz osadę",
        "zbieraj surowce, buduj, szkol wojsko i zniszcz budynki komputera",
        "dotknij jednostki, potem miejsca: ruch, zbieranie, atak"
    )
    override fun otworz(a: Activity) { a.startActivity(Intent(a, OsadaActivity::class.java)) }
    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:zagraj|pograj|gramy|wlacz|uruchom|otworz|pokaz)\\b.*\\bosad\\w*|^(?:jimi )?osada$")) { c, _ ->
            c.startActivity(Intent(c, OsadaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram osadę."
        }
    )
}
