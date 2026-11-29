package pl.artsoft.jimi

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Wyszukiwanie w internecie bez otwierania przeglądarki: Jimi sam pobiera wyniki (DuckDuckGo, wersja HTML)
 * i dokleja je do pytania jako dane, a AI odpowiada w oknie czatu.
 */
object Szukanie {

    private val WZORZEC = Regex(
        "program tv|program telewizyjn|co jest w tv|co leci|w telewizji|repertuar|seans|wyszukaj|poszukaj|znajdz w internecie|sprawdz w internecie|" +
            "sprawdz w sieci|w internecie|wyniki meczu|wynik meczu|kurs walut|kurs |cena |ile kosztuje|godziny otwarcia|rozklad jazdy|odjazd|kiedy mecz|o ktorej mecz|najnowsz|aktualn"
    )
    private val TELEWIZJA = Regex("program tv|program telewizyjn|co jest w tv|co leci|w telewizji|repertuar|seans|rozklad jazdy|odjazd")

    fun potrzebne(tekst: String): Boolean { val t = Tekst.norm(tekst); return WZORZEC.containsMatchIn(t) || tvnPytanie(t) }

    private fun pobierz(adres: String, maxZnakow: Int = 400_000): String {
        val u = URL(adres).openConnection() as HttpURLConnection
        u.connectTimeout = 6000
        u.readTimeout = 7000
        u.setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile) Jimi")
        u.setRequestProperty("Accept-Language", "pl,en;q=0.7")
        return u.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
            val sb = StringBuilder()
            val buf = CharArray(8192)
            while (sb.length < maxZnakow) {
                val n = r.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
            }
            sb.toString()
        }
    }

    private fun czysty(html: String): String =
        html.replace(Regex("(?s)<(script|style|noscript)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("\\s+"), " ").trim()

    private class Wynik(val tytul: String, val adres: String, val opis: String)

    private fun wyniki(zapytanie: String): List<Wynik> {
        val html = pobierz("https://html.duckduckgo.com/html/?kl=pl-pl&q=" + URLEncoder.encode(zapytanie, "UTF-8"))
        val tytuly = Regex("(?s)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>").findAll(html).toList()
        val opisy = Regex("(?s)<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>").findAll(html).map { czysty(it.groupValues[1]) }.toList()
        val l = ArrayList<Wynik>()
        for ((i, m) in tytuly.withIndex()) {
            var adres = m.groupValues[1].replace("&amp;", "&")
            val uddg = Regex("uddg=([^&]+)").find(adres)?.groupValues?.get(1)
            if (uddg != null) adres = URLDecoder.decode(uddg, "UTF-8")
            if (adres.startsWith("//")) adres = "https:$adres"
            if (!adres.startsWith("http") || adres.contains("duckduckgo.com")) continue
            l.add(Wynik(czysty(m.groupValues[2]), adres, opisy.getOrElse(i) { "" }))
            if (l.size >= 6) break
        }
        return l
    }

    private val TV_KANAL = Regex("\\b(tvn|turbo|ttv|fabula|metro|tvn ?7|tvn ?style|style|tvn ?24)\\b")
    private val TV_SLOWO = Regex("program|co jest|co leci|nastepn|teraz|dzis|wieczor|o ktorej|ramowk|po tym|po nim")

    /** Pytanie o program kanału z grupy TVN: źródłem jest tvnturbo.pl/program-tv (cała doba, tekst w HTML). */
    private fun tvnPytanie(t: String): Boolean = TV_KANAL.containsMatchIn(t) && TV_SLOWO.containsMatchIn(t)

    private class Pozycja(val od: Int, val do_: Int, val tytul: String)

    private fun minuty(g: String, m: String) = g.toInt() * 60 + m.toInt()

    /** Zwięzły program kanałów TVN: dla każdego kanału pozycje od chwili obecnej. Pusty tekst, gdy się nie udało. */
    private fun programTvn(): String {
        val html = pobierz("https://tvnturbo.pl/program-tv", 900_000)
        val bezSkryptow = html.replace(Regex("(?s)<(script|style|noscript)[^>]*>.*?</\\1>"), " ")
        val zAlt = bezSkryptow.replace(Regex("(?is)<img[^>]*alt=\"([^\"]*)\"[^>]*>"), " [$1] ")
        val tekst = czysty(zAlt)
        val kanalRe = Regex("\\[([^\\]]{2,30})\\]")
        val pozRe = Regex("(\\d{2}):(\\d{2})\\s*-\\s*(\\d{2}):(\\d{2})\\s+(?:NA ŻYWO\\s+)?(.+?)(?=\\s\\d{2}:\\d{2}\\s*-\\s*\\d{2}:\\d{2}|\\s\\[|$)")
        val teraz = java.util.Calendar.getInstance().let { it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE) }
        val znaczniki = kanalRe.findAll(tekst).filter { Regex("(?i)tvn|ttv|metro|fabu|style|turbo").containsMatchIn(it.groupValues[1]) }.toList()
        if (znaczniki.isEmpty()) return czysty(zAlt).take(3500)
        val sb = StringBuilder("Program z tvnturbo.pl (godziny lokalne, teraz jest ").append(String.format("%02d:%02d", teraz / 60, teraz % 60)).append("):\n")
        for ((i, z) in znaczniki.withIndex()) {
            val koniec = if (i + 1 < znaczniki.size) znaczniki[i + 1].range.first else tekst.length
            val kawalek = tekst.substring(z.range.last + 1, koniec)
            val poz = pozRe.findAll(kawalek).map {
                val od = minuty(it.groupValues[1], it.groupValues[2])
                var do_ = minuty(it.groupValues[3], it.groupValues[4])
                if (do_ <= od) do_ += 24 * 60
                Pozycja(od, do_, it.groupValues[5].trim().take(90))
            }.filter { it.do_ >= teraz - 15 }.take(4).toList()
            if (poz.isEmpty()) continue
            sb.append(z.groupValues[1]).append(": ")
            sb.append(poz.joinToString("; ") { String.format("%02d:%02d-%02d:%02d %s", it.od / 60 % 24, it.od % 60, it.do_ / 60 % 24, it.do_ % 60, it.tytul) })
            sb.append("\n")
        }
        return sb.toString()
    }

    /** Tekst z wynikami do dołączenia do pytania; pusty, gdy się nie udało. Wątek tła. */
    fun szukaj(pytanie: String): String {
        if (tvnPytanie(Tekst.norm(pytanie))) {
            try {
                val p = programTvn()
                if (p.isNotBlank()) return p
            } catch (e: Exception) { }
        }
        return try {
            val w = wyniki(pytanie)
            if (w.isEmpty()) return ""
            val sb = StringBuilder()
            for ((i, x) in w.withIndex()) {
                sb.append(i + 1).append(". ").append(x.tytul).append(" (").append(x.adres.substringAfter("//").substringBefore("/")).append("): ").append(x.opis).append("\n")
            }
            // programy TV, repertuary, rozkłady: sama zajawka nie wystarcza, czytamy początek najlepszej strony
            if (TELEWIZJA.containsMatchIn(Tekst.norm(pytanie))) {
                for (x in w.take(2)) {
                    try {
                        val tekst = czysty(pobierz(x.adres)).take(3500)
                        if (tekst.length > 300) { sb.append("\nTreść strony ").append(x.adres.substringAfter("//").substringBefore("/")).append(": ").append(tekst).append("\n"); break }
                    } catch (e: Exception) { }
                }
            }
            sb.toString()
        } catch (e: Exception) { "" }
    }
}
