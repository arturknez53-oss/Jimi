package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent

/** Przepisy kulinarne: kuchnia polska, kuchnie świata, pory dnia, produkty główne, wyszukiwarka. */
object PrzepisyModul : Modul {
    override val id = "przepisy"
    override val nazwa = "Przepisy"
    override val ikona = "🍲"
    override val przyklady = listOf(
        "przepisy / otwórz przepisy",
        "przepis na bigos / przepis na carbonarę"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, PrzepisyActivity::class.java))
    }

    private fun start(c: Context, szukaj: String): String {
        val i = Intent(c, PrzepisyActivity::class.java)
        if (szukaj.isNotBlank()) i.putExtra("szukaj", szukaj)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return if (szukaj.isBlank()) "Otwieram przepisy." else "Szukam przepisu: $szukaj."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz |uruchom |otworz |pokaz )?(?:przepisy|przepisy kulinarne|ksiazka kucharska)$")) { c, _ -> start(c, "") },
        Polecenie(Regex("^(?:jimi )?(?:znajdz |pokaz |podaj |daj )?(?:mi )?przepis (?:na|z) (.+)$")) { c, d ->
            val t = d.reszta(1).ifBlank { d.grupa(1) }
            start(c, t)
        }
    )
}
