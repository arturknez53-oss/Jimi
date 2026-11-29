package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Plansza warcabow: rysowanie i dotyk. © Artur Knez */
class WarcabyView(c: Context) : View(c) {
    var gra = WGra()
    var graczKolor = Warcaby.BIALY
    var wlaczone = true                       // false gdy mysli komputer
    var naRuch: (WRuch) -> Unit = {}
    var naKomunikat: (String) -> Unit = {}

    private var wybrany = -1
    private var prefiks = ArrayList<Int>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var bok = 0f
    private var x0 = 0f
    private var y0 = 0f

    fun reset() { wybrany = -1; prefiks.clear(); invalidate() }

    private fun idx(i: Int) = if (graczKolor == Warcaby.BIALY) i else 99 - i

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    private fun kandydaci(): List<WRuch> {
        val l = gra.legalne().filter { it.sciezka.size > prefiks.size }
        return l.filter { r -> prefiks.indices.all { r.sciezka[it] == prefiks[it] } }
    }

    override fun onDraw(cv: Canvas) {
        bok = Math.min(width, height) / 10f
        x0 = 0f; y0 = 0f
        for (i in 0 until 100) {
            val poz = idx(i)
            val r = poz / 10; val k = poz % 10
            val ciemne = (i / 10 + i % 10) % 2 == 1
            p.style = Paint.Style.FILL
            p.color = if (ciemne) Color.rgb(125, 82, 52) else Color.rgb(238, 217, 181)
            cv.drawRect(k * bok, r * bok, (k + 1) * bok, (r + 1) * bok, p)
        }
        // ostatni ruch
        gra.ostatni?.let { o ->
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 14; p.color = Color.rgb(200, 170, 60)
            for (s in intArrayOf(o.sciezka.first(), o.sciezka.last())) { val (r, k) = rk(s); cv.drawRect(k * bok + 3, r * bok + 3, (k + 1) * bok - 3, (r + 1) * bok - 3, p) }
        }
        // bierki z obowiazkowym biciem
        val leg = if (gra.tura == graczKolor && gra.wynik == null) gra.legalne() else emptyList()
        if (leg.isNotEmpty() && leg[0].zbite.isNotEmpty() && wybrany < 0) {
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 14; p.color = Color.rgb(230, 70, 60)
            for (s in leg.map { it.sciezka[0] }.distinct()) { val (r, k) = rk(s); cv.drawRect(k * bok + 3, r * bok + 3, (k + 1) * bok - 3, (r + 1) * bok - 3, p) }
        }
        // zaznaczenie
        if (wybrany >= 0) {
            val (r, k) = rk(if (prefiks.isNotEmpty()) prefiks.last() else wybrany)
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 10; p.color = Color.rgb(240, 200, 60)
            cv.drawRect(k * bok + 3, r * bok + 3, (k + 1) * bok - 3, (r + 1) * bok - 3, p)
            for (m in kandydaci()) {
                val (rr, kk) = rk(m.sciezka[prefiks.size])
                p.style = Paint.Style.FILL; p.color = Color.rgb(80, 200, 110)
                cv.drawCircle((kk + 0.5f) * bok, (rr + 0.5f) * bok, bok / 6, p)
            }
        }
        // bierki
        for (i in 0 until 100) {
            val b = gra.plansza[i]
            if (b == 0) continue
            val (r, k) = rk(i)
            val cx = (k + 0.5f) * bok; val cy = (r + 0.5f) * bok; val rad = bok * 0.40f
            p.style = Paint.Style.FILL
            p.color = if (b > 0) Color.rgb(246, 242, 230) else Color.rgb(38, 34, 34)
            cv.drawCircle(cx, cy, rad, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 24
            p.color = if (b > 0) Color.rgb(20, 20, 20) else Color.rgb(190, 190, 190)
            cv.drawCircle(cx, cy, rad, p)
            p.color = if (b > 0) Color.rgb(150, 140, 120) else Color.rgb(90, 90, 90)
            cv.drawCircle(cx, cy, rad * 0.72f, p)
            if (Math.abs(b) == 2) {
                p.style = Paint.Style.FILL; p.color = Color.rgb(235, 190, 50)
                cv.drawCircle(cx, cy, rad * 0.5f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = bok / 20; p.color = Color.rgb(215, 170, 30)
                cv.drawCircle(cx, cy, rad * 0.5f, p)
            }
        }
    }

    /** (wiersz, kolumna) na ekranie dla indeksu planszy. */
    private fun rk(i: Int): Pair<Int, Int> { val q = idx(i); return Pair(q / 10, q % 10) }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        if (!wlaczone || gra.wynik != null || gra.tura != graczKolor) return true
        val k = (e.x / bok).toInt().coerceIn(0, 9)
        val r = (e.y / bok).toInt().coerceIn(0, 9)
        val i = idx(r * 10 + k)
        val leg = gra.legalne()
        if (wybrany < 0) {
            if (leg.any { it.sciezka[0] == i }) { wybrany = i; prefiks.clear(); prefiks.add(i) }
            else naKomunikat(if (gra.plansza[i] * graczKolor > 0) (if (leg.firstOrNull()?.zbite?.isNotEmpty() == true) "Bicie obowiązkowe – inną bierką." else "Ta bierka nie ma ruchu.") else "Wybierz swoją bierkę.")
            invalidate(); return true
        }
        val kand = kandydaci()
        val koncowe = kand.filter { it.sciezka.last() == i }
        if (koncowe.size == 1) { val m = koncowe[0]; reset(); naRuch(m); return true }
        val dalej = kand.filter { it.sciezka[prefiks.size] == i }
        if (dalej.isNotEmpty()) {
            prefiks.add(i)
            val gotowy = dalej.firstOrNull { it.sciezka.size == prefiks.size }
            if (gotowy != null) { reset(); naRuch(gotowy); return true }
            naKomunikat("Kontynuuj bicie.")
        } else if (leg.any { it.sciezka[0] == i }) { wybrany = i; prefiks.clear(); prefiks.add(i) }
        else reset()
        invalidate()
        return true
    }
}
