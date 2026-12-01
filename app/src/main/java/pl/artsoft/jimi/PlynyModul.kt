package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Dobór olejów i płynów do aut popularnych w Europie: silnik, skrzynia, mosty i reduktory, chłodzenie, hamulce, wspomaganie, sprzęgło.
 * Dane szuka AI z wyszukiwaniem w internecie (Gemini pierwszy), bez zgadywania. Odpowiedzi zapamiętuje w telefonie. © Artur Knez
 */
object PlynyModul : Modul {
    override val id = "plyny"
    override val nazwa = "Oleje i płyny do aut"
    override val ikona = "🛢"
    override val przyklady = listOf(
        "jaki olej do Golfa 7 1.6 TDI 2015",
        "jaki płyn chłodniczy do Octavii III 1.4 TSI",
        "jaki olej do skrzyni biegów Toyota RAV4 2.0 2012",
        "jakie płyny do Dacii Duster 4x4 (silnik, skrzynia, most, reduktor)",
        "podaj płyn hamulcowy do Forda Focusa mk3"
    )

    private val MARKI = Regex("\\b(?:volkswagen\\w*|vw\\w*|golf\\w*|passat\\w*|polo\\w*|tiguan\\w*|touran\\w*|caddy\\w*|troc\\w*|skoda\\w*|octavi\\w*|fabi\\w*|superb\\w*|kodiaq\\w*|kamiq\\w*|karoq\\w*|rapid\\w*|audi\\w*|bmw\\w*|mercedes\\w*|sprinter\\w*|opel\\w*|astr\\w*|corsa\\w*|corsy\\w*|insignia\\w*|mokka\\w*|zafir\\w*|ford\\w*|focus\\w*|fiest\\w*|kug\\w*|mondeo\\w*|transit\\w*|renault\\w*|clio\\w*|megane\\w*|captur\\w*|kadjar\\w*|scenic\\w*|trafic\\w*|master\\w*|peugeot\\w*|partner\\w*|boxer\\w*|citroen\\w*|berlingo\\w*|jumper\\w*|toyota\\w*|corolla\\w*|yaris\\w*|rav\\w*|auris\\w*|avensis\\w*|hilux\\w*|aygo\\w*|hyundai\\w*|tucson\\w*|kona\\w*|kia\\w*|sportage\\w*|ceed\\w*|sorento\\w*|picanto\\w*|fiat\\w*|seicento\\w*|cinquecento\\w*|panda\\w*|punto\\w*|tipo\\w*|ducato\\w*|doblo\\w*|qubo\\w*|fiorino\\w*|stilo\\w*|bravo\\w*|brava\\w*|multipla\\w*|dacia\\w*|duster\\w*|sandero\\w*|logan\\w*|lodgy\\w*|dokker\\w*|seat\\w*|leon\\w*|ibiza\\w*|ateca\\w*|arona\\w*|volvo\\w*|suzuki\\w*|swift\\w*|vitar\\w*|sx4\\w*|jimny\\w*|honda\\w*|civic\\w*|jazz\\w*|mazda\\w*|nissan\\w*|qashqai\\w*|juke\\w*|micra\\w*|mitsubishi\\w*|outlander\\w*|jeep\\w*|land\\w*|range\\w*|discovery\\w*|defender\\w*|mini\\w*|smart\\w*|alfa\\w*|giulietta\\w*|lancia\\w*|chevrolet\\w*|cruze\\w*|subaru\\w*|forester\\w*|porsche\\w*|cayenne\\w*|macan\\w*|tesla\\w*|lexus\\w*|saab\\w*|lada\\w*|niva\\w*|ssangyong\\w*|iveco\\w*|daily\\w*)\\b|\\b(?:a[1-8]|q[2-8]|x[1-6]|c[1-5]|i[1-4]0|xc[469]0|v[46]0|500|126|uno|208|308|2008|3008|508|cr-?v|x-trail|seri\\w* [1-8]|klas\\w* [abcesgv]|mx-?5)\\b")
    private val CO = Regex("\\b(olej\\w*|plyn\\w*|chlodnic\\w*|wspomagan\\w*|sprzegl\\w*|hamulc\\w*|filtr\\w*|filtron\\w*)\\b")
    private val CZASOWNIK = Regex("\\b(?:jaki|jakie|jaka|jakiego|jakim|dobierz|podaj|czym zalac|co wlac|co zalac|ile oleju|ile plynu|czym uzupelnic)\\b")

    private var oczekuje: String? = null
    private var oczekujeT = 0L
    private var rundy = 0

    private fun plik(c: Context) = File(c.filesDir, "oleje_plyny.json")
    private fun cache(c: Context): JSONObject = try { JSONObject(plik(c).readText()) } catch (e: Exception) { JSONObject() }

    private fun zapytaj(c: Context, tekst: String): String {
        val klucz = Tekst.norm(tekst)
        val zapisane = cache(c).optString(klucz)
        if (zapisane.isNotEmpty()) return zapisane
        val dost = Ustawienia.dostawcy(c).sortedBy { if (it.typ == Dostawca.Typ.GEMINI) 0 else 1 }
        if (dost.isEmpty()) return "Do doboru płynów potrzebny jest klucz API (⚙)."
        val polecenie = "Dobierz oleje i płyny eksploatacyjne według pytania użytkownika: \"" + tekst + "\".\n" +
            "ZAKRES: jeśli pytanie dotyczy jednej pozycji, podaj tylko ją; jeśli ogólnie płynów lub nie wskazano pozycji, podaj wszystkie: olej silnikowy (lepkość, norma ACEA lub API, dopuszczenie producenta np. VW 504 00 lub MB 229.51, ilość z filtrem), " +
            "olej skrzyni biegów (manualna, automatyczna lub DSG: typ i norma, ilość), przekładnia rozdzielcza, most i dyferencjał, reduktor (jeśli auto ma napęd 4x4; norma np. API GL-5 i lepkość), " +
            "płyn chłodniczy (typ lub norma np. G12evo, mieszanie z wodą), płyn hamulcowy (DOT), płyn wspomagania kierownicy (ATF, CHF, Pentosin, albo informacja, że wspomaganie jest elektryczne i płynu nie ma), płyn układu sterowania sprzęgła (zwykle ten sam co hamulcowy, albo inny), a także filtry marki Filtron: filtr oleju, powietrza, kabinowy (przeciwpyłkowy lub węglowy) i paliwa, z numerem katalogowym Filtron (sprawdź w katalogu Filtron).\n" +
            "ZASADY: korzystaj z wyszukiwania (w pierwszej kolejności rekomendacje z selektorów TotalEnergies i Mobil, potem instrukcje producentów aut). Nie wymyślaj i nie zgaduj. Gdy rocznik, silnik lub skrzynia zmieniają wynik, a pytanie ich nie podaje, zadaj JEDNO krótkie pytanie doprecyzowujące, w którym zapytasz naraz o wszystkie brakujące dane (pojemność i typ silnika, moc w KM, rocznik, paliwo, skrzynia, napęd), zamiast odpowiadać; pytanie zakończ znakiem zapytania. Gdy użytkownik już odpowiedział na takie pytanie, nie pytaj ponownie, tylko podaj wynik (przy braku danych podaj najczęstszą wersję i zaznacz to). " +
            "Przy pozycji, której nie jesteś pewien, napisz: do sprawdzenia w instrukcji obsługi. Odpowiedz po polsku, zwykłymi zdaniami, jedna krótka linia na pozycję, bez markdown i bez gwiazdek (odpowiedź jest czytana na głos). " +
            "Na końcu jedno zdanie z przypomnieniem, że dopuszczenie producenta jest na korku wlewu i w instrukcji auta."
        val o = Ai.zapytaj(dost, listOf(Wiad("user", polecenie)))
        val wynik = Akcje.wyodrebnij(o.tekst).tekst.trim()
        if (wynik.isEmpty()) return "Nie udało się dobrać. Spróbuj podać markę, model, rocznik i silnik."
        // zapamiętujemy tylko pełne odpowiedzi, nie pytania doprecyzowujące
        if (!wynik.trimEnd().endsWith("?")) try { val ca = cache(c); ca.put(klucz, wynik); plik(c).writeText(ca.toString()) } catch (e: Exception) { }
        return wynik
    }

    private val POPULARNE = listOf(
        "Volkswagen Golf VII 1.6 TDI", "Volkswagen Golf VI 1.4 TSI", "Volkswagen Passat B8 2.0 TDI", "Volkswagen Polo 1.2 TSI", "Volkswagen Tiguan 2.0 TDI 4Motion",
        "Volkswagen Caddy 2.0 TDI", "Skoda Octavia III 1.4 TSI", "Skoda Octavia II 1.9 TDI", "Skoda Fabia III 1.0 MPI", "Skoda Superb III 2.0 TDI", "Skoda Kodiaq 2.0 TDI 4x4",
        "Audi A4 B8 2.0 TDI", "Audi A3 8V 1.4 TFSI", "Audi A6 C7 3.0 TDI", "BMW seria 3 F30 320d", "BMW seria 5 E60 525d", "BMW X3 F25 xDrive20d",
        "Mercedes klasy C W204 220 CDI", "Mercedes klasy E W212 220 CDI", "Mercedes Sprinter 2.2 CDI",
        "Opel Astra J 1.6", "Opel Astra H 1.7 CDTI", "Opel Corsa D 1.2", "Opel Insignia A 2.0 CDTI", "Opel Mokka 1.4 Turbo",
        "Ford Focus mk3 1.6 TDCi", "Ford Focus mk2 1.6", "Ford Fiesta mk7 1.25", "Ford Mondeo mk4 2.0 TDCi", "Ford Kuga 2.0 TDCi 4x4", "Ford Transit 2.2 TDCi",
        "Renault Clio IV 0.9 TCe", "Renault Megane III 1.5 dCi", "Renault Captur 1.5 dCi", "Renault Trafic 1.6 dCi",
        "Peugeot 208 1.2 PureTech", "Peugeot 307 1.6 HDi", "Peugeot 308 1.6 HDi", "Citroen C3 1.2 PureTech", "Citroen Berlingo 1.6 HDi",
        "Toyota Corolla E15 1.6", "Toyota Yaris 1.33", "Toyota RAV4 2.0 4x4", "Toyota Avensis T27 2.0 D-4D", "Toyota Auris 1.6",
        "Hyundai i30 1.6 CRDi", "Hyundai Tucson 1.6 GDI", "Kia Ceed 1.6 CRDi", "Kia Sportage 2.0 CRDi 4x4", "Fiat Punto 1.2", "Fiat Panda 1.2", "Fiat Seicento 1.1", "Fiat Ducato 2.3 Multijet",
        "Dacia Duster 1.5 dCi 4x4", "Dacia Sandero 0.9 TCe", "Dacia Logan 1.2 16V", "Seat Leon 1.4 TSI", "Seat Ibiza 1.2 TSI", "Volvo V50 1.6 D", "Volvo XC60 2.4 D5 AWD",
        "Suzuki Swift 1.2", "Suzuki SX4 1.6 4x4", "Mazda 3 2.0 Skyactiv", "Mazda CX-5 2.2 SkyActiv-D", "Honda Civic 1.8", "Nissan Qashqai 1.5 dCi", "Mitsubishi Outlander 2.0 4x4"
    )
    @Volatile private var budowa = false
    private fun kluczBazy(m: String) = "baza:" + Tekst.norm(m)

    @Volatile private var postepGotowe = 0
    @Volatile private var postepAktualne = ""
    /** Dla paska na ekranie czatu: (trwa, gotowe, razem, aktualne auto). */
    fun postep(): List<Any> = listOf(budowa, postepGotowe, POPULARNE.size, postepAktualne)
    private const val KANAL_BAZY = "jimi_baza_olejow"
    private const val ID_BAZY = 6120

    private fun pasek(c: Context, tekst: String, koniec: Boolean) {
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.createNotificationChannel(android.app.NotificationChannel(KANAL_BAZY, "Budowa bazy olejów", android.app.NotificationManager.IMPORTANCE_LOW))
            val b = android.app.Notification.Builder(c, KANAL_BAZY)
                .setSmallIcon(R.drawable.ic_jimi_stat)
                .setContentTitle("Jimi: baza olejów " + postepGotowe + " / " + POPULARNE.size)
                .setContentText(tekst)
                .setContentIntent(android.app.PendingIntent.getActivity(c, 0, android.content.Intent(c, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE))
                .setOnlyAlertOnce(true)
            if (koniec) b.setAutoCancel(true) else b.setOngoing(true).setProgress(POPULARNE.size, postepGotowe, false)
            nm.notify(ID_BAZY, b.build())
        } catch (e: Exception) { }
    }

    private fun budujBaze(c: Context) {
        if (budowa) return
        budowa = true
        Thread {
            var dodane = 0
            var bledy = 0
            var przerwane = ""
            postepGotowe = 0
            Postep.start("baza", "Budowa bazy olejów", POPULARNE.size)
            try {
                for (m in POPULARNE) {
                    val k = kluczBazy(m)
                    postepAktualne = m
                    Postep.ustaw("baza", postepGotowe, -1, m)
                    if (cache(c).optString(k).contains("Filtron")) { postepGotowe++; continue }
                    pasek(c, "Teraz: $m", false)
                    val dost = Ustawienia.dostawcy(c).filter { it.typ == Dostawca.Typ.GEMINI }   // tylko Gemini: baza nie zjada limitów Groq i OpenRouter
                    if (dost.isEmpty()) { przerwane = "brak klucza Gemini w ustawieniach"; break }
                    val polecenie = "Dobierz WSZYSTKIE oleje i płyny eksploatacyjne dla: $m (wersja europejska). Korzystaj z wyszukiwania, w pierwszej kolejności z rekomendacji selektorów TotalEnergies i Mobil, potem z instrukcji producenta. Nie zgaduj. " +
                        "Pozycje: olej silnikowy (lepkość, norma, ilość z filtrem), olej skrzyni, przekładnia rozdzielcza/most/reduktor (jeśli jest), płyn chłodniczy, hamulcowy, wspomagania, sprzęgła, oraz filtry Filtron z numerami katalogowymi z katalogu Filtron: filtr oleju, powietrza, kabinowy, paliwa. Przy niepewnej pozycji napisz: do sprawdzenia w instrukcji. " +
                        "Po polsku, jedna krótka linia na pozycję, bez markdown i gwiazdek. Nie zadawaj pytań. Nie podawaj numeru filtra, jeśli go nie znalazłeś w katalogu Filtron: napisz wtedy do sprawdzenia w katalogu Filtron."
                    try {
                        val w = Akcje.wyodrebnij(Ai.zapytaj(dost, listOf(Wiad("user", polecenie))).tekst).tekst.trim()
                        if (w.isNotEmpty() && !w.endsWith("?") && w.length > 60 && w.contains("Filtron")) {
                            val ca = cache(c); ca.put(k, "$m (najczęstsza wersja):\n$w"); plik(c).writeText(ca.toString()); dodane++
                        }
                    } catch (e: Exception) { if (++bledy >= 5) { przerwane = "5 błędów z rzędu (limit klucza?)"; break } }
                    postepGotowe++
                    Thread.sleep(4000)   // oszczędzamy limit darmowego klucza
                }
            } finally { budowa = false; postepAktualne = ""; Postep.koniec("baza") }
            val koniec = if (przerwane.isEmpty()) "Gotowe. Dodano $dodane aut." else "Przerwano: $przerwane. Powiedz „zbuduj bazę olejów”, by dokończyć."
            pasek(c, koniec, true)
            try { Mowa.powiedz(c, if (przerwane.isEmpty()) "Baza olejów gotowa. Dodałem $dodane aut." else "Budowa bazy olejów przerwana. $przerwane.") } catch (e: Exception) { }
        }.start()
    }

    /** Szukanie w lokalnej bazie: dopasowanie, gdy wszystkie słowa modelu (bez silnika) występują w pytaniu; pomijamy, gdy pytanie podaje własny silnik. */
    private fun zBazy(c: Context, n: String): String? {
        // pytanie z własnym silnikiem, mocą lub rocznikiem idzie do AI (doprecyzowanie), baza odpowiada tylko na ogólne pytanie o model
        if (Regex("\\b(?:\\d \\d|tdi|tsi|tfsi|hdi|dci|cdi|cdti|tdci|km|kw|diesel|benzyn\\w*|rocznik|\\d{4})\\b").containsMatchIn(n)) return null
        val ca = cache(c)
        val trafione = ArrayList<String>()
        val it = ca.keys()
        while (it.hasNext()) {
            val k = it.next(); if (!k.startsWith("baza:")) continue
            val model = k.removePrefix("baza:").split(" ").getOrNull(1) ?: continue
            val rdz = if (model.length > 4) model.dropLast(1) else model
            if (Regex("\\b" + rdz + "\\w*").containsMatchIn(n)) trafione.add(k)
        }
        if (trafione.size != 1) return null   // kilka generacji lub brak: pytamy AI, które dopyta o szczegóły
        return ca.optString(trafione[0]) + "\nJeśli masz inny silnik lub rocznik, powiedz jaki, to sprawdzę dokładniej."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:zbuduj|uzupelnij|zrob|aktualizuj) (?:lokalna )?baze (?:olejow|plynow)(?: i plynow)?$")) { c, _ ->
            budujBaze(c)
            "Zaczynam budować bazę olejów i płynów dla ${POPULARNE.size} popularnych aut. Działa w tle, kilkanaście minut, powiem, gdy skończę."
        },
        Polecenie(Regex("^(?:jimi )?jak (?:idzie|stoi|wyglada) (?:budowa )?(?:baza|bazy|bazie) (?:olejow|plynow)$")) { _, _ ->
            if (budowa) "Baza olejów: $postepGotowe z ${POPULARNE.size}. Teraz: $postepAktualne." else "Budowa bazy nie trwa. Powiedz „zbuduj bazę olejów”."
        },
        Polecenie(Regex("^(?:jimi )?(?:ile|co) (?:jest )?(?:w )?(?:bazie|bazy) (?:olejow|plynow)$")) { c, _ ->
            val ca = cache(c); var b = 0; var r = 0; val it = ca.keys()
            while (it.hasNext()) if (it.next().startsWith("baza:")) b++ else r++
            "W bazie jest $b aut z listy popularnych i $r zapamiętanych odpowiedzi."
        },
        Polecenie(Regex("^(?:jimi )?(?:wyczysc|zapomnij) (?:zapisane )?(?:oleje|plyny)$")) { c, _ ->
            try { plik(c).delete() } catch (e: Exception) { }
            "Wyczyściłem zapisane dobory olejów i płynów."
        },
        Polecenie(Regex("^.+$")) { c, d ->
            val n = d.n
            val pyt = oczekuje
            if (pyt != null && System.currentTimeMillis() - oczekujeT < 10 * 60_000L && rundy < 3) {
                // odpowiedź na pytanie doprecyzowujące Jimiego (silnik, moc, rocznik)
                if (Regex("^(?:jimi )?(?:anuluj|nie|dosc|nic|zostaw)$").containsMatchIn(n)) { oczekuje = null; return@Polecenie "Dobrze, anulowałem." }
                val razem = pyt + "\nDoprecyzowanie użytkownika: " + d.reszta(0).ifEmpty { d.n }
                rundy++
                val w = zapytaj(c, razem)
                if (w.trimEnd().endsWith("?")) { oczekuje = razem; oczekujeT = System.currentTimeMillis() } else { oczekuje = null; rundy = 0 }
                return@Polecenie w
            }
            if (n.contains("vitar") || n.contains("moj")) return@Polecenie null   // własne auto Artura: instrukcja serwisowa (Podrecznik)
            if (!CZASOWNIK.containsMatchIn(n) || !CO.containsMatchIn(n) || !MARKI.containsMatchIn(n)) return@Polecenie null
            val tekst = d.reszta(0).ifEmpty { d.n }
            rundy = 0
            zBazy(c, n)?.let { return@Polecenie it }
            val w = zapytaj(c, tekst)
            if (w.trimEnd().endsWith("?")) { oczekuje = tekst; oczekujeT = System.currentTimeMillis() } else oczekuje = null
            w
        }
    )
}
