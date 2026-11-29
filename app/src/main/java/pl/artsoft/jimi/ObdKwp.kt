package pl.artsoft.jimi

import android.content.Context

/**
 * Moduły Suzuki Grand Vitara II przez KWP2000 (ISO 14230-4, szybka inicjalizacja) na adapterze ELM327.
 * TYLKO ODCZYT. Do auta trafia wyłącznie to, co przepuszcza [dozwolone]: biała lista z Jimiego na CM5
 * (usługi 18, 1A, 3E, 82; komendy AT: Z, E0, L0, S0, H0, SP5, KW0/1, SH, ST, FI, PC) oraz usługa 21 tylko dla par
 * (moduł, ramka) używanych w OBDscan. Kasowania, zapisu, kodowania i testów wykonawczych tu nie ma i nie będzie.
 */
object ObdKwp {

    class Modul(val id: String, val nazwa: String, val adres: String, val ramka: String, val parametry: List<Parametr>)
    class Parametr(val nazwa: String, val tekst: (IntArray) -> String)

    class Wynik(val modul: Modul, val odpowiedzial: Boolean, val kody: List<String>)

    private val AT = Regex("^AT(Z|E0|L0|S0|H0|SP5|KW[01]|SH[0-9A-F]{6}|ST[0-9A-F]{1,2}|FI|PC)$")
    private val HEX = Regex("^[0-9A-F]{2,16}( [0-9])?$")
    private val PARY21 = setOf(
        "29:2100", "29:2108", "21:2108", "59:2108", "5A:2108", "99:2108", "11:2100"
    )
    @Volatile private var adresAktualny = ""

    /** Kontrola wywoływana przed każdym zapisem do adaptera. Zwraca false = nic nie jest wysyłane. */
    fun dozwolone(komenda: String): Boolean {
        val k = komenda.trim().uppercase()
        if (k.startsWith("AT")) {
            val ok = AT.matches(k)
            if (ok && k.startsWith("ATSH") && k.length == 10) adresAktualny = k.substring(6, 8)
            return ok
        }
        if (!HEX.matches(k)) return false
        val dane = k.substringBefore(" ")
        return when (dane.substring(0, 2)) {
            "18", "1A", "3E", "82" -> true
            "21" -> PARY21.contains("$adresAktualny:$dane")
            else -> false
        }
    }

    private fun wyslij(k: String, limit: Long = 3000): String {
        if (!dozwolone(k)) return "ZABLOKOWANO"
        return Obd.cmd(k, limit)
    }

    // ---------- definicje modułów (z OBDscan na CM5, moduly_suzuki.json) ----------

    private fun b(r: IntArray, i: Int): Int? = if (i in r.indices) r[i] else null
    private fun napiecie(r: IntArray, i: Int, mnoznik: Double): String =
        b(r, i)?.let { if (it == 0xFF) "brak" else String.format(java.util.Locale("pl", "PL"), "%.1f V", it * mnoznik / 255.0) } ?: "–"
    private fun bit(r: IntArray, i: Int, maska: Int): Boolean? = b(r, i)?.let { (it and maska) != 0 }
    private fun tak(v: Boolean?, t: String, n: String): String = if (v == null) "–" else if (v) t else n
    private fun surowa(r: IntArray, i: Int): String = b(r, i)?.let { String.format("0x%02X (%d)", it, it) } ?: "–"
    private fun predkoscKola(r: IntArray, i: Int): String = b(r, i)?.let { if (it == 0xFF) "brak" else "$it km/h" } ?: "–"

    val silnik = Modul("silnik", "Silnik", "11", "2100", listOf(
        Parametr("Poziom paliwa") { r -> b(r, 54)?.let { if (it == 0xFF) "brak" else (it * 100 / 255).toString() + " %" } ?: "–" }
    ))
    val abs = Modul("abs", "ABS/ESP", "29", "2100", listOf(
        Parametr("Prędkość koła: prawe przednie") { r -> predkoscKola(r, 9) },
        Parametr("Prędkość koła: lewe przednie") { r -> predkoscKola(r, 10) },
        Parametr("Prędkość koła: prawe tylne") { r -> predkoscKola(r, 11) },
        Parametr("Prędkość koła: lewe tylne") { r -> predkoscKola(r, 12) },
        Parametr("Przyspieszenie wzdłużne (~)") { r -> b(r, 13)?.let { if (it == 0xFF) "brak" else String.format(java.util.Locale("pl", "PL"), "%.2f G", (it - 128) * 0.02) } ?: "–" },
        Parametr("Napięcie akumulatora (~)") { r -> napiecie(r, 14, 20.0) },
        Parametr("Hamulec (włącznik)") { r -> tak(bit(r, 17, 0x01), "włączony", "wyłączony") }
    ))
    val wd4 = Modul("4wd", "4WD", "21", "2108", listOf(
        Parametr("Położenie pokrętła 4WD") { r ->
            val sel = b(r, 20)
            val bieg = b(r, 21)
            if (sel == null || bieg == null) "–" else when (Pair(sel, bieg)) {
                Pair(59, 107) -> "N (neutral)"
                Pair(107, 59) -> "4H"
                Pair(202, 59) -> "4H LOCK"
                Pair(59, 202) -> "4L LOCK"
                else -> "nieznane (selektor $sel, bieg $bieg)"
            }
        },
        Parametr("Napięcie akumulatora") { r -> napiecie(r, 19, 20.0) },
        Parametr("Selektor (wartość surowa)") { r -> surowa(r, 20) },
        Parametr("Bieg (wartość surowa)") { r -> surowa(r, 21) }
    ))
    val srs = Modul("srs", "SRS", "59", "2108", listOf(
        Parametr("Liczba kanałów") { r -> b(r, 9)?.let { if (it == 0xFF) "brak" else it.toString() } ?: "–" },
        Parametr("Napięcie akumulatora") { r -> napiecie(r, 11, 20.0) },
        Parametr("Napięcie rezerwowe (kondensator)") { r -> napiecie(r, 12, 40.0) }
    ))
    val bcm = Modul("bcm", "BCM", "5A", "2108", listOf(
        Parametr("Drzwi kierowcy") { r -> tak(bit(r, 33, 0x20), "OTWARTE", "zamknięte") },
        Parametr("Pozostałe drzwi / klapa") { r -> tak(bit(r, 33, 0x40), "OTWARTE", "zamknięte") },
        Parametr("Pas kierowcy") { r -> tak(bit(r, 34, 0x40), "zapięty", "odpięty") },
        Parametr("Hamulec ręczny") { r -> tak(bit(r, 34, 0x02), "zaciągnięty", "zwolniony") },
        Parametr("Zamek centralny (teraz)") { r ->
            val v = b(r, 33)
            if (v == null) "–" else if ((v and 0x08) != 0) "ZAMYKANIE" else if ((v and 0x10) != 0) "OTWIERANIE" else "bez zmian"
        },
        Parametr("Światła mijania") { r -> tak(bit(r, 34, 0x08), "włączone", "wyłączone") },
        Parametr("Światła postojowe") { r ->
            val a = bit(r, 32, 0x04)
            val c = bit(r, 34, 0x10)
            if (a == null || c == null) "–" else tak(a || c, "włączone", "wyłączone")
        },
        Parametr("Przeciwmgielne przednie") { r -> tak(bit(r, 33, 0x01), "włączone", "wyłączone") },
        Parametr("Wycieraczka tylna") { r ->
            val v = b(r, 32)
            if (v == null) "–" else if ((v and 0x20) != 0) "2 bieg" else if ((v and 0x40) != 0) "1 bieg" else "wyłączona"
        },
        Parametr("Napięcie (BCM, ~)") { r -> napiecie(r, 16, 20.0) },
        Parametr("Temperatura (prawdopodobnie zewn.; surowa)") { r -> surowa(r, 17) },
        Parametr("Czujnik BCM (bajt 12, surowy)") { r -> surowa(r, 12) }
    ))
    val hvac = Modul("hvac", "Panel nawiewu", "99", "2108", listOf(
        Parametr("Siła nadmuchu") { r ->
            val a = b(r, 51)
            if (a == null) "–" else {
                val v = a / 10.0
                val proc = if (v <= 0.5) 0 else if (v <= 4.0) maxOf(1, Math.round(100.0 / 15 * v / 4.0).toInt())
                else minOf(100, Math.round(100.0 / 15 + (100 - 100.0 / 15) * (v - 4.0) / (13.6 - 4.0)).toInt())
                "$proc % (" + String.format(java.util.Locale("pl", "PL"), "%.1f", v) + " V)"
            }
        },
        Parametr("Pokrętło dmuchawy") { r -> b(r, 11)?.let { if (it == 0) "OFF" else "poziom $it z 9" } ?: "–" },
        Parametr("Pokrętło temperatury") { r ->
            b(r, 9)?.let { if (it == 0) "max ZIMNO" else if (it >= 0x28) "max CIEPŁO" else Math.round(it * 100.0 / 40).toString() + " % w stronę ciepła" } ?: "–"
        },
        Parametr("Nawiew (surowy)") { r -> surowa(r, 10) },
        Parametr("Recyrkulacja") { r -> tak(bit(r, 63, 0x04), "WŁĄCZONA", "wyłączona") },
        Parametr("Klapa wlotu powietrza (położenie)") { r -> surowa(r, 46) },
        Parametr("Ogrzewanie tylnej szyby") { r -> tak(bit(r, 62, 0x08), "WŁĄCZONE", "wyłączone") },
        Parametr("Temperatura (~ płyn chłodzący; surowa)") { r -> surowa(r, 18) }
    ))

    /** Moduły, które auto faktycznie ma (AT/CVT, TPMS i PS są wyłączone w danych auta). Kolejność jak w „sprawdź samochód”. */
    val moduly: List<Modul> = listOf(silnik, abs, wd4, bcm, hvac, srs)

    // ---------- sesja KWP ----------

    /** Ustawia adapter pod KWP: protokół 5 i słowa kluczowe. Wołać raz przed pierwszym modułem. */
    fun przygotuj(): Boolean {
        Obd.kwp = true
        for (k in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP5", "ATKW1")) wyslij(k, 2000)
        Thread.sleep(500)
        return true
    }

    /** Szybka inicjalizacja modułu. True, gdy moduł się odezwał. */
    fun start(m: Modul): Boolean {
        wyslij("ATSH81${m.adres}F1", 2000)
        wyslij("ATST19", 2000)
        Thread.sleep(400)
        val r = wyslij("ATFI", 5000)
        if (!r.contains("OK") || r.contains("ERROR")) return false
        wyslij("ATSH80${m.adres}F1", 2000)
        return true
    }

    fun koniec() {
        wyslij("82", 2000)
        wyslij("ATPC", 2000)
        Thread.sleep(400)
    }

    /** Wraca do zwykłego OBD-II (tryb 01): reset adaptera i automatyczny protokół. */
    fun przywroc() {
        for (k in listOf("ATZ")) wyslij(k, 5000)
        for (k in listOf("ATE0", "ATL0", "ATS0", "ATH0")) wyslij(k, 2000)
        Obd.cmd("ATSP0", 2000) // powrót do automatycznego protokołu OBD-II (nie jest to zapis do auta)
        Obd.kwp = false
    }

    /** Pierwsza linia odpowiedzi zaczynająca się od [prefiks], jako bajty. */
    private fun bajty(r: String, prefiks: String): IntArray? {
        for (linia in r.split("\n")) {
            val z = linia.replace(" ", "").replace(Regex("^[0-9A-F]:"), "")
            if (z.startsWith(prefiks)) {
                val w = ArrayList<Int>()
                var k = 0
                while (k + 1 < z.length) {
                    val v = z.substring(k, k + 2).toIntOrNull(16) ?: break
                    w.add(v)
                    k += 2
                }
                return w.toIntArray()
            }
        }
        return null
    }

    /** Odczyt kodów usterek (usługa 18, trzy warianty zapytania) w już uruchomionej sesji modułu. */
    fun kody(): Pair<Boolean, List<String>> {
        for (z in listOf("18008000 1", "18004000 1", "18000000 1")) {
            val b = bajty(wyslij(z, 3000), "58") ?: continue
            if (b.size < 2) continue
            val n = b[1]
            val lista = ArrayList<String>()
            var i = 2
            var licznik = 0
            while (licznik < n && i + 1 < b.size) {
                val kod = b[i] * 256 + b[i + 1]
                i += 3
                licznik++
                if (kod == 0) continue
                lista.add("" + "PCBU"[kod shr 14] + ((kod shr 12) and 3) + String.format("%03X", kod and 0xFFF))
            }
            return Pair(true, lista.distinct())
        }
        return Pair(false, emptyList())
    }

    /** Jeden odczyt ramki danych (21xx) w sesji; zwraca całą odpowiedź (r[0] = 0x61) albo null. */
    fun ramka(m: Modul): IntArray? = bajty(wyslij(m.ramka + " 1", 3000), "61")

    /** Poziom paliwa z silnika (2100, bajt 54) w osobnej krótkiej sesji KWP; null, gdy brak odczytu. */
    fun paliwoProc(): Int? {
        var wynik: Int? = null
        try {
            przygotuj()
            if (start(silnik)) {
                val r = ramka(silnik)
                if (r != null && r.size >= 55 && r[0] == 0x61 && r[54] != 0xFF) wynik = r[54] * 100 / 255
            }
        } catch (e: Exception) {
        } finally {
            try { koniec() } catch (e: Exception) { }
            przywroc()
        }
        return wynik
    }

    // ---------- „sprawdź samochód” ----------

    class Raport(val wyniki: List<Wynik>, val drzwiKierowcy: Boolean?, val drzwiInne: Boolean?, val pasZapiety: Boolean?, val blad: String?)

    /** Sekwencja Jimiego na CM5: kody ze wszystkich modułów i stan nadwozia z BCM (3 zgodne odczyty). Limit 10 s na moduł, 90 s całość. */
    fun sprawdzSamochod(c: Context): Raport {
        val koniecCalosci = System.currentTimeMillis() + 90_000
        val wyniki = ArrayList<Wynik>()
        var dk: Boolean? = null
        var di: Boolean? = null
        var pas: Boolean? = null
        try {
            przygotuj()
            var pierwszy = true
            for (m in moduly) {
                if (System.currentTimeMillis() > koniecCalosci) break
                val tm = System.currentTimeMillis() + 10_000
                val ok = start(m)
                if (!ok) {
                    if (pierwszy && m.id == "silnik") {
                        // brak odpowiedzi silnika = auto nie odpowiada na KWP (zapłon wyłączony)
                        koniec()
                        return Raport(emptyList(), null, null, null, "zaplon")
                    }
                    wyniki.add(Wynik(m, false, emptyList()))
                    koniec()
                    continue
                }
                pierwszy = false
                val (odp, k) = if (System.currentTimeMillis() < tm) kody() else Pair(false, emptyList())
                wyniki.add(Wynik(m, odp, k))
                if (m.id == "bcm" && System.currentTimeMillis() < koniecCalosci) {
                    val odczyty = ArrayList<IntArray>()
                    for (i in 0 until 3) {
                        val r = ramka(m)
                        if (r != null && r.size >= 35 && r[0] == 0x61) odczyty.add(r)
                    }
                    if (odczyty.size == 3) {
                        val a = odczyty.map { (it[33] and 0x20) != 0 }.distinct()
                        val bb = odczyty.map { (it[33] and 0x40) != 0 }.distinct()
                        val p = odczyty.map { (it[34] and 0x40) != 0 }.distinct()
                        if (a.size == 1) dk = a[0]
                        if (bb.size == 1) di = bb[0]
                        if (p.size == 1) pas = p[0]
                    }
                }
                koniec()
            }
        } catch (e: Exception) {
            return Raport(wyniki, dk, di, pas, "wyjatek")
        } finally {
            try { koniec() } catch (e: Exception) { }
            przywroc()
        }
        return Raport(wyniki, dk, di, pas, null)
    }

    /** Zdania do powiedzenia (jak na CM5). */
    fun zdania(c: Context, r: Raport): String {
        if (r.blad == "zaplon") return "Nie mogę połączyć się z autem. Włącz zapłon i spróbuj ponownie."
        if (r.blad != null && r.wyniki.isEmpty()) return "Nie udało się dokończyć diagnostyki. Spróbuj ponownie."
        val sb = StringBuilder()
        val zKodami = r.wyniki.filter { it.kody.isNotEmpty() }
        if (zKodami.isEmpty()) sb.append("Brak kodów usterek.")
        else {
            sb.append("Błędy: ")
            sb.append(zKodami.joinToString("; ") { w ->
                w.modul.nazwa + " (" + w.kody.size + "): " + w.kody.joinToString(", ") { k ->
                    k + (ObdDane.opisKodu(c, k)?.let { " $it" } ?: "")
                }
            })
            sb.append(".")
        }
        val bez = r.wyniki.filter { !it.odpowiedzial }
        if (bez.isNotEmpty()) sb.append(" Bez odpowiedzi: " + bez.joinToString(", ") { it.modul.nazwa } + ".")
        if (r.drzwiKierowcy == true) sb.append(" Drzwi kierowcy są otwarte.")
        else if (r.drzwiInne == true) sb.append(" Któreś drzwi albo klapa są otwarte.")
        if (r.pasZapiety == false) sb.append(" Zapnij pas kierowcy.")
        if (r.drzwiKierowcy == null || r.drzwiInne == null || r.pasZapiety == null) sb.append(" Nie ustaliłem stanu drzwi i pasa.")
        if (zKodami.isEmpty() && bez.isEmpty() && r.drzwiKierowcy == false && r.drzwiInne == false && r.pasZapiety == true) {
            sb.append(" Auto gotowe do drogi.")
        }
        return sb.toString()
    }
}
