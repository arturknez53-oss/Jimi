package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent

/** Garmin Connect: ekran z mapą trasy i statystykami oraz proste pytania głosowe. © Artur Knez */
object GarminModul : Modul {
    override val id = "garmin"
    override val nazwa = "Garmin"
    override val ikona = "⌚"
    override val przyklady = listOf(
        "otwórz Garmin (ostatnia aktywność z mapą trasy, statystyki z wykresem)",
        "jaki był mój ostatni trening / ostatni spacer",
        "ile mam kroków dzisiaj / wczoraj",
        "logowanie do Garmin Connect: w ekranie Garmin, przycisk Zaloguj (dane zostają tylko w telefonie)"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, GarminActivity::class.java))
    }

    private fun trzeba(c: Context): String? =
        if (GarminKlient.zalogowany(c)) null else "Najpierw zaloguj się do Garmin Connect w programie Garmin (Programy → Garmin → Zaloguj)."

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz|uruchom|otworz|pokaz)\\s+(?:mi\\s+)?garmin\\w*$")) { c, _ ->
            val i = Intent(c, GarminActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Otwieram Garmin."
        },
        Polecenie(Regex("\\b(?:ostatni|ostatnia|ostatnie|najnowsz\\w+)\\s+(?:moj\\s+|moja\\s+)?(?:trening\\w*|aktywnosc\\w*|spacer\\w*|marsz\\w*|przejazd\\w*|przejazdz\\w*|bieg\\w*)")) { c, _ ->
            trzeba(c)?.let { return@Polecenie it }
            val l = GarminKlient.aktywnosci(c, 60)
            if (l.isEmpty()) "Nie widzę aktywności z ostatnich dwóch miesięcy."
            else {
                val a = l[0]
                "Ostatnia aktywność: " + a.typPl() + (if (a.miejsce.isNotBlank()) ", " + a.miejsce else "") + ", " + a.start.take(16) +
                    ". Dystans " + Garmin.f1(a.km) + " km, czas " + Math.round(a.czasS / 60.0) + " min" +
                    (if (a.tetnoSr > 0) ", średnie tętno " + Math.round(a.tetnoSr) else "") + ", " + Math.round(a.kalorie) + " kcal."
            }
        },
        Polecenie(Regex("\\bile\\s+(?:mam\\s+|zrobilem\\s+|zrobilam\\s+)?krokow\\b(?:.*\\b(dzis\\w*|wczoraj\\w*))?")) { c, d ->
            trzeba(c)?.let { return@Polecenie it }
            val wczoraj = d.grupa(1).startsWith("wczoraj")
            val dzien = if (wczoraj) Garmin.dzienTemu(1) else Garmin.dzisiaj()
            val k = GarminKlient.kroki(c, dzien, dzien)[dzien]
            if (k == null) "Garmin nie ma jeszcze kroków z tego dnia (zsynchronizuj zegarek w aplikacji Garmin Connect)."
            else (if (wczoraj) "Wczoraj" else "Dzisiaj") + " masz " + Garmin.tys(k) + " kroków."
        }
    )
}
