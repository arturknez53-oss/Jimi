package pl.artsoft.jimi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.provider.Settings
import android.telephony.SubscriptionManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Własny licznik danych komórkowych. Android nie pokazuje aplikacjom zużycia per karta SIM, więc co ok. 15 minut
 * dodajemy przyrost licznika danych komórkowych do karty, która jest wtedy domyślną kartą do internetu.
 */
object LicznikDanych {
    private const val JOB = 7301
    const val KANAL = "dane"

    private fun miesiac(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun idKarty(): Int = SubscriptionManager.getDefaultDataSubscriptionId()

    fun planuj(c: Context) {
        val js = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (js.getPendingJob(JOB) != null) return
        val info = JobInfo.Builder(JOB, ComponentName(c, LicznikJob::class.java))
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        js.schedule(info)
    }

    /** Dolicza przyrost od ostatniej próbki do bieżącej karty. Zwraca true, gdy próbka była sensowna. */
    @Synchronized
    fun probka(c: Context) {
        val teraz = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()
        if (teraz < 0) return
        val ostatnia = Ustawienia.pobierz(c, "dane_ostatnia").toLongOrNull()
        Ustawienia.zapisz(c, "dane_ostatnia", teraz.toString())
        if (ostatnia == null) return
        // po restarcie telefonu licznik systemu zaczyna od zera
        val przyrost = if (teraz >= ostatnia) teraz - ostatnia else teraz
        if (przyrost <= 0) return
        val klucz = "dane_" + miesiac() + "_" + idKarty()
        val suma = (Ustawienia.pobierz(c, klucz).toLongOrNull() ?: 0L) + przyrost
        Ustawienia.zapisz(c, klucz, suma.toString())
        sprawdzLimit(c)
    }

    fun uzyteMb(c: Context, idKarty: Int): Long =
        (Ustawienia.pobierz(c, "dane_" + miesiac() + "_" + idKarty).toLongOrNull() ?: 0L) / (1024 * 1024)

    private fun sprawdzLimit(c: Context) {
        val lebara = Ustawienia.pobierz(c, "dane_id_lebara").toIntOrNull() ?: return
        if (idKarty() != lebara) return
        val limit = Ustawienia.pobierz(c, "dane_limit_lebara_mb").toLongOrNull() ?: return
        if (limit <= 0) return
        val zostalo = limit - uzyteMb(c, lebara)
        val flaga = "dane_ostrzezono_" + miesiac()
        if (zostalo * 100 <= limit * 5 && Ustawienia.pobierz(c, flaga) != "tak") {
            Ustawienia.zapisz(c, flaga, "tak")
            powiadom(c, "Lebara: zostało około " + maxOf(zostalo, 0) + " MB (5%). Dotknij, żeby przełączyć na Plus.")
        }
    }

    private fun powiadom(c: Context, tekst: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Limit danych", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(
            c, 0, Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, KANAL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Jimi: limit danych")
            .setContentText(tekst)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(4412, n)
    }

    fun stan(c: Context): String {
        probka(c)
        val aktywna = idKarty()
        val lebara = Ustawienia.pobierz(c, "dane_id_lebara").toIntOrNull()
        val plus = Ustawienia.pobierz(c, "dane_id_plus").toIntOrNull()
        val sb = StringBuilder()
        val limit = Ustawienia.pobierz(c, "dane_limit_lebara_mb").toLongOrNull()
        if (lebara != null) {
            val u = uzyteMb(c, lebara)
            sb.append("Lebara: zużyto ").append(u).append(" MB")
            if (limit != null && limit > 0) sb.append(" z ").append(limit).append(" MB (zostało ").append(maxOf(limit - u, 0)).append(" MB)")
            sb.append(".\n")
        }
        if (plus != null) sb.append("Plus: zużyto ").append(uzyteMb(c, plus)).append(" MB.\n")
        if (lebara == null && plus == null) {
            sb.append("Karty jeszcze nie nazwane. Gdy internet idzie przez Lebarę, powiedz „to jest Lebara”, a gdy przez Plusa, „to jest Plus”.\n")
            sb.append("Na razie ta karta (nr ").append(aktywna).append("): ").append(uzyteMb(c, aktywna)).append(" MB w tym miesiącu.\n")
        } else {
            val nazwa = when (aktywna) {
                lebara -> "Lebara"
                plus -> "Plus"
                else -> "nieznana karta"
            }
            sb.append("Internet idzie teraz przez: ").append(nazwa).append(".")
        }
        return sb.toString().trim()
    }

    /** Próba przełączenia karty do internetu. Zwykła aplikacja nie ma do tego uprawnienia, więc ostatecznie otwiera ustawienia. */
    fun przelacz(c: Context, na: String): String {
        val id = Ustawienia.pobierz(c, "dane_id_" + na).toIntOrNull()
            ?: return "Nie znam jeszcze karty „" + na + "”. Powiedz „to jest " + na + "”, gdy internet idzie przez nią."
        try {
            val m = SubscriptionManager::class.java.getMethod("setDefaultDataSubId", Int::class.javaPrimitiveType)
            m.invoke(null, id)
            return "Przełączyłem internet na " + na + "."
        } catch (e: Exception) {
            // oczekiwane bez uprawnienia MODIFY_PHONE_STATE
        }
        val i = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Android nie pozwala aplikacji przełączyć karty sam. Otworzyłem ustawienia: wybierz „Menedżer kart SIM” i ustaw " + na + " dla danych mobilnych."
    }

    fun nazwijAktywna(c: Context, na: String): String {
        val id = idKarty()
        if (id < 0) return "Nie wiem, która karta jest teraz aktywna do internetu."
        Ustawienia.zapisz(c, "dane_id_" + na, id.toString())
        probka(c)
        return "Zapisane: karta nr $id to " + na + "."
    }

    fun ustawLimit(c: Context, mb: Long): String {
        Ustawienia.zapisz(c, "dane_limit_lebara_mb", mb.toString())
        Ustawienia.zapisz(c, "dane_ostrzezono_" + miesiac(), "nie")
        return "Limit Lebary: " + mb + " MB w miesiącu."
    }
}

class LicznikJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        try {
            LicznikDanych.probka(applicationContext)
        } catch (e: Exception) {
            // próbka jest pomocnicza
        }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
