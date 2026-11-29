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

/** Pasjans Klondike (port z CM5-Jimi). © Artur Knez */
class PasjansActivity : Activity() {
    private lateinit var widok: PasjansView
    private lateinit var status: TextView
    private lateinit var info: TextView
    private lateinit var bDobor: TextView
    private val prefs get() = getSharedPreferences("pasjans", Context.MODE_PRIVATE)
    private var policzone = false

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
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setBackgroundColor(Color.parseColor("#121418"))
        kol.fitsSystemWindows = true
        kol.setPadding(dp(6), dp(6), dp(6), dp(6))
        kol.addView(przyciskWroc(this, true))

        widok = PasjansView(this)
        val zapis = prefs.getString("gra", null)
        if (zapis != null) widok.gra.zJson(zapis)
        widok.naZmiana = { t -> if (t.isNotEmpty()) status.text = t; odswiez() }
        kol.addView(widok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).also { it.topMargin = dp(6) })

        status = TextView(this)
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f); status.setTextColor(Color.WHITE); status.setTypeface(null, Typeface.BOLD)
        status.setPadding(0, dp(6), 0, dp(2))
        kol.addView(status)
        info = TextView(this)
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f); info.setTextColor(Color.parseColor("#8A8F98"))
        kol.addView(info)

        val rz = LinearLayout(this); rz.orientation = LinearLayout.HORIZONTAL; rz.isBaselineAligned = false
        fun dodaj(v: TextView) { val lp = LinearLayout.LayoutParams(0, dp(44), 1f); lp.rightMargin = dp(5); lp.topMargin = dp(6); rz.addView(v, lp) }
        dodaj(kafel("Nowe") { nowe() })
        dodaj(kafel("Cofnij") { if (widok.gra.cofnij()) { widok.czysc(); status.text = "Cofnięto." } else status.text = "Nie ma czego cofać."; odswiez() })
        dodaj(kafel("Podpowiedź") { podpowiedz() })
        dodaj(kafel("Na bazy") { val n = widok.gra.autoNaBazy(); widok.czysc(); status.text = if (n > 0) "Na bazy: $n." else "Nic nie idzie na bazy."; if (widok.gra.wygrana()) status.text = "Wygrałeś! Wszystkie bazy pełne."; odswiez() })
        bDobor = kafel("") { widok.gra.dobor = if (widok.gra.dobor == 1) 3 else 1; status.text = "Dobieranie: " + widok.gra.dobor + " karty/a od następnego dobrania."; odswiez() }
        dodaj(bDobor)
        kol.addView(rz)
        val copy = TextView(this); copy.text = "© Artur Knez"; copy.setTextColor(Color.parseColor("#8A8F98")); copy.textSize = 11f
        kol.addView(copy)
        setContentView(kol)
        status.text = "Twój ruch."
        odswiez()
    }

    override fun onPause() { prefs.edit().putString("gra", widok.gra.doJson()).apply(); super.onPause() }

    private fun odswiez() {
        bDobor.text = "Dobór " + widok.gra.dobor
        info.text = "Ruchy: " + widok.gra.ruchy + "   Rozdanie nr " + widok.gra.seed + "   Wygrane: " + prefs.getInt("w", 0) + "  Porzucone: " + prefs.getInt("p", 0)
        if (widok.gra.wygrana() && !policzone) { policzone = true; prefs.edit().putInt("w", prefs.getInt("w", 0) + 1).apply() }
        widok.invalidate()
    }

    private fun nowe() {
        if (widok.gra.ruchy > 0 && !widok.gra.wygrana()) prefs.edit().putInt("p", prefs.getInt("p", 0) + 1).apply()
        val d = widok.gra.dobor
        widok.gra = Pasjans(0L, d); policzone = false
        widok.czysc(); status.text = "Nowe rozdanie."; odswiez()
    }

    private fun opis(r: PRuch): String {
        val g = widok.gra
        return when (r.t) {
            "dobierz" -> "dobierz kartę z talii"
            "odrz_kol" -> Pasjans.nazwa(g.odrzucone.last()) + " na kolumnę " + (r.a + 1)
            "odrz_baza" -> Pasjans.nazwa(g.odrzucone.last()) + " na bazę"
            "kol_baza" -> Pasjans.nazwa(g.kolumny[r.a].last()) + " na bazę"
            "kol_kol" -> Pasjans.nazwa(g.kolumny[r.a][g.kolumny[r.a].size - r.b]) + ": kolumna " + (r.a + 1) + " → " + (r.c + 1)
            else -> "z bazy na kolumnę " + (r.b + 1)
        }
    }

    private fun podpowiedz() {
        val r = widok.gra.podpowiedz()
        if (r == null) { status.text = "Brak ruchów."; return }
        status.text = "Podpowiedź: " + opis(r)
        when (r.t) {
            "odrz_kol", "odrz_baza" -> widok.ustawZrodlo("odrz")
            "kol_baza" -> widok.ustawZrodlo("kol", r.a, 1)
            "kol_kol" -> widok.ustawZrodlo("kol", r.a, r.b)
            else -> widok.czysc()
        }
    }
}
