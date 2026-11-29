package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Warcaby polskie 10x10 z komputerem (3 poziomy). © Artur Knez */
class WarcabyActivity : Activity() {
    private lateinit var widok: WarcabyView
    private lateinit var status: TextView
    private lateinit var stat: TextView
    private lateinit var bPoziom: TextView
    private lateinit var bKolor: TextView
    private var poziom = "średni"
    private var mysli = false
    private var przerwij = false
    private var generacja = 0

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private val prefs get() = getSharedPreferences("warcaby", Context.MODE_PRIVATE)

    private fun kafel(t: String, f: () -> Unit): TextView {
        val b = TextView(this)
        b.text = t
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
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
        kol.setPadding(dp(8), dp(6), dp(8), dp(8))
        kol.addView(przyciskWroc(this, true))

        widok = WarcabyView(this)
        widok.graczKolor = if (prefs.getInt("kolor", 1) == 1) Warcaby.BIALY else Warcaby.CZARNY
        widok.naRuch = { r -> ruchGracza(r) }
        widok.naKomunikat = { status.text = it }
        kol.addView(widok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6) })

        status = TextView(this)
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f); status.setTextColor(Color.WHITE); status.setTypeface(null, Typeface.BOLD)
        status.setPadding(0, dp(8), 0, dp(4))
        kol.addView(status)

        val rz = LinearLayout(this); rz.orientation = LinearLayout.HORIZONTAL; rz.isBaselineAligned = false
        fun dodaj(v: TextView) { val lp = LinearLayout.LayoutParams(0, dp(46), 1f); lp.rightMargin = dp(6); rz.addView(v, lp) }
        dodaj(kafel("Nowa gra") { nowa() })
        dodaj(kafel("Cofnij") { cofnij() })
        bPoziom = kafel("") { zmienPoziom() }; dodaj(bPoziom)
        bKolor = kafel("") { zmienKolor() }; dodaj(bKolor)
        kol.addView(rz)

        stat = TextView(this)
        stat.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); stat.setTextColor(Color.parseColor("#8A8F98"))
        stat.setPadding(0, dp(8), 0, 0)
        kol.addView(stat)
        val copy = TextView(this); copy.text = "© Artur Knez"; copy.setTextColor(Color.parseColor("#8A8F98")); copy.textSize = 12f
        kol.addView(copy)
        setContentView(kol)
        odswiez()
        nastepny()
    }

    override fun onDestroy() { przerwij = true; generacja++; super.onDestroy() }

    private fun odswiez() {
        bPoziom.text = poziom.replaceFirstChar { it.uppercase() }
        bKolor.text = if (widok.graczKolor == Warcaby.BIALY) "Białe" else "Czarne"
        stat.text = "Wygrane: " + prefs.getInt("w", 0) + "   Przegrane: " + prefs.getInt("p", 0) + "   Remisy: " + prefs.getInt("r", 0)
        widok.invalidate()
    }

    private fun nowa() {
        generacja++
        widok.gra = WGra(); widok.reset(); mysli = false; widok.wlaczone = true
        status.text = "Nowa gra."
        nastepny()
    }

    private fun zmienPoziom() {
        poziom = when (poziom) { "łatwy" -> "średni"; "średni" -> "trudny"; else -> "łatwy" }
        prefs.edit().putString("poziom", poziom).apply(); odswiez()
    }

    private fun zmienKolor() {
        widok.graczKolor = -widok.graczKolor
        prefs.edit().putInt("kolor", if (widok.graczKolor == Warcaby.BIALY) 1 else 0).apply()
        nowa(); odswiez()
    }

    private fun cofnij() {
        generacja++; mysli = false; widok.wlaczone = true
        val g = widok.gra
        // cofa do tury gracza
        var n = g.cofnij(1)
        while (n > 0 && g.tura != widok.graczKolor && g.cofnij(1) > 0) { }
        widok.reset(); status.text = if (n > 0) "Cofnięto ruch." else "Nie ma czego cofać."
        widok.invalidate()
    }

    private fun ruchGracza(r: WRuch) {
        widok.gra.zagraj(r)
        widok.invalidate()
        nastepny()
    }

    private fun koniec() {
        val g = widok.gra
        val ja = if (widok.graczKolor == Warcaby.BIALY) "biale" else "czarne"
        val klucz = when (g.wynik) { "remis" -> "r"; ja -> "w"; else -> "p" }
        prefs.edit().putInt(klucz, prefs.getInt(klucz, 0) + 1).apply()
        status.text = (if (g.wynik == "remis") "Remis. " else if (g.wynik == ja) "Wygrałeś! " else "Przegrałeś. ") + g.powod
        widok.wlaczone = false
        odswiez()
    }

    private fun nastepny() {
        val g = widok.gra
        if (g.wynik != null) { koniec(); return }
        if (g.tura == widok.graczKolor) {
            widok.wlaczone = true
            status.text = "Twój ruch (" + (if (g.tura == 1) "białe" else "czarne") + ")." + (if (g.legalne().firstOrNull()?.zbite?.isNotEmpty() == true) " Bicie obowiązkowe." else "")
            return
        }
        widok.wlaczone = false; mysli = true; przerwij = false
        status.text = "Komputer myśli…"
        val gen = ++generacja
        val kopia = g.plansza.copyOf(); val kto = g.tura; val poz = poziom
        Thread {
            val r = Warcaby.najlepszy(kopia, kto, poz) { gen != generacja }
            runOnUiThread {
                if (gen != generacja || isFinishing) return@runOnUiThread
                mysli = false
                if (r != null) { g.zagraj(r); widok.invalidate() }
                nastepny()
            }
        }.also { it.priority = Thread.MIN_PRIORITY }.start()
    }
}
