package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Szachy z komputerem (3 poziomy), port z CM5-Jimi. © Artur Knez */
class SzachyActivity : Activity() {
    private lateinit var widok: SzachyView
    private lateinit var status: TextView
    private lateinit var zapisTxt: TextView
    private lateinit var stat: TextView
    private lateinit var bPoziom: TextView
    private lateinit var bKolor: TextView
    private var poziom = "średni"
    private var generacja = 0
    private val prefs get() = getSharedPreferences("szachy", Context.MODE_PRIVATE)

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun kafel(t: String, f: () -> Unit): TextView {
        val b = TextView(this)
        b.text = t
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
        b.setTypeface(null, Typeface.BOLD)
        b.setTextColor(Color.WHITE)
        b.gravity = android.view.Gravity.CENTER
        b.maxLines = 1
        b.setPadding(dp(2), 0, dp(2), 0)
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 18, 1, TypedValue.COMPLEX_UNIT_DIP)
        val g = GradientDrawable(); g.setColor(Color.parseColor("#2E2F33")); g.setStroke(dp(1), Color.parseColor("#4B4D53")); g.cornerRadius = dp(6).toFloat()
        b.background = g
        b.setOnClickListener { f() }
        return b
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        poziom = prefs.getString("poziom", "średni") ?: "średni"
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setBackgroundColor(Color.parseColor("#121418"))
        kol.fitsSystemWindows = true
        kol.setPadding(dp(6), dp(6), dp(6), dp(6))
        kol.addView(przyciskWroc(this, true))

        widok = SzachyView(this)
        widok.graczKolor = if (prefs.getInt("kolor", 1) == 1) Sz.BIALE else Sz.CZARNE
        widok.obrocona = widok.graczKolor == Sz.CZARNE
        prefs.getString("gra", null)?.let { widok.gra.zTekstu(it) }
        widok.naRuch = { m -> ruchGracza(m) }
        widok.naKomunikat = { status.text = it }
        widok.wybierzPromocje = { l, f -> promocja(l, f) }
        kol.addView(widok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })

        status = TextView(this)
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f); status.setTextColor(Color.WHITE); status.setTypeface(null, Typeface.BOLD)
        status.setPadding(0, dp(6), 0, dp(2))
        kol.addView(status)
        zapisTxt = TextView(this)
        zapisTxt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f); zapisTxt.setTextColor(Color.parseColor("#C8CCD4"))
        zapisTxt.maxLines = 3
        kol.addView(zapisTxt)

        val rz = LinearLayout(this); rz.orientation = LinearLayout.HORIZONTAL; rz.isBaselineAligned = false
        fun dodaj(v: TextView) { val lp = LinearLayout.LayoutParams(0, dp(44), 1f); lp.rightMargin = dp(5); lp.topMargin = dp(6); rz.addView(v, lp) }
        dodaj(kafel("Nowa") { nowa() })
        dodaj(kafel("Cofnij") { cofnij() })
        dodaj(kafel("Podpowiedź") { podpowiedz() })
        dodaj(kafel("Obróć") { widok.obrocona = !widok.obrocona; widok.invalidate() })
        kol.addView(rz)
        val rz2 = LinearLayout(this); rz2.orientation = LinearLayout.HORIZONTAL; rz2.isBaselineAligned = false
        bPoziom = kafel("") { poziom = when (poziom) { "łatwy" -> "średni"; "średni" -> "trudny"; else -> "łatwy" }; prefs.edit().putString("poziom", poziom).apply(); odswiez() }
        bKolor = kafel("") { widok.graczKolor = -widok.graczKolor; prefs.edit().putInt("kolor", if (widok.graczKolor == Sz.BIALE) 1 else 0).apply(); widok.obrocona = widok.graczKolor == Sz.CZARNE; nowa() }
        for (v in listOf(bPoziom, bKolor)) { val lp = LinearLayout.LayoutParams(0, dp(44), 1f); lp.rightMargin = dp(5); lp.topMargin = dp(6); rz2.addView(v, lp) }
        kol.addView(rz2)
        stat = TextView(this)
        stat.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f); stat.setTextColor(Color.parseColor("#8A8F98")); stat.setPadding(0, dp(6), 0, 0)
        kol.addView(stat)
        val copy = TextView(this); copy.text = "© Artur Knez"; copy.setTextColor(Color.parseColor("#8A8F98")); copy.textSize = 11f
        kol.addView(copy)
        setContentView(kol)
        odswiez()
        nastepny()
    }

    override fun onPause() { prefs.edit().putString("gra", widok.gra.doTekstu()).apply(); super.onPause() }
    override fun onDestroy() { generacja++; super.onDestroy() }

    private fun odswiez() {
        bPoziom.text = "Poziom: " + poziom
        bKolor.text = if (widok.graczKolor == Sz.BIALE) "Gram białymi" else "Gram czarnymi"
        stat.text = "Wygrane: " + prefs.getInt("w", 0) + "   Przegrane: " + prefs.getInt("p", 0) + "   Remisy: " + prefs.getInt("r", 0)
        zapisTxt.text = widok.gra.zapisNumerowany()
        widok.invalidate()
    }

    private fun nowa() {
        generacja++
        widok.gra.nowa(); widok.reset(); widok.podpowiedz = -1; widok.wlaczone = true
        status.text = "Nowa gra."
        odswiez(); nastepny()
    }

    private fun cofnij() {
        generacja++
        val g = widok.gra
        var n = g.cofnij(1)
        while (n > 0 && g.tura != widok.graczKolor && g.cofnij(1) > 0) { }
        widok.reset(); widok.podpowiedz = -1; widok.wlaczone = true
        status.text = if (n > 0) "Cofnięto ruch." else "Nie ma czego cofać."
        odswiez(); nastepny()
    }

    private fun promocja(l: List<Int>, f: (Int) -> Unit) {
        val nazwy = arrayOf("Hetman", "Wieża", "Goniec", "Skoczek")
        val kody = intArrayOf(Sz.Q, Sz.R, Sz.B, Sz.N)
        AlertDialog.Builder(this).setTitle("Promocja – wybierz figurę")
            .setItems(nazwy) { _, i -> f(l.first { Sz.mp(it) == kody[i] }) }
            .setOnCancelListener { f(l.first { Sz.mp(it) == Sz.Q }) }.show()
    }

    private fun ruchGracza(m: Int) {
        widok.gra.zagraj(m); widok.podpowiedz = -1
        odswiez(); nastepny()
    }

    private fun koniec() {
        val g = widok.gra
        val ja = if (widok.graczKolor == Sz.BIALE) "biale" else "czarne"
        val k = when (g.wynik) { "remis" -> "r"; ja -> "w"; else -> "p" }
        if (!zliczone) { prefs.edit().putInt(k, prefs.getInt(k, 0) + 1).apply(); zliczone = true }
        status.text = (if (g.wynik == "remis") "Remis. " else if (g.wynik == ja) "Wygrałeś! " else "Przegrałeś. ") + g.powod
        widok.wlaczone = false
        odswiez()
    }
    private var zliczone = false

    private fun nastepny() {
        val g = widok.gra
        if (g.wynik != null) { koniec(); return }
        zliczone = false
        if (g.tura == widok.graczKolor) {
            widok.wlaczone = true
            status.text = "Twój ruch (" + (if (g.tura == 1) "białe" else "czarne") + ")." + (if (Sz.wSzachu(g.poz)) " Szach!" else "")
            return
        }
        widok.wlaczone = false
        status.text = "Komputer myśli…"
        val gen = ++generacja
        val poz = g.poz; val poz0 = poziom; val hist = g.kluczePozycji()
        Thread {
            val m = Sz.najlepszy(poz, poz0, { gen != generacja }, hist)
            runOnUiThread {
                if (gen != generacja || isFinishing) return@runOnUiThread
                if (m >= 0) { g.zagraj(m) }
                odswiez(); nastepny()
            }
        }.also { it.priority = Thread.MIN_PRIORITY }.start()
    }

    private fun podpowiedz() {
        val g = widok.gra
        if (g.wynik != null || g.tura != widok.graczKolor) return
        status.text = "Szukam podpowiedzi…"
        val poz = g.poz; val hist = g.kluczePozycji(); val gen = generacja
        Thread {
            val m = Sz.najlepszy(poz, "średni", { gen != generacja }, hist)
            runOnUiThread {
                if (gen != generacja || isFinishing) return@runOnUiThread
                if (m >= 0) { widok.podpowiedz = m; status.text = "Podpowiedź: " + Sz.zapisRuchu(poz, m, Sz.legalne(poz)); widok.invalidate() }
            }
        }.start()
    }
}
