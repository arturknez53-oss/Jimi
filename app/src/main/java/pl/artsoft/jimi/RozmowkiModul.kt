package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Rozmówki angielsko-łotewsko-polskie: słuchanie zdań, słuchanie ciągłe, quiz. Osobny element obok kursu angielskiego. */
object RozmowkiModul : Modul {
    override val id = "rozmowki"
    override val nazwa = "Rozmówki EN–LV–PL"
    override val ikona = "📖"
    override val przyklady = listOf(
        "otwórz rozmówki / rozmówki łotewskie",
        "w rozmówkach: dotknij zdanie, żeby je usłyszeć; ▶ Ciągłe czyta po kolei"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, RozmowkiActivity::class.java))
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |pokaz )?rozmowki(?: (?:lotewsk\\w*|angielsk\\w*|en lv|lv))?$")) { c, _ ->
            val i = Intent(c, RozmowkiActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Otwieram rozmówki."
        }
    )
}
