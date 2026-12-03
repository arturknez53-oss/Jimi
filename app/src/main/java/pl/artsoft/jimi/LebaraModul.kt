package pl.artsoft.jimi

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pilnuje ważności karty Lebara. Na hasło "doładowałem Lebarę" Jimi liczy od dzisiejszej daty:
 * koniec danych komórkowych (miesiąc) i koniec ważności numeru (dwa miesiące), i ostrzega głosem
 * tydzień przed każdym z tych terminów, nawet bez logowania się na stronę Lebary. © Artur Knez
 */
object LebaraModul : Modul {
    override val id = "lebara"
    override val nazwa = "Karta Lebara"
    override val ikona = "📶"
    override val przyklady = listOf("doładowałem Lebarę")
    override val naLiscieProgramow = false

    private const val PREFS = "jimi_lebara"
    private val fmt = SimpleDateFormat("d.MM.yyyy", Locale("pl", "PL"))

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dodajMiesiace(od: Long, ile: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = od
        cal.add(Calendar.MONTH, ile)
        return cal.timeInMillis
    }

    private fun minusDni(czas: Long, dni: Int): Long = czas - dni * 24 * 60 * 60_000L

    private fun pi(c: Context, kod: Int): PendingIntent {
        val i = Intent(c, LebaraOdbiornik::class.java).putExtra("kod", kod)
        return PendingIntent.getBroadcast(c, 9400 + kod, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun zaplanuj(c: Context, kod: Int, czas: Long) {
        if (czas <= System.currentTimeMillis()) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pokaz = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(czas, pokaz), pi(c, kod))
    }

    private fun odwolajZaplanowane(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (kod in 1..2) am.cancel(pi(c, kod))
    }

    /** Wołane głosem: "doładowałem Lebarę". Liczy terminy od dziś i planuje oba ostrzeżenia. */
    fun doladowano(c: Context): String {
        val teraz = System.currentTimeMillis()
        val koniecDanych = dodajMiesiace(teraz, 1)
        val koniecNumeru = dodajMiesiace(teraz, 2)
        prefs(c).edit()
            .putLong("doladowano", teraz)
            .putLong("koniec_danych", koniecDanych)
            .putLong("koniec_numeru", koniecNumeru)
            .apply()
        odwolajZaplanowane(c)
        zaplanuj(c, 1, minusDni(koniecDanych, 7))
        zaplanuj(c, 2, minusDni(koniecNumeru, 7))
        return "Zapisałem doładowanie. Dane komórkowe aktywne do " + fmt.format(Date(koniecDanych)) +
            ", numer aktywny do " + fmt.format(Date(koniecNumeru)) + ". Przypomnę tydzień przed każdym z tych terminów."
    }

    /** Po restarcie telefonu alarmy systemowe znikają, więc trzeba je ustawić od nowa. */
    fun przywroc(c: Context) {
        val p = prefs(c)
        val koniecDanych = p.getLong("koniec_danych", 0L)
        val koniecNumeru = p.getLong("koniec_numeru", 0L)
        if (koniecDanych > 0) zaplanuj(c, 1, minusDni(koniecDanych, 7))
        if (koniecNumeru > 0) zaplanuj(c, 2, minusDni(koniecNumeru, 7))
    }

    /** Wołane przez alarm: mówi ostrzeżenie na głos i pokazuje powiadomienie. */
    fun ostrzezenie(c: Context, kod: Int) {
        val tekst = when (kod) {
            1 -> "Za tydzień skończą się dane komórkowe w Lebarze. Warto doładować kartę."
            2 -> "Za tydzień wygaśnie numer w Lebarze, jeśli nie doładujesz karty. Zrób to jak najszybciej."
            else -> return
        }
        GlosAlert.powiedz(c, tekst)
        Pamiec.pokazPowiadomienie(c, 9400 + kod, tekst)
    }

    /** Status na pytanie np. "do kiedy mam dane w Lebarze". Null, jeśli nic jeszcze nie zapisano. */
    fun status(c: Context): String? {
        val p = prefs(c)
        val koniecDanych = p.getLong("koniec_danych", 0L)
        val koniecNumeru = p.getLong("koniec_numeru", 0L)
        if (koniecDanych == 0L) return null
        return "Dane komórkowe w Lebarze aktywne do " + fmt.format(Date(koniecDanych)) +
            ", numer aktywny do " + fmt.format(Date(koniecNumeru)) + "."
    }

    private val WZORZEC_DOLADOWANO = Regex("doladowal\\w* (?:konto )?lebar\\w*|doladowanie lebar\\w*|lebar\\w* doladowan\\w*")
    private val WZORZEC_STATUS = Regex("(?:do kiedy|ile).*lebar\\w*|lebar\\w*.*(?:do kiedy|wazn\\w*|ile zostalo)")

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(WZORZEC_DOLADOWANO) { c, _ -> doladowano(c) },
        Polecenie(WZORZEC_STATUS) { c, _ -> status(c) ?: "Nie wiem jeszcze, kiedy ostatnio doładowałeś Lebarę. Powiedz: doładowałem Lebarę, gdy to zrobisz." }
    )
}

class LebaraOdbiornik : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        LebaraModul.ostrzezenie(c, i.getIntExtra("kod", 0))
    }
}
