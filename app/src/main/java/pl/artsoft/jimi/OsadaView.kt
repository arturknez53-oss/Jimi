package pl.artsoft.jimi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Mapa Osady: rysowanie (plaskie ksztalty), przesuwanie, zoom, zaznaczanie, rozkazy. © Artur Knez */
class OsadaView(c: Context) : View(c) {
    var sw: OSwiat? = null
    var cs = 0f
    var ox = 0f
    var oy = 0f
    val ids = HashSet<Int>()
    var budWybr = 0
    var budowa: String? = null
    var trybAtak = false
    var trybRamka = false
    var duchX = -1
    var duchY = -1
    var naZmiana: () -> Unit = {}
    var naKomunikat: (String) -> Unit = {}

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var mini: Bitmap? = null
    private var miniSeed = -1L
    private var gotowaKamera = false

    // dotyk
    private var dx0 = 0f; private var dy0 = 0f
    private var ruszono = false
    private var rx0 = 0f; private var ry0 = 0f; private var rx1 = 0f; private var ry1 = 0f
    private var dystans0 = 0f; private var cs0 = 0f
    private var dwa = false
    private var markX = -1f; private var markY = -1f; private var markT = 0L

    private fun mw(x: Float) = (x - ox) / cs
    private fun mh(y: Float) = (y - oy) / cs
    private val miniR get() = RectF(8 * d, height - 8 * d - 96 * d, 8 * d + 96 * d, height - 8 * d)

    fun centruj(x: Float, y: Float) { ox = width / 2f - x * cs; oy = height / 2f - y * cs; ogranicz() }

    private fun ogranicz() {
        val s = Osada.SZER * cs
        ox = if (s <= width) (width - s) / 2 else ox.coerceIn(width - s, 0f)
        oy = if (s <= height) (height - s) / 2 else oy.coerceIn(height - s, 0f)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (!gotowaKamera && w > 0) { cs = w / 13f; centruj(6.5f, 8f); gotowaKamera = true } else ogranicz()
    }

    fun wyczysc() { ids.clear(); budWybr = 0; budowa = null; duchX = -1; trybRamka = false; invalidate() }

    private fun tlo(): Bitmap {
        val s = sw!!
        if (mini == null || miniSeed != s.seed) {
            val b = Bitmap.createBitmap(Osada.SZER, Osada.WYS, Bitmap.Config.ARGB_8888)
            for (y in 0 until Osada.WYS) for (x in 0 until Osada.SZER) {
                val t = s.ter[s.i(x, y)].toInt()
                b.setPixel(x, y, when (t) { 1 -> Color.rgb(34, 82, 150); 2 -> Color.rgb(118, 118, 126); else -> if ((x + y) % 2 == 0) Color.rgb(70, 126, 54) else Color.rgb(64, 120, 50) })
            }
            mini = b; miniSeed = s.seed
        }
        return mini!!
    }

    override fun onDraw(cv: Canvas) {
        val s = sw ?: return
        cv.drawColor(Color.BLACK)
        cv.save(); cv.translate(ox, oy)
        // teren
        p.isFilterBitmap = false
        cv.drawBitmap(tlo(), null, RectF(0f, 0f, Osada.SZER * cs, Osada.WYS * cs), p)
        val x0 = Math.max(0, (-ox / cs).toInt()); val y0 = Math.max(0, (-oy / cs).toInt())
        val x1 = Math.min(Osada.SZER - 1, ((width - ox) / cs).toInt()); val y1 = Math.min(Osada.WYS - 1, ((height - oy) / cs).toInt())
        // zasoby
        for (y in y0..y1) for (x in x0..x1) {
            val z = s.zasoby[s.zasId[s.i(x, y)]] ?: continue
            if (!s.odk[0][s.i(x, y)]) continue
            val cx = (x + 0.5f) * cs; val cy = (y + 0.5f) * cs
            p.style = Paint.Style.FILL
            when (z.typ) {
                "drewno" -> { p.color = Color.rgb(24, 80, 34); cv.drawCircle(cx, cy, cs * 0.42f, p); p.color = Color.rgb(36, 110, 46); cv.drawCircle(cx - cs * 0.08f, cy - cs * 0.08f, cs * 0.26f, p) }
                "jedzenie" -> { p.color = Color.rgb(40, 100, 40); cv.drawCircle(cx, cy, cs * 0.36f, p); p.color = Color.rgb(200, 40, 70); cv.drawCircle(cx - cs * 0.1f, cy, cs * 0.1f, p); cv.drawCircle(cx + cs * 0.12f, cy + cs * 0.08f, cs * 0.1f, p); cv.drawCircle(cx, cy - cs * 0.14f, cs * 0.1f, p) }
                "kamien" -> { p.color = Color.rgb(170, 170, 178); cv.drawRoundRect(RectF(cx - cs * 0.4f, cy - cs * 0.35f, cx + cs * 0.4f, cy + cs * 0.38f), cs * 0.12f, cs * 0.12f, p) }
                "zwierzyna" -> { p.color = Color.rgb(196, 150, 96); cv.drawOval(RectF(cx - cs * 0.36f, cy - cs * 0.2f, cx + cs * 0.3f, cy + cs * 0.2f), p); cv.drawCircle(cx + cs * 0.34f, cy - cs * 0.2f, cs * 0.12f, p); p.color = Color.rgb(120, 84, 50); cv.drawRect(cx - cs * 0.28f, cy + cs * 0.12f, cx - cs * 0.2f, cy + cs * 0.4f, p); cv.drawRect(cx + cs * 0.14f, cy + cs * 0.12f, cx + cs * 0.22f, cy + cs * 0.4f, p) }
                "ryby" -> { p.color = Color.rgb(210, 225, 240); cv.drawOval(RectF(cx - cs * 0.3f, cy - cs * 0.14f, cx + cs * 0.22f, cy + cs * 0.14f), p); val tr = android.graphics.Path(); tr.moveTo(cx + cs * 0.2f, cy); tr.lineTo(cx + cs * 0.4f, cy - cs * 0.16f); tr.lineTo(cx + cs * 0.4f, cy + cs * 0.16f); tr.close(); cv.drawPath(tr, p) }
                "zloto" -> { p.color = Color.rgb(120, 100, 30); cv.drawRoundRect(RectF(cx - cs * 0.4f, cy - cs * 0.35f, cx + cs * 0.4f, cy + cs * 0.38f), cs * 0.12f, cs * 0.12f, p); p.color = Color.rgb(250, 204, 48); cv.drawRect(cx - cs * 0.22f, cy - cs * 0.2f, cx + cs * 0.18f, cy + cs * 0.15f, p) }
            }
        }
        // budynki
        for (b in s.bud.values) {
            var widac = false
            loop@ for (a in b.x until b.x + b.w) for (c in b.y until b.y + b.h) if (s.odk[0][s.i(a, c)]) { widac = true; break@loop }
            if (!widac) continue
            val r = RectF(b.x * cs + 2, b.y * cs + 2, (b.x + b.w) * cs - 2, (b.y + b.h) * cs - 2)
            val kol = if (b.dr == 0) Color.rgb(70, 120, 215) else Color.rgb(215, 80, 75)
            p.style = Paint.Style.FILL; p.color = kol; p.alpha = if (b.gotowy) 255 else 110
            cv.drawRoundRect(r, cs * 0.12f, cs * 0.12f, p); p.alpha = 255
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = if (b.id == budWybr) Color.rgb(250, 214, 60) else Color.rgb(22, 22, 28)
            if (b.id == budWybr) p.strokeWidth = 6f
            cv.drawRoundRect(r, cs * 0.12f, cs * 0.12f, p)
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; p.textSize = cs * 0.8f
            val ety = when (b.typ) { "ratusz" -> "R"; "dom" -> "D"; "spichlerz" -> "S"; "farma" -> "F"; "koszary" -> "K"; "kuznia" -> "Kz"; "strzelnica" -> "St"; else -> "W" }
            cv.drawText(ety, r.centerX(), r.centerY() + cs * 0.28f, p); p.isFakeBoldText = false
            if (!b.gotowy) { p.color = Color.argb(200, 0, 0, 0); cv.drawRect(r.left, r.bottom - cs * 0.18f, r.right, r.bottom, p); p.color = Color.rgb(250, 214, 60); cv.drawRect(r.left, r.bottom - cs * 0.18f, r.left + (r.width()) * b.postep, r.bottom, p) }
            else if (b.hp < b.hpmax) pasek(cv, r.left, r.top - cs * 0.14f, r.width(), b.hp / b.hpmax)
            if (b.kolejka.isNotEmpty() && b.dr == 0) { p.color = Color.WHITE; p.textSize = cs * 0.32f; cv.drawText("+" + b.kolejka.size, r.centerX(), r.top + cs * 0.4f, p) }
        }
        // jednostki
        p.textAlign = Paint.Align.CENTER
        for (u in s.jedn.values) {
            val ci = s.i(u.x.toInt().coerceIn(0, 47), u.y.toInt().coerceIn(0, 47))
            if (u.dr != 0 && !s.wid[0][ci]) continue
            val cx = u.x * cs; val cy = u.y * cs
            val rad = cs * when (u.typ) { "wiesniak" -> 0.22f; "lucznik" -> 0.27f; "jezdziec" -> 0.34f; else -> 0.29f }
            if (u.id in ids) { p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.rgb(250, 214, 60); cv.drawCircle(cx, cy, rad + cs * 0.1f, p) }
            p.style = Paint.Style.FILL; p.color = if (u.dr == 0) Color.rgb(50, 115, 235) else Color.rgb(225, 65, 60)
            cv.drawCircle(cx, cy, rad, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.rgb(15, 15, 20); cv.drawCircle(cx, cy, rad, p)
            val lit = when (u.typ) { "wloczink" -> "W"; "lucznik" -> "Ł"; "jezdziec" -> "J"; else -> "" }
            if (lit.isNotEmpty()) { p.style = Paint.Style.FILL; p.color = Color.WHITE; p.isFakeBoldText = true; p.textSize = rad * 1.2f; cv.drawText(lit, cx, cy + rad * 0.42f, p); p.isFakeBoldText = false }
            if (u.ile > 0f) { p.style = Paint.Style.FILL; p.color = when (u.nosi) { "drewno" -> Color.rgb(120, 80, 30); "jedzenie" -> Color.rgb(230, 60, 90); "kamien" -> Color.LTGRAY; else -> Color.YELLOW }; cv.drawCircle(cx + rad * 0.8f, cy - rad * 0.8f, rad * 0.4f, p) }
            if (u.hp < Osada.JEDN[u.typ]!!.hp) pasek(cv, cx - rad, cy - rad - cs * 0.14f, rad * 2, u.hp / Osada.JEDN[u.typ]!!.hp)
        }
        // strzaly
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.rgb(255, 240, 160)
        for (a in s.strzaly) cv.drawLine(a[0] * cs, a[1] * cs, a[2] * cs, a[3] * cs, p)
        // marker celu
        if (markX >= 0 && System.currentTimeMillis() - markT < 700) { p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.WHITE; cv.drawCircle(markX * cs, markY * cs, cs * 0.35f, p) }
        // mgla
        p.style = Paint.Style.FILL
        for (y in y0..y1) for (x in x0..x1) {
            val c = s.i(x, y)
            if (!s.odk[0][c]) { p.color = Color.BLACK; cv.drawRect(x * cs, y * cs, (x + 1) * cs + 1, (y + 1) * cs + 1, p) }
            else if (!s.wid[0][c]) { p.color = Color.argb(110, 0, 0, 0); cv.drawRect(x * cs, y * cs, (x + 1) * cs + 1, (y + 1) * cs + 1, p) }
        }
        // duch budynku
        val bt = budowa
        if (bt != null) {
            val t = Osada.BUD[bt]!!
            val gx = if (duchX >= 0) duchX else Math.round(mw(width / 2f) - t.w / 2f); val gy = if (duchY >= 0) duchY else Math.round(mh(height / 2f) - t.h / 2f)
            val ok = s.moze(bt, gx, gy)
            p.style = Paint.Style.FILL; p.color = if (ok) Color.argb(120, 80, 220, 110) else Color.argb(120, 230, 70, 60)
            cv.drawRect(gx * cs, gy * cs, (gx + t.w) * cs, (gy + t.h) * cs, p)
        }
        cv.restore()
        // ramka zaznaczania
        if (trybRamka && ruszono) { p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.WHITE; cv.drawRect(Math.min(rx0, rx1), Math.min(ry0, ry1), Math.max(rx0, rx1), Math.max(ry0, ry1), p) }
        // minimapa
        val m = miniR
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 0, 0, 0); cv.drawRect(m.left - 3, m.top - 3, m.right + 3, m.bottom + 3, p)
        cv.drawBitmap(tlo(), null, m, p)
        val k = m.width() / Osada.SZER
        for (y in 0 until Osada.WYS) for (x in 0 until Osada.SZER) if (!s.odk[0][s.i(x, y)]) { p.color = Color.BLACK; cv.drawRect(m.left + x * k, m.top + y * k, m.left + (x + 1) * k + 0.6f, m.top + (y + 1) * k + 0.6f, p) }
        for (b in s.bud.values) { if (b.dr != 0 && !s.odk[0][s.i(b.x, b.y)]) continue; p.color = if (b.dr == 0) Color.rgb(90, 150, 255) else Color.rgb(255, 90, 80); cv.drawRect(m.left + b.x * k, m.top + b.y * k, m.left + (b.x + b.w) * k, m.top + (b.y + b.h) * k, p) }
        for (u in s.jedn.values) { if (u.dr != 0 && !s.wid[0][s.i(u.x.toInt().coerceIn(0, 47), u.y.toInt().coerceIn(0, 47))]) continue; p.color = if (u.dr == 0) Color.rgb(140, 190, 255) else Color.rgb(255, 130, 120); cv.drawRect(m.left + u.x * k - 1, m.top + u.y * k - 1, m.left + u.x * k + 1.5f, m.top + u.y * k + 1.5f, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.WHITE
        cv.drawRect(m.left + mw(0f) * k, m.top + mh(0f) * k, m.left + mw(width.toFloat()) * k, m.top + mh(height.toFloat()) * k, p)
    }

    private fun pasek(cv: Canvas, x: Float, y: Float, w: Float, f: Float) {
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 0, 0, 0); cv.drawRect(x, y, x + w, y + cs * 0.09f, p)
        p.color = if (f > 0.5f) Color.rgb(80, 200, 90) else if (f > 0.25f) Color.rgb(240, 200, 60) else Color.rgb(230, 70, 60)
        cv.drawRect(x, y, x + w * f.coerceIn(0f, 1f), y + cs * 0.09f, p)
    }

    // ------------------------------------------------------------ dotyk
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = sw ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dx0 = e.x; dy0 = e.y; ruszono = false; dwa = false; rx0 = e.x; ry0 = e.y; rx1 = e.x; ry1 = e.y }
            MotionEvent.ACTION_POINTER_DOWN -> { if (e.pointerCount == 2) { dwa = true; dystans0 = rozstaw(e); cs0 = cs } }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val ds = rozstaw(e)
                    if (dystans0 > 10f) {
                        val mx = (e.getX(0) + e.getX(1)) / 2; val my = (e.getY(0) + e.getY(1)) / 2
                        val wx = mw(mx); val wy = mh(my)
                        cs = (cs0 * ds / dystans0).coerceIn(14f * d, 70f * d)
                        ox = mx - wx * cs; oy = my - wy * cs; ogranicz(); invalidate()
                    }
                } else if (!dwa) {
                    val dx = e.x - dx0; val dy = e.y - dy0
                    if (!ruszono && Math.hypot(dx.toDouble(), dy.toDouble()) > 14 * d) ruszono = true
                    if (ruszono) {
                        if (trybRamka) { rx1 = e.x; ry1 = e.y }
                        else { ox += e.x - rx1; oy += e.y - ry1; rx1 = e.x; ry1 = e.y; ogranicz() }
                        invalidate()
                    } else { rx1 = e.x; ry1 = e.y }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dwa) { dwa = false; return true }
                if (!ruszono) tap(e.x, e.y)
                else if (trybRamka) { ramka(); trybRamka = false; invalidate(); naZmiana() }
            }
        }
        return true
    }

    private fun rozstaw(e: MotionEvent) = Math.hypot((e.getX(0) - e.getX(1)).toDouble(), (e.getY(0) - e.getY(1)).toDouble()).toFloat()

    private fun ramka() {
        val s = sw ?: return
        val ax = mw(Math.min(rx0, rx1)); val bx = mw(Math.max(rx0, rx1)); val ay = mh(Math.min(ry0, ry1)); val by = mh(Math.max(ry0, ry1))
        ids.clear(); budWybr = 0
        for (u in s.jedn.values) if (u.dr == 0 && u.x in ax..bx && u.y in ay..by) ids.add(u.id)
    }

    private fun tap(sx: Float, sy: Float) {
        val s = sw ?: return
        val m = miniR
        if (m.contains(sx, sy)) { val k = Osada.SZER / m.width(); centruj((sx - m.left) * k, (sy - m.top) * k); invalidate(); return }
        val x = mw(sx); val y = mh(sy)
        if (x < 0 || y < 0 || x >= Osada.SZER || y >= Osada.WYS) return
        val bt = budowa
        if (bt != null) {
            val t = Osada.BUD[bt]!!
            val gx = Math.round(x - t.w / 2f); val gy = Math.round(y - t.h / 2f)
            if (duchX >= 0 && x >= duchX && x < duchX + t.w && y >= duchY && y < duchY + t.h) {
                val blad = s.postaw(0, bt, duchX, duchY, ids.toList())
                if (blad != null) naKomunikat(blad) else { budowa = null; duchX = -1; naKomunikat(t.nazwa + ": budowa rozpoczęta.") }
            } else { duchX = gx; duchY = gy; naKomunikat("Dotknij zielonego pola, aby postawić (" + t.nazwa + ").") }
            invalidate(); naZmiana(); return
        }
        val u = s.jednostkaW(x, y, 0, 0.75f)
        if (u != null) {
            if (ids.size == 1 && u.id in ids) {            // drugie dotkniecie: wszystkie takie same na ekranie
                ids.clear()
                for (w in s.jedn.values) if (w.dr == 0 && w.typ == u.typ && w.x * cs + ox in 0f..width.toFloat() && w.y * cs + oy in 0f..height.toFloat()) ids.add(w.id)
            } else { ids.clear(); ids.add(u.id) }
            budWybr = 0; invalidate(); naZmiana(); return
        }
        val b = s.bud[s.budId[s.i(x.toInt(), y.toInt())]]
        if (b != null && b.dr == 0 && !(b.typ == "farma" && ids.isNotEmpty() && ids.any { s.jedn[it]?.typ == "wiesniak" }) && !(!b.gotowy && ids.isNotEmpty())) {
            ids.clear(); budWybr = b.id; invalidate(); naZmiana(); return
        }
        if (ids.isNotEmpty()) {
            s.rozkazKontekst(0, ids.toList(), x, y, trybAtak)
            markX = x; markY = y; markT = System.currentTimeMillis()
        } else if (budWybr != 0) { budWybr = 0 }
        invalidate(); naZmiana()
    }
}
