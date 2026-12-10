package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Licznik użycia dostawców AI: zapytania, błędy, tokeny i przesłane bajty, w podziale na dni. Dane tylko w telefonie. © Artur Knez */
object Zuzycie {
    class Suma(var zapytan: Int = 0, var bledow: Int = 0, var wyslano: Long = 0, var odebrano: Long = 0, var tokWe: Long = 0, var tokWy: Long = 0)

    private const val PREFS = "jimi_zuzycie"
    private fun dzien(t: Long = System.currentTimeMillis()) = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(t))

    fun dostawcaZUrl(url: String): String = when {
        url.contains("anthropic") -> "Claude"
        url.contains("groq") -> "Groq"
        url.contains("generativelanguage") -> "Gemini"
        url.contains("openrouter") -> "OpenRouter"
        url.contains("/v1/chat/completions") -> "Ollama"
        else -> "Inne"
    }

    @Synchronized
    fun zapisz(c: Context?, url: String, wyslano: Int, odebrano: Int, tekstOdpowiedzi: String, blad: Boolean) {
        c ?: return
        try {
            val sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val j = JSONObject(sp.getString("dane", "{}") ?: "{}")
            val nazwa = dostawcaZUrl(url)
            val d = dzien()
            val dp = j.optJSONObject(nazwa) ?: JSONObject().also { j.put(nazwa, it) }
            val r = dp.optJSONObject(d) ?: JSONObject().also { dp.put(d, it) }
            r.put("z", r.optInt("z") + 1)
            if (blad) r.put("b", r.optInt("b") + 1)
            r.put("u", r.optLong("u") + wyslano)
            r.put("o", r.optLong("o") + odebrano)
            if (!blad) {
                try {
                    val o = JSONObject(tekstOdpowiedzi)
                    val u = o.optJSONObject("usage")
                    val g = o.optJSONObject("usageMetadata")
                    val we = u?.let { if (it.has("prompt_tokens")) it.optLong("prompt_tokens") else it.optLong("input_tokens") } ?: g?.optLong("promptTokenCount") ?: 0L
                    val wy = u?.let { if (it.has("completion_tokens")) it.optLong("completion_tokens") else it.optLong("output_tokens") } ?: g?.optLong("candidatesTokenCount") ?: 0L
                    r.put("tw", r.optLong("tw") + we); r.put("ty", r.optLong("ty") + wy)
                } catch (e: Exception) { }
            }
            // porządki: zostaje 400 dni
            val graniczny = dzien(System.currentTimeMillis() - 400L * 86400000L)
            val kluczeD = dp.keys().asSequence().toList()
            for (k in kluczeD) if (k < graniczny) dp.remove(k)
            sp.edit().putString("dane", j.toString()).apply()
        } catch (e: Exception) { }
    }

    /** Sumy dla dostawców za okres: dni = 1 (dziś), 7, 30, 0 = razem. */
    fun sumy(c: Context, dni: Int): Map<String, Suma> {
        val wynik = LinkedHashMap<String, Suma>()
        val j = try { JSONObject(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("dane", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        val od = if (dni <= 0) "00000000" else dzien(System.currentTimeMillis() - (dni - 1L) * 86400000L)
        for (n in listOf("Claude", "Groq", "Gemini", "OpenRouter", "Ollama", "Inne")) {
            val dp = j.optJSONObject(n) ?: continue
            val s = Suma()
            for (k in dp.keys()) {
                if (k < od) continue
                val r = dp.getJSONObject(k)
                s.zapytan += r.optInt("z"); s.bledow += r.optInt("b"); s.wyslano += r.optLong("u"); s.odebrano += r.optLong("o")
                s.tokWe += r.optLong("tw"); s.tokWy += r.optLong("ty")
            }
            if (s.zapytan > 0) wynik[n] = s
        }
        return wynik
    }

    fun wyzeruj(c: Context) { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }

    fun rozmiar(b: Long): String = when {
        b >= 1_000_000 -> "%.1f MB".format(b / 1e6)
        b >= 1000 -> "%.0f kB".format(b / 1e3)
        else -> "$b B"
    }
}
