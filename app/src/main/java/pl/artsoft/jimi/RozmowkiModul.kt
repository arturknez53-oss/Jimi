package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Rozmówki angielsko-łotewsko-polskie: słuchanie zdań, słuchanie ciągłe, quiz. Osobny element obok kursu angielskiego. */
object RozmowkiModul : Modul {
    override val id = "rozmowki"
    override val nazwa = "Rozmówki EN–LV–PL (program z repozytorium, bez zmian)"
    override val ikona = "📖"
    override val przyklady = listOf(
        "otwórz rozmówki / rozmówki łotewskie",
        "w rozmówkach: dotknij zdanie, żeby je usłyszeć; ▶ Ciągłe czyta po kolei"
    )

    override fun otworz(a: Activity) {
        val i = Intent(a, pl.artsoft.rozmowki.MainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(i)
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |pokaz )?rozmowki(?: (?:lotewsk\\w*|angielsk\\w*|en lv|lv))?$")) { c, _ ->
            val i = Intent(c, pl.artsoft.rozmowki.MainActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Otwieram rozmówki."
        }
    )
}
