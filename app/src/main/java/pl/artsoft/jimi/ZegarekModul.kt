package pl.artsoft.jimi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * Powiadomienia Jimiego dla zegarka Garmin (Fenix). Zegarek lustrzanie pokazuje powiadomienia telefonu (aplikacja Garmin Connect),
 * więc Jimi wysyła zwykłe powiadomienie „Jimi” z krótką treścią. Opcja włącz/wyłącz i godziny w ustawieniach.
 * Powiadomienie ma przycisk „Odpowiedz”: tekst lub dyktowanie z zegarka wraca do Jimiego jako polecenie. © Artur Knez
 */
object ZegarekModul : Modul {
    override val id = "zegarek"
    override val nazwa = "Zegarek Garmin"
    override val ikona = "⌚"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf(
        "test zegarka",
        "wyślij na zegarek kup chleb",
        "włącz powiadomienia na zegarek",
        "wyłącz powiadomienia na zegarek"
    )

    const val KANAL = "jimi_zegarek"
    private const val KLUCZ_ODP = "odp_zegarek"

    fun wlaczone(c: Context) = Ustawienia.pobierz(c, "zegarek_on", "0") == "1"
    fun od(c: Context) = Ustawienia.pobierz(c, "zegarek_od", "7").toIntOrNull() ?: 7
    fun do_(c: Context) = Ustawienia.pobierz(c, "zegarek_do", "22").toIntOrNull() ?: 22

    fun wOknie(c: Context): Boolean {
        val g = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val a = od(c); val b = do_(c)
        return if (a == b) true else if (a < b) g in a until b else (g >= a || g < b)
    }

    /** Wysyła powiadomienie na zegarek. wymus = true pomija godziny (np. odpowiedź na polecenie z zegarka). */
    fun wyslij(c: Context, tekst: String, wymus: Boolean = false): Boolean {
        if (!wymus && (!wlaczone(c) || !wOknie(c))) return false
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Zegarek (Garmin)", NotificationManager.IMPORTANCE_HIGH))
        val otworz = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val ri = RemoteInput.Builder(KLUCZ_ODP).setLabel("Polecenie dla Jimiego").build()
        val pi = PendingIntent.getBroadcast(
            c, 7, Intent(c, ZegarekOdbiornik::class.java).setPackage(c.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val akcja = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_jimi_stat), "Odpowiedz", pi
        ).addRemoteInput(ri).build()
        val n = Notification.Builder(c, KANAL)
            .setSmallIcon(R.drawable.ic_jimi_stat)
            .setContentTitle("Jimi")
            .setContentText(tekst)
            .setStyle(Notification.BigTextStyle().bigText(tekst))
            .setContentIntent(otworz)
            .setAutoCancel(true)
            .addAction(akcja)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt() + 5000, n)
        return true
    }

    /** Wykonuje polecenie z zegarka tak, jakby je wpisać: moduły, a gdy nic nie pasuje, AI (krótka odpowiedź). */
    fun przetworz(app: Context, tekst: String): String {
        val odp = try { Moduly.sprobuj(app, tekst) } catch (e: Exception) { null } ?: run {
            val dost = Ustawienia.dostawcy(app)
            if (dost.isEmpty()) "Brak klucza API w ustawieniach."
            else Akcje.wyodrebnij(Ai.zapytaj(dost, listOf(Wiad("user", tekst + "\n(Odpowiedz maksymalnie dwoma krótkimi zdaniami, bez markdown: odpowiedź idzie na mały ekran zegarka.)"))).tekst).tekst.ifBlank { "Dobrze." }
        }
        return odp.take(400)
    }

    fun odczytajOdpowiedz(i: Intent): String? = RemoteInput.getResultsFromIntent(i)?.getCharSequence(KLUCZ_ODP)?.toString()

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz|wlaczaj|wysylaj) (?:powiadomienia|alerty|wiadomosci) (?:na|do) zegare\\w*(?: garmin)?$")) { c, _ ->
            Ustawienia.zapisz(c, "zegarek_on", "1")
            "Włączone. Jimi wysyła powiadomienia na zegarek od ${od(c)} do ${do_(c)}. W Garmin Connect zezwól na powiadomienia aplikacji Jimi."
        },
        Polecenie(Regex("^(?:jimi )?(?:wylacz|nie wysylaj) (?:powiadomienia|alerty|wiadomosci) (?:na|do) zegare\\w*(?: garmin)?$")) { c, _ ->
            Ustawienia.zapisz(c, "zegarek_on", "0"); "Wyłączone. Nic nie wyślę na zegarek."
        },
        Polecenie(Regex("^(?:jimi )?test zegarka$")) { c, _ ->
            if (wyslij(c, "Test: Jimi jest połączony z zegarkiem.", true)) "Wysłałem testowe powiadomienie. Sprawdź zegarek." else "Nie udało się wysłać."
        },
        Polecenie(Regex("^(?:jimi )?(?:wyslij|pokaz) (?:to )?(?:na|do) zegare\\w*(?: garmin)? (.+)$")) { c, d ->
            val t = d.reszta(1).trim()
            if (t.isEmpty()) "Co mam wysłać?" else { wyslij(c, t, true); "Wysłane na zegarek." }
        }
    )
}

/** Polecenie wpisane lub podyktowane na zegarku: Jimi odpowiada krótko powiadomieniem. */
class ZegarekOdbiornik : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val tekst = ZegarekModul.odczytajOdpowiedz(i)?.trim() ?: return
        if (tekst.isEmpty()) return
        val app = c.applicationContext
        val p = goAsync()
        Thread {
            try {
                ZegarekModul.wyslij(app, ZegarekModul.przetworz(app, tekst), true)
            } catch (e: Exception) {
                ZegarekModul.wyslij(app, "Nie udało się uzyskać odpowiedzi.", true)
            } finally { p.finish() }
        }.start()
    }
}
