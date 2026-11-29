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

    /** Ustawiane przy każdym pytaniu (Ustawienia.dostawcy): potrzebne do lokalizacji telefonu. */
    @Volatile
    var app: android.content.Context? = null

    private val GODZINY = Regex("(?:otwart\\w*|godziny otwarcia|do ktorej)\\s+(?:jest\\s+|czynn\\w+\\s+)?(?:otwart\\w*\\s+|czynn\\w+\\s+)?(?:sklep\\w*\\s+|apteka\\s+|apteki\\s+|market\\s+|bank\\s+)?(.+?)(?:\\s+(?:w|we|na|przy)\\s+(?:mojej|moim|okolicy|poblizu|pobliskim)|\\s+blisko|\\s+kolo|\\s+obok|\\s+dzisiaj|\\s+dzis|\\s+teraz|$)")

    private fun odleglosc(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(c - a)
        val dLon = Math.toRadians(d - b)
        val x = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(x))
    }

    /** Godziny otwarcia sklepu w okolicy z OpenStreetMap (Overpass). Pusty tekst, gdy brak lokalizacji lub danych. */
    private fun godzinyOtwarcia(pytanie: String): String {
        val c = app ?: return ""
        val nazwa = GODZINY.find(Tekst.norm(pytanie))?.groupValues?.get(1)?.trim()?.takeIf { it.length in 2..40 } ?: return ""
        val poz = PogodaModul.pozycja(c) ?: return ""
        val q = "[out:json][timeout:12];nwr[\"name\"~\"" + nazwa.replace(Regex("[^a-z0-9 ]"), "") + "\",i](around:6000," + poz.first + "," + poz.second + ");out tags center 12;"
        val json = org.json.JSONObject(pobierz("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8"), 200_000))
        val el = json.optJSONArray("elements") ?: return ""
        val l = ArrayList<Pair<Double, String>>()
        for (i in 0 until el.length()) {
            val e = el.getJSONObject(i)
            val t = e.optJSONObject("tags") ?: continue
            val lat = if (e.has("lat")) e.getDouble("lat") else e.optJSONObject("center")?.optDouble("lat") ?: continue
            val lon = if (e.has("lon")) e.getDouble("lon") else e.optJSONObject("center")?.optDouble("lon") ?: continue
            val adres = listOf(t.optString("addr:street"), t.optString("addr:housenumber"), t.optString("addr:city")).filter { it.isNotBlank() }.joinToString(" ")
            val godz = t.optString("opening_hours", "brak danych o godzinach")
            val km = odleglosc(poz.first, poz.second, lat, lon)
            l.add(Pair(km, t.optString("name") + " (" + adres + ", " + String.format("%.1f", km) + " km): " + godz))
        }
        if (l.isEmpty()) return ""
        return "Dane z OpenStreetMap, najbliższe obiekty o nazwie „" + nazwa + "” (opening_hours: Mo=poniedziałek … Su=niedziela, PH=święta):\n" +
            l.sortedBy { it.first }.take(4).joinToString("\n") { it.second } + "\n"
    }

    private val WZORZEC = Regex(
        "program tv|program telewizyjn|co jest w tv|co leci|w telewizji|repertuar|seans|wyszukaj|poszukaj|znajdz w internecie|sprawdz w internecie|" +
            "sprawdz w sieci|otwart|do ktorej|w internecie|wyniki meczu|wynik meczu|kurs walut|kurs |cena |ile kosztuje|godziny otwarcia|rozklad jazdy|odjazd|kiedy mecz|o ktorej mecz|najnowsz|aktualn|metro|tramwaj|autobus|pociag|polaczeni|rozklad|dojazd|dojade|jak dojechac|kolej |lotnisk|lot do|bilet|pogoda na|korki|korek|wynik|tabela|transfer|premiera|kiedy bedzie|kiedy jest|ile trwa|ile jedzie"
    )
    private val TELEWIZJA = Regex("program tv|program telewizyjn|co jest w tv|co leci|w telewizji|repertuar|seans|rozklad jazdy|odjazd|rozklad|polaczeni|metro|tramwaj|autobus|pociag")

    private val PYTANIE = Regex("^(?:jimi )?(?:co|kto|ile|jak|jaki|jaka|jakie|jakiej|jakiego|kiedy|gdzie|dlaczego|czemu|czy|ktory|ktora|ktore|skad|dokad|po co|podaj|powiedz|sprawdz|znajdz|wyszukaj|poszukaj|wytlumacz|opowiedz)\\b")
    private val NIE_SZUKAJ = Regex("zapamietaj|zapomnij|przypomnij|przypomnienie|budzik|minutnik|timer|zagraj|wlacz|wylacz|zadzwon|zatelefonuj|napisz|zart|dowcip|czesc|dzien dobry|dziekuje|jak sie masz|co slychac|kim jestes|jak masz na imie|co umiesz|moje notatki|co zapamietales")
    private val CHWILOWO = 10 * 60 * 1000L
    @Volatile private var wylaczoneDo = 0L

    /** Czy pytanie o informacje: wtedy Jimi najpierw szuka w internecie i odpowiada w czacie. */
    fun potrzebne(tekst: String): Boolean {
        val t = Tekst.norm(tekst)
        if (NIE_SZUKAJ.containsMatchIn(t)) return false
        return WZORZEC.containsMatchIn(t) || tvnPytanie(t) || kanalTv(t) != null || PYTANIE.containsMatchIn(t) || tekst.trim().endsWith("?")
    }

    private fun pobierz(adres: String, maxZnakow: Int = 400_000): String {
        val u = URL(adres).openConnection() as HttpURLConnection
        u.connectTimeout = 4000
        u.readTimeout = 5000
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

    // ---------- program TV z teleman.pl (wszystkie popularne kanały) ----------

    private val KANALY_TV: List<Pair<String, String>> = listOf(
        "tvp 1" to "TVP-1", "tvp1" to "TVP-1", "jedynk" to "TVP-1", "tvp 2" to "TVP-2", "tvp2" to "TVP-2", "dwojk" to "TVP-2",
        "tvp info" to "TVP-Info", "tvp kultura" to "TVP-Kultura", "tvp sport" to "TVP-Sport", "tvp seriale" to "TVP-Seriale",
        "polsat news" to "Polsat-News", "polsat" to "Polsat",
        "tvn turbo" to "TVN-Turbo", "turbo" to "TVN-Turbo", "tvn 7" to "TVN-Siedem", "tvn7" to "TVN-Siedem", "tvn siedem" to "TVN-Siedem",
        "tvn style" to "TVN-Style", "tvn fabula" to "TVN-Fabula", "fabula" to "TVN-Fabula", "tvn 24" to "TVN-24", "tvn24" to "TVN-24", "tvn" to "TVN",
        "ttv" to "TTV", "puls 2" to "Puls-2", "tv puls" to "Puls", "puls" to "Puls", "tv 4" to "TV-4", "tv4" to "TV-4",
        "eurosport 1" to "Eurosport-1", "eurosport 2" to "Eurosport-2"
    ).sortedByDescending { it.first.length }

    private val TV_SLOWO2 = Regex("program|co jest|co leci|nastepn|teraz|dzis|wieczor|o ktorej|ramowk|po tym|po nim|leci|grane|puszcza|nadaje")

    /** Nazwa kanału z pytania i jego identyfikator na teleman.pl, np. „pokaż następny program dla tvn turbo”. */
    private fun kanalTv(t: String): Pair<String, String>? {
        if (!TV_SLOWO2.containsMatchIn(t)) return null
        for ((k, slug) in KANALY_TV) if (Regex("(?:^|\\s)" + Regex.escape(k) + "(?:\\s|$)").containsMatchIn(t)) return Pair(k, slug)
        return null
    }

    /** Teraz i dalej na kanale (teleman.pl): do czterech pozycji od trwającej. Pusty tekst, gdy się nie udało. */
    private fun programTeleman(slug: String): String {
        val html = pobierz("https://www.teleman.pl/program-tv/stacje/" + slug, 900_000)
        val tekst = czysty(html.replace(Regex("(?s)<(script|style|noscript|nav|header|footer)[^>]*>.*?</\\1>"), " "))
        val re = Regex("(?<![\\d:])(\\d{1,2}):(\\d{2})\\s+(.+?)(?=\\s(?<![\\d:])\\d{1,2}:\\d{2}\\s|$)")
        class P(val abs: Int, val t: String)
        val l = ArrayList<P>()
        var poprz = -1
        var przesuniecie = 0
        for (m in re.findAll(tekst)) {
            val tytul = m.groupValues[3].trim()
            if (tytul.length < 3 || tytul.matches(Regex("^\\d{1,2}:\\d{2}.*"))) continue
            val min = minuty(m.groupValues[1], m.groupValues[2])
            if (min > 24 * 60) continue
            if (poprz >= 0 && min < poprz - 120) przesuniecie += 24 * 60
            poprz = min
            l.add(P(min + przesuniecie, tytul.take(80)))
        }
        if (l.size < 3) return ""
        val c = java.util.Calendar.getInstance()
        var teraz = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        if (teraz < l.first().abs - 120) teraz += 24 * 60
        var idx = l.indexOfLast { it.abs <= teraz }
        if (idx < 0) idx = 0
        val sb = StringBuilder("Program z teleman.pl (kanał ").append(slug).append(", teraz jest ").append(String.format("%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))).append("). Trwa od ")
        for ((i, p) in l.subList(idx, Math.min(l.size, idx + 4)).withIndex()) {
            sb.append(if (i == 0) "" else "; potem ").append(String.format("%02d:%02d", p.abs / 60 % 24, p.abs % 60)).append(" ").append(p.t)
        }
        return sb.toString()
    }

    /** Pytania, na które nie wolno zgadywać: program TV, godziny otwarcia. */
    fun wymagaDanych(tekst: String): Boolean { val t = Tekst.norm(tekst); return tvnPytanie(t) || kanalTv(t) != null || TELEWIZJA.containsMatchIn(t) || GODZINY.containsMatchIn(t) }

    /** Test czytania programu TVN: pokazuje, co faktycznie wczytano (do diagnozy). */
    fun testTvn(): String {
        return try {
            val html = pobierz("https://tvnturbo.pl/program-tv", 900_000)
            val zAlt = html.replace(Regex("(?s)<(script|style|noscript)[^>]*>.*?</\\1>"), " ").replace(Regex("(?is)<img[^>]*alt=\"([^\"]*)\"[^>]*>"), " [$1] ")
            val tekst = czysty(zAlt)
            val znaczniki = Regex("\\[([^\\]]{2,30})\\]").findAll(tekst).map { it.groupValues[1] }.toList()
            val pierwszy = Regex("\\d{2}:\\d{2}\\s*-\\s*\\d{2}:\\d{2}").find(tekst)?.range?.first ?: 0
            val tele = try { programTeleman("TVN-Turbo").ifBlank { "teleman: pusto" } } catch (e: Exception) { "teleman błąd: " + (e.message ?: "") }
            "teleman TVN Turbo: " + tele + "\n---\nHTML: " + html.length + " znaków, tekst: " + tekst.length + ". Znaczniki [..]: " + znaczniki.distinct().take(12).joinToString(", ") +
                ". Próbka od pierwszej godziny: " + tekst.substring(pierwszy, Math.min(tekst.length, pierwszy + 350)) + "\n---\n" + programTvn().take(600)
        } catch (e: Exception) { "Błąd: " + (e.message ?: e.javaClass.simpleName) }
    }

    /** Tekst z wynikami do dołączenia do pytania; pusty, gdy się nie udało. Wątek tła. */
    fun szukaj(pytanie: String, zwykleWyniki: Boolean = true): String {
        try {
            val g = godzinyOtwarcia(pytanie)
            if (g.isNotBlank()) return g
        } catch (e: Exception) { }
        kanalTv(Tekst.norm(pytanie))?.let { (_, slug) ->
            try {
                val p = programTeleman(slug)
                if (p.isNotBlank()) return p
            } catch (e: Exception) { }
        }
        if (tvnPytanie(Tekst.norm(pytanie))) {
            try {
                val p = programTvn()
                if (p.isNotBlank()) return p
            } catch (e: Exception) { }
        }
        if (!zwykleWyniki || System.currentTimeMillis() < wylaczoneDo) return ""
        return try {
            val w = wyniki(pytanie)
            if (w.isEmpty()) { wylaczoneDo = System.currentTimeMillis() + CHWILOWO; return "" }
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
        } catch (e: Exception) { wylaczoneDo = System.currentTimeMillis() + CHWILOWO; "" }
    }
}
