package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Odtwarzanie plików mp3 i filmów (także z adresu w internecie). © Artur Knez */
object OdtwarzaczMediaModul : Modul {
    override val id = "odtwarzaczmedia"
    override val nazwa = "Filmy i mp3"
    override val ikona = "🎬"
    override val przyklady = listOf("odtwórz mp3", "film z internetu", "odtwórz plik wideo")

    override fun otworz(a: Activity) { a.startActivity(Intent(a, OdtwarzaczMediaActivity::class.java)) }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:odtworz|pusc|wlacz|pokaz|otworz) (?:mi )?(?:plik |film |nagranie )?(?:mp3|mp4|wideo|video|film|filmik|plik audio|plik wideo|film z internetu|film z linku|plik z linku)(?: z internetu| z linku)?$")) { c, _ ->
            c.startActivity(Intent(c, OdtwarzaczMediaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Wybierz plik albo wklej adres filmu."
        }
    )
}
