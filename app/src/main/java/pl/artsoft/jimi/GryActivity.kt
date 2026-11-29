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

/** Grupa „Gry” w programach: lista gier (moduły z grupa = "Gry"). © Artur Knez */
class GryActivity : Activity() {
    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Color.parseColor("#121418"))
        sv.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        sv.addView(kol)
        kol.addView(przyciskWroc(this))
        val t = TextView(this)
        t.text = "Gry"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(8), 0, dp(12))
        kol.addView(t)
        for (m in Moduly.wszystkie.filter { it.grupa == "Gry" }) {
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
        setContentView(sv)
    }
}
