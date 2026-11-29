package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** Szachownica: rysowanie (czcionka DejaVu z assets) i dotyk. © Artur Knez */
class SzachyView(c: Context) : View(c) {
    var gra = SzGra()
    var graczKolor = Sz.BIALE
    var obrocona = false
    var wlaczone = true
    var podpowiedz = -1
    var naRuch: (Int) -> Unit = {}
    var naKomunikat: (String) -> Unit = {}
    var wybierzPromocje: (List<Int>, (Int) -> Unit) -> Unit = { l, f -> f(l[0]) }

    private var wybrany = -1
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val font: Typeface = try { Typeface.createFromAsset(c.assets, "DejaVuSans.ttf") } catch (e: Exception) { Typeface.DEFAULT }
    private var bok = 0f

    fun reset() { wybrany = -1; invalidate() }
    private fun ekran(i: Int) = if (obrocona) 63 - i else i
    private fun odwrotnie(i: Int) = if (obrocona) 63 - i else i

    override fun onMeasure(w: Int, h: Int) { val s = MeasureSpec.getSize(w); setMeasuredDimension(s, s) }

    override fun onDraw(cv: Canvas) {
        bok = Math.min(width, height) / 8f
        val ost = if (gra.ruchy.isNotEmpty()) gra.ruchy.last() else -1
        for (i in 0 until 64) {
            val e = ekran(i); val r = e / 8; val k = e % 8
            val ciemne = (i / 8 + i % 8) % 2 == 1
            p.style = Paint.Style.FILL
            p.color = if (ciemne) Color.rgb(181, 136, 99) else Color.rgb(240, 217, 181)
            cv.drawRect(k * bok, r * bok, (k + 1) * bok, (r + 1) * bok, p)
            if (ost >= 0 && (i == Sz.mz(ost) || i == Sz.mn(ost))) { p.color = Color.argb(150, 205, 210, 90); cv.drawRect(k * bok, r * bok, (k + 1) * bok, (r + 1) * bok, p) }
            if (i == wybrany) { p.color = Color.argb(190, 246, 226, 80); cv.drawRect(k * bok, r * bok, (k + 1) * bok, (r + 1) * bok, p) }
        }
        // szach
        if (Sz.wSzachu(gra.poz)) {
            val e = ekran(gra.poz.kr(gra.tura)); p.style = Paint.Style.FILL; p.color = Color.argb(170, 230, 60, 60)
            cv.drawCircle((e % 8 + 0.5f) * bok, (e / 8 + 0.5f) * bok, bok * 0.48f, p)
        }
        // opisy
        p.typeface = Typeface.DEFAULT_BOLD; p.style = Paint.Style.FILL; p.textSize = bok / 5
        for (k in 0 until 8) {
            val i = if (obrocona) 7 - k else k
            p.color = Color.rgb(90, 70, 50)
            cv.drawText("abcdefgh"[i].toString(), k * bok + bok * 0.05f, 8 * bok - bok * 0.06f, p)
            cv.drawText((if (obrocona) k + 1 else 8 - k).toString(), 8 * bok - bok * 0.18f, k * bok + bok * 0.22f, p)
        }
        // podpowiedz
        if (podpowiedz >= 0) {
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 12; p.color = Color.rgb(255, 140, 40)
            for (s in intArrayOf(Sz.mz(podpowiedz), Sz.mn(podpowiedz))) { val e = ekran(s); cv.drawRect((e % 8) * bok + 3, (e / 8) * bok + 3, (e % 8 + 1) * bok - 3, (e / 8 + 1) * bok - 3, p) }
        }
        // bierki
        p.typeface = font; p.textAlign = Paint.Align.CENTER; p.textSize = bok * 0.78f
        for (i in 0 until 64) {
            val b = gra.poz.pl[i]; if (b == 0) continue
            val e = ekran(i)
            val x = (e % 8 + 0.5f) * bok
            val y = (e / 8) * bok + bok * 0.76f
            val znak = String(Character.toChars(0x265A + (6 - Math.abs(b)) + 0)).let { _ -> glif(Math.abs(b)) }
            p.style = Paint.Style.STROKE; p.strokeWidth = bok / 14; p.strokeJoin = Paint.Join.ROUND
            p.color = if (b > 0) Color.rgb(20, 20, 20) else Color.rgb(235, 235, 235)
            cv.drawText(znak, x, y, p)
            p.style = Paint.Style.FILL
            p.color = if (b > 0) Color.rgb(250, 248, 240) else Color.rgb(30, 28, 28)
            cv.drawText(znak, x, y, p)
        }
        p.textAlign = Paint.Align.LEFT
        // mozliwe ruchy
        if (wybrany >= 0) {
            for (m in gra.legalne().filter { Sz.mz(it) == wybrany }) {
                val e = ekran(Sz.mn(m))
                val cx = (e % 8 + 0.5f) * bok; val cy = (e / 8 + 0.5f) * bok
                if (gra.poz.pl[Sz.mn(m)] != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = bok / 12; p.color = Color.rgb(60, 150, 90); cv.drawCircle(cx, cy, bok * 0.44f, p) }
                else { p.style = Paint.Style.FILL; p.color = Color.argb(200, 60, 150, 90); cv.drawCircle(cx, cy, bok / 7, p) }
            }
        }
    }

    private fun glif(a: Int) = when (a) { Sz.K -> "♚"; Sz.Q -> "♛"; Sz.R -> "♜"; Sz.B -> "♝"; Sz.N -> "♞"; else -> "♟" }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        if (!wlaczone || gra.wynik != null || gra.tura != graczKolor) return true
        val k = (e.x / bok).toInt().coerceIn(0, 7); val r = (e.y / bok).toInt().coerceIn(0, 7)
        val i = odwrotnie(r * 8 + k)
        val leg = gra.legalne()
        podpowiedz = -1
        if (wybrany >= 0) {
            val ruchy = leg.filter { Sz.mz(it) == wybrany && Sz.mn(it) == i }
            if (ruchy.size == 1) { reset(); naRuch(ruchy[0]); return true }
            if (ruchy.size > 1) { val z = wybrany; reset(); wybierzPromocje(ruchy) { m -> naRuch(m) }; return true }
        }
        if (leg.any { Sz.mz(it) == i }) wybrany = i
        else { wybrany = -1; naKomunikat(if (gra.poz.pl[i] * graczKolor > 0) "Ta bierka nie ma ruchu." else "Wybierz swoją bierkę.") }
        invalidate()
        return true
    }
}
