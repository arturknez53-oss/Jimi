package pl.artsoft.jimi

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Wiadomości: nagłówki z RSS (TVN24 i Polsat News dla kraju i świata, Google News dla miejscowości i działów). */
object WiadomosciModul : Modul {
    override val id = "wiadomosci"
    override val nazwa = "Wiadomości"
    override val ikona = "📰"
    override val przyklady = listOf(
        "wiadomości / odśwież wiadomości",
        "co nowego w Lublinie / wiadomości z Lublina",
        "co nowego w kosmosie / w technologii"
    )

    private val krajowe = listOf("https://tvn24.pl/najnowsze.xml", "https://www.polsatnews.pl/rss/wszystkie.xml")

    private fun pobierz(adres: String): String {
        val c = URL(adres).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "Jimi-Android")
        return c.inputStream.bufferedReader().readText()
    }

    private fun odkoduj(s: String): String = s.replace("&quot;", "\"").replace("&amp;", "&").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&#8222;", "„").replace("&#8221;", "”").trim()

    private fun naglowki(adres: String, ile: Int, utnijZrodlo: Boolean = false): List<String> {
        val xml = pobierz(adres)
        val wynik = ArrayList<String>()
        val re = Regex("<item>.*?<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>", RegexOption.DOT_MATCHES_ALL)
        for (m in re.findAll(xml)) {
            var t = odkoduj(m.groupValues[1])
            if (utnijZrodlo && t.contains(" - ")) t = t.substringBeforeLast(" - ")
            if (t.isNotEmpty()) wynik.add(t)
            if (wynik.size >= ile) break
        }
        return wynik
    }

    private fun czytaj(l: List<String>, wstep: String): String =
        if (l.isEmpty()) "Nie mogę teraz pobrać wiadomości. Sprawdź internet."
        else wstep + l.withIndex().joinToString(" ") { (i, t) -> "${i + 1}. " + t.trimEnd('.') + "." }

    private fun kraj(): String {
        val wszystkie = ArrayList<String>()
        for (a in krajowe) {
            try { wszystkie.addAll(naglowki(a, 3)) } catch (e: Exception) { }
        }
        return czytaj(wszystkie.take(5), "Wiadomości: ")
    }

    private fun szukaj(temat: String, wstep: String): String {
        val a = "https://news.google.com/rss/search?q=" + URLEncoder.encode(temat, "UTF-8") + "&hl=pl&gl=PL&ceid=PL:pl"
        return try { czytaj(naglowki(a, 5, true), wstep) } catch (e: Exception) { "Nie mogę teraz pobrać wiadomości. Sprawdź internet." }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:odswiez )?wiadomosci(?: z kraju| ze swiata| z kraju i swiata)?$|^(?:jimi )?co nowego w (?:kraju|swiecie|polsce)$")) { _, _ ->
            try { kraj() } catch (e: Exception) { "Nie mogę teraz pobrać wiadomości. Sprawdź internet." }
        },
        Polecenie(Regex("^(?:jimi )?wiadomosci (?:z|ze|o) (.+)$")) { _, d ->
            val m = d.reszta(1)
            szukaj(m, "Wiadomości: ")
        },
        Polecenie(Regex("^(?:jimi )?co nowego (?:w|we|na) (.+)$")) { _, d ->
            val m = d.reszta(1)
            if (m.isBlank()) null else szukaj(m, "Co nowego: ")
        }
    )
}
