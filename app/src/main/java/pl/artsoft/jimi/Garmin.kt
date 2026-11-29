package pl.artsoft.jimi

import java.time.LocalDate
import java.util.Locale

/** Pomocnicze: daty, nazwy rodzajów aktywności, formaty liczb oraz obliczanie statystyk okresu (jak „Statystyki” w CM5). © Artur Knez */
object Garmin {

    fun dzienTemu(n: Int): String = LocalDate.now().minusDays(n.toLong()).toString()
    fun dzisiaj(): String = LocalDate.now().toString()
    fun dzienPo(d: String, n: Int): String = LocalDate.parse(d).plusDays(n.toLong()).toString()
    fun dniMiedzy(a: String, b: String): Int = (LocalDate.parse(b).toEpochDay() - LocalDate.parse(a).toEpochDay()).toInt()

    /** Nazwa w tytule aktywności („Chodzenie”, „Kolarstwo”). */
    fun typNazwa(k: String): String = when (k) {
        "walking" -> "Chodzenie"
        "running", "trail_running", "treadmill_running" -> "Bieganie"
        "cycling", "road_biking", "mountain_biking", "gravel_cycling", "e_bike_fitness" -> "Kolarstwo"
        "hiking" -> "Wędrówka"
        "lap_swimming", "open_water_swimming" -> "Pływanie"
        "strength_training" -> "Siła"
        "yoga" -> "Joga"
        "" -> "Aktywność"
        else -> k.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /** Nazwa w statystykach wg rodzaju („Marsz”, „Rower”). */
    fun typStat(k: String): String = when (k) {
        "walking" -> "Marsz"
        "running", "trail_running", "treadmill_running" -> "Bieg"
        "cycling", "road_biking", "mountain_biking", "gravel_cycling", "e_bike_fitness" -> "Rower"
        "hiking" -> "Wędrówka"
        "lap_swimming", "open_water_swimming" -> "Pływanie"
        "strength_training" -> "Siła"
        "" -> "Inne"
        else -> k.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    fun f1(x: Double): String = String.format(Locale.US, "%.1f", x)
    fun tys(x: Int): String = String.format(Locale.US, "%,d", x).replace(',', ' ')

    fun czas(s: Double): String {
        val m = Math.round(s / 60.0).toInt()
        return if (m >= 60) "${m / 60} godz ${m % 60} min" else "$m min"
    }

    fun tempo(predkoscMs: Double): String {
        if (predkoscMs <= 0.05) return "-"
        val minNaKm = 1000.0 / predkoscMs / 60.0
        val m = minNaKm.toInt()
        val s = Math.round((minNaKm - m) * 60).toInt()
        return if (s == 60) "${m + 1}:00 /km" else String.format(Locale.US, "%d:%02d /km", m, s)
    }

    /** Opis jednej aktywności jak w ramce na mapie. */
    fun opisAktywnosci(a: GarminKlient.Aktywnosc): String {
        val sb = StringBuilder()
        sb.append("DYSTANS: ").append(String.format(Locale.US, "%.2f", a.km)).append(" km\n")
        sb.append("CZAS: ").append(Math.round(a.czasS / 60.0)).append(" min\n")
        sb.append("TEMPO: ").append(tempo(a.predkoscMs)).append("\n")
        sb.append("PRĘDKOŚĆ: ").append(f1(a.predkoscMs * 3.6)).append(" km/h\n")
        sb.append("PRĘD. MAKS.: ").append(f1(a.predkoscMaksMs * 3.6)).append(" km/h\n")
        if (a.tetnoSr > 0) sb.append("TĘTNO: ").append(Math.round(a.tetnoSr)).append(" bpm (max ").append(Math.round(a.tetnoMaks)).append(")\n")
        sb.append("PRZEWYŻSZENIE: ").append(Math.round(a.przewyzszenieM)).append(" m\n")
        sb.append("KALORIE: ").append(Math.round(a.kalorie)).append(" kcal")
        if (a.kadencja > 0) sb.append("\nKADENCJA: ").append(Math.round(a.kadencja))
        return sb.toString()
    }

    /** Podsumowanie kilku aktywności z jednego dnia (jak w CM5). */
    fun opisDnia(l: List<GarminKlient.Aktywnosc>): String {
        val km = l.sumOf { it.km }
        val s = l.sumOf { it.czasS }
        val ruch = l.sumOf { it.ruchS }
        val v = if (ruch > 0) km * 1000.0 / ruch else 0.0
        val tetno = l.filter { it.tetnoSr > 0 }
        val waga = tetno.sumOf { it.czasS }
        val sr = if (waga > 0) tetno.sumOf { it.tetnoSr * it.czasS } / waga else 0.0
        val sb = StringBuilder()
        sb.append("AKTYWNOŚCI: ").append(l.size).append("\n")
        sb.append("DYSTANS: ").append(String.format(Locale.US, "%.2f", km)).append(" km\n")
        sb.append("CZAS: ").append(czas(s)).append("\n")
        sb.append("TEMPO: ").append(tempo(v)).append("\n")
        sb.append("PRĘDKOŚĆ: ").append(f1(v * 3.6)).append(" km/h\n")
        if (sr > 0) sb.append("TĘTNO: ").append(Math.round(sr)).append(" bpm (max ").append(Math.round(l.maxOf { it.tetnoMaks })).append(")\n")
        sb.append("PRZEWYŻSZENIE: ").append(Math.round(l.sumOf { it.przewyzszenieM })).append(" m\n")
        sb.append("KALORIE: ").append(Math.round(l.sumOf { it.kalorie })).append(" kcal")
        return sb.toString()
    }

    fun tytulAktywnosci(a: GarminKlient.Aktywnosc): String =
        (if (a.miejsce.isNotBlank()) a.miejsce + " " else "") + a.typPl() + " – " + a.start

    fun etykietaListy(a: GarminKlient.Aktywnosc): String =
        a.start.take(16) + " – " + (if (a.miejsce.isNotBlank()) a.miejsce + " " else "") + a.typPl() + " (" + f1(a.km) + " km)"

    // ------------------------------------------------------------------ statystyki okresu

    class Wskazniki(
        val treningi: Int, val km: Double, val ruchMin: Double, val kalorie: Double, val przew: Double,
        val perTyp: Map<String, Triple<Int, Double, Double>>, // typ -> (ile, km, minuty)
        val kalPerTyp: Map<String, Double>,
        val krokiRazem: Int, val krokiDzien: Int, val krokiRekord: Int, val dni: Int,
        val tetno: Double, val minIntens: Double, val senH: Double, val stres: Double, val kalDzien: Double, val probka: Int
    )

    fun policz(
        dni: Int, od: String, doDnia: String, akt: List<GarminKlient.Aktywnosc>,
        kroki: Map<String, Int>, zdr: List<GarminKlient.DzienZdrowia>
    ): Wskazniki {
        val a = akt.filter { it.dzien in od..doDnia }
        val per = LinkedHashMap<String, Triple<Int, Double, Double>>()
        val kal = LinkedHashMap<String, Double>()
        for (x in a) {
            val k = typStat(x.typ)
            val p = per[k] ?: Triple(0, 0.0, 0.0)
            per[k] = Triple(p.first + 1, p.second + x.km, p.third + x.ruchS / 60.0)
            kal[k] = (kal[k] ?: 0.0) + x.kalorie
        }
        val ks = kroki.filterKeys { it in od..doDnia }
        val razem = ks.values.sum()
        val z = zdr.filter { it.tetnoSpocz > 0 || it.kalorie > 0 }
        fun sr(l: List<Double>) = if (l.isEmpty()) 0.0 else l.average()
        return Wskazniki(
            a.size, a.sumOf { it.km }, a.sumOf { it.ruchS } / 60.0, a.sumOf { it.kalorie }, a.sumOf { it.przewyzszenieM },
            per, kal, razem, if (ks.isEmpty()) 0 else razem / ks.size, ks.values.maxOrNull() ?: 0, dni,
            sr(z.filter { it.tetnoSpocz > 0 }.map { it.tetnoSpocz.toDouble() }),
            sr(z.map { it.minIntens.toDouble() }) * 7.0,
            sr(z.filter { it.senS > 0 }.map { it.senS / 3600.0 }),
            sr(z.filter { it.stres > 0 }.map { it.stres.toDouble() }),
            sr(z.filter { it.kalorie > 0 }.map { it.kalorie.toDouble() }), z.size
        )
    }

    fun tekstStatystyk(nazwa: String, od: String, doDnia: String, t: Wskazniki, p: Wskazniki): String {
        val sb = StringBuilder()
        sb.append(nazwa.uppercase()).append("   (").append(od).append(" – ").append(doDnia).append(")\n\n")
        sb.append("AKTYWNOŚCI\n")
        sb.append("  Treningi:        ").append(t.treningi).append("\n")
        sb.append("  Dystans:         ").append(f1(t.km)).append(" km\n")
        sb.append("  Czas ruchu:      ").append(czas(t.ruchMin * 60)).append("\n")
        sb.append("  Kalorie:         ").append(Math.round(t.kalorie)).append(" kcal\n")
        sb.append("  Przewyższenie:   ").append(Math.round(t.przew)).append(" m\n")
        if (t.perTyp.isNotEmpty()) {
            sb.append("\n  wg rodzaju:\n")
            for ((k, v) in t.perTyp) sb.append("    ").append((k + ":").padEnd(14)).append(v.first).append("× · ").append(f1(v.second)).append(" km · ").append(czas(v.third * 60)).append("\n")
        }
        sb.append("\nKROKI\n")
        sb.append("  Razem:           ").append(tys(t.krokiRazem)).append("\n")
        sb.append("  Średnio/dzień:   ").append(tys(t.krokiDzien)).append("\n")
        sb.append("  Rekord dnia:     ").append(tys(t.krokiRekord)).append("\n")
        sb.append("\nZDROWIE  (średnie z próbki ").append(t.probka).append(" dni)\n")
        sb.append("  Tętno spoczynkowe: ").append(if (t.tetno > 0) Math.round(t.tetno).toString() + " bpm" else "-").append("\n")
        sb.append("  Minuty intensywne: ").append(Math.round(t.minIntens)).append(" /tydz.  (cel WHO: 150)\n")
        sb.append("  Sen:               ").append(if (t.senH > 0) f1(t.senH) + " godz/noc" else "-").append("\n")
        sb.append("  Stres (0-100):     ").append(if (t.stres > 0) Math.round(t.stres).toString() else "-").append("\n")
        sb.append("  Kalorie/dzień:     ").append(Math.round(t.kalDzien)).append(" kcal\n")
        sb.append("\nPORÓWNANIE z poprzednim okresem\n")
        fun linia(n: String, a: Double, b: Double, jednostka: String, wiecejLepiej: Boolean, cyfry: Int = 0) {
            val d = a - b
            val strzalka = if (d > 0.0001) "▲" else if (d < -0.0001) "▼" else "="
            val dobrze = if (Math.abs(d) < 0.0001) "bez zmian" else if ((d > 0) == wiecejLepiej) "lepiej" else "gorzej"
            val liczba = if (cyfry == 0) String.format(Locale.US, "%+d", Math.round(d)) else String.format(Locale.US, "%+." + cyfry + "f", d)
            sb.append("  ").append((n + ":").padEnd(18)).append(strzalka).append(" ").append(liczba).append(" ").append(jednostka).append("   (").append(dobrze).append(")\n")
        }
        linia("Treningi", t.treningi.toDouble(), p.treningi.toDouble(), "", true)
        linia("Dystans", t.km, p.km, "km", true, 1)
        linia("Czas ruchu", t.ruchMin, p.ruchMin, "min", true)
        linia("Kalorie", t.kalorie, p.kalorie, "kcal", true)
        linia("Przewyższenie", t.przew, p.przew, "m", true)
        linia("Kroki/dzień", t.krokiDzien.toDouble(), p.krokiDzien.toDouble(), "", true)
        if (t.tetno > 0 && p.tetno > 0) linia("Tętno spocz.", t.tetno, p.tetno, "bpm", false)
        linia("Min. intensywne", t.minIntens, p.minIntens, "/tydz.", true)
        if (t.senH > 0 && p.senH > 0) linia("Sen", t.senH, p.senH, "godz", true, 1)
        if (t.stres > 0 && p.stres > 0) linia("Stres", t.stres, p.stres, "", false)
        return sb.toString()
    }
}
