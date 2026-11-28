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

        val karty = listOf("czujniki" to "Czujniki", "bledy" to "Błędy", "status" to "Status", "wykres" to "Wykres")
        for (wiersz in karty.chunked(2)) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            for ((id, nazwa) in wiersz) {
                r.addView(przycisk(nazwa) { pokazKarte(id) }, LinearLayout.LayoutParams(0, dp(56), 1f))
            }
            korzen.addView(r)
        }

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
        zawartosc.removeAllViews()
        when (id) {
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
                val s = tekstWiersz("")
                statusTekst = s
                zawartosc.addView(s)
                if (Obd.polaczony) zacznijOdswiezanie() else s.text = "Połącz się z adapterem."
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
                        val s = Obd.status()
                        val nap = Obd.napiecie()
                        val tekst = if (s == null) "Brak odczytu statusu." else
                            "Kontrolka Check Engine: " + (if (s.first) "ZAPALONA" else "zgaszona") + "\n" +
                                "Liczba zapisanych kodów: " + s.second + "\nNapięcie: " + (nap ?: "–") + " V"
                        glowny.post { statusTekst?.text = tekst }
                        Thread.sleep(1500)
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
        super.onPause()
    }
}
