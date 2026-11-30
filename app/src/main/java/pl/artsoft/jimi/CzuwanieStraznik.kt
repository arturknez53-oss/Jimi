package pl.artsoft.jimi

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Strażnik czuwania: co kilkanaście minut (także w Doze) sprawdza, czy usługa nasłuchu hasła „Jimi” żyje,
 * i wznawia ją, gdy system ją zabił. Gdy Android nie pozwala wznowić w tle, pokazuje powiadomienie do dotknięcia. © Artur Knez
 */
class CzuwanieStraznik : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        sprawdz(c)
    }

    companion object {
        private const val KANAL = "czuwanie_alert"
        private const val ID_POW = 78
        private const val CO_MS = 12 * 60_000L

        fun czas(): String = SimpleDateFormat("d.MM HH:mm", Locale("pl", "PL")).format(Date())

        private fun pi(c: Context): PendingIntent =
            PendingIntent.getBroadcast(c, 91, Intent(c, CzuwanieStraznik::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun zaplanuj(c: Context) {
            try {
                val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + CO_MS, pi(c))
            } catch (e: Exception) {
            }
        }

        fun anuluj(c: Context) {
            try {
                (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c))
            } catch (e: Exception) {
            }
        }

        /** Wołane przez alarm i po restarcie telefonu. */
        fun sprawdz(c: Context) {
            val app = c.applicationContext
            if (!Ustawienia.czuwanie(app)) return
            zaplanuj(app)
            if (NasluchUsluga.zyje || NasluchUsluga.appWidoczna) return
            if (app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            Ustawienia.zapisz(app, "czuw_wznowienia", ((Ustawienia.pobierz(app, "czuw_wznowienia", "0").toIntOrNull() ?: 0) + 1).toString())
            if (!NasluchUsluga.startZeStrazy(app)) powiadom(app)
        }

        fun powiadom(c: Context) {
            try {
                val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(KANAL, "Jimi przestał czuwać", NotificationManager.IMPORTANCE_DEFAULT))
                val otworz = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                val n = Notification.Builder(c, KANAL)
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentTitle("Jimi nie czuwa")
                    .setContentText("System zatrzymał nasłuch hasła. Dotknij, aby go wznowić.")
                    .setContentIntent(otworz)
                    .setAutoCancel(true)
                    .build()
                nm.notify(ID_POW, n)
                Ustawienia.zapisz(c, "czuw_ostatni_alert", czas())
            } catch (e: Exception) {
            }
        }
    }
}
