package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Lista modułów z rejestru: dotknięcie otwiera ekran modułu albo pokazuje jego polecenia głosowe. */
class ProgramyActivity : Activity() {

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val przewijanie = ScrollView(this)
        przewijanie.setBackgroundColor(Color.parseColor("#121418"))
        przewijanie.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        przewijanie.addView(kol)

        val wroc = TextView(this)
        wroc.text = "←  Wróć"
        wroc.textSize = 17f
        wroc.setTypeface(null, Typeface.BOLD)
        wroc.setTextColor(Color.WHITE)
        wroc.setPadding(dp(14), dp(9), dp(14), dp(9))
        val tloW = android.graphics.drawable.GradientDrawable()
        tloW.setColor(Color.parseColor("#2A6FA8"))
        tloW.cornerRadius = dp(12).toFloat()
        wroc.background = tloW
        wroc.setOnClickListener { finish() }
        kol.addView(wroc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val t = TextView(this)
        t.text = "Programy"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(8), 0, dp(12))
        kol.addView(t)

        val komendy = Button(this)
        komendy.text = "📖  Wszystkie komendy głosowe"
        komendy.textSize = 22f
        komendy.isAllCaps = false
        komendy.minHeight = dp(72)
        komendy.minimumHeight = dp(72)
        komendy.setOnClickListener { startActivity(android.content.Intent(this, KomendyActivity::class.java)) }
        val lpk = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpk.topMargin = dp(8)
        kol.addView(komendy, lpk)

        if (Moduly.wszystkie.any { it.grupa == "Gry" }) {
            val g = Button(this)
            g.text = "🎮  Gry"
            g.textSize = 22f
            g.isAllCaps = false
            g.minHeight = dp(72)
            g.minimumHeight = dp(72)
            g.setOnClickListener { startActivity(android.content.Intent(this, GryActivity::class.java)) }
            val lpg = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpg.topMargin = dp(8)
            kol.addView(g, lpg)
        }

        for (m in Moduly.wszystkie.filter { it.grupa.isEmpty() && it.naLiscieProgramow }) {
            val b = Button(this)
            b.text = m.ikona + "  " + m.nazwa
            b.textSize = 22f
            b.isAllCaps = false
            b.minHeight = dp(72)
            b.minimumHeight = dp(72)
            b.setOnClickListener { m.otworz(this) }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(8)
            kol.addView(b, lp)
        }

        val stopka = TextView(this)
        stopka.text = Wersja.napis(this)
        stopka.textSize = 12f
        stopka.setTextColor(Color.parseColor("#8A8F98"))
        stopka.setPadding(0, dp(16), 0, 0)
        kol.addView(stopka)

        setContentView(przewijanie)
    }
}
