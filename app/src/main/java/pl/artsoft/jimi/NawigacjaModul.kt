package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Własna nawigacja Artura (aplikacja „Nawigacja” na telefonie): uruchamianie i (gdy aplikacja to obsługuje) cel podróży. */
object NawigacjaModul : Modul {
    override val id = "nawigacja"
    override val nazwa = "Nawigacja"
    override val ikona = "🧭"
    override val przyklady = listOf(
        "włącz nawigację",
        "nawiguj do Lublina / prowadź do domu",
        "zamknij nawigację",
        "jedź do Rotterdamu",
        "pokaż aplikacje nawig (pokazuje nazwy i pakiety, pomocne w ustawieniach)"
    )

    private fun nazwaAplikacji(c: Context): String =
        Ustawienia.pobierz(c, "nazwa_nawigacji", "Nawigacja").ifBlank { "Nawigacja" }

    /** Nazwa z ustawień może być też pakietem (np. pl.artsoft.nawigacja): wtedy uruchamiamy dokładnie ten pakiet. */
    private fun uruchom(c: Context): String {
        val n = nazwaAplikacji(c)
        if (n.contains('.') && !n.contains(' ')) {
            val i = c.packageManager.getLaunchIntentForPackage(n)
                ?: return "Nie ma aplikacji o pakiecie $n."
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            return "Uruchamiam nawigację."
        }
        return Akcje.wykonaj(c, Akcje.Akcja("uruchom", n))
    }

    private fun pakietNawigacji(c: Context): String? {
        val n = nazwaAplikacji(c)
        if (n.contains('.') && !n.contains(' ')) return n
        val pm = c.packageManager
        val szukana = Tekst.norm(n)
        val glowny = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        var najlepszy: String? = null
        var ocenaMax = 0
        for (ri in pm.queryIntentActivities(glowny, 0)) {
            val e = Tekst.norm(ri.loadLabel(pm).toString())
            val ocena = when {
                e == szukana -> 3
                e.startsWith(szukana) || szukana.startsWith(e) -> 2
                e.contains(szukana) -> 1
                else -> 0
            }
            if (ocena > ocenaMax) {
                ocenaMax = ocena
                najlepszy = ri.activityInfo.packageName
            }
        }
        return najlepszy
    }

    /**
     * Android nie pozwala zwykłej aplikacji zabić innej. Robimy, co się da: wracamy na ekran główny (nawigacja idzie w tło)
     * i prosimy system o zakończenie jej procesów w tle. Aplikacja z usługą na pierwszym planie może się nie zamknąć.
     */
    private fun zamknij(c: Context): String {
        val pakiet = pakietNawigacji(c) ?: return "Nie znalazłem aplikacji nawigacji. Sprawdź nazwę w ustawieniach."
        if (pakiet == c.packageName) return "To jest Jimi, nie nawigacja."
        val app = c.applicationContext
        val dom = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(dom)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try {
                (app.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).killBackgroundProcesses(pakiet)
            } catch (e: Exception) {
                // brak zgody systemu
            }
        }, 1200)
        return "Zamykam nawigację. Jeśli nadal działa w tle (np. prowadzi trasę), zamknij ją w przełączniku aplikacji."
    }

    /** Pomoc w ustawieniu: lista aplikacji pasujących do frazy, z nazwą pod ikoną i pakietem. */
    private fun pokazAplikacje(c: Context, fraza: String): String {
        val pm = c.packageManager
        val f = Tekst.norm(fraza)
        val glowny = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val trafione = pm.queryIntentActivities(glowny, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { Tekst.norm(it.first).contains(f) || it.second.lowercase().contains(f) }
            .distinct()
        if (trafione.isEmpty()) return "Nie widzę aplikacji pasującej do „$fraza”."
        return trafione.joinToString("\n") { it.first + " → " + it.second }
    }

    // ---------- ulubione miejsca: „dom = Ulica 5, Lublin” (jedno w linii; edycja w Ustawienia → Aplikacje) ----------

    private const val KLUCZ_MIEJSC = "ulubione_miejsca"

    private fun miejsca(c: Context): List<Pair<String, String>> =
        Ustawienia.pobierz(c, KLUCZ_MIEJSC, "").lines().mapNotNull { l ->
            val i = l.indexOf('=')
            if (i <= 0) null else l.substring(0, i).trim() to l.substring(i + 1).trim()
        }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }

    /** Dopasowanie nazwy z odmianą: „dom”, „domu”, „do domu”; zwraca adres albo null. */
    private fun ulubione(c: Context, cel: String): String? {
        val k = Tekst.norm(cel).trim()
        for ((n, adres) in miejsca(c)) {
            val nn = Tekst.norm(n).trim()
            if (k == nn || (nn.length >= 3 && k.length >= 3 && (k.startsWith(nn) || nn.startsWith(k)))) return adres
        }
        return null
    }

    // ---------- własna aplikacja Nawigacja (pl.artsoft.nawigacja): lokalny serwer 127.0.0.1:8765, bez kodu dla klienta z telefonu ----------

    private const val PAKIET_NAW = "pl.artsoft.nawigacja"
    private const val SERWER = "http://127.0.0.1:8765"

    private fun http(sciezka: String, cialo: String? = null, limitMs: Int = 20000): String? = try {
        val u = java.net.URL(SERWER + sciezka)
        val p = u.openConnection() as java.net.HttpURLConnection
        p.connectTimeout = 2500
        p.readTimeout = limitMs
        if (cialo != null) {
            p.requestMethod = "POST"
            p.doOutput = true
            p.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            p.outputStream.use { it.write(cialo.toByteArray(Charsets.UTF_8)) }
        }
        val kod = p.responseCode
        val t = (if (kod in 200..299) p.inputStream else p.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        if (kod in 200..299) t else null
    } catch (e: Exception) { null }

    private fun serwerZyje(): Boolean = http("/api/mapy", null, 4000) != null

    /** Uruchamia aplikację Nawigacja i czeka (do ok. 12 s), aż odpowie jej lokalny serwer. */
    private fun uruchomIPoczekaj(c: Context): Boolean {
        if (serwerZyje()) return true
        val i = c.packageManager.getLaunchIntentForPackage(PAKIET_NAW) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        for (n in 1..12) {
            try { Thread.sleep(1000) } catch (e: Exception) { }
            if (serwerZyje()) return true
        }
        return false
    }

    private fun wspolrzedneUlubionych(): List<Triple<String, String, Pair<Double, Double>>> {
        val t = http("/api/ulubione") ?: return emptyList()
        return try {
            val a = org.json.JSONObject(t).optJSONArray("ulubione") ?: return emptyList()
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                Triple(it.optString("nazwa"), it.optString("typ"), Pair(it.getDouble("lat"), it.getDouble("lon")))
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun zNawigacjiUlubione(cel: String): Triple<String, String, Pair<Double, Double>>? {
        val k = Tekst.norm(cel).trim()
        if (k.length < 2) return null
        val lista = wspolrzedneUlubionych()
        for (x in lista) {
            val nn = Tekst.norm(x.first).trim()
            if (nn.isNotEmpty() && (k == nn || (nn.length >= 3 && k.length >= 3 && (k.startsWith(nn) || nn.startsWith(k))))) return x
        }
        // odmiana i dopiski: „do Lidla” ~ „Lidl Lublin”, „do mamy” ~ „Mama”: każde słowo celu musi być początkiem słowa z nazwy (pierwsze 4 litery)
        val sk = k.split(" ").filter { it.length >= 3 }
        if (sk.isNotEmpty()) {
            for (x in lista) {
                val sn = Tekst.norm(x.first).split(" ").filter { it.isNotEmpty() }
                if (sk.all { w -> sn.any { n -> n.startsWith(w.take(4)) || w.startsWith(n.take(4)) } }) return x
            }
        }
        val typ = when {
            k.startsWith("dom") -> "dom"
            k.startsWith("prac") -> "praca"
            else -> null
        }
        return if (typ == null) null else lista.firstOrNull { it.second == typ }
    }

    private fun szukajWNawigacji(fraza: String): Triple<String, String, Pair<Double, Double>>? {
        val t = http("/api/szukaj?q=" + Uri.encode(fraza)) ?: return null
        return try {
            val a = org.json.JSONArray(t)
            if (a.length() == 0) null else {
                val o = a.getJSONObject(0)
                Triple(o.optString("etykieta").ifBlank { o.optString("nazwa", fraza) }, "", Pair(o.getDouble("lat"), o.getDouble("lon")))
            }
        } catch (e: Exception) { null }
    }

    /** Ustawia cel w aplikacji Nawigacja: najpierw jej ulubione (dom/praca/nazwa), potem moje ulubione adresy z Jimiego, na końcu zwykłe wyszukiwanie. null = nie udało się. */
    private fun jedzDoNawigacji(c: Context, cel: String): String? {
        if (c.packageManager.getLaunchIntentForPackage(PAKIET_NAW) == null) return null
        if (!uruchomIPoczekaj(c)) return null
        var miejsce = zNawigacjiUlubione(cel)
        if (miejsce == null) {
            val adres = ulubione(c, cel)
            miejsce = szukajWNawigacji(adres ?: cel)
        }
        if (miejsce == null) return "W Nawigacji nie znalazłem miejsca „$cel”. Dodaj je do ulubionych w Nawigacji albo podaj pełny adres."
        val nazwa = if (miejsce.first.isBlank()) cel else miejsce.first
        val cialo = org.json.JSONObject().put("nazwa", nazwa).put("lat", miejsce.third.first).put("lon", miejsce.third.second).toString()
        val odp = http("/api/cel", cialo, 40000)
        if (odp == null) return "Nawigacja nie przyjęła celu „$nazwa” (brak sygnału GPS albo trasa jest właśnie liczona). Spróbuj jeszcze raz za chwilę."
        val i = c.packageManager.getLaunchIntentForPackage(PAKIET_NAW)
        if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i) }
        return "Prowadzę do: $nazwa (Nawigacja)."
    }

    private fun jedzDo(c: Context, cel: String, opis: String): String {
        val pm = c.packageManager
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(cel)))
        val etykieta = Tekst.norm(nazwaAplikacji(c))
        val obsluga = pm.queryIntentActivities(geo, 0)
            .firstOrNull { Tekst.norm(it.loadLabel(pm).toString()).contains(etykieta) }
        if (obsluga != null) {
            geo.setPackage(obsluga.activityInfo.packageName)
            geo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(geo)
            return "Prowadzę do: $opis."
        }
        // aplikacja nawigacji nie przyjmuje celu: używamy nawigacji, którą ma telefon (np. Mapy Google)
        val mapy = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(cel)))
        if (mapy.resolveActivity(pm) != null) {
            mapy.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(mapy)
            return "Prowadzę do: $opis (Mapy Google, bo „" + nazwaAplikacji(c) + "” nie przyjmuje celu od Jimiego)."
        }
        return uruchom(c) + " Cel „" + opis + "” wpisz w nawigacji, bo ta aplikacja jeszcze nie przyjmuje celu od Jimiego."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:zapamietaj|dodaj|zapisz)\\s+(?:ulubione\\s+)?miejsce\\s+(.+?)\\s+(?:to|adres|jako|pod adresem)\\s+(.+)$")) { c, d ->
            val nazwa = d.reszta(1).trim()
            val adres = d.reszta(2).trim()
            if (nazwa.isEmpty() || adres.isEmpty()) return@Polecenie "Powiedz: zapamiętaj miejsce dom adres ulica numer miasto."
            val reszta = miejsca(c).filter { Tekst.norm(it.first) != Tekst.norm(nazwa) }
            Ustawienia.zapisz(c, KLUCZ_MIEJSC, (reszta + (nazwa to adres)).joinToString("\n") { it.first + " = " + it.second })
            "Zapamiętałem miejsce „$nazwa”: $adres."
        },
        Polecenie(Regex("^(?:jimi )?(?:jakie mam |pokaz |wymien )?ulubione miejsca$")) { c, _ ->
            val zNaw = wspolrzedneUlubionych()
            if (zNaw.isNotEmpty()) return@Polecenie "Ulubione w Nawigacji: " + zNaw.joinToString(", ") { it.first } + ". Powiedz: prowadź do <nazwa>."
            val l = miejsca(c)
            if (l.isEmpty()) "Nie masz jeszcze ulubionych miejsc. Powiedz: zapamiętaj miejsce dom adres …, albo wpisz je w ustawieniach → Aplikacje."
            else l.joinToString("\n") { it.first + " → " + it.second }
        },
        Polecenie(Regex("^(?:jimi )?(?:zamknij|wylacz|zakoncz|zatrzymaj|zabij)\\s+(?:mi\\s+)?(?:moja\\s+|moje\\s+)?(?:nawigacj\\w*|mape|mapy)$")) { c, _ ->
            zamknij(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:pokaz|wymien|znajdz) aplikacje (.+)$")) { c, d ->
            val f = d.reszta(1)
            if (f.isEmpty()) null else pokazAplikacje(c, f)
        },
        Polecenie(Regex("^(?:jimi )?(?:wlacz|uruchom|otworz|odpal|pokaz)\\s+(?:mi\\s+)?(?:moja\\s+|moje\\s+)?(?:nawigacj\\w*|mape|mapy)$")) { c, _ ->
            uruchom(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:nawiguj|prowadz|jedz|dojedz|wyznacz trase|wyznacz droge|trasa|droga)\\s+(?:mnie\\s+)?(?:do|na)\\s+(.+)$")) { c, d ->
            val cel = d.reszta(1)
            if (cel.isEmpty()) return@Polecenie "Dokąd jedziemy?"
            jedzDoNawigacji(c, cel)?.let { return@Polecenie it }
            val adres = ulubione(c, cel)
            if (adres != null) jedzDo(c, adres, cel + " (" + adres + ")") else jedzDo(c, cel, cel)
        }
    )
}
