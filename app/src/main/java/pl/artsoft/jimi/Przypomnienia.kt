package pl.artsoft.jimi

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Przyp(val id: Int, val czas: Long, val tekst: String)

/** Przypomnienia o wybranej porze: budzik systemowy (bez zgody na dokładne alarmy) i powiadomienie. */
object Przypomnienia {
    private const val PLIK = "przypomnienia.json"
    const val KANAL = "przypomnienia"

    private fun plik(c: Context) = File(c.filesDir, PLIK)

    @Synchronized
    fun lista(c: Context): List<Przyp> {
        val f = plik(c)
        if (!f.exists()) return emptyList()
        val a = JSONArray(f.readText())
        val w = ArrayList<Przyp>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            w.add(Przyp(o.getInt("id"), o.getLong("czas"), o.getString("tekst")))
        }
        return w.sortedBy { it.czas }
    }

    @Synchronized
    private fun zapisz(c: Context, l: List<Przyp>) {
        val a = JSONArray()
        for (p in l) a.put(JSONObject().put("id", p.id).put("czas", p.czas).put("tekst", p.tekst))
        plik(c).writeText(a.toString())
    }

    fun opis(czas: Long): String =
        SimpleDateFormat("EEEE d.MM 'o' HH:mm", Locale("pl", "PL")).format(Date(czas))

    fun dodaj(c: Context, czas: Long, tekst: String): Przyp {
        val p = Przyp((System.currentTimeMillis() % 1_000_000_000L).toInt(), czas, tekst.ifBlank { "Przypomnienie" })
        val l = ArrayList(lista(c))
        l.add(p)
        zapisz(c, l)
        zaplanuj(c, p)
        return p
    }

    fun usunId(c: Context, id: Int) {
        zapisz(c, lista(c).filter { it.id != id })
    }

    fun usunWszystkie(c: Context): Int {
        val l = lista(c)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (p in l) am.cancel(pending(c, p))
        zapisz(c, emptyList())
        return l.size
    }

    private fun pending(c: Context, p: Przyp): PendingIntent {
        val i = Intent(c, PrzypomnienieReceiver::class.java).putExtra("id", p.id).putExtra("tekst", p.tekst)
        return PendingIntent.getBroadcast(c, p.id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun zaplanuj(c: Context, p: Przyp) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pokaz = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(p.czas, pokaz), pending(c, p))
    }

    /** Po restarcie telefonu: planuje ponownie, a zaległe z ostatniej doby pokazuje od razu. */
    fun zaplanujWszystkie(c: Context) {
        val teraz = System.currentTimeMillis()
        for (p in lista(c)) {
            if (p.czas > teraz) zaplanuj(c, p)
            else if (teraz - p.czas < 24L * 3600_000L) pokazPowiadomienie(c, p.id, p.tekst)
            else usunId(c, p.id)
        }
    }

    fun pokazPowiadomienie(c: Context, id: Int, tekst: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Przypomnienia", NotificationManager.IMPORTANCE_HIGH))
        val otworz = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, KANAL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Jimi: przypomnienie")
            .setContentText(tekst)
            .setStyle(Notification.BigTextStyle().bigText(tekst))
            .setContentIntent(otworz)
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)
        usunId(c, id)
    }
}

class PrzypomnienieReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val tekst = intent.getStringExtra("tekst") ?: "Przypomnienie"
        Przypomnienia.pokazPowiadomienie(context, id, tekst)
    }
}

class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Przypomnienia.zaplanujWszystkie(context)
    }
}
