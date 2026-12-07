package pl.artsoft.jimi

import android.content.Context

/**
 * Diagnostyka UDS (ISO 14229) i KWP2000 po CAN dla Grupy VW i Hyundaia ix35 na adapterze ELM327.
 * Przeniesione z OBDscan na CM5 (vag_modules.py, hyundai_modules.py). TYLKO ODCZYT:
 *  - VW: usługi 22 (odczyt DID) i 19 (kody usterek),
 *  - Hyundai: dodatkowo KWP 1A (identyfikacja), 18 (kody) i 21 (odczyt bloku).
 * Bez zmiany sesji diagnostycznej (10 xx), bez kasowania, kodowania i testów wykonawczych.
 * Żaden identyfikator CAN nie był jeszcze sprawdzony na prawdziwym aucie.
 */
object ObdCan {

    class Modul(
        val id: String, val zakladka: String, val nazwa: String,
        val zapytanie: Int, val odpowiedz: Int, val potwierdzony: Boolean, val st: String
    ) {
        fun hex(x: Int) = String.format("%03X", x)
    }

    private val VW = listOf(
        Modul("vw_01", "01 Silnik", "01 Silnik", 0x7E0, 0x7E8, true, "96"),
        Modul("vw_02", "02 Skrzynia", "02 Skrzynia biegów", 0x7E1, 0x7E9, true, "96"),
        Modul("vw_03", "03 ABS/ESP", "03 ABS / ESP", 0x713, 0x77D, false, "96"),
        Modul("vw_08", "08 Klima", "08 Klimatyzacja / ogrzewanie", 0x746, 0x7B0, false, "96"),
        Modul("vw_09", "09 Centralna", "09 Elektronika centralna", 0x70E, 0x778, false, "96"),
        Modul("vw_13", "13 Radar ACC", "13 Radar ACC", 0x757, 0x7C1, true, "96"),
        Modul("vw_15", "15 Poduszki", "15 Poduszki powietrzne", 0x715, 0x77F, true, "96"),
        Modul("vw_16", "16 Kierownica", "16 Kolumna kierownicza", 0x70C, 0x776, false, "96"),
        Modul("vw_17", "17 Zegary", "17 Zestaw wskaźników", 0x714, 0x77E, false, "96"),
        Modul("vw_19", "19 Gateway", "19 Gateway", 0x710, 0x77A, false, "96"),
        Modul("vw_44", "44 Wspomaganie", "44 Wspomaganie kierownicy", 0x712, 0x77C, true, "96"),
        Modul("vw_a5", "A5 Kamera", "A5 Kamera przednia", 0x74F, 0x7B9, true, "96")
    )

    private val HYUNDAI = listOf(
        Modul("hy_silnik", "Silnik", "Silnik", 0x7E0, 0x7E8, false, "64"),
        Modul("hy_skrzynia", "Skrzynia", "Skrzynia biegów", 0x7E1, 0x7E9, false, "64"),
        Modul("hy_abs", "ABS/ESP", "ABS / ESP", 0x7D1, 0x7D9, false, "64"),
        Modul("hy_mdps", "MDPS", "Wspomaganie (MDPS)", 0x7D4, 0x7DC, false, "64"),
        Modul("hy_srs", "Poduszki", "Poduszki (SRS)", 0x7D2, 0x7DA, false, "64"),
        Modul("hy_bcm", "BCM", "Moduł nadwozia (BCM)", 0x7A0, 0x7A8, false, "64"),
        Modul("hy_zegary", "Zegary", "Zestaw wskaźników", 0x7C6, 0x7CE, false, "64")
    )

    fun moduly(p: ObdProfil): List<Modul> = when (p) {
        ObdProfil.VW_NOWE -> VW
        ObdProfil.HYUNDAI -> HYUNDAI
        else -> emptyList()
    }

    fun modul(p: ObdProfil, id: String): Modul? = moduly(p).firstOrNull { it.id == id }

    /** Adresy modułów VAG (tylko informacja; ogólna lista, numeracja jak w VAG-COM). */
    val ADRESY_VAG = listOf(
        "01" to "Elektronika silnika", "02" to "Elektronika skrzyni biegów", "03" to "Hamulce (ABS/ESP)",
        "04" to "Kąt skrętu kierownicy", "05" to "Dostęp i autoryzacja rozruchu", "06" to "Elektronika fotela pasażera",
        "07" to "Wyświetlacz przedni", "08" to "Klimatyzacja / ogrzewanie", "09" to "Elektronika centralna",
        "10" to "Parkowanie (park assist)", "11" to "Elektronika silnika II", "12" to "Sprzęgło",
        "13" to "Adaptacyjny tempomat (ACC)", "14" to "Regulacja zawieszenia", "15" to "Poduszki powietrzne",
        "16" to "Elektronika kolumny kierownicy", "17" to "Zestaw wskaźników", "18" to "Ogrzewanie dodatkowe",
        "19" to "Gateway (interfejs magistral)", "22" to "Napęd na cztery koła", "25" to "Immobilizer",
        "26" to "Dach otwierany / składany", "28" to "Klimatyzacja tylna", "29" to "Sterowanie światłami",
        "34" to "Regulacja poziomu", "35" to "Zamek centralny", "36" to "Fotel kierowcy", "37" to "Nawigacja",
        "3C" to "Asystent zmiany pasa", "42" to "Drzwi kierowcy", "44" to "Wspomaganie kierownicy",
        "45" to "Ochrona wnętrza", "46" to "Moduł komfortu", "47" to "Dźwięk", "51" to "Napęd elektryczny",
        "52" to "Drzwi pasażera", "53" to "Hamulec postojowy", "55" to "Regulacja zasięgu świateł", "56" to "Radio",
        "5F" to "Informacja i rozrywka", "61" to "Akumulator", "62" to "Drzwi tylne lewe",
        "65" to "Kontrola ciśnienia w oponach", "6C" to "Kamera cofania", "72" to "Drzwi tylne prawe",
        "75" to "Telematyka / eCall", "76" to "Czujniki parkowania", "77" to "Telefon", "A5" to "Kamera przednia"
    )

    val INFO_IX35 = listOf(
        "Model" to "Hyundai ix35 (LM), produkcja 2009–2015 (lifting 2013), następca: Tucson",
        "Silnik 2.0 benzyna" to "2.0 MPI ok. 163 KM (do 2013), 2.0 GDI 166 KM (od 2013); kod silnika z tabliczki",
        "Diagnostyka" to "CAN ISO 15765 (11 bit, 500 kb/s)",
        "Adresy CAN" to "odpowiedź = zapytanie + 8",
        "Dane na żywo" to "brak wiarygodnych publicznych danych – użyj „Skanuj bloki” i wyślij plik z logów",
        "Stan" to "identyfikatory CAN nie są potwierdzone na ix35"
    )

    // ---------- biała lista: do adaptera trafia tylko to ----------

    private val AT = Regex("^AT(Z|E0|L0|S0|H0|CAF1|SP6|SH[0-9A-F]{3}|CRA([0-9A-F]{3})?|FCSH[0-9A-F]{3}|FCSD300000|FCSM[01]|ST[0-9A-F]{1,2})$")
    private val VW_DANE = Regex("^(22[0-9A-F]{4}|1902FF|19020C)$")
    private val HY_DANE = Regex("^(22[0-9A-F]{4}|1902FF|19020C|1A(80|87|90)|1802FF00|1800FF00|21[0-9A-F]{2})$")
    @Volatile private var hyundai = false

    fun dozwolone(komenda: String): Boolean {
        val k = komenda.trim().uppercase()
        if (k.startsWith("AT")) return AT.matches(k)
        return (if (hyundai) HY_DANE else VW_DANE).matches(k)
    }

    private fun wyslij(k: String, limit: Long = 4000): String {
        if (!dozwolone(k)) return "ZABLOKOWANO"
        return Obd.cmd(k, limit)
    }

    // ---------- odpowiedzi ----------

    class Odp(val bajty: IntArray, val tekst: String) {
        fun dodatnia(usluga: Int) = bajty.isNotEmpty() && bajty[0] == usluga + 0x40
        /** Kod odmowy (NRC), gdy moduł odpowiedział „7F usługa kod”. */
        val nrc: Int? get() = if (bajty.size >= 3 && bajty[0] == 0x7F) bajty[2] else null
    }

    private fun bajtyZHex(h: String): IntArray {
        val w = ArrayList<Int>()
        var k = 0
        while (k + 1 < h.length) {
            val v = h.substring(k, k + 2).toIntOrNull(16) ?: break
            w.add(v)
            k += 2
        }
        return w.toIntArray()
    }

    /** Skleja ramki ISO-TP z odpowiedzi ELM („0:…”, „1:…”), pomija „7F xx 78” (response pending) i komunikaty adaptera. */
    fun parsuj(r: String): Odp {
        val linie = r.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            .filter { l -> listOf("SEARCHING", "BUS INIT", "STOPPED", "BUFFER FULL").none { l.contains(it) } }
        val ramkowe = linie.any { Regex("^[0-9A-F]:").containsMatchIn(it.replace(" ", "")) }
        val wiadomosci = ArrayList<StringBuilder>()
        for (l in linie) {
            val z = l.replace(" ", "")
            if (Regex("^[0-9A-F]:").containsMatchIn(z)) {
                if (wiadomosci.isNotEmpty()) wiadomosci.last().append(z.substring(2))
            } else if (ramkowe && z.length == 3) {
                continue // nagłówek z długością
            } else if (Regex("^[0-9A-F]+$").matches(z)) {
                wiadomosci.add(StringBuilder(z))
            }
        }
        for (w in wiadomosci) {
            val b = bajtyZHex(w.toString())
            if (b.size == 3 && b[0] == 0x7F && b[2] == 0x78) continue
            return Odp(b, r)
        }
        return Odp(IntArray(0), r)
    }

    private fun pytaj(k: String): Odp {
        val r = wyslij(k)
        return parsuj(r)
    }

    // ---------- sesja ----------

    fun przygotuj(hy: Boolean) {
        hyundai = hy
        Obd.kwp = true // wstrzymuje zwykłe zapytania OBD-II na czas sesji
        for (k in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP6")) wyslij(k, 2500)
        Thread.sleep(400)
    }

    fun start(m: Modul) {
        val z = m.hex(m.zapytanie)
        for (k in listOf("ATH0", "ATCAF1", "ATSH$z", "ATCRA" + m.hex(m.odpowiedz), "ATFCSH$z", "ATFCSD300000", "ATFCSM1", "ATST" + m.st)) wyslij(k, 2500)
    }

    /** Koniec sesji: reset adaptera i powrót do zwykłego OBD-II. */
    fun koniec() {
        try { wyslij("ATCRA", 1500); wyslij("ATFCSM0", 1500); wyslij("ATST32", 1500) } catch (e: Exception) { }
        ObdKwp.przywroc()
    }

    // ---------- dekodowanie ----------

    private fun ascii(b: IntArray, od: Int): String {
        if (od >= b.size) return ""
        val sb = StringBuilder()
        for (i in od until b.size) sb.append(if (b[i] in 32..126) b[i].toChar() else ' ')
        val t = sb.toString().trim()
        return if (t.isEmpty()) hexTekst(b, od) else t
    }

    private fun hexTekst(b: IntArray, od: Int = 0): String =
        (od until b.size).joinToString(" ") { String.format("%02X", b[it]) }

    fun dtcTekst(b0: Int, b1: Int, b2: Int): String =
        "" + "PCBU"[b0 shr 6] + ((b0 shr 4) and 3) + String.format("%X%02X", b0 and 0xF, b1) + "-" + String.format("%02X", b2)

    fun statusTekst(s: Int): String {
        val l = ArrayList<String>()
        if (s and 0x01 != 0) l.add("aktywny teraz")
        if (s and 0x08 != 0) l.add("zapisany")
        if (s and 0x04 != 0) l.add("oczekujący")
        if (s and 0x80 != 0) l.add("kontrolka")
        return if (l.isEmpty()) "nieaktywny (historia)" else l.joinToString(", ")
    }

    private fun nrcOpis(o: Odp): String = String.format("Moduł odrzucił zapytanie (kod NRC 0x%02X)", o.nrc ?: 0)

    private val DID_VW = listOf(
        "F187" to "Numer części (VW)", "F189" to "Wersja oprogramowania", "F191" to "Numer sprzętu (VW)",
        "F197" to "Nazwa systemu / typ silnika", "F18C" to "Numer seryjny sterownika", "F190" to "VIN", "F19E" to "Plik opisu ODX"
    )
    private val DID_HY = listOf(
        "F100" to "Opis sterownika (Hyundai)", "F187" to "Numer części", "F18C" to "Numer seryjny", "F190" to "VIN"
    )
    private val KWP_HY = listOf("80" to "Identyfikacja sterownika", "87" to "Numer części", "90" to "VIN")

    private fun opisKodu(c: Context, kod: String): String {
        val o = ObdDane.opisKodu(c, kod.substringBefore("-"))
        return if (o != null) " – $o" else ""
    }

    /** Pełny odczyt modułu: identyfikacja i kody usterek. Sesja musi być już przygotowana ([przygotuj], [start]). */
    fun odczyt(m: Modul, hy: Boolean, c: Context): List<Pair<String, String>> {
        val w = ArrayList<Pair<String, String>>()
        w.add("Identyfikator CAN (zapytanie / odpowiedź)" to ("0x" + m.hex(m.zapytanie) + " / 0x" + m.hex(m.odpowiedz)))
        w.add("Źródło identyfikatora" to (if (m.potwierdzony) "z projektu openpilot (w tym aucie niesprawdzony)" else "numeracja producenta – do potwierdzenia w aucie"))
        var dialekt = ""
        var cokolwiek = false
        for ((did, nazwa) in if (hy) DID_HY else DID_VW) {
            val o = pytaj("22$did")
            if (o.dodatnia(0x22)) { dialekt = "UDS"; cokolwiek = true; w.add(nazwa to ascii(o.bajty, 3)) }
            else if (o.nrc != null) cokolwiek = true
        }
        if (hy && dialekt.isEmpty()) {
            for ((id, nazwa) in KWP_HY) {
                val o = pytaj("1A$id")
                if (o.dodatnia(0x1A)) { dialekt = "KWP2000 po CAN"; cokolwiek = true; w.add(nazwa to ascii(o.bajty, 2)) }
                else if (o.nrc != null) cokolwiek = true
            }
        }
        // kody usterek
        var dtc = pytaj("1902FF")
        if (!dtc.dodatnia(0x19)) dtc = pytaj("19020C")
        var kodyOdczytane = false
        if (dtc.dodatnia(0x19) && dtc.bajty.size >= 3) {
            kodyOdczytane = true
            cokolwiek = true
            val b = dtc.bajty
            var i = 3
            var n = 0
            while (i + 3 < b.size) {
                val kod = dtcTekst(b[i], b[i + 1], b[i + 2])
                w.add("Kod błędu" to (kod + " (" + statusTekst(b[i + 3]) + ")" + opisKodu(c, kod)))
                i += 4
                n++
            }
            if (n == 0) w.add("Kody błędów" to "brak")
        } else if (hy) {
            var k = pytaj("1802FF00")
            if (!k.dodatnia(0x18)) k = pytaj("1800FF00")
            if (k.dodatnia(0x18) && k.bajty.size >= 2) {
                kodyOdczytane = true
                cokolwiek = true
                if (dialekt.isEmpty()) dialekt = "KWP2000 po CAN"
                val b = k.bajty
                var i = 2
                var n = 0
                while (n < b[1] && i + 2 < b.size) {
                    val kod = dtcTekst(b[i], b[i + 1], 0)
                    val bez = kod.substringBefore("-")
                    w.add("Kod błędu (KWP)" to (bez + " (" + statusTekst(b[i + 2]) + ")" + opisKodu(c, bez)))
                    i += 3
                    n++
                }
                if (n == 0) w.add("Kody błędów" to "brak")
            }
        }
        if (!kodyOdczytane && dtc.nrc != null) w.add("Kody błędów" to nrcOpis(dtc))
        if (hy && !cokolwiek) {
            val o = pytaj("2101")
            if (o.dodatnia(0x21) || o.nrc != null) {
                dialekt = "KWP2000 po CAN (tylko odczyt danych)"
                cokolwiek = true
                w.add("Obecność" to "moduł odpowiada na 21 01")
            }
        }
        if (hy && dialekt.isNotEmpty()) w.add(2, "Dialekt diagnostyki" to dialekt)
        if (!cokolwiek) w.add("Stan modułu" to "brak odpowiedzi (włącz zapłon; możliwe, że identyfikator CAN jest inny w tym aucie)")
        return w
    }

    /** Ręczne zapytanie: VW „F187” (DID), Hyundai także „2101” (blok). Wynik: hex i tekst. */
    fun reczne(wejscie: String): List<Pair<String, String>> {
        val h = wejscie.uppercase().replace(Regex("[^0-9A-F]"), "")
        val k = when {
            h.length == 4 && hyundai && h.startsWith("21") -> h
            h.length == 4 -> "22$h"
            h.length == 2 && hyundai -> "21$h"
            else -> return listOf("Błąd" to "Wpisz 4 znaki szesnastkowe, np. F187" + (if (hyundai) " albo blok 21xx, np. 2101" else ""))
        }
        val o = pytaj(k)
        if (o.nrc != null) return listOf(k to nrcOpis(o))
        val usl = k.substring(0, 2).toInt(16)
        if (!o.dodatnia(usl)) return listOf(k to "brak odpowiedzi")
        val od = if (usl == 0x22) 3 else 2
        return listOf(k to ("hex: " + hexTekst(o.bajty, od)), "tekst" to ascii(o.bajty, od))
    }

    /** Skaner bloków Hyundaia: 21 01…21 FF i 22 0100…22 011F (287 zapytań). Zwraca liczbę bloków, które odpowiedziały. */
    fun skanuj(plik: java.io.File, postep: (Int, Int) -> Unit, przerwij: () -> Boolean): Int {
        val zapytania = ArrayList<String>()
        for (i in 1..255) zapytania.add(String.format("21%02X", i))
        for (i in 0..0x1F) zapytania.add(String.format("22%04X", 0x0100 + i))
        var trafione = 0
        plik.bufferedWriter().use { w ->
            for ((n, z) in zapytania.withIndex()) {
                if (przerwij()) break
                val o = pytaj(z)
                val usl = z.substring(0, 2).toInt(16)
                val odp = if (o.dodatnia(usl)) { trafione++; hexTekst(o.bajty) } else if (o.nrc != null) String.format("NRC %02X", o.nrc) else "-"
                w.write(System.currentTimeMillis().toString() + "\t" + z + "\t" + odp + "\n")
                postep(n + 1, zapytania.size)
            }
        }
        return trafione
    }
}
