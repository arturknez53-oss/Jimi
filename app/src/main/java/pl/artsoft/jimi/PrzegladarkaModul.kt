package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Wyświetlanie obrazów i plików PDF: „pokaż pdf”, „pokaż zdjęcie”, „otwórz plik”. © Artur Knez */
object PrzegladarkaModul : Modul {
    override val id = "przegladarka"
    override val nazwa = "Obrazy i PDF"
    override val ikona = "🖼"
    override val przyklady = listOf("pokaż pdf", "pokaż zdjęcie", "otwórz obraz", "pokaż dokument")

    override fun otworz(a: Activity) { a.startActivity(Intent(a, PrzegladarkaActivity::class.java)) }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:pokaz|otworz|wyswietl) (?:mi )?(?:pdf |plik pdf |plik |dokument |obraz |zdjecie )?(https? .+)$")) { c, d ->
            val u = d.reszta(1).trim()
            c.startActivity(Intent(c, PrzegladarkaActivity::class.java).setData(android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Otwieram w przeglądarce Jimiego."
        },
        Polecenie(Regex("^(?:jimi )?(?:pokaz|otworz|wyswietl|wlacz) (?:mi )?(?:plik pdf|pdf\\w*|obraz\\w*|zdjec\\w*|dokument\\w*|plik\\w*)$")) { c, _ ->
            c.startActivity(Intent(c, PrzegladarkaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Wybierz plik PDF lub obraz."
        }
    )
}
