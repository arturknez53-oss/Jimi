package pl.artsoft.jimi

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/** Diagnostyka: czy system może uśpić Jimiego w tle (Doze, ograniczenia baterii, kubełki, Samsung „głęboko uśpione aplikacje”). © Artur Knez */
object Uspienie {

    class Wynik(val tekst: String, val ryzyko: Boolean)

    fun sprawdz(c: Context): List<Wynik> {
        val w = ArrayList<Wynik>()
        val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

        val bezOptymalizacji = pm.isIgnoringBatteryOptimizations(c.packageName)
        w.add(Wynik(if (bezOptymalizacji) "Optymalizacja baterii: wyłączona dla Jimiego (dobrze)" else "Optymalizacja baterii: WŁĄCZONA, system może ograniczać Jimiego w tle", !bezOptymalizacji))

        if (Build.VERSION.SDK_INT >= 28) {
            val ogr = am.isBackgroundRestricted
            w.add(Wynik(if (ogr) "Praca w tle: OGRANICZONA przez użytkownika albo system" else "Praca w tle: dozwolona", ogr))
            try {
                val b = (c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager).appStandbyBucket
                val nazwa = when {
                    b <= 10 -> "aktywna"
                    b <= 20 -> "używana często (zestaw roboczy)"
                    b <= 30 -> "używana rzadko-częściej"
                    b <= 40 -> "rzadko używana (ograniczone zadania i alarmy)"
                    b <= 45 -> "ograniczona (najsilniejsze ograniczenia)"
                    else -> "nieznana ($b)"
                }
                w.add(Wynik("Kubełek aplikacji Androida: $nazwa", b >= 40))
            } catch (e: Exception) {
            }
        }

        w.add(Wynik(if (pm.isPowerSaveMode) "Oszczędzanie energii: WŁĄCZONE (ogranicza pracę w tle)" else "Oszczędzanie energii: wyłączone", pm.isPowerSaveMode))
        w.add(Wynik(if (pm.isDeviceIdleMode) "Doze (głęboki sen telefonu): telefon teraz w Doze" else "Doze: telefon teraz nie śpi", false))

        @Suppress("DEPRECATION")
        val usluga = try {
            am.getRunningServices(100).any { it.service.className == NasluchUsluga::class.java.name }
        } catch (e: Exception) {
            false
        }
        w.add(Wynik(if (usluga) "Czuwanie: działa (usługa pierwszoplanowa, system rzadko ją usypia)" else "Czuwanie: nie działa teraz", false))

        val zab = Ustawienia.pobierz(c, "czuw_zabita_ile", "0").toIntOrNull() ?: 0
        if (zab > 0) w.add(Wynik("System zabił usługę czuwania $zab razy (ostatnio " + Ustawienia.pobierz(c, "czuw_zabita", "?") + ")", true))
        val wzn = Ustawienia.pobierz(c, "czuw_wznowienia", "0")
        if (wzn != "0") w.add(Wynik("Strażnik wznawiał czuwanie $wzn razy", false))
        val rea = Ustawienia.pobierz(c, "czuw_reanimacji", "0")
        if (rea != "0") w.add(Wynik("Pętla nasłuchu stawała i była odtwarzana $rea razy", true))
        val blad = Ustawienia.pobierz(c, "czuw_blad_startu", "")
        if (blad.isNotBlank()) w.add(Wynik("Ostatni odmowny start czuwania w tle: $blad (Android nie pozwolił)", true))
        val alert = Ustawienia.pobierz(c, "czuw_ostatni_alert", "")
        if (alert.isNotBlank()) w.add(Wynik("Ostatnie powiadomienie „Jimi nie czuwa”: $alert", true))
        w.add(Wynik("Blokada procesora w czuwaniu: " + (if (Ustawienia.pobierz(c, "czuw_wakelock", "1") == "1") "włączona" else "wyłączona"), false))

        if (Build.VERSION.SDK_INT >= 31) {
            val ok = (c.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms()
            w.add(Wynik(if (ok) "Dokładne alarmy: dozwolone" else "Dokładne alarmy: niedozwolone", !ok))
        }
        return w
    }

    fun raport(c: Context): String {
        val l = sprawdz(c)
        val ryzyka = l.count { it.ryzyko }
        val sb = StringBuilder()
        sb.append(if (ryzyka == 0) "Nic nie wskazuje, że Jimi jest uśpiony." else "Znalazłem $ryzyka rzecz(y), które mogą usypiać Jimiego.")
        sb.append("\n\n")
        for (x in l) sb.append(if (x.ryzyko) "⚠ " else "✅ ").append(x.tekst).append("\n")
        sb.append("\nSamsung ma jeszcze własną listę „Głęboko uśpione aplikacje” (Ustawienia → Bateria → Limity użycia w tle). Aplikacja nie może jej odczytać, więc sprawdź tam ręcznie, czy Jimi jej nie ma. Jimi nie może sam się z niej usunąć.")
        return sb.toString()
    }
}
