package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** Siatka krzyzowki: rysowanie i dotyk. © Artur Knez */
class KrzyzowkaView(c: Context) : View(c) {
    var gra: KGra? = null
    var kursor = -1
    var kier = 0
    var naZmiana: () -> Unit = {}
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cs = 0f

    fun aktywneHaslo(): Int { val g = gra ?: return -1; return g.haslaW(kursor)[kier] ?: g.haslaW(kursor).values.firstOrNull() ?: -1 }

    fun ustawKursor(kom: Int, nowyKier: Int? = null) {
        val g = gra ?: return
        kursor = kom
        val hw = g.haslaW(kom)
        kier = when {
            nowyKier != null && hw.containsKey(nowyKier) -> nowyKier
            hw.containsKey(kier) -> kier
            hw.isNotEmpty() -> hw.keys.first()
            else -> kier
        }
        invalidate(); naZmiana()
    }

    fun naPoczatekHasla(idx: Int) {
        val g = gra ?: return
        if (idx !in g.hasla.indices) return
        val h = g.hasla[idx]
        kursor = KGra.kk(h.r, h.c); kier = h.kier
        invalidate(); naZmiana()
    }

    override fun onMeasure(w: Int, h: Int) {
        val ws = MeasureSpec.getSize(w)
        val g = gra
        if (g == null) { setMeasuredDimension(ws, ws); return }
        val cs = ws / Math.max(g.uklad.szer, g.uklad.wys).toFloat()
        setMeasuredDimension(ws, (cs * g.uklad.wys).toInt() + 2)
    }

    override fun onDraw(cv: Canvas) {
        val g = gra ?: return
        val u = g.uklad
        cs = width / Math.max(u.szer, u.wys).toFloat()
        val x0 = (width - cs * u.szer) / 2
        val akt = HashSet<Int>()
        val ih = aktywneHaslo()
        if (ih >= 0) akt.addAll(g.komorkiHasla(g.hasla[ih]))
        val numery = HashMap<Int, Int>(); for (h in g.hasla) numery[KGra.kk(h.r, h.c)] = h.nr
        for (kom in g.rozw.keys) {
            val r = KGra.rr(kom); val c = KGra.cc(kom)
            val l = x0 + c * cs; val t = r * cs
            p.style = Paint.Style.FILL
            p.color = when {
                kom == kursor -> Color.rgb(255, 160, 40)
                kom in g.bledne -> Color.rgb(255, 215, 215)
                kom in akt -> Color.rgb(255, 232, 110)
                kom in g.blok -> Color.rgb(205, 225, 255)
                else -> Color.rgb(250, 250, 246)
            }
            cv.drawRect(l, t, l + cs, t + cs, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.rgb(50, 54, 64)
            cv.drawRect(l, t, l + cs, t + cs, p)
            val lit = g.wpis[kom]
            if (lit != null) {
                p.style = Paint.Style.FILL; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = cs * 0.66f; p.textAlign = Paint.Align.CENTER
                p.color = if (kom in g.bledne) Color.rgb(140, 0, 15) else if (kom in g.blok) Color.rgb(0, 40, 120) else Color.BLACK
                cv.drawText(lit.toString(), l + cs / 2, t + cs * 0.78f, p)
            }
            numery[kom]?.let {
                p.style = Paint.Style.FILL; p.typeface = Typeface.DEFAULT; p.textAlign = Paint.Align.LEFT; p.color = Color.rgb(40, 40, 50)
                p.textSize = Math.max(cs * 0.3f, 18f); cv.drawText(it.toString(), l + 3f, t + p.textSize, p)
            }
        }
        if (kursor >= 0 && kursor in g.rozw) {
            val l = x0 + KGra.cc(kursor) * cs; val t = KGra.rr(kursor) * cs
            p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = Color.rgb(0, 40, 130)
            cv.drawRect(l + 2, t + 2, l + cs - 2, t + cs - 2, p)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        val g = gra ?: return true
        val x0 = (width - cs * g.uklad.szer) / 2
        val c = ((e.x - x0) / cs).toInt(); val r = (e.y / cs).toInt()
        val kom = KGra.kk(r, c)
        if (kom !in g.rozw) return true
        if (kom == kursor) {
            val hw = g.haslaW(kom)
            if (hw.size > 1) ustawKursor(kom, 1 - kier)
        } else ustawKursor(kom)
        return true
    }
}
