package pl.artsoft.jimi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Opis parametru OBD (tryb 01) z tabeli OBDscan na CM5: nazwa po polsku, jednostka i wzór (wartość = bajty·k + o). */
class Pid(
    val pid: String,
    val nazwa: String,
    val jednostka: String,
    private val bajty: String,
    private val k: Double,
    private val o: Double,
    private val ze: Boolean
) {
    /** Wartość liczbowa z bajtów odpowiedzi (po nagłówku „41 xx”) albo null, gdy za mało bajtów. */
    fun wartosc(b: IntArray): Double? {
        val surowa: Double = when (bajty) {
            "A" -> if (b.isNotEmpty()) b[0].toDouble() else return null
            "AB" -> {
                if (b.size < 2) return null
                var v = b[0] * 256 + b[1]
                if (ze && v > 32767) v -= 65536
                v.toDouble()
            }
            "CD" -> if (b.size >= 4) (b[2] * 256 + b[3]).toDouble() else return null
            else -> return null
        }
        return surowa * k + o
    }

    fun tekst(b: IntArray): String {
        val w = wartosc(b) ?: return "–"
        val s = if (Math.abs(w - Math.rint(w)) < 0.005 || Math.abs(w) >= 1000) Math.rint(w).toLong().toString()
        else String.format(java.util.Locale("pl", "PL"), "%.2f", w)
        return if (jednostka.isEmpty()) s else "$s $jednostka"
    }
}

object ObdDane {
    private var pidy: Map<String, Pid>? = null
    private var kody: JSONObject? = null

    @Synchronized
    fun pidy(c: Context): Map<String, Pid> {
        pidy?.let { return it }
        val a = JSONArray(c.assets.open("obd_pidy.json").bufferedReader().use { it.readText() })
        val m = LinkedHashMap<String, Pid>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            m[o.getString("pid")] = Pid(
                o.getString("pid"), o.getString("nazwa"), o.getString("jedn"), o.getString("b"),
                o.getDouble("k"), o.getDouble("o"), o.getInt("s") == 1
            )
        }
        pidy = m
        return m
    }

    /** Polski opis kodu usterki z bazy OBDscan (2066 kodów) albo null. */
    @Synchronized
    fun opisKodu(c: Context, kod: String): String? {
        if (kody == null) {
            kody = JSONObject(c.assets.open("dtc_pl.json").bufferedReader().use { it.readText() })
        }
        val k = kody ?: return null
        return if (k.has(kod)) k.getString(kod) else null
    }
}
