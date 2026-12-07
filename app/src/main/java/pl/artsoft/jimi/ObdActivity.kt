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
import android.view.Gravity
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
    private var karta = "status"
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
    private var odniesienie: List<String>? = null
    private var ostatnie: List<String> = emptyList()
    private var serwisOtwarty = false
    private var dystansM = 0.0
    private var paliwoL = 0.0
    @Volatile private var odswiezaj = false
    private val zadanieBt = 61
    private val kartyWidoki = LinkedHashMap<String, TextView>()
    private var profil = ObdProfil.SUZUKI
    private lateinit var rzadKart: LinearLayout
    private lateinit var podtytul: TextView
    private var wynikCan: LinearLayout? = null
    @Volatile private var skan = false

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    /** Kafelek jak w OBDscan: szerokość wg napisu, mały odstęp. */
    private fun kafelek(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.rightMargin = dp(8)
        lp.bottomMargin = dp(6)
        return lp
    }

    private fun polowa(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, dp(40), 1f)
        lp.rightMargin = dp(8)
        lp.bottomMargin = dp(6)
        return lp
    }

    private fun przycisk(tekst: String, wys: Int = 60, kompakt: Boolean = true, akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = tekst
        b.textSize = 13f
        b.isAllCaps = false
        b.maxLines = 1
        b.setTypeface(null, Typeface.NORMAL)
        b.setTextColor(Color.parseColor("#EDEDED"))
        b.stateListAnimator = null
        b.setPadding(dp(8), 0, dp(8), 0)
        b.minHeight = dp(36)
        b.minimumHeight = dp(36)
        b.minWidth = 0
        b.minimumWidth = 0
        val tlo = android.graphics.drawable.GradientDrawable()
        tlo.setColor(Color.parseColor("#2E2F33"))
        tlo.setStroke(dp(1), Color.parseColor("#4B4D53"))
        tlo.cornerRadius = dp(5).toFloat()
        b.background = tlo
        b.layoutParams = kafelek()
        b.setOnClickListener { akcja() }
        return b
    }

    /** Pojedynczy kafelek o szerokości połowy ekranu. */
    private fun polowaSama(b: Button): LinearLayout {
        b.layoutParams = polowa()
        val sp = View(this)
        sp.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        return rzad(b, sp)
    }

    private fun rzad(vararg v: View): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.isBaselineAligned = false
        for (x in v) r.addView(x)
        return r
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profil = ObdProfil.wybrany(this)
        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true

        korzen.setPadding(0, dp(4), 0, dp(4))

        // Pasek menu jak w OBDscan
        val pasekMenu = android.widget.HorizontalScrollView(this)
        pasekMenu.isHorizontalScrollBarEnabled = false
        pasekMenu.setBackgroundColor(Color.parseColor("#2B2D31"))
        val rzadMenu = LinearLayout(this)
        rzadMenu.orientation = LinearLayout.HORIZONTAL
        fun menuPozycja(nazwa: String, buduj: (android.widget.PopupMenu) -> Unit, wybrano: (Int) -> Unit) {
            val v = TextView(this)
            v.text = nazwa
            v.textSize = 16f
            v.setTextColor(Color.WHITE)
            v.setPadding(dp(10), dp(10), dp(10), dp(10))
            v.setOnClickListener {
                val pm = android.widget.PopupMenu(this, v)
                buduj(pm)
                pm.setOnMenuItemClickListener { wybrano(it.itemId); true }
                pm.show()
            }
            rzadMenu.addView(v)
        }
        menuPozycja("Plik", { m ->
            m.menu.add(0, 1, 0, "Połącz z adapterem…")
            m.menu.add(0, 2, 1, "Rozłącz")
            m.menu.add(0, 3, 2, "Zamknij")
        }) { id ->
            when (id) {
                1 -> wybierz()
                2 -> { odswiezaj = false; zywo = false; Thread { Obd.rozlacz(); glowny.post { odswiezStan(); pokazKarte(karta) } }.start() }
                3 -> finish()
            }
        }
        menuPozycja("Pojazd", { m ->
            for ((i, p) in ObdProfil.values().withIndex()) {
                m.menu.add(0, i, i, (if (p == profil) "✓ " else "") + p.nazwa)
            }
        }) { id -> zmienProfil(ObdProfil.values()[id]) }
        menuPozycja("OBD-II", { m ->
            m.menu.add(0, 1, 0, "Konfiguracja")
            m.menu.add(0, 2, 1, "Połącz").isEnabled = !Obd.polaczony
            m.menu.add(0, 3, 2, "Rozłącz").isEnabled = Obd.polaczony
            m.menu.add(0, 4, 3, "Adapter Bluetooth – połącz i uruchom")
            m.menu.add(0, 5, 4, "Adapter Bluetooth – nowy adapter…")
            m.menu.add(0, 6, 5, "Adapter Bluetooth – rozłącz").isEnabled = Obd.polaczony
            m.menu.add(0, 7, 6, "Adapter Bluetooth – zapisane adaptery…")
        }) { id ->
            when (id) {
                1 -> {
                    val zapisany = Ustawienia.pobierz(this, "obd_adres")
                    AlertDialog.Builder(this).setTitle("Konfiguracja")
                        .setMessage("Adapter: ELM327 przez Bluetooth\nZapisany adres: " + (if (zapisany.isEmpty()) "brak" else zapisany) + "\nPojazd: " + profil.nazwa + "\nProtokół: automatyczny (Suzuki: KWP 14230-4, VW i Hyundai: UDS po CAN)\nTryb: tylko odczyt")
                        .setPositiveButton("OK", null).show()
                }
                2, 4 -> polaczZapisany()
                5 -> wybierz()
                3, 6 -> { odswiezaj = false; zywo = false; Thread { Obd.rozlacz(); glowny.post { odswiezStan(); pokazKarte(karta) } }.start() }
                7 -> {
                    val zapisany = Ustawienia.pobierz(this, "obd_adres")
                    if (zapisany.isEmpty()) AlertDialog.Builder(this).setTitle("Zapisane adaptery").setMessage("Brak. Użyj „nowy adapter…”.").setPositiveButton("OK", null).show()
                    else AlertDialog.Builder(this).setTitle("Zapisane adaptery")
                        .setItems(arrayOf(zapisany)) { _, _ -> polacz(zapisany) }.show()
                }
            }
        }
        menuPozycja("Kody błędów", { m ->
            m.menu.add(0, 1, 0, "Odczytaj kody DTC").isEnabled = Obd.polaczony
            m.menu.add(0, 2, 1, "Kasuj kody DTC").isEnabled = Obd.polaczony && profil.kasowanie
            m.menu.add(0, 3, 2, "Szukaj kodu")
        }) { id ->
            when (id) {
                1 -> { pokazKarte("bledy"); odczytajBledy() }
                2 -> if (profil.kasowanie) potwierdzKasowanie()
                3 -> szukajKodu()
            }
        }
        menuPozycja("Serwis", { m ->
            m.menu.add(0, 1, 0, "Edycja dopisanych danych (silniki, wyposażenie, tłumaczenia)…")
            m.menu.add(0, 2, 1, "Dekoder VIN (dopisywanie silnika i wyposażenia)…")
            m.menu.add(0, 3, 2, "Eksportuj dane dekodera VIN…")
            m.menu.add(0, 4, 3, "Zmień hasło serwisowe…")
            m.menu.add(0, 5, 4, "Zablokuj menu serwisowe")
            m.menu.add(0, 6, 5, "Odczyt OBD (kilometry, VIN, błędy)…")
            m.menu.add(0, 7, 6, "Nagrywanie silnika…")
            m.menu.add(0, 8, 7, "Nagrywanie wszystkich modułów…")
            m.menu.add(0, 9, 8, "Logi (udostępnij)…")
        }) { id ->
            when (id) {
                6 -> zSerwisem { odczytObd() }
                7 -> zSerwisem { nagrywanie(false) }
                8 -> zSerwisem { nagrywanie(true) }
                9 -> zSerwisem { udostepnijLogi() }
                1 -> zSerwisem { edycjaDanych() }
                2 -> zSerwisem { dekoderVin() }
                3 -> zSerwisem { eksportVin() }
                4 -> zSerwisem { zmienHaslo() }
                5 -> { serwisOtwarty = false; android.widget.Toast.makeText(this, "Menu serwisowe zablokowane", android.widget.Toast.LENGTH_SHORT).show() }
            }
        }
        menuPozycja("Pomoc", { m ->
            m.menu.add(0, 1, 0, "Komendy głosowe")
            m.menu.add(0, 2, 1, "O programie")
        }) { id ->
            if (id == 1) startActivity(android.content.Intent(this, KomendyActivity::class.java))
            else AlertDialog.Builder(this).setTitle("OBD w Jimim")
                .setMessage("Diagnostyka przez adapter ELM327: Suzuki Grand Vitara II, ogólny OBD-II, Grupa VW (UDS) i Hyundai ix35. Tylko odczyt. Kasowanie błędów tylko w profilach Suzuki i Ogólny OBD-II, z potwierdzeniem.\n\nVW i Hyundai: identyfikatory CAN nie były jeszcze sprawdzone na prawdziwym aucie.\n\n© Artur Knez")
                .setPositiveButton("OK", null).show()
        }
        pasekMenu.addView(rzadMenu)
        korzen.addView(pasekMenu)

        val baner = android.widget.FrameLayout(this)
        val foto = android.widget.ImageView(this)
        foto.setImageResource(R.drawable.baner_obd)
        foto.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        baner.addView(foto, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val cien = View(this)
        cien.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#B0000000"), Color.parseColor("#00000000"))
        )
        baner.addView(cien, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val napisy = LinearLayout(this)
        napisy.orientation = LinearLayout.VERTICAL
        napisy.setPadding(dp(12), dp(10), dp(12), dp(10))
        val bt = TextView(this)
        bt.text = "OBDscan 1.1"
        bt.textSize = 22f
        bt.setTypeface(null, Typeface.BOLD)
        bt.setTextColor(Color.WHITE)
        bt.setShadowLayer(6f, 0f, 0f, Color.BLACK)
        napisy.addView(bt)
        val bp = TextView(this)
        podtytul = bp
        bp.text = profil.podtytul
        bp.textSize = 12f
        bp.setTextColor(Color.WHITE)
        bp.setShadowLayer(6f, 0f, 0f, Color.BLACK)
        napisy.addView(bp)
        baner.addView(napisy, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        baner.minimumHeight = dp(76)
        korzen.addView(baner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)))

        stan = TextView(this)
        stan.textSize = 15f
        stan.setTextColor(Color.parseColor("#4FC3F7"))
        stan.setPadding(dp(12), dp(4), dp(12), dp(4))
        korzen.addView(stan)

        val pasekKart = android.widget.HorizontalScrollView(this)
        pasekKart.isHorizontalScrollBarEnabled = false
        rzadKart = LinearLayout(this)
        rzadKart.orientation = LinearLayout.HORIZONTAL
        zbudujKarty()
        pasekKart.addView(rzadKart)
        val wierszKart = LinearLayout(this)
        wierszKart.orientation = LinearLayout.HORIZONTAL
        wierszKart.gravity = Gravity.CENTER_VERTICAL
        wierszKart.setBackgroundColor(Color.parseColor("#2B2D31"))
        fun strzalka(znak: String, krok: Int): TextView {
            val z = TextView(this)
            z.text = znak
            z.textSize = 14f
            z.setTextColor(Color.parseColor("#9AA0A8"))
            z.setPadding(dp(10), dp(10), dp(10), dp(10))
            z.setOnClickListener { pasekKart.smoothScrollBy(dp(krok), 0) }
            return z
        }
        wierszKart.addView(strzalka("◂", -220))
        wierszKart.addView(pasekKart, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        wierszKart.addView(strzalka("▸", 220))
        korzen.addView(wierszKart)

        val przewijanie = ScrollView(this)
        zawartosc = LinearLayout(this)
        zawartosc.orientation = LinearLayout.VERTICAL
        zawartosc.setPadding(dp(8), dp(8), dp(8), dp(16))
        przewijanie.addView(zawartosc)
        korzen.addView(przewijanie, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(korzen)
        odswiezStan()
        pokazKarte("status")
    }

    private fun zbudujKarty() {
        rzadKart.removeAllViews()
        kartyWidoki.clear()
        for ((id, nazwa) in profil.karty()) {
            val b = TextView(this)
            b.text = nazwa
            b.textSize = 16f
            b.setTextColor(Color.WHITE)
            b.setPadding(dp(14), dp(10), dp(14), dp(10))
            b.setOnClickListener { pokazKarte(id) }
            kartyWidoki[id] = b
            rzadKart.addView(b)
        }
    }

    private fun zmienProfil(p: ObdProfil) {
        if (p == profil) return
        odswiezaj = false
        zywo = false
        skan = false
        profil = p
        ObdProfil.zapisz(this, p)
        podtytul.text = p.podtytul
        zbudujKarty()
        pokazKarte("status")
    }

    private fun tekstWiersz(tekst: String, rozmiar: Float = 20f, kolor: String = "#FFFFFF"): TextView {
        val v = TextView(this)
        v.text = tekst
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(kolor))
        v.setPadding(0, dp(4), 0, dp(4))
        return v
    }

    /** Wiersz tabeli jak w OBDscan: opis | wartość, co drugi wiersz jaśniejszy. */
    private fun wierszTabeli(lewa: String, prawa: String, nr: Int, naglowek: Boolean = false, kompakt: Boolean = false): Pair<LinearLayout, TextView> {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.setBackgroundColor(Color.parseColor(if (naglowek) "#1E2A38" else if (nr % 2 == 0) "#1C1F26" else "#252932"))
        r.setPadding(dp(8), dp(if (kompakt) 7 else 10), dp(8), dp(if (kompakt) 7 else 10))
        val rozm = if (kompakt) 14f else 18f
        val l = tekstWiersz(lewa, rozm, if (naglowek) "#FFFFFF" else "#C9CDD4")
        l.setPadding(0, 0, dp(6), 0)
        if (kompakt) { l.maxLines = 1; l.ellipsize = android.text.TextUtils.TruncateAt.END }
        r.addView(l, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, if (kompakt) 7f else 1f))
        val w = tekstWiersz(prawa, rozm)
        w.setPadding(0, 0, 0, 0)
        if (kompakt) { w.maxLines = 1; w.ellipsize = android.text.TextUtils.TruncateAt.END }
        r.addView(w, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, if (kompakt) 4f else 1f))
        return Pair(r, w)
    }

    private fun katalogLogow() = java.io.File(filesDir, "logi").apply { mkdirs() }
    private fun znacznikCzasu() = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())

    /** Jednorazowy odczyt: VIN, kody usterek (tryb 03), kilometry (PID A6, jeśli auto go podaje). Zapis do logu. */
    private fun odczytObd() {
        if (!Obd.polaczony) { android.widget.Toast.makeText(this, "Połącz się z adapterem.", android.widget.Toast.LENGTH_SHORT).show(); return }
        val app = applicationContext
        val d = AlertDialog.Builder(this).setTitle("Odczyt OBD").setMessage("Czytam…").setCancelable(false).show()
        Thread {
            val vin = Obd.vin()
            val kody = Obd.bledy()
            val km = Obd.bajty("A6")?.let { if (it.size >= 4) ((it[0].toLong() shl 24) + (it[1] shl 16) + (it[2] shl 8) + it[3]) / 10.0 else null }
            val napiecie = Obd.napiecie()
            val sb = StringBuilder()
            sb.append("VIN: ").append(vin ?: "auto nie podaje").append("\n")
            sb.append("Kilometry: ").append(km?.let { String.format("%.1f km", it) } ?: "auto nie podaje licznika (PID A6)").append("\n")
            sb.append("Napięcie: ").append(napiecie?.let { "$it V" } ?: "–").append("\n\n")
            if (kody.isEmpty()) sb.append("Błędy: brak zapisanych.")
            else {
                sb.append("Błędy:\n")
                for (k in kody) sb.append(k).append(" ").append(ObdDane.opisKodu(app, k) ?: "(brak opisu)").append("\n")
            }
            try { java.io.File(katalogLogow(), "odczyt_" + znacznikCzasu() + ".txt").writeText(sb.toString()) } catch (e: Exception) { }
            if (vin != null) Ustawienia.zapisz(app, "vin_ostatni", vin)
            glowny.post { d.dismiss(); AlertDialog.Builder(this).setTitle("Odczyt OBD").setMessage(sb.toString()).setPositiveButton("OK", null).show() }
        }.start()
    }

    @Volatile private var nagrywa = false

    /** Nagrywanie do pliku CSV w telefonie: tylko odczyt. Silnik = zwykłe PID-y trybu 01, moduły = ramki KWP z białej listy. */
    private fun nagrywanie(moduly: Boolean) {
        if (!Obd.polaczony) { android.widget.Toast.makeText(this, "Połącz się z adapterem.", android.widget.Toast.LENGTH_SHORT).show(); return }
        if (nagrywa) { nagrywa = false; return }
        nagrywa = true
        odswiezaj = false
        zywo = false
        val plik = java.io.File(katalogLogow(), (if (moduly) "moduly_" else "silnik_") + znacznikCzasu() + ".csv")
        val d = AlertDialog.Builder(this).setTitle(if (moduly) "Nagrywanie modułów" else "Nagrywanie silnika")
            .setMessage("Nagrywam… 0 próbek").setCancelable(false)
            .setPositiveButton("Zakończ") { _, _ -> nagrywa = false }.show()
        Thread {
            var n = 0
            try {
                plik.bufferedWriter().use { w ->
                    val t0 = System.currentTimeMillis()
                    if (!moduly) {
                        w.write("t_s;obroty;predkosc;temp_plynu;MAF;obciazenie;przepustnica\n")
                        while (nagrywa && Obd.polaczony) {
                            val maf = Obd.bajty("10")?.let { if (it.size >= 2) (it[0] * 256 + it[1]) * 0.01 else null }
                            w.write(String.format(java.util.Locale.US, "%.1f;%s;%s;%s;%s;%s;%s\n", (System.currentTimeMillis() - t0) / 1000.0,
                                Obd.obroty() ?: "", Obd.predkosc() ?: "", Obd.temperaturaSilnika() ?: "", maf ?: "", Obd.obciazenie() ?: "", Obd.przepustnica() ?: ""))
                            n++
                            if (n % 5 == 0) w.flush()
                            val ile = n
                            glowny.post { d.setMessage("Nagrywam… $ile próbek") }
                        }
                    } else {
                        w.write("t_s;modul;ramka_hex\n")
                        ObdKwp.przygotuj()
                        try {
                            while (nagrywa && Obd.polaczony) {
                                for (m in ObdKwp.moduly) {
                                    if (!nagrywa) break
                                    if (!ObdKwp.start(m)) { w.write(String.format(java.util.Locale.US, "%.1f;%s;brak odpowiedzi\n", (System.currentTimeMillis() - t0) / 1000.0, m.nazwa)); ObdKwp.koniec(); continue }
                                    val r = ObdKwp.ramka(m)
                                    w.write(String.format(java.util.Locale.US, "%.1f;%s;%s\n", (System.currentTimeMillis() - t0) / 1000.0, m.nazwa,
                                        r?.joinToString("") { String.format("%02X", it) } ?: "brak"))
                                    ObdKwp.koniec()
                                    n++
                                    val ile = n
                                    glowny.post { d.setMessage("Nagrywam… $ile ramek") }
                                }
                                w.flush()
                            }
                        } finally {
                            try { ObdKwp.koniec() } catch (e: Exception) { }
                            ObdKwp.przywroc()
                        }
                    }
                }
            } catch (e: Exception) { }
            nagrywa = false
            glowny.post {
                d.dismiss()
                AlertDialog.Builder(this).setTitle("Nagranie zakończone").setMessage("Zapisano $n wpisów:\n" + plik.name + "\n(Serwis → Logi (udostępnij))").setPositiveButton("OK", null).show()
            }
        }.start()
    }

    private fun udostepnijLogi() {
        val pliki = (katalogLogow().listFiles() ?: emptyArray()).sortedByDescending { it.lastModified() }
        if (pliki.isEmpty()) { android.widget.Toast.makeText(this, "Brak logów.", android.widget.Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Logi")
            .setItems(pliki.map { it.name + " (" + (it.length() / 1024) + " KB)" }.toTypedArray()) { _, i ->
                val tekst = try { pliki[i].readText().take(900_000) } catch (e: Exception) { "" }
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND)
                intent.type = "text/plain"
                intent.putExtra(android.content.Intent.EXTRA_SUBJECT, pliki[i].name)
                intent.putExtra(android.content.Intent.EXTRA_TEXT, tekst)
                startActivity(android.content.Intent.createChooser(intent, "Udostępnij log"))
            }.show()
    }

    private fun zSerwisem(akcja: () -> Unit) {
        val haslo = Ustawienia.pobierz(this, "serwis_haslo")
        if (haslo.isEmpty() || serwisOtwarty) { akcja(); return }
        val pole = android.widget.EditText(this)
        pole.hint = "Hasło serwisowe"
        pole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        AlertDialog.Builder(this).setTitle("Menu serwisowe").setView(pole)
            .setPositiveButton("OK") { _, _ ->
                if (pole.text.toString() == haslo) { serwisOtwarty = true; akcja() }
                else android.widget.Toast.makeText(this, "Złe hasło", android.widget.Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Anuluj", null).show()
    }

    private fun zmienHaslo() {
        val pole = android.widget.EditText(this)
        pole.hint = "Nowe hasło (puste = bez hasła)"
        pole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        AlertDialog.Builder(this).setTitle("Hasło serwisowe").setView(pole)
            .setPositiveButton("Zapisz") { _, _ ->
                Ustawienia.zapisz(this, "serwis_haslo", pole.text.toString())
                android.widget.Toast.makeText(this, if (pole.text.isEmpty()) "Hasło usunięte" else "Hasło zapisane", android.widget.Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Anuluj", null).show()
    }

    private fun zapamietanyVin(): String {
        val z = Ustawienia.pobierz(this, "vin_ostatni")
        return if (z.isNotEmpty()) z else ""
    }

    private fun dekoderVin() {
        val pole = android.widget.EditText(this)
        pole.hint = "VIN (17 znaków)"
        pole.textSize = 20f
        pole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        pole.setText(zapamietanyVin())
        val app = applicationContext
        val ramka = LinearLayout(this)
        ramka.orientation = LinearLayout.VERTICAL
        ramka.setPadding(dp(16), dp(8), dp(16), 0)
        ramka.addView(pole)
        val wynik = TextView(this)
        wynik.textSize = 17f
        wynik.setPadding(0, dp(10), 0, 0)
        ramka.addView(wynik)
        val sk = ScrollView(this)
        sk.addView(ramka)
        fun dekoduj() {
            val w = VinDekoder.dekoduj(pole.text.toString())
            wynik.text = w.tekst
            if (w.poprawny) {
                Ustawienia.zapisz(app, "vin_ostatni", w.vin)
                Ustawienia.zapisz(app, "vin_dane_" + w.vin, w.tekst)
            }
        }
        val d = AlertDialog.Builder(this).setTitle("Dekoder VIN").setView(sk)
            .setPositiveButton("Dekoduj", null)
            .setNeutralButton("Z adaptera", null)
            .setNegativeButton("Online (NHTSA)", null)
            .setCancelable(true).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { dekoduj() }
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if (!Obd.polaczony) { wynik.text = "Połącz się z adapterem."; return@setOnClickListener }
                wynik.text = "Czytam VIN z auta…"
                Thread {
                    val v = Obd.vin()
                    glowny.post {
                        if (v == null) wynik.text = "Auto nie podało VIN (tryb 09)."
                        else { pole.setText(v); dekoduj() }
                    }
                }.start()
            }
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                val w = VinDekoder.dekoduj(pole.text.toString())
                if (!w.poprawny) { wynik.text = w.tekst; return@setOnClickListener }
                AlertDialog.Builder(this).setTitle("Wysłać VIN do internetu?")
                    .setMessage("VIN zostanie wysłany do bazy NHTSA (vpic.nhtsa.dot.gov), żeby pobrać markę, model i silnik. To jedyne miejsce, gdzie VIN wychodzi z telefonu.")
                    .setPositiveButton("Wyślij") { _, _ ->
                        wynik.text = "Pytam NHTSA…"
                        Thread {
                            val o = VinDekoder.online(w.vin)
                            glowny.post {
                                wynik.text = w.tekst + "\n\nNHTSA:\n" + o
                                Ustawienia.zapisz(app, "vin_ostatni", w.vin)
                                Ustawienia.zapisz(app, "vin_dane_" + w.vin, w.tekst + "\n\nNHTSA:\n" + o)
                            }
                        }.start()
                    }.setNegativeButton("Anuluj", null).show()
            }
        }
        d.show()
        if (pole.text.isNotEmpty()) dekoduj()
    }

    private fun eksportVin() {
        val vin = zapamietanyVin()
        if (vin.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Eksport").setMessage("Najpierw zdekoduj jakiś VIN.").setPositiveButton("OK", null).show()
            return
        }
        val tekst = Ustawienia.pobierz(this, "vin_dane_$vin") + "\n\nDopisane dane:\n" + Ustawienia.pobierz(this, "vin_notatki_$vin") + "\n\n© Artur Knez"
        val i = android.content.Intent(android.content.Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(android.content.Intent.EXTRA_SUBJECT, "VIN $vin")
        i.putExtra(android.content.Intent.EXTRA_TEXT, tekst)
        startActivity(android.content.Intent.createChooser(i, "Eksportuj dane VIN"))
    }

    private fun edycjaDanych() {
        val vin = zapamietanyVin()
        val vinPole = android.widget.EditText(this)
        vinPole.hint = "VIN"
        vinPole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        vinPole.setText(vin)
        val notatki = android.widget.EditText(this)
        notatki.hint = "Silnik, wyposażenie, tłumaczenia – własne dopiski"
        notatki.minLines = 5
        notatki.gravity = android.view.Gravity.TOP
        notatki.setText(if (vin.isNotEmpty()) Ustawienia.pobierz(this, "vin_notatki_$vin") else "")
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(16), dp(8), dp(16), 0)
        l.addView(vinPole)
        l.addView(notatki)
        AlertDialog.Builder(this).setTitle("Dopisane dane").setView(l)
            .setPositiveButton("Zapisz") { _, _ ->
                val v = vinPole.text.toString().trim().uppercase()
                if (v.isNotEmpty()) {
                    Ustawienia.zapisz(this, "vin_ostatni", v)
                    Ustawienia.zapisz(this, "vin_notatki_$v", notatki.text.toString())
                }
            }.setNegativeButton("Anuluj", null).show()
    }

    private fun szukajKodu() {
        val pole = android.widget.EditText(this)
        pole.hint = "np. P0300"
        pole.textSize = 20f
        pole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        val app = applicationContext
        AlertDialog.Builder(this).setTitle("Szukaj kodu").setView(pole)
            .setPositiveButton("Szukaj") { _, _ ->
                val k = pole.text.toString().trim().uppercase()
                val opis = if (k.isEmpty()) "Wpisz kod." else (ObdDane.opisKodu(app, k) ?: "Brak opisu w bazie (kod producenta).")
                AlertDialog.Builder(this).setTitle(k).setMessage(opis).setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Anuluj", null).show()
    }

    private fun odswiezStan() {
        stan.text = if (Obd.polaczony) "Połączono: " + Obd.nazwa else "Nie połączono"
    }

    private fun pokazKarte(id: String) {
        karta = id
        for ((k, v) in kartyWidoki) {
            val wybrana = k == id
            v.setTextColor(Color.WHITE)
            val tlo = android.graphics.drawable.ColorDrawable(Color.parseColor("#2B2D31"))
            if (wybrana) {
                val ld = android.graphics.drawable.LayerDrawable(arrayOf(tlo, android.graphics.drawable.ColorDrawable(Color.parseColor("#2F7FD0"))))
                ld.setLayerGravity(1, Gravity.BOTTOM)
                ld.setLayerHeight(1, dp(3))
                v.background = ld
            } else v.background = tlo
        }
        wiersze = emptyMap()
        wykres = null
        statusTekst = null
        tabela = emptyMap()
        licznik = null
        zywo = false
        wierszeModulu = emptyList()
        opisModulu = null
        wynikCan = null
        skan = false
        zawartosc.removeAllViews()
        val modulCan = ObdCan.modul(profil, id)
        if (modulCan != null) {
            odswiezaj = false
            pokazModulCan(modulCan)
            return
        }
        if (id == "adresy" || id == "hy_info") {
            odswiezaj = false
            pokazInformacje(id)
            return
        }
        val modul = if (profil == ObdProfil.SUZUKI) ObdKwp.moduly.firstOrNull { it.id == id && it.id != "silnik" } else null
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
                zawartosc.addView(przyciskiBledow())
            }
            "status" -> {
                val m = LinkedHashMap<String, TextView>()
                zawartosc.addView(wierszTabeli("Opis", "Wartość", 0, true).first)
                for ((i, nazwa) in listOf("Stan łącza", "Protokół", "Wersja kabla", "Port", "Numer VIN", "Napięcie ELM", "Check Engine", "Kody usterek").withIndex()) {
                    val (r, w) = wierszTabeli(nazwa, "----", i + 1)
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
                paliwoL = (Ustawienia.pobierz(this, "licznik_ml").toDoubleOrNull() ?: 0.0) / 1000.0
                v.dystansKm = dystansM / 1000.0
                licznik = v
                zawartosc.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(480)))
                zawartosc.addView(polowaSama(przycisk("Zeruj dystans i spalanie") {
                    AlertDialog.Builder(this).setTitle("Wyzerować dystans i średnie spalanie?")
                        .setPositiveButton("Zeruj") { _, _ ->
                            dystansM = 0.0
                            paliwoL = 0.0
                            Ustawienia.zapisz(this, "licznik_m", "0")
                            Ustawienia.zapisz(this, "licznik_ml", "0")
                        }.setNegativeButton("Anuluj", null).show()
                }))
                if (Obd.polaczony) zacznijOdswiezanie()
            }
            "wykres" -> {
                if (!Obd.polaczony) {
                    zawartosc.addView(tekstWiersz("Połącz się z adapterem."))
                    return
                }
                zawartosc.addView(polowaSama(przycisk("Wybierz parametr") { wybierzPid() }))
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

    private fun polaczZapisany() {
        val zapisany = Ustawienia.pobierz(this, "obd_adres")
        if (zapisany.isEmpty()) wybierz() else polacz(zapisany)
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
                                zawartosc.addView(wierszTabeli("Parametr", "Wartość", 0, true, true).first)
                                for ((i, pid) in lista.withIndex()) {
                                    val (r, v) = wierszTabeli(pidy[pid]?.nazwa ?: pid, "…", i + 1, false, true)
                                    zawartosc.addView(r)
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
                            val tekst = if (b == null) "–" else p.tekst(b)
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
                        val proby = ArrayList<Int>()
                        var tPaliwo = 0L
                        while (odswiezaj && Obd.polaczony && karta == "licznik") {
                            if (System.currentTimeMillis() - tPaliwo > 30_000) {
                                val p = (if (profil.paliwoSuzuki) ObdKwp.paliwoProc() else null) ?: Obd.bajty("2F")?.firstOrNull()?.let { it * 100 / 255 }
                                if (p != null) {
                                    proby.add(p)
                                    if (proby.size > 5) proby.removeAt(0)
                                    paliwoProc = proby.average().toInt()
                                }
                                tPaliwo = System.currentTimeMillis()
                                t0 = tPaliwo
                                if (!odswiezaj || karta != "licznik") break
                            }
                            val v = licznik
                            val o = Obd.obroty()
                            val pr = Obd.predkosc()
                            val maf = Obd.bajty("10")?.let { if (it.size >= 2) (it[0] * 256 + it[1]) * 0.01 else null }
                            if (cykl % 5 == 0) {
                                temp = Obd.temperaturaSilnika()
                            }
                            val teraz = System.currentTimeMillis()
                            val dt = minOf((teraz - t0) / 1000.0, 5.0)
                            t0 = teraz
                            if (pr != null) dystansM += pr / 3.6 * dt
                            // paliwo z MAF (benzyna: AFR 14,7; gęstość 745 g/l)
                            if (maf != null) paliwoL += maf / 14.7 / 745.0 * dt
                            val chwilowe = if (maf != null && pr != null && pr > 3) maf / 14.7 / 745.0 * 3600.0 / pr * 100.0 else null
                            val srednie = if (dystansM > 500 && paliwoL > 0) paliwoL / (dystansM / 1000.0) * 100.0 else null
                            val lit = if (profil.paliwoSuzuki) paliwoProc?.let { it / 100.0 * 66.0 } else null
                            val doZasiegu = if (dystansM > 20_000 && srednie != null) srednie else 9.0
                            val zasieg = lit?.let { Math.round(it / maxOf(doZasiegu, 3.0) * 100.0 / 10.0).toInt() * 10 }
                            cykl++
                            if (cykl % 20 == 0) {
                                Ustawienia.zapisz(app, "licznik_m", dystansM.toLong().toString())
                                Ustawienia.zapisz(app, "licznik_ml", (paliwoL * 1000).toLong().toString())
                            }
                            glowny.post {
                                v?.obroty = o
                                v?.predkosc = pr
                                v?.paliwoProc = paliwoProc
                                v?.temperatura = temp
                                v?.dystansKm = dystansM / 1000.0
                                v?.srednieSpalanie = srednie
                                v?.chwiloweSpalanie = chwilowe
                                v?.litry = lit
                                v?.zasieg = zasieg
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
        val rz = LinearLayout(this)
        rz.orientation = LinearLayout.HORIZONTAL
        rz.isBaselineAligned = false
        rz.addView(przycisk("Odczytaj", kompakt = true) { odczytModulu(m) }, polowa())
        rz.addView(przycisk("Na żywo", kompakt = true) { if (zywo) zywo = false else daneNaZywo(m) }, polowa())
        zawartosc.addView(rz)
        odniesienie = null
        ostatnie = emptyList()
        val rz2 = LinearLayout(this)
        rz2.orientation = LinearLayout.HORIZONTAL
        rz2.isBaselineAligned = false
        rz2.addView(przycisk("Punkt odn.", kompakt = true) {
            if (odniesienie != null) {
                odniesienie = null
                opisModulu?.text = "Punkt odniesienia usunięty."
            } else if (ostatnie.isEmpty()) {
                opisModulu?.text = "Najpierw odczytaj dane, potem zapamiętaj punkt odniesienia."
            } else {
                odniesienie = ostatnie
                opisModulu?.text = "Zapamiętano punkt odniesienia. Następne odczyty pokażą zmiany. Dotknij ponownie, żeby usunąć."
            }
        }, polowa())
        rz2.addView(przycisk("Kody usterek", kompakt = true) { kodyModulu(m) }, polowa())
        zawartosc.addView(rz2)
        val o = tekstWiersz(
            if (Obd.polaczony) "Moduł " + m.nazwa + " (adres 0x" + m.adres + "). Włącz zapłon. Tylko odczyt."
            else "Najpierw połącz z adapterem, potem kliknij „Odczytaj” lub „Na żywo”.", 17f, "#8A8F98")
        opisModulu = o
        zawartosc.addView(o)
        zawartosc.addView(wierszTabeli("Parametr", "Wartość", 0, true, true).first)
        val w = ArrayList<TextView>()
        for ((i, p) in m.parametry.withIndex()) {
            val (r, v) = wierszTabeli(p.nazwa, "----", i + 1, false, true)
            zawartosc.addView(r)
            w.add(v)
        }
        wierszeModulu = w
    }

    private fun ustawWartosci(teksty: List<String>) {
        ostatnie = teksty
        val odn = odniesienie
        for ((i, t) in teksty.withIndex()) {
            val w = wierszeModulu.getOrNull(i) ?: continue
            w.text = if (odn != null && odn.getOrNull(i) != null && odn[i] != t) t + " (było: " + odn[i] + ")" else t
            w.setTextColor(Color.parseColor(if (odn != null && odn.getOrNull(i) != null && odn[i] != t) "#FFB300" else "#FFFFFF"))
        }
    }

    private fun odczytModulu(m: ObdKwp.Modul) {
        if (!Obd.polaczony) { opisModulu?.text = "Połącz się z adapterem."; return }
        opisModulu?.text = "Czytam…"
        Thread {
            Thread.sleep(800)
            var komunikat = ""
            var teksty: List<String>? = null
            try {
                ObdKwp.przygotuj()
                if (!ObdKwp.start(m)) komunikat = "Moduł nie odpowiada (włącz zapłon i spróbuj ponownie)."
                else {
                    val r = ObdKwp.ramka(m)
                    if (r == null) komunikat = "Moduł nie zwrócił danych."
                    else { teksty = m.parametry.map { it.tekst(r) }; komunikat = "Odczytano." }
                }
            } catch (e: Exception) {
                komunikat = "Błąd komunikacji z modułem."
            } finally {
                try { ObdKwp.koniec() } catch (e: Exception) { }
                ObdKwp.przywroc()
            }
            glowny.post {
                opisModulu?.text = komunikat
                if (teksty != null) ustawWartosci(teksty)
            }
        }.start()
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
        Thread {
            Thread.sleep(1200)
            try {
                ObdKwp.przygotuj()
                if (!ObdKwp.start(m)) {
                    glowny.post { opisModulu?.text = "Moduł nie odpowiada (włącz zapłon)." }
                    return@Thread
                }
                glowny.post { opisModulu?.text = "Na żywo. Dotknij „Na żywo”, żeby zakończyć." }
                while (zywo && karta == m.id && Obd.polaczony) {
                    val r = ObdKwp.ramka(m)
                    val teksty = m.parametry.map { p -> if (r == null) "–" else p.tekst(r) }
                    glowny.post { ustawWartosci(teksty) }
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

    // ---------- Grupa VW / Hyundai: moduły UDS (tylko odczyt) ----------

    private fun pokazInformacje(id: String) {
        zawartosc.addView(tekstWiersz(
            if (id == "adresy") "Adresy modułów Grupy VW (tylko informacja, ogólna lista). Starsze auta VW (KWP1281) nie działają z ELM327; dla nich zostaje ogólny OBD-II."
            else "Hyundai ix35: informacje o aucie i diagnostyce.", 15f, "#8A8F98"))
        zawartosc.addView(wierszTabeli(if (id == "adresy") "Adres" else "Opis", if (id == "adresy") "Moduł" else "Wartość", 0, true, true).first)
        val lista = if (id == "adresy") ObdCan.ADRESY_VAG else ObdCan.INFO_IX35
        for ((i, p) in lista.withIndex()) zawartosc.addView(wierszTabeli(p.first, p.second, i + 1, false, true).first)
    }

    private fun pokazModulCan(m: ObdCan.Modul) {
        val hy = profil == ObdProfil.HYUNDAI
        val rz = LinearLayout(this)
        rz.orientation = LinearLayout.HORIZONTAL
        rz.isBaselineAligned = false
        rz.addView(przycisk("Odczytaj (tylko odczyt)", kompakt = true) { odczytCan(m, hy) }, polowa())
        if (hy) rz.addView(przycisk("Skanuj bloki", kompakt = true) { if (skan) skan = false else skanujCan(m) }, polowa())
        zawartosc.addView(rz)
        val pole = android.widget.EditText(this)
        pole.hint = if (hy) "2101 albo F187" else "F187"
        pole.setTextColor(Color.WHITE)
        pole.setHintTextColor(Color.parseColor("#6E7480"))
        pole.setText(if (hy) "2101" else "F187")
        pole.filters = arrayOf(android.text.InputFilter.AllCaps(), android.text.InputFilter.LengthFilter(4))
        val rz2 = LinearLayout(this)
        rz2.orientation = LinearLayout.HORIZONTAL
        rz2.gravity = Gravity.CENTER_VERTICAL
        rz2.addView(pole, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        rz2.addView(przycisk("Czytaj", kompakt = true) { recznyCan(m, hy, pole.text.toString()) }, polowa())
        zawartosc.addView(rz2)
        val o = tekstWiersz(
            if (Obd.polaczony) "Moduł " + m.nazwa + " (CAN 0x" + m.hex(m.zapytanie) + " → 0x" + m.hex(m.odpowiedz) + "). Włącz zapłon. Tylko odczyt."
            else "Najpierw połącz z adapterem, potem kliknij „Odczytaj”.", 15f, "#8A8F98")
        opisModulu = o
        zawartosc.addView(o)
        val w = LinearLayout(this)
        w.orientation = LinearLayout.VERTICAL
        wynikCan = w
        zawartosc.addView(w)
    }

    private fun pokazWierszeCan(wiersze: List<Pair<String, String>>) {
        val w = wynikCan ?: return
        w.removeAllViews()
        w.addView(wierszTabeli("Parametr", "Wartość", 0, true, true).first)
        for ((i, p) in wiersze.withIndex()) w.addView(wierszTabeli(p.first, p.second, i + 1, false, true).first)
    }

    private fun sesjaCan(m: ObdCan.Modul, hy: Boolean, praca: () -> List<Pair<String, String>>) {
        if (!Obd.polaczony) { opisModulu?.text = "Połącz się z adapterem."; return }
        opisModulu?.text = "Czytam…"
        Thread {
            Thread.sleep(800)
            var wiersze: List<Pair<String, String>> = emptyList()
            var komunikat: String
            try {
                ObdCan.przygotuj(hy)
                ObdCan.start(m)
                wiersze = praca()
                komunikat = "Odczytano."
            } catch (e: Exception) {
                komunikat = "Błąd komunikacji z modułem."
            } finally {
                ObdCan.koniec()
            }
            glowny.post {
                opisModulu?.text = komunikat
                pokazWierszeCan(wiersze)
            }
        }.start()
    }

    private fun odczytCan(m: ObdCan.Modul, hy: Boolean) {
        val app = applicationContext
        sesjaCan(m, hy) { ObdCan.odczyt(m, hy, app) }
    }

    private fun recznyCan(m: ObdCan.Modul, hy: Boolean, tekst: String) {
        sesjaCan(m, hy) { ObdCan.reczne(tekst) }
    }

    private fun skanujCan(m: ObdCan.Modul) {
        if (!Obd.polaczony) { opisModulu?.text = "Połącz się z adapterem."; return }
        skan = true
        val plik = java.io.File(katalogLogow(), "hyundai_" + m.id + "_" + znacznikCzasu() + ".txt")
        opisModulu?.text = "Skanuję bloki… dotknij „Skanuj bloki”, żeby przerwać."
        Thread {
            Thread.sleep(800)
            var komunikat: String
            try {
                ObdCan.przygotuj(true)
                ObdCan.start(m)
                val n = ObdCan.skanuj(plik, { i, razem -> if (i % 10 == 0) glowny.post { opisModulu?.text = "Skanuję: $i z $razem…" } }, { !skan || !Obd.polaczony })
                komunikat = "Skan zakończony: odpowiedziało $n bloków. Plik: " + plik.name + " (Serwis → Logi, udostępnij)."
            } catch (e: Exception) {
                komunikat = "Błąd komunikacji z modułem."
            } finally {
                ObdCan.koniec()
                skan = false
            }
            glowny.post { opisModulu?.text = komunikat }
        }.start()
    }

    private fun przyciskiBledow(): View {
        val odczyt = przycisk("Odczytaj błędy") { odczytajBledy() }.also { it.layoutParams = polowa() }
        if (!profil.kasowanie) return polowaSama(odczyt)
        return rzad(odczyt, przycisk("Skasuj błędy…") { potwierdzKasowanie() }.also { it.layoutParams = polowa() })
    }

    private fun odczytajBledy() {
        odswiezaj = false
        val wyn = tekstWiersz("Czytam…")
        zawartosc.removeAllViews()
        zawartosc.addView(przyciskiBledow())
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
