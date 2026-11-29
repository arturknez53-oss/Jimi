package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Poziome słupki z podpisami (jak wykres w Statystykach CM5). © Artur Knez */
class WykresSlupkowy(c: Context) : View(c) {
    class Slupek(val etykieta: String, val wartosc: Double, val opis: String, val kolor: Int)

    private var tytul = ""
    private var slupki: List<Slupek> = emptyList()
    private val d = c.resources.displayMetrics.density
    private val pTytul = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 16f * d; typeface = Typeface.DEFAULT_BOLD }
    private val pTekst = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DDDDDD"); textSize = 14f * d }
    private val pSlupek = Paint(Paint.ANTI_ALIAS_FLAG)

    fun ustaw(t: String, s: List<Slupek>) {
        tytul = t; slupki = s
        requestLayout(); invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val wys = ((44 + 34 * slupki.size) * d).toInt().coerceAtLeast((80 * d).toInt())
        setMeasuredDimension(MeasureSpec.getSize(w), wys)
    }

    override fun onDraw(c: Canvas) {
        c.drawText(tytul, 6f * d, 22f * d, pTytul)
        val maks = (slupki.maxOfOrNull { Math.abs(it.wartosc) } ?: 1.0).coerceAtLeast(0.0001)
        val lewy = 80f * d
        val prawy = width - 90f * d
        var y = 40f * d
        for (s in slupki) {
            c.drawText(s.etykieta, 6f * d, y + 20f * d, pTekst)
            pSlupek.color = s.kolor
            val dl = ((Math.abs(s.wartosc) / maks) * (prawy - lewy)).toFloat().coerceAtLeast(2f * d)
            c.drawRoundRect(lewy, y, lewy + dl, y + 26f * d, 4f * d, 4f * d, pSlupek)
            c.drawText(s.opis, lewy + dl + 6f * d, y + 20f * d, pTekst)
            y += 34f * d
        }
    }
}
