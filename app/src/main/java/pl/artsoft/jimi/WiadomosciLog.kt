package pl.artsoft.jimi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lokalny zapis treści powiadomień z WhatsAppa, SMS-ów i poczty (14 dni, do 500 pozycji), żeby Jimi mógł je przeczytać także po zamknięciu powiadomienia.
 * Plik zostaje tylko w telefonie (nie trafia do kopii zapasowej ani do AI, chyba że sam o to poprosisz). © Artur Knez
 */
object WiadomosciLog {
    const val PLIK = "wiadomosci_log.json"
    class Wpis(val czas: Long, val rodzaj: String, val od: String, val tekst: String)

    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val SMS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging")

    fun rodzaj(pakiet: String): String? = when {
        pakiet in WHATSAPP -> "whatsapp"
        pakiet in SMS -> "sms"
        pakiet == "com.google.android.gm" || pakiet == "com.google.android.gm.lite" || pakiet == "com.microsoft.office.outlook" ||
            pakiet == "com.samsung.android.email.provider" || pakiet.contains("protonmail") || pakiet.contains("yahoo.mobile.client.android.mail") -> "mail"
        else -> null
    }

    fun wlaczone(c: Context) = Ustawienia.pobierz(c, "zapisuj_wiadomosci", "1") == "1"

    @Synchronized
    fun dodaj(c: Context, pakiet: String, od: String, tekst: String) {
        val r = rodzaj(pakiet) ?: return
        if (!wlaczone(c) || (od.isBlank() && tekst.isBlank())) return
        try {
            val f = File(c.filesDir, PLIK)
            val a = if (f.exists()) JSONArray(f.readText()) else JSONArray()
            val ost = a.optJSONObject(a.length() - 1)
            if (ost != null && ost.optString("od") == od && ost.optString("t") == tekst && System.currentTimeMillis() - ost.optLong("c") < 15000) return
            a.put(JSONObject().put("c", System.currentTimeMillis()).put("r", r).put("od", od).put("t", tekst))
            val gr = System.currentTimeMillis() - 14L * 86400000L
            val nowa = JSONArray()
            val start = maxOf(0, a.length() - 500)
            for (i in start until a.length()) if (a.getJSONObject(i).optLong("c") >= gr) nowa.put(a.getJSONObject(i))
            f.writeText(nowa.toString())
        } catch (e: Exception) { }
    }

    @Synchronized
    fun lista(c: Context, rodzaj: String?, kto: String?, dni: Int = 14): List<Wpis> {
        return try {
            val f = File(c.filesDir, PLIK); if (!f.exists()) return emptyList()
            val a = JSONArray(f.readText())
            val gr = System.currentTimeMillis() - dni * 86400000L
            val szuk = kto?.let { Tekst.norm(it) }
            (0 until a.length()).map { a.getJSONObject(it) }
                .filter { it.optLong("c") >= gr && (rodzaj == null || it.optString("r") == rodzaj) && (szuk == null || Tekst.norm(it.optString("od")).contains(szuk)) }
                .map { Wpis(it.optLong("c"), it.optString("r"), it.optString("od"), it.optString("t")) }.sortedByDescending { it.czas }
        } catch (e: Exception) { emptyList() }
    }

    fun wyczysc(c: Context) { File(c.filesDir, PLIK).delete() }

    fun kiedy(t: Long): String {
        val d = Date(t); val dzis = SimpleDateFormat("yyyyMMdd", Locale.US)
        return if (dzis.format(d) == dzis.format(Date())) SimpleDateFormat("HH:mm", Locale("pl")).format(d) else SimpleDateFormat("d.MM HH:mm", Locale("pl")).format(d)
    }
}
