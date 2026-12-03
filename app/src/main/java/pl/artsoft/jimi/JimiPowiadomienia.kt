package pl.artsoft.jimi

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Odczyt i czyszczenie powiadomień na polecenie („przeczytaj powiadomienia”). Nic nie jest zapisywane ani wysyłane. © Artur Knez */
class JimiPowiadomienia : NotificationListenerService() {

    override fun onListenerConnected() {
        inst = this
    }

    override fun onListenerDisconnected() {
        if (inst === this) inst = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        try {
            val n = s.notification ?: return
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            if (WiadomosciLog.rodzaj(s.packageName) == null) return
            val ex = n.extras
            val tytul = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val tekst = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
            WiadomosciLog.dodaj(applicationContext, s.packageName, tytul, tekst)
            if (WiadomosciLog.rodzaj(s.packageName) == "sms") sprawdzAlert(tytul, tekst)
        } catch (e: Exception) { }
    }

    /** SMS od wskazanego nadawcy (ustawienia: „Ważne SMS-y na głos”) - przeczytany od razu, bez pytania. */
    private var ostatniAlert = ""
    private var ostatniAlertCzas = 0L
    private fun sprawdzAlert(tytul: String, tekst: String) {
        val c = applicationContext
        if (Ustawienia.pobierz(c, "alert_sms_wl", "0") != "1") return
        val nadawca = Ustawienia.pobierz(c, "alert_sms_nadawca", "Lebara").trim()
        if (nadawca.isEmpty() || tytul.isBlank()) return
        if (!Tekst.norm(tytul).contains(Tekst.norm(nadawca))) return
        val klucz = tytul + "|" + tekst
        if (klucz == ostatniAlert && System.currentTimeMillis() - ostatniAlertCzas < 120_000L) return
        ostatniAlert = klucz; ostatniAlertCzas = System.currentTimeMillis()
        GlosAlert.powiedz(c, "Wiadomość od $tytul: " + tekst.ifBlank { "(bez treści)" })
    }

    class Wpis(val aplikacja: String, val tytul: String, val tekst: String, val pakiet: String = "")

    /** Bieżące powiadomienia (bez trwałych, bez grup zbiorczych i bez własnych). Najnowsze pierwsze. */
    fun lista(c: Context): List<Wpis> {
        val wynik = ArrayList<Wpis>()
        val sbns = try {
            activeNotifications
        } catch (e: Exception) {
            null
        } ?: return wynik
        val pm = c.packageManager
        for (s in sbns.sortedByDescending { it.postTime }) {
            val n = s.notification ?: continue
            if (s.packageName == c.packageName) continue
            if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            val ex = n.extras
            val tytul = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val tekst = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
            if (tytul.isBlank() && tekst.isBlank()) continue
            val app = try {
                pm.getApplicationLabel(pm.getApplicationInfo(s.packageName, 0)).toString()
            } catch (e: Exception) {
                s.packageName
            }
            wynik.add(Wpis(app, tytul, tekst, s.packageName))
        }
        return wynik
    }

    companion object {
        @Volatile
        var inst: JimiPowiadomienia? = null

        fun dziala(): Boolean = inst != null

        fun wlaczony(c: Context): Boolean {
            val v = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            val k = ComponentName(c, JimiPowiadomienia::class.java)
            return v.split(':').any { it.equals(k.flattenToString(), true) || it.equals(k.flattenToShortString(), true) }
        }
    }
}
