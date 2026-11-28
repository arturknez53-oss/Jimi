package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray

/** Telewizja WP Pilot: otwiera kanał w aplikacji WP Pilot (lub przeglądarce). Logowanie i odtwarzanie robi tamta aplikacja. */
object TelewizjaModul : Modul {
    override val id = "tv"
    override val nazwa = "Telewizja"
    override val ikona = "📺"
    override val przyklady = listOf(
        "włącz TVN",
        "włącz telewizję (ostatni kanał)",
        "włącz TVP 1 / jedynka",
        "jakie mam kanały"
    )

    private class Kanal(val nazwa: String, val adres: String, val inne: List<String>)

    private fun kanaly(c: Context): List<Kanal> {
        val a = JSONArray(c.assets.open("tv_kanaly.json").bufferedReader().use { it.readText() })
        val w = ArrayList<Kanal>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val inne = ArrayList<String>()
            val ia = o.optJSONArray("inne")
            if (ia != null) for (j in 0 until ia.length()) inne.add(ia.getString(j))
            w.add(Kanal(o.getString("nazwa"), o.getString("adres"), inne))
        }
        return w
    }

    private val pomijane = setOf("jimi", "telewizje", "telewizja", "telewizor", "tv", "kanal", "program", "na", "mi", "prosze", "wp", "pilot")

    private fun otworz(c: Context, k: Kanal): String {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://pilot.wp.pl/program/" + k.adres))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        Odtwarzacz.stop()
        Ustawienia.zapisz(c, "tv_ostatni", k.nazwa)
        return "Włączam: " + k.nazwa + "."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:wylacz|zgas|zamknij)\\b.*\\b(?:telewizj\\w*|telewizor\\w*|tv|pilot)\\b")) { c, _ ->
            val i = Intent(c, MainActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            c.startActivity(i)
            "Wracam do Jimiego. Telewizję zamkniesz w aplikacji WP Pilot, bo Android nie pozwala mi wyłączać innych programów."
        },
        Polecenie(Regex("\\b(?:jakie|lista|wymien|pokaz)\\b.*\\bkanal")) { c, _ ->
            "Mam kanały: " + kanaly(c).joinToString(", ") { it.nazwa } + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:wlacz|pusc|pokaz|ogladaj|ogladam|przelacz|daj|nastaw|otworz|uruchom|chce ogladac)\\s+(.*)$")) { c, d ->
            val wszystkie = Tekst.slowa(d.grupa(1))
            val maTv = wszystkie.any { it == "tv" || it.startsWith("telewizj") || it.startsWith("telewizor") }
            val slowa = wszystkie.filter { it !in pomijane }
            val lista = kanaly(c)
            if (slowa.isEmpty()) {
                if (!maTv) return@Polecenie null
                val ostatni = Ustawienia.pobierz(c, "tv_ostatni", "")
                val k = lista.firstOrNull { it.nazwa == ostatni } ?: lista.first()
                return@Polecenie otworz(c, k)
            }
            val zapytanie = slowa.joinToString("")
            val k = lista.firstOrNull { k ->
                Tekst.norm(k.nazwa).replace(" ", "") == zapytanie ||
                    k.inne.any { Tekst.norm(it).replace(" ", "") == zapytanie }
            }
            if (k != null) otworz(c, k)
            else if (maTv) "Nie znalazłem kanału „" + slowa.joinToString(" ") + "”. Powiedz „jakie mam kanały”."
            else null
        }
    )
}
