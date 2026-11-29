package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Wszystkie komendy głosowe w podziale na programy: wbudowane oraz z rejestru modułów. */
class KomendyActivity : Activity() {

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    /** Funkcje wbudowane (poza rejestrem modułów): czuwanie, aplikacje i zegar, notatki, pytania do AI. */
    private val wbudowane: List<Triple<String, String, List<String>>> = listOf(
        Triple("👂", "Czuwanie na hasło „Jimi”", listOf(
            "Jimi (budzi Jimiego, odpowiada „Słucham.”)",
            "Jimi, i od razu polecenie, np. „Jimi, ustaw minutnik na 5 minut”",
            "śpij / idź spać / dobranoc / do widzenia (usypia Jimiego)",
            "po 3,5 minuty ciszy Jimi zasypia sam"
        )),
        Triple("📱", "Aplikacje i zegar", listOf(
            "uruchom / otwórz [nazwa aplikacji]",
            "ustaw minutnik na 10 minut",
            "ustaw budzik na 7:30",
            "wyszukaj [fraza] w internecie",
            "otwórz stronę [adres] (po potwierdzeniu w aplikacji)"
        )),
        Triple("📝", "Notatki i przypomnienia", listOf(
            "zapamiętaj, że [treść]",
            "zapomnij [fraza]",
            "co zapamiętałeś / pokaż notatki",
            "przypomnij mi jutro o 8:30, żeby [treść]",
            "jakie mam przypomnienia",
            "anuluj przypomnienie [fraza]"
        )),
        Triple("💬", "Pytania do AI", listOf(
            "każde inne pytanie lub prośba swobodną mową, np. pogoda, ciśnienie, fakty, tłumaczenia dłuższych tekstów",
            "AI korzysta z wyszukiwania, a notatki mogą być doklejane (ustawienie w ⚙)"
        ))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val przewijanie = ScrollView(this)
        przewijanie.setBackgroundColor(Color.parseColor("#121418"))
        przewijanie.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        przewijanie.addView(kol)

        kol.addView(przyciskWroc(this))
        val t = TextView(this)
        t.text = "Komendy głosowe"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(8), 0, dp(4))
        kol.addView(t)

        val opis = TextView(this)
        opis.text = "Mów swobodnie, to są przykłady. Polecenia z programów działają w telefonie bez AI."
        opis.textSize = 14f
        opis.setTextColor(Color.parseColor("#8A8F98"))
        opis.setPadding(0, 0, 0, dp(8))
        kol.addView(opis)

        for ((ikona, nazwa, lista) in wbudowane) sekcja(kol, ikona, nazwa, lista)
        for (m in Moduly.wszystkie) sekcja(kol, m.ikona, m.nazwa, m.przyklady)

        setContentView(przewijanie)
    }

    private fun sekcja(kol: LinearLayout, ikona: String, nazwa: String, lista: List<String>) {
        val h = TextView(this)
        h.text = "$ikona  $nazwa"
        h.textSize = 20f
        h.setTypeface(null, Typeface.BOLD)
        h.setTextColor(Color.parseColor("#4FC3F7"))
        h.setPadding(0, dp(18), 0, dp(4))
        kol.addView(h)
        for (k in lista) {
            val w = TextView(this)
            w.text = "•  $k"
            w.textSize = 17f
            w.setTextColor(Color.WHITE)
            w.setPadding(dp(4), dp(3), 0, dp(3))
            w.setTextIsSelectable(true)
            kol.addView(w)
        }
    }
}

/** Mały niebieski kafel „← Wróć” (jak w Programach): zamyka ekran. */
fun przyciskWroc(a: android.app.Activity, maly: Boolean = false): android.widget.TextView {
    val d = a.resources.displayMetrics.density
    val w = android.widget.TextView(a)
    w.text = "←  Wróć"
    w.textSize = if (maly) 14f else 17f
    w.setTypeface(null, android.graphics.Typeface.BOLD)
    w.setTextColor(android.graphics.Color.WHITE)
    if (maly) w.setPadding((10 * d).toInt(), (5 * d).toInt(), (10 * d).toInt(), (5 * d).toInt())
    else w.setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
    val tlo = android.graphics.drawable.GradientDrawable()
    tlo.setColor(android.graphics.Color.parseColor("#2A6FA8"))
    tlo.cornerRadius = 12 * d
    w.background = tlo
    w.setOnClickListener { a.finish() }
    w.layoutParams = android.widget.LinearLayout.LayoutParams(
        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
    return w
}
