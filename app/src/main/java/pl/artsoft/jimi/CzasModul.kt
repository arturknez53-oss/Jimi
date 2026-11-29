package pl.artsoft.jimi

import java.util.Calendar

/** Godzina i data (lokalnie, bez internetu). */
object CzasModul : Modul {
    override val id = "czas"
    override val nazwa = "Godzina i data"
    override val ikona = "🕒"
    override val przyklady = listOf(
        "która godzina",
        "jaka jest data / jaki dziś dzień / którego dzisiaj mamy"
    )

    private val dni = listOf("niedziela", "poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota")
    private val miesiace = listOf("stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca", "sierpnia", "września", "października", "listopada", "grudnia")

    fun dataTekst(c: Calendar = Calendar.getInstance()): String =
        dni[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + miesiace[c.get(Calendar.MONTH)] + " " + c.get(Calendar.YEAR)

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:ktora (?:jest )?godzina|jaka (?:jest )?godzina|ktora teraz|jaki jest czas|ktora)$")) { _, _ ->
            val c = Calendar.getInstance()
            "Jest " + c.get(Calendar.HOUR_OF_DAY) + ":" + String.format("%02d", c.get(Calendar.MINUTE)) + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?(?:dzis )?data|jaki (?:jest )?dzis dzien|jaki mamy dzis dzien|co dzis za dzien|ktorego dzisiaj mamy|ktorego mamy|jaki dzis dzien tygodnia|jaki dzien tygodnia)$")) { _, _ ->
            "Dziś jest " + dataTekst() + "."
        }
    )
}
