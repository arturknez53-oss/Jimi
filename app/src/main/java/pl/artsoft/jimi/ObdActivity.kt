package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Prosty wykres jednej wartości w czasie (ostatnie ok. 120 próbek). */
class WykresView(c: Context) : View(c) {
    private val dane = ArrayList<Double>()
    private val linia = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4FC3F7"); strokeWidth = 4f; style = Paint.Style.STROKE }
    private val tekst = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 34f }
    private val ramka = Paint().apply { color = Color.parseColor("#2A2F38") }

    fun dodaj(v: Double) {
        dane.add(v)
        while (dane.size > 120) dane.removeAt(0)
        invalidate()
    }

    fun wyczysc() {
        dane.clear()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ramka)
        if (dane.size < 2) return
        val mn = dane.min()
        val mx = dane.max()
        val zakres = if (mx - mn < 1e-9) 1.0 else mx - mn
        val p = Path()
        for ((i, v) in dane.withIndex()) {
            val x = 8f + (width - 16f) * i / 119f
            val y = (height - 50f) - ((v - mn) / zakres * (height - 100f)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        c.drawPath(p, linia)
        c.drawText("max " + String.format("%.1f", mx), 12f, 36f, tekst)
        c.drawText("min " + String.format("%.1f", mn), 12f, height - 12f, tekst)
    }
}

/** Ekran OBD jak w OBDscan: czujniki (wszystkie obsługiwane PID-y), błędy z polskimi opisami, status, wykres. */
class ObdActivity : Activity() {

    private val glowny = Handler(Looper.getMainLooper())
    private lateinit var stan: TextView
    private lateinit var zawartosc: LinearLayout
    private var karta = "czujniki"
    private var wiersze: Map<String, TextView> = emptyMap()
    private var obslugiwane: List<String> = emptyList()
    private var pidWykresu: String? = null
    private var wykres: WykresView? = null
    private var statusTekst: TextView? = null
    private var tabela: Map<String, TextView> = emptyMap()
    private var licznik: LicznikView? = null
    @Volatile private var zywo = false
    private var wierszeModulu: List<TextView> = emptyList()
    private var opisModulu: TextView? = null
    private var dystansM = 0.0
    private var paliwoL = 0.0
    @Volatile private var odswiezaj = false
    private val zadanieBt = 61

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private fun przycisk(tekst: String, wys: Int = 60, akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = tekst
        b.textSize = 17f
        b.isAllCaps = false
        b.maxLines = 1
        b.setPadding(dp(4), 0, dp(4), 0)
        b.minHeight = 0
        b.minimumHeight = 0
        b.setOnClickListener { akcja() }
        return b
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(12), dp(8), dp(12), dp(8))

        val t = TextView(this)
        t.text = "🚗 OBD"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        korzen.addView(t)

        stan = TextView(this)
        stan.textSize = 17f
        stan.setTextColor(Color.parseColor("#4FC3F7"))
        stan.setPadding(0, dp(4), 0, dp(4))
        korzen.addView(stan)

        val rzad1 = LinearLayout(this)
        rzad1.orientation = LinearLayout.HORIZONTAL
        rzad1.addView(przycisk("Wybierz adapter") { wybierz() }, LinearLayout.LayoutParams(0, dp(56), 1f))
        rzad1.addView(przycisk("Rozłącz") {
            odswiezaj = false
            Thread { Obd.rozlacz(); glowny.post { odswiezStan() } }.start()
        }, LinearLayout.LayoutParams(0, dp(56), 1f))
        korzen.addView(rzad1)

        val karty = listOf(
            "status" to "Status", "czujniki" to "Czujniki", "bledy" to "Błędy (DTC)", "licznik" to "Licznik",
            "testy" to "Testy", "abs" to "ABS/ESP", "4wd" to "4WD", "bcm" to "BCM", "hvac" to "Nawiew", "srs" to "SRS",
            "wykres" to "Wykres"
        )
        val pasekKart = android.widget.HorizontalScrollView(this)
        val rzadKart = LinearLayout(this)
        rzadKart.orientation = LinearLayout.HORIZONTAL
        for ((id, nazwa) in karty) {
            val b = przycisk(nazwa) { pokazKarte(id) }
            b.setPadding(dp(14), 0, dp(14), 0)
            rzadKart.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52)))
        }
        pasekKart.addView(rzadKart)
        korzen.addView(pasekKart)

        val przewijanie = ScrollView(this)
        zawartosc = LinearLayout(this)
        zawartosc.orientation = LinearLayout.VERTICAL
        zawartosc.setPadding(0, dp(8), 0, dp(16))
        przewijanie.addView(zawartosc)
        korzen.addView(przewijanie, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(korzen)
        odswiezStan()
        pokazKarte("czujniki")
    }

    private fun tekstWiersz(tekst: String, rozmiar: Float = 20f, kolor: String = "#FFFFFF"): TextView {
        val v = TextView(this)
        v.text = tekst
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(kolor))
        v.setPadding(0, dp(4), 0, dp(4))
        return v
    }

    private fun odswiezStan() {
        stan.text = if (Obd.polaczony) "Połączono: " + Obd.nazwa else "Nie połączono"
    }

    private fun pokazKarte(id: String) {
        karta = id
        wiersze = emptyMap()
        wykres = null
        statusTekst = null
        tabela = emptyMap()
        licznik = null
        zywo = false
        wierszeModulu = emptyList()
        opisModulu = null
        zawartosc.removeAllViews()
        val modul = ObdKwp.moduly.firstOrNull { it.id == id && it.id != "silnik" }
        if (modul != null) {
            odswiezaj = false
            pokazModul(modul)
            return
        }
        when (id) {
            "testy" -> {
                val w = tekstWiersz("Czytam monitory gotowości…", 18f)
                zawartosc.addView(w)
                if (Obd.polaczony) odczytajTesty(w) else w.text = "Połącz się z adapterem."
            }
            "czujniki" -> {
                if (!Obd.polaczony) {
                    zawartosc.addView(tekstWiersz("Połącz się z adapterem, a pokażę wszystkie czujniki, na które odpowiada auto."))
                    return
                }
                zawartosc.addView(tekstWiersz("Czytam, co obsługuje auto…", 16f, "#8A8F98"))
                zacznijOdswiezanie()
            }
            "bledy" -> {
                zawartosc.addView(przycisk("Odczytaj błędy") { odczytajBledy() })
                zawartosc.addView(przycisk("Skasuj błędy…") { potwierdzKasowanie() })
            }
            "status" -> {
                val m = LinkedHashMap<String, TextView>()
                for (nazwa in listOf("Stan łącza", "Protokół", "Wersja kabla", "Port", "Numer VIN", "Napięcie ELM", "Check Engine", "Kody usterek")) {
                    val r = LinearLayout(this)
                    r.orientation = LinearLayout.HORIZONTAL
                    r.setPadding(0, dp(6), 0, dp(6))
                    r.addView(tekstWiersz(nazwa, 18f, "#8A8F98"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    val w = tekstWiersz("----", 18f)
                    r.addView(w, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    zawartosc.addView(r)
                    m[nazwa] = w
                }
                tabela = m
                if (Obd.polaczony) zacznijOdswiezanie()
                else {
                    m["Stan łącza"]?.text = "Rozłączono"
                    m["Stan łącza"]?.setTextColor(Color.parseColor("#FF6E6E"))
                }
            }
            "licznik" -> {
                if (!Obd.polaczony) {
                    zawartosc.addView(tekstWiersz("Brak połączenia z adapterem. Zegary pokażą dane po połączeniu."))
                }
                val v = LicznikView(this)
                dystansM = (Ustawienia.pobierz(this, "licznik_m").toDoubleOrNull() ?: 0.0)
                v.dystansKm = dystansM / 1000.0
                licznik = v
                zawartosc.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(480)))
                zawartosc.addView(przycisk("Zeruj dystans i spalanie") {
                    dystansM = 0.0
                    paliwoL = 0.0
                    Ustawienia.zapisz(this, "licznik_m", "0")
                })
                if (Obd.polaczony) zacznijOdswiezanie()
            }
            "wykres" -> {
                if (!Obd.polaczony) {
                    zawartosc.addView(tekstWiersz("Połącz się z adapterem."))
                    return
                }
                zawartosc.addView(przycisk("Wybierz parametr") { wybierzPid() })
                val w = WykresView(this)
                wykres = w
                zawartosc.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)))
                if (pidWykresu != null) zacznijOdswiezanie()
            }
        }
    }

    private fun wybierzPid() {
        val pidy = ObdDane.pidy(this)
        val lista = obslugiwane.filter { pidy.containsKey(it) }
        if (lista.isEmpty()) {
            Thread {
                val o = Obd.obslugiwane().filter { pidy.containsKey(it) }
                glowny.post {
                    obslugiwane = o
                    if (o.isNotEmpty()) wybierzPid()
                }
            }.start()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Który parametr?")
            .setItems(lista.map { pidy[it]!!.nazwa }.toTypedArray()) { _, i ->
                pidWykresu = lista[i]
                wykres?.wyczysc()
                zacznijOdswiezanie()
            }
            .show()
    }

    private fun wybierz() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), zadanieBt)
            return
        }
        val lista = Obd.sparowane(this)
        if (lista.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Brak sparowanych urządzeń")
                .setMessage("Najpierw sparuj adapter OBD (ELM327) w ustawieniach Bluetooth telefonu (zwykle kod 1234 lub 0000). Na Androidzie parowanie trzeba zrobić od nowa.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Który to adapter?")
            .setItems(lista.map { it.nazwa + "\n" + it.adres }.toTypedArray()) { _, i -> polacz(lista[i].adres) }
            .show()
    }

    private fun polacz(adres: String) {
        stan.text = "Łączę…"
        val app = applicationContext
        Thread {
            val blad = Obd.polacz(app, adres)
            glowny.post {
                if (blad != null) stan.text = blad
                else {
                    odswiezStan()
                    pokazKarte(karta)
                }
            }
        }.start()
    }

    private fun zacznijOdswiezanie() {
        if (odswiezaj) return
        odswiezaj = true
        val app = applicationContext
        Thread {
            val pidy = ObdDane.pidy(app)
            if (obslugiwane.isEmpty()) {
                val o = Obd.obslugiwane().filter { pidy.containsKey(it) }
                glowny.post { obslugiwane = o }
                var czekaj = 0
                while (obslugiwane.isEmpty() && czekaj < 40) { Thread.sleep(50); czekaj++ }
            }
            var zbudowane = false
            while (odswiezaj && Obd.polaczony) {
                when (karta) {
                    "czujniki" -> {
                        if (!zbudowane) {
                            val lista = obslugiwane
                            glowny.post {
                                if (karta != "czujniki") return@post
                                zawartosc.removeAllViews()
                                val m = LinkedHashMap<String, TextView>()
                                if (lista.isEmpty()) zawartosc.addView(tekstWiersz("Auto nie odpowiedziało na listę czujników."))
                                for (pid in lista) {
                                    val v = tekstWiersz((pidy[pid]?.nazwa ?: pid) + ": …")
                                    zawartosc.addView(v)
                                    m[pid] = v
                                }
                                wiersze = m
                            }
                            zbudowane = true
                            Thread.sleep(300)
                        }
                        for (pid in obslugiwane) {
                            if (!odswiezaj || karta != "czujniki") break
                            val p = pidy[pid] ?: continue
                            val b = Obd.bajty(pid)
                            val tekst = p.nazwa + ": " + (if (b == null) "–" else p.tekst(b))
                            glowny.post { wiersze[pid]?.text = tekst }
                        }
                    }
                    "status" -> {
                        val st = Obd.status()
                        val nap = Obd.napiecie()
                        val proto = Obd.protokol()
                        val ati = Obd.wersjaAdaptera()
                        val vin = Obd.vin()
                        val wartosci = mapOf(
                            "Stan łącza" to "Połączono",
                            "Protokół" to proto,
                            "Wersja kabla" to ati,
                            "Port" to "Bluetooth: " + Obd.nazwa,
                            "Numer VIN" to (vin ?: "----"),
                            "Napięcie ELM" to (if (nap != null) "$nap V" else "----"),
                            "Check Engine" to (if (st == null) "----" else if (st.first) "ZAPALONA" else "zgaszona"),
                            "Kody usterek" to (st?.second?.toString() ?: "----")
                        )
                        glowny.post {
                            for ((k, v) in wartosci) {
                                tabela[k]?.text = v
                                tabela[k]?.setTextColor(Color.parseColor(if (k == "Stan łącza") "#69F0AE" else "#FFFFFF"))
                            }
                        }
                        Thread.sleep(2500)
                    }
                    "licznik" -> {
                        var t0 = System.currentTimeMillis()
                        var cykl = 0
                        var paliwoProc: Int? = null
                        var temp: Int? = null
                        while (odswiezaj && Obd.polaczony && karta == "licznik") {
                            val v = licznik
                            val o = Obd.obroty()
                            val pr = Obd.predkosc()
                            val maf = Obd.bajty("10")?.let { if (it.size >= 2) (it[0] * 256 + it[1]) * 0.01 else null }
                            if (cykl % 5 == 0) {
                                paliwoProc = Obd.bajty("2F")?.firstOrNull()?.let { it * 100 / 255 }
                                temp = Obd.temperaturaSilnika()
                            }
                            val teraz = System.currentTimeMillis()
                            val dt = (teraz - t0) / 1000.0
                            t0 = teraz
                            if (pr != null) dystansM += pr / 3.6 * dt
                            // paliwo z MAF (benzyna: AFR 14,7; gęstość 745 g/l)
                            if (maf != null) paliwoL += maf / 14.7 / 745.0 * dt
                            val chwilowe = if (maf != null && pr != null && pr > 3) maf / 14.7 / 745.0 * 3600.0 / pr * 100.0 else null
                            val srednie = if (dystansM > 500 && paliwoL > 0) paliwoL / (dystansM / 1000.0) * 100.0 else null
                            cykl++
                            if (cykl % 20 == 0) Ustawienia.zapisz(app, "licznik_m", dystansM.toLong().toString())
                            glowny.post {
                                v?.obroty = o
                                v?.predkosc = pr
                                v?.paliwoProc = paliwoProc
                                v?.temperatura = temp
                                v?.dystansKm = dystansM / 1000.0
                                v?.srednieSpalanie = srednie
                                v?.chwiloweSpalanie = chwilowe
                                v?.invalidate()
                            }
                        }
                    }
                    "wykres" -> {
                        val pid = pidWykresu
                        val p = if (pid != null) pidy[pid] else null
                        if (pid != null && p != null) {
                            val b = Obd.bajty(pid)
                            val w = if (b != null) p.wartosc(b) else null
                            if (w != null) glowny.post { wykres?.dodaj(w) }
                        } else Thread.sleep(300)
                    }
                    else -> Thread.sleep(300)
                }
            }
            odswiezaj = false
            glowny.post { odswiezStan() }
        }.start()
    }

    private fun odczytajTesty(w: TextView) {
        Thread {
            val b = Obd.bajty("01")
            val tekst = if (b == null || b.size < 4) "Brak odpowiedzi auta na status monitorów." else {
                val sb = StringBuilder()
                fun wiersz(n: String, dost: Boolean, niegot: Boolean) {
                    sb.append(n).append(": ").append(if (!dost) "niedostępny" else if (niegot) "Incomplete" else "Complete").append("\n")
                }
                wiersz("Zapłon (misfire)", (b[1] and 0x01) != 0, (b[1] and 0x10) != 0)
                wiersz("Układ paliwowy", (b[1] and 0x02) != 0, (b[1] and 0x20) != 0)
                wiersz("Komponenty", (b[1] and 0x04) != 0, (b[1] and 0x40) != 0)
                val nazwy = listOf("Katalizator", "Katalizator grzany", "Układ EVAP", "Powietrze wtórne", "Klimatyzacja (czynnik)", "Sonda lambda", "Podgrzewanie sondy", "EGR / VVT")
                for (i in 0 until 8) wiersz(nazwy[i], (b[2] and (1 shl i)) != 0, (b[3] and (1 shl i)) != 0)
                sb.toString().trim()
            }
            glowny.post { w.text = tekst }
        }.start()
    }

    private fun pokazModul(m: ObdKwp.Modul) {
        zawartosc.addView(przycisk("Odczytaj kody usterek") { kodyModulu(m) })
        zawartosc.addView(przycisk("Dane na żywo: start / stop") {
            if (zywo) zywo = false else daneNaZywo(m)
        })
        val o = tekstWiersz("Moduł " + m.nazwa + " (adres 0x" + m.adres + "). Włącz zapłon. Tylko odczyt.", 16f, "#8A8F98")
        opisModulu = o
        zawartosc.addView(o)
    }

    private fun kodyModulu(m: ObdKwp.Modul) {
        if (!Obd.polaczony) { opisModulu?.text = "Połącz się z adapterem."; return }
        opisModulu?.text = "Czytam kody…"
        val app = applicationContext
        Thread {
            Thread.sleep(1200)
            val tekst = try {
                ObdKwp.przygotuj()
                if (!ObdKwp.start(m)) "Moduł nie odpowiada (włącz zapłon i spróbuj ponownie)."
                else {
                    val (odp, k) = ObdKwp.kody()
                    if (!odp) "Moduł nie zwrócił kodów."
                    else if (k.isEmpty()) "Brak kodów usterek."
                    else k.joinToString("\n\n") { it + "\n" + (ObdDane.opisKodu(app, it) ?: "(bez opisu w bazie; kod producenta)") }
                }
            } catch (e: Exception) {
                "Błąd komunikacji z modułem."
            } finally {
                try { ObdKwp.koniec() } catch (e: Exception) { }
                ObdKwp.przywroc()
            }
            glowny.post { opisModulu?.text = tekst }
        }.start()
    }

    private fun daneNaZywo(m: ObdKwp.Modul) {
        if (!Obd.polaczony) { opisModulu?.text = "Połącz się z adapterem."; return }
        zywo = true
        opisModulu?.text = "Łączę z modułem…"
        val wiersze = m.parametry.map { tekstWiersz(it.nazwa + ": …", 18f) }
        wierszeModulu = wiersze
        for (w in wiersze) zawartosc.addView(w)
        Thread {
            Thread.sleep(1200)
            try {
                ObdKwp.przygotuj()
                if (!ObdKwp.start(m)) {
                    glowny.post { opisModulu?.text = "Moduł nie odpowiada (włącz zapłon)." }
                    return@Thread
                }
                glowny.post { opisModulu?.text = "Na żywo. Dotknij „start / stop”, żeby zakończyć." }
                while (zywo && karta == m.id && Obd.polaczony) {
                    val r = ObdKwp.ramka(m)
                    val teksty = m.parametry.map { p -> p.nazwa + ": " + (if (r == null) "–" else p.tekst(r)) }
                    glowny.post { for ((i, t) in teksty.withIndex()) wierszeModulu.getOrNull(i)?.text = t }
                    Thread.sleep(250)
                }
            } catch (e: Exception) {
                glowny.post { opisModulu?.text = "Błąd komunikacji z modułem." }
            } finally {
                try { ObdKwp.koniec() } catch (e: Exception) { }
                ObdKwp.przywroc()
                zywo = false
            }
        }.start()
    }

    private fun odczytajBledy() {
        odswiezaj = false
        val wyn = tekstWiersz("Czytam…")
        zawartosc.removeAllViews()
        zawartosc.addView(przycisk("Odczytaj błędy") { odczytajBledy() })
        zawartosc.addView(przycisk("Skasuj błędy…") { potwierdzKasowanie() })
        zawartosc.addView(wyn)
        val app = applicationContext
        Thread {
            val blad = Obd.zapewnij(app)
            val tekst = if (blad != null) blad else {
                val k = Obd.bledy()
                if (k.isEmpty()) "Brak zapisanych błędów."
                else k.joinToString("\n\n") { it + "\n" + (ObdDane.opisKodu(app, it) ?: "(brak opisu w bazie)") }
            }
            glowny.post { wyn.text = tekst; odswiezStan() }
        }.start()
    }

    private fun potwierdzKasowanie() {
        AlertDialog.Builder(this)
            .setTitle("Skasować błędy?")
            .setMessage("Skasuje zapisane kody usterek i zgasi kontrolkę Check Engine. Zapisz kody wcześniej. Tego nie da się cofnąć.")
            .setPositiveButton("Skasuj") { _, _ ->
                odswiezaj = false
                val app = applicationContext
                Thread {
                    val blad = Obd.zapewnij(app)
                    val wynik = blad ?: if (Obd.skasujBledy()) "Błędy skasowane." else "Samochód nie potwierdził kasowania."
                    glowny.post { zawartosc.addView(tekstWiersz(wynik)) }
                }.start()
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == zadanieBt && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) wybierz()
    }

    override fun onResume() {
        super.onResume()
        odswiezStan()
        if (Obd.polaczony && karta != "bledy") pokazKarte(karta)
    }

    override fun onPause() {
        odswiezaj = false
        zywo = false
        super.onPause()
    }
}
