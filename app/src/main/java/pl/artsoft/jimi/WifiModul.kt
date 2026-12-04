package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Lista sieci Wi-Fi w zasięgu i logowanie do nich. © Artur Knez */
object WifiModul : Modul {
    override val id = "wifi"
    override val nazwa = "Sieci Wi-Fi"
    override val ikona = "📶"
    override val przyklady = listOf("pokaż sieci wifi", "wifi", "połącz z wifi", "sieci wifi")

    override fun otworz(a: Activity) { a.startActivity(Intent(a, WifiActivity::class.java)) }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:pokaz |pokaz mi )?(?:dostepne )?sieci? wifi$|^wifi$|^(?:jimi )?polacz z (?:siec[iae] )?wifi$")) { c, _ ->
            c.startActivity(Intent(c, WifiActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Pokazuję dostępne sieci Wi-Fi."
        }
    )
}
