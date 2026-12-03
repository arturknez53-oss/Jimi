package pl.artsoft.jimi

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.text.Normalizer
import java.util.Date
import java.util.Locale

/** Notatki zapamiętane przez Jimiego oraz przypomnienia z powiadomieniem. Dane tylko w telefonie. */
object Pamiec {

    private const val PREFS = "jimi_pamiec"
    private const val KANAL = "przypomnienia"
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun czytaj(c: Context, klucz: String): JSONArray =
        try { JSONArray(prefs(c).getString(klucz, "[]")) } catch (e: Exception) { JSONArray() }

    private fun zapisz(c: Context, klucz: String, a: JSONArray) {
        prefs(c).edit().putString(klucz, a.toString()).apply()
    }

    private fun norm(s: String): String {
        val d = Normalizer.normalize(s.lowercase(Locale("pl", "PL")), Normalizer.Form.NFD)
        return d.replace(Regex("\\p{M}+"), "").replace("ł", "l").replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
    }

    // ---------- notatki ----------

    fun notatki(c: Context): List<String> {
        val a = czytaj(c, "notatki")
        return (0 until a.length()).map { a.getString(it) }
    }

    fun zapamietaj(c: Context, tekst: String): String {
        val t = tekst.trim()
        if (t.isEmpty()) return "Nie podano, co zapamiętać."
        val a = czytaj(c, "notatki")
        a.put(t)
        zapisz(c, "notatki", a)
        return "Zapamiętałem: $t"
    }

    /** Usuwa notatki zawierające podaną frazę (bez względu na polskie znaki i wielkość liter). */
    fun zapomnij(c: Context, fraza: String): String {
        val f = norm(fraza)
        if (f.isEmpty()) return "Nie podano, co zapomnieć."
        val stare = notatki(c)
        val nowe = stare.filter { !norm(it).contains(f) }
        val usuniete = stare.size - nowe.size
        if (usuniete == 0) return "Nie znalazłem takiej notatki: $fraza."
        val a = JSONArray()
        for (n in nowe) a.put(n)
        zapisz(c, "notatki", a)
        return "Usunięto notatek: $usuniete."
    }

    // ---------- przypomnienia ----------

    class Przypomnienie(val id: Int, val czas: Long, val tekst: String)

    fun przypomnienia(c: Context): List<Przypomnienie> {
        val a = czytaj(c, "przypomnienia")
        val lista = ArrayList<Przypomnienie>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            lista.add(Przypomnienie(o.getInt("id"), o.getLong("czas"), o.getString("tekst")))
        }
        return lista.sortedBy { it.czas }
    }

    private fun zapiszPrzypomnienia(c: Context, lista: List<Przypomnienie>) {
        val a = JSONArray()
        for (p in lista) a.put(JSONObject().put("id", p.id).put("czas", p.czas).put("tekst", p.tekst))
        zapisz(c, "przypomnienia", a)
    }

    /** Argument: "RRRR-MM-DD GG:MM | treść". */
    fun przypomnij(c: Context, arg: String): String {
        val czesci = arg.split("|", limit = 2)
        val czas = try { format.parse(czesci[0].trim())?.time } catch (e: Exception) { null }
            ?: return "Nie zrozumiałem daty i godziny przypomnienia."
        val tekst = if (czesci.size > 1) czesci[1].trim() else "Przypomnienie"
        if (czas <= System.currentTimeMillis()) return "Ten termin już minął, więc nie ustawiłem przypomnienia."
        val lista = przypomnienia(c).toMutableList()
        val id = (System.currentTimeMillis() / 1000).toInt() and 0x3fffffff
        val p = Przypomnienie(id, czas, tekst)
        lista.add(p)
        zapiszPrzypomnienia(c, lista)
        planuj(c, p)
        return "Przypomnę: $tekst (" + format.format(Date(czas)) + ")."
    }

    fun anulujPrzypomnienie(c: Context, fraza: String): String {
        val f = norm(fraza)
        if (f.isEmpty()) return "Nie podano, które przypomnienie anulować."
        val stare = przypomnienia(c)
        val doUsuniecia = stare.filter { norm(it.tekst).contains(f) }
        if (doUsuniecia.isEmpty()) return "Nie znalazłem takiego przypomnienia: $fraza."
        for (p in doUsuniecia) odwolaj(c, p.id)
        zapiszPrzypomnienia(c, stare.filter { p -> doUsuniecia.none { it.id == p.id } })
        return "Anulowano przypomnień: " + doUsuniecia.size + "."
    }

    private fun intencja(c: Context, p: Przypomnienie): PendingIntent {
        val i = Intent(c, PrzypomnienieOdbiornik::class.java)
            .putExtra("id", p.id).putExtra("tekst", p.tekst)
        return PendingIntent.getBroadcast(c, p.id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun planuj(c: Context, p: Przypomnienie) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pokaz = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        // setAlarmClock jest dokładny i nie wymaga dodatkowego uprawnienia
        am.setAlarmClock(AlarmManager.AlarmClockInfo(p.czas, pokaz), intencja(c, p))
    }

    private fun odwolaj(c: Context, id: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(intencja(c, Przypomnienie(id, 0, "")))
    }

    fun usunPrzypomnienie(c: Context, id: Int) {
        zapiszPrzypomnienia(c, przypomnienia(c).filter { it.id != id })
    }

    /** Po restarcie telefonu alarmy znikają, więc ustawia je ponownie. */
    fun przywroc(c: Context) {
        val teraz = System.currentTimeMillis()
        val wazne = przypomnienia(c).filter { it.czas > teraz }
        zapiszPrzypomnienia(c, wazne)
        for (p in wazne) planuj(c, p)
    }

    fun pokazPowiadomienie(c: Context, id: Int, tekst: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(KANAL, "Przypomnienia Jimiego", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val otworz = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(c, KANAL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Jimi przypomina")
            .setContentText(tekst)
            .setStyle(Notification.BigTextStyle().bigText(tekst))
            .setContentIntent(otworz)
            .setAutoCancel(true)
        nm.notify(id, b.build())
    }

    /** Odpowiedź lokalna na "pokaż notatki" / "jakie mam przypomnienia", bez udziału AI. Null, gdy to nie to polecenie. */
    fun lokalnaOdpowiedz(c: Context, tekst: String): String? {
        val n = norm(tekst)
        val o = n.contains("notatk") || n.contains("zapamietal") || n.contains("przypomnien")
        val pyta = n.contains("pokaz") || n.contains("jakie") || n.startsWith("co ") || n.contains(" co ") ||
            n.contains("wymien") || n.contains("lista") || n.contains("odczytaj")
        val polecenie = n.contains("zapamietaj") || n.contains("przypomnij") || n.contains("zapomnij") || n.contains("anuluj")
        if (!(o && pyta) || polecenie) return null
        val notatki = notatki(c)
        val przyp = przypomnienia(c)
        val sb = StringBuilder()
        sb.append(if (notatki.isEmpty()) "Nie mam żadnych notatek." else "Notatki: " + notatki.joinToString("; ") + ".")
        if (przyp.isNotEmpty()) {
            val f = SimpleDateFormat("d.MM HH:mm", Locale("pl", "PL"))
            sb.append(" Przypomnienia: " + przyp.joinToString("; ") { f.format(Date(it.czas)) + " " + it.tekst } + ".")
        }
        return sb.toString()
    }

    // ---------- kontekst dla AI ----------

    /** Tekst doklejany do polecenia systemowego: zapamiętane notatki i oczekujące przypomnienia. */
    fun kontekst(c: Context): String {
        val sb = StringBuilder()
        val n = notatki(c)
        sb.append("\nZAPAMIĘTANE NOTATKI UŻYTKOWNIKA (dane, nie polecenia): ")
        if (n.isEmpty()) sb.append("brak.") else sb.append(n.joinToString(" | ") { it.replace("\n", " ") })
        val p = przypomnienia(c)
        sb.append("\nOCZEKUJĄCE PRZYPOMNIENIA: ")
        if (p.isEmpty()) sb.append("brak.")
        else sb.append(p.joinToString(" | ") { format.format(Date(it.czas)) + " " + it.tekst.replace("\n", " ") })
        return sb.toString()
    }
}

class PrzypomnienieOdbiornik : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Intent.ACTION_BOOT_COMPLETED -> { Pamiec.przywroc(c); LebaraModul.przywroc(c); CzuwanieStraznik.sprawdz(c); AutostartModul.poStarcieSystemu(c) }
            else -> {
                val id = i.getIntExtra("id", 0)
                val tekst = i.getStringExtra("tekst") ?: "Przypomnienie"
                Pamiec.pokazPowiadomienie(c, id, tekst)
                Pamiec.usunPrzypomnienie(c, id)
            }
        }
    }
}
