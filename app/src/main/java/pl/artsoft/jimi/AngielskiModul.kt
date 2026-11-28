package pl.artsoft.jimi

import android.app.Activity
import android.content.Intent

/** Kurs angielskiego: fiszki z wymową i quizem wyboru (poziomy od najprostszego). */
object AngielskiModul : Modul {
    override val id = "angielski"
    override val nazwa = "Angielski"
    override val ikona = "🎓"
    override val przyklady = listOf(
        "kurs angielskiego / nauka angielskiego / lekcja angielskiego",
        "w kursie: dotknij dobrą odpowiedź, 🔊 odczytuje słowo po angielsku"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, AngielskiActivity::class.java))
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |zacznij )?(?:kurs|nauk\\w*|lekcj\\w*|cwiczen\\w*|quiz\\w*) (?:z )?(?:angielski\\w*|angielsk\\w*|angola)$")) { c, _ ->
            val i = Intent(c, AngielskiActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Zaczynamy lekcję angielskiego."
        }
    )
}
