package pl.artsoft.jimi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/** Mapa Osady w rzucie izometrycznym (2:1) ze spritami 3D, przesuwanie, zoom, zaznaczanie, rozkazy. © Artur Knez */
class OsadaView(c: Context) : View(c) {
    var sw: OSwiat? = null
    var zoom = 1.3f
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

    private val spr = OSprity(c)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pt = Paint()
    private val pb = Paint(Paint.FILTER_BITMAP_FLAG)
    private val d = resources.displayMetrics.density
    private val path = Path()
    private val rr = RectF()
    private val src = Rect()
    private var gotowaKamera = false
    private val SEKT = arrayOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")
    private val kier = HashMap<Int, Int>()
    private val ost = HashMap<Int, FloatArray>()

    class HU(val id: Int, val r: RectF, val dr: Int)
    class HB(val id: Int, val r: RectF, val bmp: Bitmap?, val dr: Int, val px: FloatArray)
    class It(val d: Float, val k: Int, val o: Any?)
    private val hitU = ArrayList<HU>()
    private val hitB = ArrayList<HB>()

    // minimapa
    private var mini: Bitmap? = null
    private var miniT = 0L
    private val miniM = Matrix()

    // dekoracyjne żaglówki plynace po wiekszych zbiornikach wody (bez logiki gry, czysto wizualne)
    private var zagSwiat: OSwiat? = null
    private var zagDek: List<IntArray> = emptyList()

    // dotyk
    private val uchwyt = Handler(Looper.getMainLooper())
    private var dx0 = 0f; private var dy0 = 0f
    private var ruszono = false
    private var rx1 = 0f; private var ry1 = 0f; private var rx0 = 0f; private var ry0 = 0f
    private var dystans0 = 0f; private var z0 = 1f
    private var dwa = false
    private var dlugi = false
    private var boxDlugi = false
    private var markX = -1f; private var markY = -1f; private var markT = 0L
    private val dlugiAkcja = Runnable { dlugoNacisniety() }

    private fun sxw(x: Float, y: Float) = ox + (x - y) * 32f * zoom
    private fun syw(x: Float, y: Float) = oy + (x + y) * 16f * zoom
    private fun wx(sx: Float, sy: Float): Float { val a = (sx - ox) / (32f * zoom); val b = (sy - oy) / (16f * zoom); return (a + b) / 2f }
    private fun wy(sx: Float, sy: Float): Float { val a = (sx - ox) / (32f * zoom); val b = (sy - oy) / (16f * zoom); return (b - a) / 2f }

    fun centruj(x: Float, y: Float) { ox = width / 2f - (x - y) * 32f * zoom; oy = height / 2f - (x + y) * 16f * zoom; ogranicz() }

    private fun ogranicz() {
        if (width == 0) return
        val cx = wx(width / 2f, height / 2f).coerceIn(0f, 48f); val cy = wy(width / 2f, height / 2f).coerceIn(0f, 48f)
        ox = width / 2f - (cx - cy) * 32f * zoom; oy = height / 2f - (cx + cy) * 16f * zoom
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        winieta = RadialGradient(w / 2f, h / 2f, Math.hypot(w.toDouble(), h.toDouble()).toFloat() * 0.55f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        if (!gotowaKamera && w > 0) { centruj(6.5f, 8f); gotowaKamera = true } else ogranicz()
    }

    fun wyczysc() { ids.clear(); budWybr = 0; budowa = null; duchX = -1; trybRamka = false; kier.clear(); ost.clear(); invalidate() }

    // ------------------------------------------------------------ rysowanie
    private val shMat = Matrix()
    private val shCache = HashMap<String, android.graphics.BitmapShader?>()
    private fun shader(nazwa: String): android.graphics.BitmapShader? {
        if (shCache.containsKey(nazwa)) return shCache[nazwa]
        val b = spr.tekstura(nazwa)
        val sh = if (b != null) android.graphics.BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) else null
        shCache[nazwa] = sh; return sh
    }
    /** Tekstura 1024 px pokrywa 24 kafle swiata; rzut izometryczny jak sxw/syw. du,dv - przesuniecie w kaflach. */
    private fun ustawSh(sh: android.graphics.BitmapShader, du: Float, dv: Float) {
        val k = zoom / (1024f / 24f)
        shMat.setValues(floatArrayOf(32f * k, -32f * k, ox + (du - dv) * 32f * zoom, 16f * k, 16f * k, oy + (du + dv) * 16f * zoom, 0f, 0f, 1f))
        sh.setLocalMatrix(shMat)
    }
    // ---- plynna linia brzegowa: maski (plaza, woda, piana) liczone z rozmytej mapy wody ----
    private var brzegDla: OSwiat? = null
    private var mPlaza: Bitmap? = null; private var mWoda: Bitmap? = null; private var mPiana: Bitmap? = null
    private val BR = 8
    private val upadl = HashMap<Int, Long>()
    private val upadlD = HashSet<Int>()
    private fun zbudujBrzeg(s: OSwiat) {
        val n = 48 * BR; val w = FloatArray(n * n)
        for (py in 0 until n) for (px in 0 until n) w[py * n + px] = if (s.ter[s.i(px / BR, py / BR)].toInt() == 1) 1f else 0f
        fun blur(src: FloatArray, r: Int): FloatArray {
            val t = FloatArray(n * n); val o = FloatArray(n * n); val k = 2 * r + 1
            for (y in 0 until n) { var acc = 0f; for (i in -r..r) acc += src[y * n + i.coerceIn(0, n - 1)]; for (x in 0 until n) { t[y * n + x] = acc / k; acc += src[y * n + (x + r + 1).coerceIn(0, n - 1)] - src[y * n + (x - r).coerceIn(0, n - 1)] } }
            for (x in 0 until n) { var acc = 0f; for (i in -r..r) acc += t[i.coerceIn(0, n - 1) * n + x]; for (y in 0 until n) { o[y * n + x] = acc / k; acc += t[(y + r + 1).coerceIn(0, n - 1) * n + x] - t[(y - r).coerceIn(0, n - 1) * n + x] } }
            return o
        }
        val v = blur(blur(w, 5), 4)
        val bp = ByteArray(n * n); val bw = ByteArray(n * n); val bf = ByteArray(n * n)
        for (py in 0 until n) for (px in 0 until n) {
            val nz = (szum(px * 0.11f, py * 0.11f, 2) - 0.5f) * 0.34f + (szum(px * 0.37f, py * 0.37f, 1) - 0.5f) * 0.12f
            val q = v[py * n + px] + nz
            val i = py * n + px
            bw[i] = (((q - 0.47f) / 0.06f).coerceIn(0f, 1f) * 255f).toInt().toByte()
            bp[i] = (((q - 0.06f) / 0.34f).coerceIn(0f, 1f) * 235f).toInt().toByte()
            bf[i] = ((1f - Math.abs(q - 0.5f) / 0.07f).coerceIn(0f, 1f) * 150f).toInt().toByte()
        }
        fun mk(b: ByteArray): Bitmap { val bm = Bitmap.createBitmap(n, n, Bitmap.Config.ALPHA_8); bm.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(b)); return bm }
        mPlaza = mk(bp); mWoda = mk(bw); mPiana = mk(bf); brzegDla = s
    }
    private val dstIn = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN); isFilterBitmap = true }
    private val pPiana = Paint().apply { isFilterBitmap = true; color = Color.argb(255, 235, 248, 255) }
    private val mxB = Matrix()
    private fun rysujBrzeg(cv: Canvas, s: OSwiat, shP: Shader?, shW: Shader?, x0: Int, y0: Int, x1: Int, y1: Int) {
        if (brzegDla !== s) zbudujBrzeg(s)
        val z = zoom
        mxB.setValues(floatArrayOf(4f * z, -4f * z, sxw(0f, 0f), 2f * z, 2f * z, syw(0f, 0f), 0f, 0f, 1f))
        val big = RectF(-width.toFloat(), -height.toFloat(), 2f * width, 2f * height)
        // plaza
        val l1 = cv.saveLayer(null, null)
        pt.style = Paint.Style.FILL; pt.shader = shP; pt.color = Color.WHITE; cv.drawRect(big, pt); pt.shader = null
        mPlaza?.let { cv.drawBitmap(it, mxB, dstIn) }
        cv.restoreToCount(l1)
        // woda
        val l2 = cv.saveLayer(null, null)
        pt.shader = shW; pt.color = Color.WHITE; cv.drawRect(big, pt); pt.shader = null
        mWoda?.let { cv.drawBitmap(it, mxB, dstIn) }
        cv.restoreToCount(l2)
        // piana na linii brzegu
        mPiana?.let { cv.drawBitmap(it, mxB, pPiana) }
        // nieodkryte pola zostaja czarne
        pt.shader = null; pt.color = Color.BLACK
        for (y in y0..y1) for (x in x0..x1) { if (!s.odk[0][s.i(x, y)]) { path.reset(); romb(sxw(x + 0.5f, y + 0.5f), syw(x + 0.5f, y + 0.5f), 32f * z + 0.7f, 16f * z + 0.4f); cv.drawPath(path, pt) } }
    }

    private fun sasiadWody(s: OSwiat, x: Int, y: Int): Boolean {
        for (d in 0..3) { val a = x + (if (d == 0) 1 else if (d == 1) -1 else 0); val b = y + (if (d == 2) 1 else if (d == 3) -1 else 0); if (s.inBounds(a, b) && s.ter[s.i(a, b)].toInt() == 1) return true }
        return false
    }
    private fun hasz(x: Int, y: Int): Int { var h = x * 73856093 xor y * 19349663; h = h xor (h ushr 13); return h and 0x7fffffff }

    /** Znajduje kilka miejsc na mapie z duza otwarta woda dookola - kotwice dla dekoracyjnych zaglowek. */
    private fun zbudujZagDek(s: OSwiat) {
        val kand = ArrayList<IntArray>()
        var y = 4
        while (y < Osada.WYS - 4) {
            var x = 4
            while (x < Osada.SZER - 4) {
                var wodaCnt = 0
                for (dy in -3..3) for (dx in -3..3) if (s.inBounds(x + dx, y + dy) && s.ter[s.i(x + dx, y + dy)].toInt() == 1) wodaCnt++
                if (wodaCnt >= 44) kand.add(intArrayOf(x, y))
                x += 4
            }
            y += 4
        }
        zagDek = kand.shuffled(kotlin.random.Random(s.seed)).take(3)
        zagSwiat = s
    }

    /** Rysuje dekoracyjne zaglowki dryfujace po otwartej wodzie - czysto wizualne, bez wplywu na rozgrywke. */
    private fun rysujZaglowki(cv: Canvas, s: OSwiat) {
        if (zagSwiat !== s) zbudujZagDek(s)
        if (zagDek.isEmpty()) return
        val z = zoom
        val t = SystemClock.uptimeMillis() / 1000f
        for ((idx, kot) in zagDek.withIndex()) {
            val cx0 = kot[0]; val cy0 = kot[1]
            val faza = idx * 2.1f
            val w1 = 0.08f; val w2 = 0.065f
            val wx0 = cx0 + 0.5f + Math.sin((t * w1 + faza).toDouble()).toFloat() * 1.8f
            val wy0 = cy0 + 0.5f + Math.cos((t * w2 + faza * 1.3f).toDouble()).toFloat() * 1.8f
            val vx = Math.cos((t * w1 + faza).toDouble()).toFloat() * w1
            val vy = -Math.sin((t * w2 + faza * 1.3f).toDouble()).toFloat() * w2
            val kd = kierunek(vx, vy)
            val ang = kd * 45f
            val fx = sxw(wx0, wy0); val fy = syw(wx0, wy0)
            if (fx < -40f || fx > width + 40f || fy < -40f || fy > height + 40f) continue
            cienOwal(cv, fx, fy + 2 * z, 13 * z, 5 * z, 55)
            cv.save(); cv.rotate(ang, fx, fy)
            p.style = Paint.Style.FILL; p.color = Color.rgb(102, 76, 50)
            path.reset(); path.moveTo(fx - 12 * z, fy); path.lineTo(fx + 12 * z, fy); path.lineTo(fx + 7 * z, fy + 6 * z); path.lineTo(fx - 7 * z, fy + 6 * z); path.close()
            cv.drawPath(path, p)
            p.color = Color.rgb(66, 48, 30); cv.drawRect(fx - 1f * z, fy - 22 * z, fx + 1f * z, fy, p)
            p.color = Color.rgb(235, 232, 222)
            path.reset(); path.moveTo(fx + 1f * z, fy - 21 * z); path.lineTo(fx + 1f * z, fy - 3 * z); path.lineTo(fx + 11 * z, fy - 7 * z); path.close()
            cv.drawPath(path, p)
            cv.restore()
        }
    }

    private fun gl(x: Int, y: Int, sd: Int): Float = (hasz(x + sd * 131, y - sd * 71) % 1000) / 1000f
    /** gladki szum wartosciowy 0..1 */
    private fun szum(x: Float, y: Float, sd: Int): Float {
        val ix = Math.floor(x.toDouble()).toInt(); val iy = Math.floor(y.toDouble()).toInt()
        var fx = x - ix; var fy = y - iy; fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
        val a = gl(ix, iy, sd); val b = gl(ix + 1, iy, sd); val c = gl(ix, iy + 1, sd); val d2 = gl(ix + 1, iy + 1, sd)
        return (a + (b - a) * fx) + ((c + (d2 - c) * fx) - (a + (b - a) * fx)) * fy
    }
    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
    }
    private fun kolorTrawy(x: Int, y: Int): Int {
        val n1 = szum(x * 0.16f, y * 0.16f, 1); val n2 = szum(x * 0.55f, y * 0.55f, 2)
        var c = mix(Color.rgb(58, 112, 44), Color.rgb(96, 148, 60), n1 * 0.8f + n2 * 0.35f)
        // ubita ziemia wokol baz
        val d1 = Math.hypot((x - 6.0), (y - 6.0)); val d2 = Math.hypot((x - 41.0), (y - 41.0)); val dd = Math.min(d1, d2).toFloat()
        if (dd < 7.5f) c = mix(c, Color.rgb(150, 126, 84), (1f - dd / 7.5f) * (0.55f + n2 * 0.5f))
        return c
    }
    private fun kolorWody(x: Int, y: Int, s: OSwiat): Int {
        var brzeg = false
        for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val b = y + dy; if (s.inBounds(a, b) && s.ter[s.i(a, b)].toInt() != 1) brzeg = true }
        val n = szum(x * 0.3f, y * 0.3f, 3)
        val c = mix(Color.rgb(28, 74, 140), Color.rgb(52, 108, 176), n)
        return if (brzeg) mix(c, Color.rgb(150, 200, 225), 0.35f) else c
    }

    private val DRZEWA = arrayOf("r_a", "r_c", "r_f", "r_d", "r_g", "r_h", "r_e", "r_i", "r_j", "r_k", "r_b", "r_l", "r_m", "r_c", "r_d", "r_k", "r_e", "r_g", "r_a", "r_f")
    private val TRAWY = arrayOf("k_trawa1", "k_trawa2", "k_trawa3", "k_trawa4")
    private val KWIATY = arrayOf("k_kw_cz", "k_kw_zo", "k_kw_fi", "k_kw_zo2")
    private val PALMY = arrayOf("d_palma", "d_palma2")
    private val KRZAKI = arrayOf("p_krzak1", "p_krzak2", "p_krzak3", "p_krzak4", "p_krzak5", "p_krzak6", "p_krzak7", "p_krzak4")
    private val DROBNE = arrayOf("k_kam1", "k_kam2", "k_kam3", "k_grzyb", "k_pien", "k_kloda")
    private fun dekor(cv: Canvas, nazwa: String, cx: Float, cy: Float, sk: Float, cien: Float) {
        val bm = spr.drzewo(nazwa) ?: return; val an = spr.drz[nazwa] ?: return
        val z = zoom * sk
        if (cien > 0f) cienOwal(cv, cx + 3 * z, cy + 1 * z, cien * z, cien * 0.38f * z, 56)
        val l = cx - an.first * z; val t = cy - an.second * z
        cv.drawBitmap(bm, null, RectF(l, t, l + bm.width * z, t + bm.height * z), pb)
    }

    private fun drzewoSprite(cv: Canvas, nazwa: String, cx: Float, cy: Float, sk: Float) {
        val bm = spr.drzewo(nazwa); val an = spr.drz[nazwa] ?: return
        if (bm == null) return
        val z = zoom * sk
        cienOwal(cv, cx + 9 * z, cy + 1 * z, 26 * z, 8 * z, 70)
        val l = cx - an.first * z; val t = cy - an.second * z
        cv.drawBitmap(bm, null, RectF(l, t, l + bm.width * z, t + bm.height * z), pb)
    }

    private fun plotek(cv: Canvas, x: Float, y: Float) {
        val z = zoom; val cx = sxw(x, y); val cy = syw(x, y)
        p.style = Paint.Style.FILL; p.color = Color.argb(60, 10, 20, 10); rr.set(cx - 5 * z, cy - 2 * z, cx + 9 * z, cy + 3 * z); cv.drawOval(rr, p)
        p.color = Color.rgb(112, 80, 48); cv.drawRoundRect(cx - 2.5f * z, cy - 20 * z, cx + 2.5f * z, cy, 1.5f * z, 1.5f * z, p)
        p.color = Color.rgb(150, 112, 70); cv.drawRect(cx - 2.5f * z, cy - 20 * z, cx - 0.5f * z, cy, p)
    }

    private fun szczebel(cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        val z = zoom
        p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(2f, 2.4f * z); p.color = Color.rgb(128, 92, 56)
        cv.drawLine(sxw(x1, y1), syw(x1, y1) - 15 * z, sxw(x2, y2), syw(x2, y2) - 15 * z, p)
        cv.drawLine(sxw(x1, y1), syw(x1, y1) - 8 * z, sxw(x2, y2), syw(x2, y2) - 8 * z, p)
    }

    private fun ognisko(cv: Canvas, x: Float, y: Float) {
        val z = zoom; val cx = sxw(x, y); val cy = syw(x, y); val t = SystemClock.uptimeMillis()
        p.style = Paint.Style.FILL
        p.color = Color.argb(40, 255, 170, 60); rr.set(cx - 34 * z, cy - 18 * z, cx + 34 * z, cy + 14 * z); cv.drawOval(rr, p)
        p.color = Color.rgb(120, 118, 112)
        for (k in 0 until 8) { val a = k * Math.PI / 4; cv.drawCircle(cx + (Math.cos(a) * 11 * z).toFloat(), cy + (Math.sin(a) * 5.5 * z).toFloat(), 3.2f * z, p) }
        p.color = Color.rgb(90, 56, 30); cv.drawRect(cx - 7 * z, cy - 3 * z, cx + 7 * z, cy, p)
        val f1 = 1f + 0.22f * Math.sin(t / 90.0 + x).toFloat(); val f2 = 1f + 0.3f * Math.sin(t / 70.0 + y).toFloat()
        p.color = Color.rgb(236, 110, 30); path.reset(); path.moveTo(cx - 7 * z, cy - 2 * z); path.lineTo(cx, cy - 20 * z * f1); path.lineTo(cx + 7 * z, cy - 2 * z); path.close(); cv.drawPath(path, p)
        p.color = Color.rgb(255, 206, 70); path.reset(); path.moveTo(cx - 4 * z, cy - 2 * z); path.lineTo(cx + 1 * z, cy - 13 * z * f2); path.lineTo(cx + 4.5f * z, cy - 2 * z); path.close(); cv.drawPath(path, p)
    }

    private fun worek(cv: Canvas, x: Float, y: Float, kolor: Int) {
        val z = zoom; val cx = sxw(x, y); val cy = syw(x, y)
        cienOwal(cv, cx + 3 * z, cy + 1 * z, 9 * z, 3.5f * z, 60)
        p.style = Paint.Style.FILL; p.color = kolor; rr.set(cx - 6 * z, cy - 9 * z, cx + 6 * z, cy + 1 * z); cv.drawOval(rr, p)
        p.color = Color.argb(70, 255, 255, 255); rr.set(cx - 3.5f * z, cy - 8 * z, cx + 1 * z, cy - 3 * z); cv.drawOval(rr, p)
    }

    private fun beczka(cv: Canvas, x: Float, y: Float) {
        val z = zoom; val cx = sxw(x, y); val cy = syw(x, y)
        cienOwal(cv, cx + 3 * z, cy + 1 * z, 8 * z, 3f * z, 60)
        p.style = Paint.Style.FILL; p.color = Color.rgb(128, 86, 48); cv.drawRoundRect(cx - 5 * z, cy - 11 * z, cx + 5 * z, cy, 2f * z, 2f * z, p)
        p.color = Color.rgb(70, 62, 56); cv.drawRect(cx - 5 * z, cy - 8 * z, cx + 5 * z, cy - 6.5f * z, p); cv.drawRect(cx - 5 * z, cy - 3.5f * z, cx + 5 * z, cy - 2 * z, p)
        p.color = Color.rgb(160, 114, 66); rr.set(cx - 5 * z, cy - 13 * z, cx + 5 * z, cy - 9 * z); cv.drawOval(rr, p)
    }

    private fun sztandar(cv: Canvas, x: Float, y: Float, kolor: Int) {
        val z = zoom; val cx = sxw(x, y); val cy = syw(x, y); val t = SystemClock.uptimeMillis()
        p.style = Paint.Style.FILL; p.color = Color.rgb(96, 70, 44); cv.drawRect(cx - 1.5f * z, cy - 48 * z, cx + 1.5f * z, cy, p)
        val w = (Math.sin(t / 260.0 + x) * 3.0 * z).toFloat()
        p.color = kolor; path.reset(); path.moveTo(cx + 1.5f * z, cy - 47 * z); path.lineTo(cx + 22 * z, cy - 45 * z + w); path.lineTo(cx + 22 * z, cy - 28 * z + w); path.lineTo(cx + 12 * z, cy - 32 * z + w * 0.6f); path.lineTo(cx + 1.5f * z, cy - 28 * z); path.close(); cv.drawPath(path, p)
        p.color = Color.argb(180, 255, 255, 255); cv.drawCircle(cx + 11 * z, cy - 38 * z + w * 0.6f, 3.2f * z, p)
    }

    private var winieta: RadialGradient? = null
    private fun cienOwal(cv: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, alfa: Int) {
        p.style = Paint.Style.FILL; p.color = Color.argb(alfa, 10, 20, 10); rr.set(cx - rx, cy - ry, cx + rx, cy + ry); cv.drawOval(rr, p)
    }

    private fun romb(cx: Float, cy: Float, hw: Float, hh: Float) {
        path.moveTo(cx, cy - hh); path.lineTo(cx + hw, cy); path.lineTo(cx, cy + hh); path.lineTo(cx - hw, cy); path.close()
    }

    private fun pryzma(cv: Canvas, cx: Float, cy: Float, sk: Float, wys: Float, gora: Int, lewa: Int, prawa: Int) {
        val z = zoom; val hw = 32f * z * sk; val hh = 16f * z * sk; val h = wys * z
        p.style = Paint.Style.FILL
        p.color = lewa; path.reset(); path.moveTo(cx - hw, cy); path.lineTo(cx, cy + hh); path.lineTo(cx, cy + hh - h); path.lineTo(cx - hw, cy - h); path.close(); cv.drawPath(path, p)
        p.color = prawa; path.reset(); path.moveTo(cx + hw, cy); path.lineTo(cx, cy + hh); path.lineTo(cx, cy + hh - h); path.lineTo(cx + hw, cy - h); path.close(); cv.drawPath(path, p)
        p.color = gora; path.reset(); romb(cx, cy - h, hw, hh); cv.drawPath(path, p)
    }

    private fun kierunek(dx: Float, dy: Float): Int {
        val kat = Math.toDegrees(Math.atan2((dx + dy).toDouble(), (dx - dy).toDouble()))
        return ((Math.round(kat / 45.0).toInt() % 8) + 8) % 8
    }

    private fun pasek(cv: Canvas, x: Float, y: Float, w: Float, f: Float) {
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 0, 0, 0); cv.drawRect(x, y, x + w, y + 4 * d, p)
        p.color = if (f > 0.5f) Color.rgb(80, 200, 90) else if (f > 0.25f) Color.rgb(240, 200, 60) else Color.rgb(230, 70, 60)
        cv.drawRect(x, y, x + w * f.coerceIn(0f, 1f), y + 4 * d, p)
    }

    private fun klatka(anim: Int, id: Int, ms: Int = 110): Int = (((SystemClock.uptimeMillis() / ms) + id * 3) % anim).toInt()

    override fun onDraw(cv: Canvas) {
        val s = sw ?: return
        cv.drawColor(Color.BLACK)
        hitU.clear(); hitB.clear()
        val z = zoom
        // zakres kafli
        val xs = floatArrayOf(wx(0f, 0f), wx(width.toFloat(), 0f), wx(0f, height.toFloat()), wx(width.toFloat(), height.toFloat()))
        val ys = floatArrayOf(wy(0f, 0f), wy(width.toFloat(), 0f), wy(0f, height.toFloat()), wy(width.toFloat(), height.toFloat()))
        val x0 = Math.max(0, Math.floor(xs.min().toDouble()).toInt() - 1); val x1 = Math.min(47, Math.ceil(xs.max().toDouble()).toInt() + 1)
        val y0 = Math.max(0, Math.floor(ys.min().toDouble()).toInt() - 1); val y1 = Math.min(47, Math.ceil(ys.max().toDouble()).toInt() + 1)
        // teren (tekstury rzutowane izometrycznie - ciagle, bez szwow miedzy kaflami)
        pt.style = Paint.Style.FILL
        val shG = shader("trawa"); val shW = shader("woda"); val shK = shader("kamien"); val shP = shader("piasek"); val shZ = shader("ziemia"); val shL = shader("las")
        val anim = SystemClock.uptimeMillis() / 1000f
        shG?.let { ustawSh(it, 0f, 0f) }; shK?.let { ustawSh(it, 0f, 0f) }; shP?.let { ustawSh(it, 0f, 0f) }; shZ?.let { ustawSh(it, 0f, 0f) }; shL?.let { ustawSh(it, 0f, 0f) }
        shW?.let { ustawSh(it, anim * 0.30f, anim * 0.10f) }
        for (y in y0..y1) for (x in x0..x1) {
            val c = s.i(x, y)
            if (!s.odk[0][c]) continue
            val t = s.ter[c].toInt(); val h = hasz(x, y) % 7 - 3
            val sh = when (t) { 1 -> shP; 2 -> shK; else -> shG }
            val cx = sxw(x + 0.5f, y + 0.5f); val cy = syw(x + 0.5f, y + 0.5f)
            if (sh != null) { pt.shader = sh; pt.color = Color.WHITE } else { pt.shader = null; pt.color = when (t) { 1 -> kolorWody(x, y, s); 2 -> Color.rgb(98 + h, 104 + h, 90 + h); else -> kolorTrawy(x, y) } }
            path.reset(); romb(cx, cy, 32f * z + 0.7f, 16f * z + 0.4f); cv.drawPath(path, pt)
            if (sh != null && t == 0) {
                if (shP != null && sasiadWody(s, x, y)) { pt.shader = shP; pt.color = Color.WHITE; cv.drawPath(path, pt) }
                else if (shZ != null) {
                    val dd = Math.min(Math.hypot(x - 6.0, y - 6.0), Math.hypot(x - 41.0, y - 41.0)).toFloat()
                    if (dd < 7.5f) { val a = ((1f - dd / 7.5f) * (0.55f + szum(x * 0.55f, y * 0.55f, 2) * 0.5f) * 255f).toInt().coerceIn(0, 255); if (a > 12) { pt.shader = shZ; pt.color = Color.argb(a, 255, 255, 255); cv.drawPath(path, pt) } }
                }
            }
        }
        pt.shader = null
        rysujBrzeg(cv, s, shP, shW, x0, y0, x1, y1)
        rysujZaglowki(cv, s)
        // las wokol mapy (dekoracja) - ciemna trawa
        val qx0 = Math.floor(xs.min().toDouble()).toInt() - 1; val qx1 = Math.ceil(xs.max().toDouble()).toInt() + 1
        val qy0 = Math.floor(ys.min().toDouble()).toInt() - 1; val qy1 = Math.ceil(ys.max().toDouble()).toInt() + 1
        pt.style = Paint.Style.FILL
        val poza = ArrayList<Int>()
        for (y in qy0..qy1) for (x in qx0..qx1) {
            if (x in 0..47 && y in 0..47) continue
            if (x < -14 || x > 61 || y < -14 || y > 61) continue
            val h = hasz(x, y) % 7 - 3
            if (shL != null) { pt.shader = shL; pt.color = Color.WHITE } else { pt.shader = null; pt.color = Color.rgb(38 + h, 82 + h * 2, 36 + h) }
            path.reset(); romb(sxw(x + 0.5f, y + 0.5f), syw(x + 0.5f, y + 0.5f), 32f * z + 0.7f, 16f * z + 0.4f); cv.drawPath(path, pt)
            poza.add((x + 100) * 1000 + (y + 100))
        }
        pt.shader = null
        // drogi ubitej ziemi miedzy Ratuszem a budynkami
        val rat = s.bud.values.firstOrNull { it.dr == 0 && it.typ == "ratusz" }
        if (rat != null) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 26f * z; if (shZ != null) { p.shader = shZ; p.color = Color.argb(215, 255, 255, 255) } else p.color = Color.argb(150, 160, 134, 90)
            val rx = rat.x + 1.5f; val ry = rat.y + 1.5f
            for (b in s.bud.values) {
                if (b.dr != 0 || b === rat || !b.gotowy) continue
                val bx = b.x + b.w / 2f; val by = b.y + b.h / 2f
                path.reset(); path.moveTo(sxw(rx, ry), syw(rx, ry)); path.lineTo(sxw(bx, by), syw(bx, by)); cv.drawPath(path, p)
            }
            p.strokeCap = Paint.Cap.BUTT; p.shader = null
        }
        // kepki trawy, kwiaty i blyski wody
        p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1.5f, 1.6f * z)
        val tt = (SystemClock.uptimeMillis() / 500).toInt()
        for (y in y0..y1) for (x in x0..x1) {
            val c = s.i(x, y); if (!s.odk[0][c]) continue
            val hs = hasz(x, y)
            if (s.ter[c].toInt() == 0 && s.zasId[c] == 0 && s.budId[c] == 0 && hs % 3 == 0 && false && !sasiadWody(s, x, y)) {
                val ox2 = 0.25f + (hs % 5) * 0.12f; val oy2 = 0.3f + ((hs / 5) % 5) * 0.1f
                val dn = if (hs % 11 == 0) KWIATY[(hs / 11) % 4] else TRAWY[(hs / 7) % 4]
                dekor(cv, dn, sxw(x + ox2, y + oy2), syw(x + ox2, y + oy2), 0.9f + (hs / 13 % 4) * 0.08f, 0f)
            } else if (s.ter[c].toInt() == 1 && (hs + tt) % 9 == 0) {
                val cx = sxw(x + 0.5f, y + 0.5f); val cy = syw(x + 0.5f, y + 0.5f)
                p.color = Color.argb(110, 210, 235, 255); cv.drawLine(cx - 8 * z, cy, cx + 6 * z, cy, p)
            }
        }
        // elementy do sortowania
        val items = ArrayList<It>()
        for (y in y0..y1) for (x in x0..x1) {
            val c = s.i(x, y); if (!s.odk[0][c]) continue
            val zz = s.zasoby[s.zasId[c]]
            if (zz != null) items.add(It(x + y + 1f, 1, zz))
            else if (s.pnie.contains(c)) items.add(It(x + y + 0.9f, 12, c))
            else if (s.ter[c].toInt() == 2) items.add(It(x + y + 1f, 2, c))
            else if (s.ter[c].toInt() == 0 && s.budId[c] == 0 && Math.min(Math.hypot(x - 6.0, y - 6.0), Math.hypot(x - 41.0, y - 41.0)) > 9.0) {
                val hd = hasz(x * 3 + 1, y * 7 + 2)
                if (sasiadWody(s, x, y)) { }
                else when (hd % 41) { 0 -> items.add(It(x + y + 1f, 11, Triple(KRZAKI[(hd / 41) % 4], x, y))); else -> {} }
            }
        }
        for (k in poza) {
            val x = k / 1000 - 100; val y = k % 1000 - 100; val h = hasz(x, y)
            if (h % 10 < 8) items.add(It(x + y + 1f, 6, k))
        }
        // plot i rekwizyty obozu (dekoracje)
        for (bz in 0..1) {
            val ex = if (bz == 0) 1f else -1f
            fun mx(x: Float) = if (bz == 0) x else 47f - x
            fun my(y: Float) = if (bz == 0) y else 47f - y
            if (bz == 1 && !s.odk[0][s.i(40, 40)]) continue
            var q = 2f
            while (q <= 11f) {
                if (!(q in 6f..8f)) { items.add(It(mx(2f) + my(q), 7, floatArrayOf(mx(2f), my(q), 0f))); items.add(It(mx(q) + my(2f), 7, floatArrayOf(mx(q), my(2f), 1f))) }
                q += 1f
            }
            items.add(It(mx(9.5f) + my(5.5f), 8, floatArrayOf(mx(9.5f), my(5.5f), bz.toFloat())))
            items.add(It(mx(3.6f) + my(9.4f), 9, floatArrayOf(mx(3.6f), my(9.4f), 0f)))
            items.add(It(mx(3.2f) + my(8.6f), 9, floatArrayOf(mx(3.2f), my(8.6f), 1f)))
            items.add(It(mx(4.2f) + my(8.9f), 9, floatArrayOf(mx(4.2f), my(8.9f), 2f)))
            items.add(It(mx(9.6f) + my(3.6f), 10, floatArrayOf(mx(9.6f), my(3.6f), bz.toFloat())))
        }
        for (b in s.bud.values) {
            var widac = false
            loop@ for (a in b.x until b.x + b.w) for (cc in b.y until b.y + b.h) if (s.odk[0][s.i(a, cc)]) { widac = true; break@loop }
            if (widac) items.add(It(b.x + b.y + (b.w + b.h) / 2f - 0.2f, 3, b))
        }
        for (u in s.jedn.values) {
            val ci = s.i(u.x.toInt().coerceIn(0, 47), u.y.toInt().coerceIn(0, 47))
            if (u.dr != 0 && !s.wid[0][ci]) continue
            items.add(It(if (u.typ == "wiesniak" && u.dr == 0) 1000f + u.x + u.y else u.x + u.y, 4, u))
        }
        for (m in s.smierci) if (m.typ != "wiesniak" && s.odk[0][s.i(m.x.toInt().coerceIn(0, 47), m.y.toInt().coerceIn(0, 47))]) items.add(It(m.x + m.y - 0.3f, 5, m))
        items.sortBy { it.d }
        val tms = SystemClock.uptimeMillis()
        for (it in items) try { when (it.k) {
            6 -> { val k = it.o as Int; val x = k / 1000 - 100; val y = k % 1000 - 100; val h = hasz(x, y); val nm = DRZEWA[h % DRZEWA.size]; val sk = 0.9f + (h / 7 % 5) * 0.06f
                   drzewoSprite(cv, nm, sxw(x + 0.5f + ((h / 3) % 5) * 0.08f - 0.16f, y + 0.5f), syw(x + 0.5f, y + 0.5f), sk) }
            7 -> { val a = it.o as FloatArray; plotek(cv, a[0], a[1]); if (a[2] == 0f) szczebel(cv, a[0], a[1], a[0], a[1] + 1f) else szczebel(cv, a[0], a[1], a[0] + 1f, a[1]) }
            11 -> { val tr = it.o as Triple<*, *, *>; val nm = tr.first as String; val x = tr.second as Int; val y = tr.third as Int; val h = hasz(x, y)
                   dekor(cv, nm, sxw(x + 0.5f + ((h / 3) % 5) * 0.06f - 0.12f, y + 0.5f), syw(x + 0.5f, y + 0.5f), 0.9f + (h / 7 % 4) * 0.07f, if (nm.startsWith("d_palma")) 14f else if (nm.startsWith("k_krzak") || nm.startsWith("p_krzak")) 16f else 0f) }
            8 -> { val a = it.o as FloatArray; ognisko(cv, a[0], a[1]) }
            9 -> { val a = it.o as FloatArray; if (a[2] == 1f) beczka(cv, a[0], a[1]) else worek(cv, a[0], a[1], if (a[2] == 0f) Color.rgb(214, 196, 150) else Color.rgb(196, 176, 130)) }
            10 -> { val a = it.o as FloatArray; sztandar(cv, a[0], a[1], if (a[2] == 0f) Color.rgb(46, 100, 210) else Color.rgb(200, 56, 52)) }
            1 -> rysujZasob(cv, it.o as OZas, s)
            12 -> { val c = it.o as Int; val x = c % Osada.SZER; val y = c / Osada.SZER; val h2 = hasz(y, x); dekor(cv, DRZEWA[h2 % DRZEWA.size] + "_l", sxw(x + 0.5f, y + 0.5f) - 6 * zoom, syw(x + 0.5f, y + 0.5f), 0.8f + (h2 / 5 % 4) * 0.06f, 0f) }
            2 -> {
                val c = it.o as Int; val x = c % 48; val y = c / 48
                rysujSkale(cv, sxw(x + 0.5f, y + 0.5f), syw(x + 0.5f, y + 0.5f) + 4 * zoom, 0, hasz(x, y) % 6)
            }
            3 -> rysujBud(cv, it.o as OBud, s)
            4 -> rysujJedn(cv, it.o as OJedn, s)
            5 -> {
                val m = it.o as OSmierc; val baza = if (m.typ == "lucznik") "lucznik" else "wlocznik"
                val mu = spr.jed[baza]; val bm = spr.pasek(baza, "die", "S", m.dr == 1)
                if (mu != null && bm != null) {
                    val n = mu.anims["die"] ?: 6; val age = (s.n - m.n) * Osada.DT; val f = Math.min(n - 1, (age / 0.17f).toInt())
                    val fx = sxw(m.x, m.y); val fy = syw(m.x, m.y)
                    src.set(f * mu.f, 0, (f + 1) * mu.f, mu.f); rr.set(fx - mu.ax * z, fy - mu.ay * z, fx - mu.ax * z + mu.f * z, fy - mu.ay * z + mu.f * z)
                    pb.alpha = if (age > 3f) ((4.5f - age) / 1.5f * 255).toInt().coerceIn(0, 255) else 255
                    cv.drawBitmap(bm, src, rr, pb); pb.alpha = 255
                }
            }
        }
        } catch (e: Exception) { JimiApp.zapiszBlad(context, e) }
        // strzaly
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.rgb(255, 240, 160)
        for (a in s.strzaly) cv.drawLine(sxw(a[0], a[1]), syw(a[0], a[1]) - 22 * z, sxw(a[2], a[3]), syw(a[2], a[3]) - 18 * z, p)
        // marker celu
        if (markX >= 0 && System.currentTimeMillis() - markT < 700) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.WHITE
            rr.set(sxw(markX, markY) - 16 * z, syw(markX, markY) - 8 * z, sxw(markX, markY) + 16 * z, syw(markX, markY) + 8 * z); cv.drawOval(rr, p)
        }
        // mgla
        val czarne = Path(); val mglawa = Path()
        for (y in y0..y1) for (x in x0..x1) {
            val c = s.i(x, y)
            if (s.odk[0][c] && s.wid[0][c]) continue
            val pp = if (!s.odk[0][c]) czarne else mglawa
            val cx = sxw(x + 0.5f, y + 0.5f); val cy = syw(x + 0.5f, y + 0.5f); val hw = 32f * z + 1f; val hh = 16f * z + 0.6f
            pp.moveTo(cx, cy - hh); pp.lineTo(cx + hw, cy); pp.lineTo(cx, cy + hh); pp.lineTo(cx - hw, cy); pp.close()
        }
        p.style = Paint.Style.FILL; p.color = Color.argb(115, 0, 0, 0); cv.drawPath(mglawa, p)
        p.color = Color.BLACK; cv.drawPath(czarne, p)
        // duch budynku
        val bt = budowa
        if (bt != null) {
            val t = Osada.BUD[bt]!!
            val gx = if (duchX >= 0) duchX else Math.round(wx(width / 2f, height / 2f) - t.w / 2f)
            val gy = if (duchY >= 0) duchY else Math.round(wy(width / 2f, height / 2f) - t.h / 2f)
            val ok = s.moze(bt, gx, gy) && (bt != "stocznia" || s.przyWodzie(gx, gy, t.w, t.h))
            p.style = Paint.Style.FILL; p.color = if (ok) Color.argb(120, 80, 220, 110) else Color.argb(120, 230, 70, 60)
            path.reset(); path.moveTo(sxw(gx.toFloat(), gy.toFloat()), syw(gx.toFloat(), gy.toFloat())); path.lineTo(sxw((gx + t.w).toFloat(), gy.toFloat()), syw((gx + t.w).toFloat(), gy.toFloat()))
            path.lineTo(sxw((gx + t.w).toFloat(), (gy + t.h).toFloat()), syw((gx + t.w).toFloat(), (gy + t.h).toFloat())); path.lineTo(sxw(gx.toFloat(), (gy + t.h).toFloat()), syw(gx.toFloat(), (gy + t.h).toFloat())); path.close()
            cv.drawPath(path, p)
            val sk = if (bt == "kuznia" || bt == "strzelnica") "koszary" else bt
            val sn = if (sk == "farma") "farma_e3" else sk + "_a" + s.era[0].coerceIn(0, 3); val mb = spr.bud[sn]; val bm = spr.budynek(sn, false)
            if (mb != null && bm != null) {
                val l = sxw(gx.toFloat(), gy.toFloat()) - mb.ax * z; val tp = syw(gx.toFloat(), gy.toFloat()) - mb.ay * z
                pb.alpha = 150; cv.drawBitmap(bm, null, RectF(l, tp, l + bm.width * z, tp + bm.height * z), pb); pb.alpha = 255
            }
        }
        // ramka zaznaczania
        if (trybRamka && ruszono) { p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.WHITE; cv.drawRect(Math.min(rx0, rx1), Math.min(ry0, ry1), Math.max(rx0, rx1), Math.max(ry0, ry1), p) }
        p.style = Paint.Style.FILL; p.shader = android.graphics.LinearGradient(0f, 0f, width * 0.6f, height * 0.7f, Color.argb(34, 255, 226, 150), Color.TRANSPARENT, Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.shader = null
        val wg = winieta
        if (wg != null) { p.style = Paint.Style.FILL; p.shader = wg; cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.shader = null }
        rysujMinimape(cv, s)
    }

    private val skalaCache = HashMap<Int, Bitmap>()
    private fun skalaBmp(typ: Int, wr: Int): Bitmap = skalaCache.getOrPut(typ * 100 + wr) { budujSkale(typ, wr) }

    /** Ścięte, kanciaste głazy z cieniowaniem od światła z lewej-góry (typ 0 pole skalne, 1 kamień, 2 złoto). Rysowane raz, potem skalowane. */
    private fun budujSkale(typ: Int, wr: Int): Bitmap {
        val w = if (typ == 0) 144 else 96; val hh = if (typ == 0) 112 else 76
        val rng = java.util.Random((typ * 1000 + wr * 77 + 5).toLong())
        val n = if (typ == 0) 6 else 4
        val bx = FloatArray(n); val by = FloatArray(n); val brx = FloatArray(n); val bry = FloatArray(n); val bh = FloatArray(n)
        val kat = Array(n) { FloatArray(7) }; val rk = Array(n) { FloatArray(7) }
        for (i in 0 until n) {
            val ang = rng.nextFloat() * 6.2832f; val rad = rng.nextFloat() * (if (typ == 0) 0.6f else 0.42f)
            bx[i] = w / 2f + Math.cos(ang.toDouble()).toFloat() * rad * w * 0.45f
            by[i] = hh * 0.64f + Math.sin(ang.toDouble()).toFloat() * rad * hh * 0.22f
            brx[i] = w * ((if (typ == 0) 0.12f else 0.17f) + rng.nextFloat() * 0.09f)
            bry[i] = brx[i] * (0.6f + rng.nextFloat() * 0.2f)
            bh[i] = brx[i] * (0.7f + rng.nextFloat() * 0.5f)
            for (k in 0 until 7) { kat[i][k] = k * 0.8976f + rng.nextFloat() * 0.5f; rk[i][k] = 0.82f + rng.nextFloat() * 0.3f }
        }
        val h = FloatArray(w * hh); val idx = IntArray(w * hh)
        for (y in 0 until hh) for (x in 0 until w) {
            var best = 0f; var bi = -1
            for (i in 0 until n) {
                val dx = (x - bx[i]) / brx[i]; val dy = (y - by[i]) / brx[i] / (bry[i] / brx[i])
                var d = 0f
                for (k in 0 until 7) { val v = (dx * Math.cos(kat[i][k].toDouble()).toFloat() + dy * Math.sin(kat[i][k].toDouble()).toFloat()) / rk[i][k]; if (v > d) d = v }
                if (d < 1f) { val hv = bh[i] * Math.pow((1f - d).toDouble(), 0.75).toFloat(); if (hv > best) { best = hv; bi = i } }
            }
            h[y * w + x] = best; idx[y * w + x] = bi
        }
        val bm = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888)
        val lx = -0.5f; val ly = -0.6f; val lz = 0.62f
        val baza = if (typ == 2) intArrayOf(128, 114, 96) else intArrayOf(158, 158, 166)
        for (y in 1 until hh - 1) for (x in 1 until w - 1) {
            val c = y * w + x; val hv = h[c]
            if (hv <= 0f) continue
            val gx = (h[c + 1] - h[c - 1]) / 2f; val gy = (h[c + w] - h[c - w]) / 2f
            val nl = Math.sqrt((gx * gx + gy * gy + 1f).toDouble()).toFloat()
            var sh = ((-gx * lx - gy * ly + lz) / nl).coerceIn(0f, 1.2f)
            val hs = (x * 73856093 xor y * 19349663) ushr 4 and 255
            val ns = 1f + ((hs / 255f) - 0.5f) * 0.16f
            val ao = 0.62f + 0.38f * Math.min(1f, hv / 9f)
            val f = (0.34f + 0.78f * sh) * ns * ao
            val tint = if (idx[c] >= 0) (idx[c] % 3 - 1) * 5 else 0
            val r = ((baza[0] + tint) * f).toInt().coerceIn(0, 255); val g = ((baza[1] + tint) * f).toInt().coerceIn(0, 255); val b = ((baza[2] + tint + 2) * f).toInt().coerceIn(0, 255)
            val al = Math.min(255, (hv * 70f).toInt())
            bm.setPixel(x, y, Color.argb(al, r, g, b))
        }
        if (typ == 2) {
            val cv2 = Canvas(bm); val pg = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0 until 9) {
                var tx = 0; var ty = 0; var ok = false
                for (t in 0 until 30) { tx = (w * 0.2f + rng.nextFloat() * w * 0.6f).toInt(); ty = (hh * 0.3f + rng.nextFloat() * hh * 0.55f).toInt(); if (h[ty * w + tx] > 3f) { ok = true; break } }
                if (!ok) continue
                val r = 4.5f + rng.nextFloat() * 4f
                pg.style = Paint.Style.FILL
                pg.shader = RadialGradient(tx - r * 0.35f, ty - r * 0.35f, r * 1.4f, Color.rgb(255, 244, 160), Color.rgb(184, 130, 14), Shader.TileMode.CLAMP)
                cv2.drawOval(RectF(tx - r, ty - r * 0.8f, tx + r, ty + r * 0.8f), pg); pg.shader = null
                pg.style = Paint.Style.STROKE; pg.strokeWidth = 1f; pg.color = Color.argb(140, 96, 60, 0)
                cv2.drawOval(RectF(tx - r, ty - r * 0.8f, tx + r, ty + r * 0.8f), pg)
                pg.style = Paint.Style.FILL; pg.color = Color.WHITE; cv2.drawCircle(tx - r * 0.35f, ty - r * 0.4f, 1.3f, pg)
            }
        }
        return bm
    }

    private fun rysujSkale(cv: Canvas, bx: Float, by: Float, typ: Int, wr: Int) {
        val bm = skalaBmp(typ, wr)
        val k = zoom * 0.5f; val w = bm.width * k; val hh = bm.height * k
        cienOwal(cv, bx + 4 * zoom, by + 3 * zoom, w * 0.32f, w * 0.1f, 70)
        rr.set(bx - w / 2f, by - hh * 0.64f, bx + w / 2f, by - hh * 0.64f + hh)
        cv.drawBitmap(bm, null, rr, pb)
    }

    private fun rnd(sd: Int, i: Int): Float = (((sd * 73856093) xor (i * 19349663)) ushr 5 and 255) / 255f

    /** Nieregularny głaz z cieniem, ciemniejszą dolną ścianą i połyskiem. */
    private fun glaz(cv: Canvas, cx: Float, cy: Float, r: Float, seed: Int, jasny: Int, ciemny: Int) {
        p.style = Paint.Style.FILL; p.shader = null; p.color = Color.argb(70, 0, 0, 0)
        rr.set(cx - r * 1.05f, cy - r * 0.3f, cx + r * 1.3f, cy + r * 0.3f); cv.drawOval(rr, p)
        val mx = cx; val my = cy - r * 0.5f; val n = 9
        val px = FloatArray(n); val py = FloatArray(n)
        path.reset()
        for (i in 0 until n) {
            val a = (i * 2.0 * Math.PI / n) + rnd(seed, 50) * 0.5
            val rad = r * (0.78f + 0.3f * rnd(seed, i))
            px[i] = mx + Math.cos(a).toFloat() * rad
            py[i] = my + Math.sin(a).toFloat() * rad * 0.74f
            if (i == 0) path.moveTo(px[i], py[i]) else path.lineTo(px[i], py[i])
        }
        path.close()
        p.shader = android.graphics.LinearGradient(mx - r, my - r * 0.7f, mx + r * 0.8f, my + r * 0.8f, jasny, ciemny, Shader.TileMode.CLAMP)
        cv.drawPath(path, p); p.shader = null
        val d = Path()
        d.moveTo(px[0], py[0]); for (i in 1..4) d.lineTo(px[i], py[i]); d.lineTo(mx - r * 0.1f, my + r * 0.1f); d.close()
        p.color = Color.argb(60, 0, 0, 0); cv.drawPath(d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1f, zoom * 1.2f); p.color = Color.argb(80, 0, 0, 0); cv.drawPath(path, p)
        p.style = Paint.Style.FILL; p.color = Color.argb(85, 255, 255, 255)
        rr.set(mx - r * 0.6f, my - r * 0.52f, mx - r * 0.05f, my - r * 0.2f); cv.drawOval(rr, p)
    }

    private fun samorodek(cv: Canvas, x: Float, y: Float, r: Float) {
        p.style = Paint.Style.FILL
        p.shader = android.graphics.RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f, Color.rgb(255, 242, 150), Color.rgb(186, 134, 16), Shader.TileMode.CLAMP)
        rr.set(x - r, y - r * 0.78f, x + r, y + r * 0.78f); cv.drawOval(rr, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1f, zoom); p.color = Color.argb(110, 110, 70, 0); cv.drawOval(rr, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE; cv.drawCircle(x - r * 0.35f, y - r * 0.35f, Math.max(1f, r * 0.2f), p)
    }

    private fun rysujZasob(cv: Canvas, zz: OZas, s: OSwiat) {
        val z = zoom; val cx = sxw(zz.x + 0.5f, zz.y + 0.5f); val cy = syw(zz.x + 0.5f, zz.y + 0.5f)
        when (zz.typ) {
            "drewno" -> {
                val h2 = hasz(zz.y, zz.x); val baza = DRZEWA[h2 % DRZEWA.size]
                if (zz.ile < 12f) { dekor(cv, baza + "_l", cx - 6 * z, cy, 0.8f + (h2 / 5 % 4) * 0.06f, 0f) } else {
                    val nazwa = if (zz.ile >= 70f) baza else if (zz.ile >= 34f) baza + "_p" else baza + "_g"
                    drzewoSprite(cv, nazwa, cx - 14 * z, cy - 6 * z, 0.8f + (h2 / 5 % 4) * 0.06f) }
            }
            "kamien" -> rysujSkale(cv, cx, cy + 2 * z, 1, hasz(zz.x, zz.y) % 5)
            "zloto" -> rysujSkale(cv, cx, cy + 2 * z, 2, hasz(zz.x, zz.y) % 5)
            "jedzenie" -> {
                val h0 = hasz(zz.x, zz.y); dekor(cv, if (h0 % 2 == 0) "p_krzak4" else "p_krzak5", cx, cy, 0.85f, 14f)
                p.style = Paint.Style.FILL
                val rs = java.util.Random(h0.toLong())
                // jagody tylko na krzaku: kilka gron po 3-4 owoce na liściach, bez rozsypanych po trawie
                for (gr in 0 until 5) { val ang = rs.nextFloat() * 6.283f; val rr0 = 0.25f + 0.6f * Math.sqrt(rs.nextFloat().toDouble()).toFloat()
                    val gx = cx + Math.cos(ang.toDouble()).toFloat() * 10f * rr0 * z; val gy = cy - 14f * z + Math.sin(ang.toDouble()).toFloat() * 7f * rr0 * z
                    for (j in 0 until 3 + rs.nextInt(2)) { val fx = gx + (rs.nextFloat() - 0.5f) * 3.6f * z; val fy = gy + (rs.nextFloat() - 0.5f) * 3.2f * z
                        p.color = Color.rgb(150, 22, 34); cv.drawCircle(fx, fy, 1.25f * z, p); p.color = Color.rgb(205, 44, 56); cv.drawCircle(fx - 0.2f * z, fy - 0.2f * z, 0.85f * z, p)
                        p.color = Color.argb(170, 255, 215, 205); cv.drawCircle(fx - 0.45f * z, fy - 0.45f * z, 0.3f * z, p) } }
            }
            "zwierzyna" -> {
                val h = hasz(zz.x, zz.y); val baza = if (h % 5 < 3) "sarna" else "owca"
                val mu = spr.jed[baza]
                val ranna = zz.ile < 146f
                if (ranna && !upadl.containsKey(zz.id)) { upadl[zz.id] = SystemClock.uptimeMillis(); graj("krzyk", 0.8f) }
                if (ranna && (SystemClock.uptimeMillis() - (upadl[zz.id] ?: 0L)) in 350L..520L && !upadlD.contains(zz.id)) { upadlD.add(zz.id); graj("upadek", 0.8f) }
                val tPad = if (ranna) (SystemClock.uptimeMillis() - (upadl[zz.id] ?: 0L)) else 0L
                if (ranna) {
                    val kr = Math.min(1f, tPad / 4000f); val rr0 = (6f + 10f * kr) * z
                    p.style = Paint.Style.FILL; p.color = Color.argb(150, 120, 12, 18); rr.set(cx - rr0 * 1.3f, cy - rr0 * 0.45f, cx + rr0 * 1.3f, cy + rr0 * 0.55f); cv.drawOval(rr, p)
                    p.color = Color.argb(170, 150, 18, 24); rr.set(cx - rr0 * 0.8f, cy - rr0 * 0.25f, cx + rr0 * 0.8f, cy + rr0 * 0.35f); cv.drawOval(rr, p)
                }
                // zwierzę żyje własnym cyklem 30 s: stoi ~10 s (rozgląda się, skubie trawę), przechodzi kawałek w losowym kierunku, znów stoi ~10 s, wraca
                val tz = SystemClock.uptimeMillis() / 1000f + (h % 97); val cyc = (tz / 30f).toInt(); val tc = tz % 30f
                val k0 = (h / 13 + cyc * 3) % 8; val kw = (h / 29 + cyc * 5 + 1) % 8
                var anim = "idle"; var kz = k0; var ox = 0f; var oy = 0f
                val rw = 26f * z
                fun wek(k: Int, sk: Float) { ox = Math.cos(k * Math.PI / 4).toFloat() * rw * sk; oy = Math.sin(k * Math.PI / 4).toFloat() * rw * 0.5f * sk }
                if (!ranna) when {
                    tc < 10f -> { anim = if (tc in 3f..8f) "graze" else "idle" }
                    tc < 13f -> { anim = "walk"; kz = kw; wek(kw, (tc - 10f) / 3f) }
                    tc < 23f -> { anim = if (tc in 16f..21f) "graze" else "idle"; kz = kw; wek(kw, 1f) }
                    tc < 26f -> { anim = "walk"; kz = (kw + 4) % 8; wek(kw, 1f - (tc - 23f) / 3f) }
                    else -> { anim = "idle"; kz = (kw + 4) % 8 }
                } else kz = (h / 13) % 8
                val bm = spr.pasek(baza, anim, SEKT[kz], false)
                if (mu != null && bm != null) {
                    val n = mu.anims[anim] ?: 4; val f = if (ranna) 0 else klatka(n, h % 17, if (anim == "walk") 110 else 180)
                    src.set(f * mu.f, 0, (f + 1) * mu.f, mu.f); rr.set(cx + ox - mu.ax * z, cy + oy - mu.ay * z, cx + ox - mu.ax * z + mu.f * z, cy + oy - mu.ay * z + mu.f * z); if (ranna) { val kat = Math.min(86f, tPad / 6f) * (if (h % 2 == 0) 1f else -1f); cv.save(); cv.rotate(kat, cx, cy); cv.scale(1f, 0.8f, cx, cy) ; cv.drawBitmap(bm, src, rr, pb); cv.restore() } else cv.drawBitmap(bm, src, rr, pb)
                } else { p.style = Paint.Style.FILL; p.color = Color.rgb(196, 150, 96); rr.set(cx - 12 * z, cy - 10 * z, cx + 10 * z, cy); cv.drawOval(rr, p) }
            }
            "ryby" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.argb(150, 255, 255, 255); rr.set(cx - 12 * z, cy - 5 * z, cx + 12 * z, cy + 5 * z); cv.drawOval(rr, p)
                p.style = Paint.Style.FILL; p.color = Color.rgb(215, 228, 242); rr.set(cx - 7 * z, cy - 3 * z, cx + 5 * z, cy + 3 * z); cv.drawOval(rr, p)
                path.reset(); path.moveTo(cx + 4 * z, cy); path.lineTo(cx + 10 * z, cy - 4 * z); path.lineTo(cx + 10 * z, cy + 4 * z); path.close(); cv.drawPath(path, p)
            }
        }
    }

    private fun rysujBud(cv: Canvas, b: OBud, s: OSwiat) {
        val z = zoom
        val typ = if (b.typ == "kuznia" || b.typ == "strzelnica") "koszary" else b.typ
        val nazwa = if (!b.gotowy) { if (b.postep < 0.33f) "fundament_${b.w}x${b.h}" else if (b.postep < 0.66f) (if (b.typ == "farma") "farma_e1" else typ + "_e1") else (if (b.typ == "farma") "farma_e2" else typ + "_e2") }
                    else if (typ == "farma") "farma_e3" else typ + "_a" + s.era[b.dr].coerceIn(0, 3)
        val nz = if (!b.gotowy && b.postep < 0.33f && b.typ == "farma") "farma_e0" else nazwa
        val mb = spr.bud[nz]; val bm = spr.budynek(nz, b.dr == 1)
        val tx = sxw(b.x.toFloat(), b.y.toFloat()); val ty = syw(b.x.toFloat(), b.y.toFloat())
        val pts = floatArrayOf(tx, ty, sxw((b.x + b.w).toFloat(), b.y.toFloat()), syw((b.x + b.w).toFloat(), b.y.toFloat()), sxw((b.x + b.w).toFloat(), (b.y + b.h).toFloat()), syw((b.x + b.w).toFloat(), (b.y + b.h).toFloat()), sxw(b.x.toFloat(), (b.y + b.h).toFloat()), syw(b.x.toFloat(), (b.y + b.h).toFloat()))
        var gora = ty
        p.style = Paint.Style.FILL; p.color = Color.argb(60, 10, 20, 10)
        path.reset(); path.moveTo(pts[0] + 10 * z, pts[1] + 5 * z); path.lineTo(pts[2] + 18 * z, pts[3] + 8 * z); path.lineTo(pts[4] + 18 * z, pts[5] + 8 * z); path.lineTo(pts[6] + 10 * z, pts[7] + 5 * z); path.close(); cv.drawPath(path, p)
        if (mb != null && bm != null) {
            val l = tx - mb.ax * z; val t = ty - mb.ay * z
            rr.set(l, t, l + bm.width * z, t + bm.height * z); cv.drawBitmap(bm, null, rr, pb); gora = t
            hitB.add(HB(b.id, RectF(rr), bm, b.dr, pts))
        } else {
            p.style = Paint.Style.FILL; p.color = if (b.dr == 0) Color.rgb(70, 120, 215) else Color.rgb(215, 80, 75)
            path.reset(); path.moveTo(pts[0], pts[1]); path.lineTo(pts[2], pts[3]); path.lineTo(pts[4], pts[5]); path.lineTo(pts[6], pts[7]); path.close(); cv.drawPath(path, p)
            hitB.add(HB(b.id, RectF(pts[6], pts[1], pts[2], pts[5]), null, b.dr, pts))
        }
        if (b.typ == "kuznia" || b.typ == "strzelnica") {
            p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; p.textSize = 13 * d * z.coerceIn(0.8f, 1.3f)
            p.color = Color.BLACK; cv.drawText(b.t.nazwa, (pts[0] + pts[4]) / 2f + 1, (pts[1] + pts[5]) / 2f + 1, p)
            p.color = Color.WHITE; cv.drawText(b.t.nazwa, (pts[0] + pts[4]) / 2f, (pts[1] + pts[5]) / 2f, p); p.isFakeBoldText = false
        }
        if (b.id == budWybr) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.rgb(250, 214, 60)
            path.reset(); path.moveTo(pts[0], pts[1]); path.lineTo(pts[2], pts[3]); path.lineTo(pts[4], pts[5]); path.lineTo(pts[6], pts[7]); path.close(); cv.drawPath(path, p)
        }
        val cxm = (pts[6] + pts[2]) / 2f
        if (!b.gotowy) { pasekPostepu(cv, cxm - 30 * z, gora + 6 * z, 60 * z, b.postep) }
        else if (b.hp < b.hpmax) pasek(cv, cxm - 25 * z, gora - 2 * z, 50 * z, b.hp / b.hpmax)
        if (b.kolejka.isNotEmpty() && b.dr == 0) { p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = 14 * d; p.isFakeBoldText = true; cv.drawText("+" + b.kolejka.size, cxm, gora + 14 * d, p); p.isFakeBoldText = false }
    }

    private fun pasekPostepu(cv: Canvas, x: Float, y: Float, w: Float, f: Float) {
        p.style = Paint.Style.FILL; p.color = Color.argb(200, 0, 0, 0); cv.drawRect(x, y, x + w, y + 5 * d, p)
        p.color = Color.rgb(250, 214, 60); cv.drawRect(x, y, x + w * f.coerceIn(0f, 1f), y + 5 * d, p)
    }

    private fun zbieranieReka(typ: String) = typ == "jedzenie" || typ == "zwierzyna" || typ == "ryby"

    /** Efekty pracy: jagody i mięso lecą do wieśniaka, wióry z drzewa, odłamki skały, iskry złota i budowy. */
    private fun efektPracy(cv: Canvas, u: OJedn, fx: Float, fy: Float, tsx: Float, tsy: Float, strona: Float, czas: Long) {
        val z = zoom
        p.style = Paint.Style.FILL
        if (u.rozkaz == 2 && zbieranieReka(u.typZ)) {
            val hx = fx - strona * 13 * z; val hy = fy + 1 * z
            val ty = tsy - 5 * z
            val ph = ((czas + u.id * 211) % 900) / 900f
            for (k in 0..1) {
                val q = (ph + k * 0.5f) % 1f
                val px = tsx + (hx - tsx) * q; val py = ty + (hy - ty) * q - Math.sin(q * Math.PI).toFloat() * 15 * z
                when (u.typZ) {
                    "jedzenie" -> { p.color = Color.rgb(214, 36, 70); cv.drawCircle(px, py, 2.8f * z, p); p.color = Color.argb(200, 255, 190, 200); cv.drawCircle(px - 0.8f * z, py - 0.9f * z, 0.9f * z, p) }
                    "zwierzyna" -> { p.color = Color.rgb(196, 62, 70); rr.set(px - 3.4f * z, py - 2.4f * z, px + 3.4f * z, py + 2.4f * z); cv.drawOval(rr, p); p.color = Color.rgb(238, 150, 150); rr.set(px - 2.4f * z, py - 1.8f * z, px + 1f * z, py); cv.drawOval(rr, p) }
                    else -> { p.color = Color.rgb(205, 220, 236); rr.set(px - 3.6f * z, py - 1.8f * z, px + 3.6f * z, py + 1.8f * z); cv.drawOval(rr, p) }
                }
            }
            if (u.typZ == "zwierzyna" && ph < 0.3f) {
                p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1.5f, 2f * z); p.color = Color.argb((255 * (1f - ph / 0.3f)).toInt(), 255, 255, 255)
                cv.drawLine(tsx - 7 * z, ty - 12 * z, tsx + 5 * z, ty - 2 * z, p); p.style = Paint.Style.FILL
            }
            // koszyk w ręku przy jagodach
            if (u.typZ == "jedzenie") { p.color = Color.rgb(150, 104, 52); rr.set(hx - 6f * z, hy - 4f * z, hx + 6f * z, hy + 3.5f * z); cv.drawOval(rr, p); p.color = Color.rgb(188, 140, 80); rr.set(hx - 6f * z, hy - 4f * z, hx + 6f * z, hy - 1f * z); cv.drawOval(rr, p)
                p.color = Color.rgb(214, 36, 70); cv.drawCircle(hx - 2f * z, hy - 3f * z, 1.9f * z, p); cv.drawCircle(hx + 1.5f * z, hy - 3.4f * z, 1.9f * z, p); cv.drawCircle(hx + 3.6f * z, hy - 2.6f * z, 1.7f * z, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1f, 1.2f * z); p.color = Color.rgb(120, 80, 38); rr.set(hx - 5f * z, hy - 10f * z, hx + 5f * z, hy - 1f * z); cv.drawArc(rr, 180f, 180f, false, p); p.style = Paint.Style.FILL }
            return
        }
        if (u.rozkaz == 6) return
        // uderzenia narzędziem: odpryski
        val ph = ((czas + u.id * 137) % 700) / 700f
        if (ph > 0.55f) return
        val q = ph / 0.55f
        val kol = if (u.rozkaz == 3) Color.rgb(214, 170, 110) else when (u.typZ) { "drewno" -> Color.rgb(196, 150, 90); "kamien" -> Color.rgb(190, 190, 198); "zloto" -> Color.rgb(255, 224, 70); else -> Color.rgb(214, 170, 110) }
        p.color = Color.argb((255 * (1f - q)).toInt(), Color.red(kol), Color.green(kol), Color.blue(kol))
        for (k in 0..3) {
            val dx = (k - 1.5f) * 6f * z * q * 1.6f
            cv.drawCircle(tsx + dx - strona * 8 * z, tsy - 6 * z - Math.sin(q * Math.PI).toFloat() * (7 + k * 2) * z, 1.8f * z, p)
        }
    }

    /** Co wieśniak niesie: kłody (drwal), mięso (myśliwy), kosz z rybami, kosz z jagodami, kosz ze złotem, kamień. */
    // ---- dzwieki pracy i polowania ----
    var dzwieki = true
    private val sp = android.media.SoundPool.Builder().setMaxStreams(6).setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val sid = HashMap<String, Int>()
    private val sOk = HashSet<Int>()
    private val sOstatni = HashMap<Int, Long>()
    private var sBudzet = 0L; private var sLicz = 0
    init {
        sp.setOnLoadCompleteListener { _, id, st -> if (st == 0) sOk.add(id) }
        for ((k, r) in listOf("chop" to R.raw.osada_s_chop, "mine" to R.raw.osada_s_mine, "build" to R.raw.osada_s_build, "berry" to R.raw.osada_s_berry, "fish" to R.raw.osada_s_fish, "farm" to R.raw.osada_s_farm, "hunt" to R.raw.osada_s_hunt, "krzyk" to R.raw.osada_s_krzyk, "upadek" to R.raw.osada_s_upadek)) sid[k] = sp.load(c, r, 1)
    }
    private fun graj(nazwa: String, gl: Float = 0.5f) {
        if (!dzwieki) return
        val now = SystemClock.uptimeMillis(); if (now - sBudzet > 100) { sBudzet = now; sLicz = 0 }; if (sLicz >= 3) return; sLicz++
        val id = sid[nazwa] ?: return; if (!sOk.contains(id)) return
        sp.play(id, gl, gl, 1, 0, 0.92f + (now % 17) / 100f)
    }
    private fun graPracy(u: OJedn) {
        val now = SystemClock.uptimeMillis(); val ost = sOstatni[u.id] ?: 0L
        if (now - ost < 1250L + (u.id * 53) % 300) return; sOstatni[u.id] = now
        val s = sw
        val k = if (u.rozkaz == 3) "build" else if (u.rozkaz == 6) "farm" else when (u.typZ) {
            "drewno" -> "chop"; "kamien", "zloto" -> "mine"; "ryby" -> "fish"
            "zwierzyna" -> if ((s?.zasoby?.get(u.cel)?.ile ?: 0f) < 146f) "farm" else "hunt"
            else -> "berry" }
        graj(k, if (k == "hunt") 0.7f else 0.45f)
    }

    private fun noszony(cv: Canvas, typ: String, ax: Float, ay: Float, z: Float) {
        val nm = when (typ) { "drewno" -> "n_drewno"; "zwierzyna" -> "n_mieso"; "ryby" -> "n_ryby"; "jedzenie" -> "n_jagody"; "zloto" -> "n_zloto"; else -> "n_kamien" }
        dekor(cv, nm, ax, ay + 3 * z, if (nm == "n_mieso") 0.5f else 1f, 0f)
    }

    private fun rysujJedn(cv: Canvas, u: OJedn, s: OSwiat) {
        val z = zoom; val fx = sxw(u.x, u.y); val fy = syw(u.x, u.y)
        if (u.typ == "lodz") { rysujLodz(cv, u, s, fx, fy, z); return }
        // kierunek: gdy jednostka idzie po ścieżce, liczymy kierunek wprost do następnego
        // punktu ścieżki (ten sam cel co ruch() w OsadaSwiat) - niezależnie od tego, czy w
        // tej konkretnej klatce rysowania pozycja faktycznie zdążyła się już zmienić.
        // Liczenie z samej delty pozycji między klatkami bywa niestabilne (tiki symulacji
        // i klatki rysowania nie zawsze są zsynchronizowane 1:1), przez co postać potrafiła
        // "zamarznąć" w jednym kierunku mimo realnego ruchu w inną stronę ("chodzenie bokiem").
        val o = ost[u.id]
        var kd = kier[u.id] ?: (if (u.dr == 0) 2 else 6)
        if (u.sciezka.isNotEmpty()) {
            val c = u.sciezka[0]
            val ddx = c % Osada.SZER + 0.5f - u.x; val ddy = c / Osada.SZER + 0.5f - u.y
            if (ddx * ddx + ddy * ddy > 1e-4f) kd = kierunek(ddx, ddy)
        } else if (o != null) { val dx = u.x - o[0]; val dy = u.y - o[1]; if (dx * dx + dy * dy > 1e-5f) kd = kierunek(dx, dy) }
        if (u.rozkaz == 4 && u.sciezka.isEmpty()) {
            val tx: Float; val ty: Float
            if (u.celBud) { val b = s.bud[u.cel]; tx = (b?.x ?: 0) + (b?.w ?: 0) / 2f; ty = (b?.y ?: 0) + (b?.h ?: 0) / 2f } else { val w = s.jedn[u.cel]; tx = w?.x ?: u.x; ty = w?.y ?: u.y }
            if ((tx - u.x) * (tx - u.x) + (ty - u.y) * (ty - u.y) > 0.01f) kd = kierunek(tx - u.x, ty - u.y)
        }
        val wojsko = u.typ != "wiesniak"
        // cel pracy wieśniaka (zasób, budowa, farma): patrzy w jego stronę
        var tgx = u.x; var tgy = u.y; var praca = false
        if (!wojsko && u.sciezka.isEmpty() && (u.rozkaz == 2 || u.rozkaz == 3 || u.rozkaz == 6)) {
            if (u.rozkaz == 2) { val zs = s.zasoby[u.cel]; if (zs != null) { tgx = zs.x + 0.5f; tgy = zs.y + 0.5f; praca = true } }
            else { val bb = s.bud[u.cel]; if (bb != null) { tgx = bb.x + bb.w / 2f; tgy = bb.y + bb.h / 2f; praca = true } }
            if (praca && (tgx - u.x) * (tgx - u.x) + (tgy - u.y) * (tgy - u.y) > 0.01f) kd = kierunek(tgx - u.x, tgy - u.y)
        }
        kier[u.id] = kd; ost[u.id] = floatArrayOf(u.x, u.y)
        val baza = if (!wojsko) "rolnik" else if (u.typ == "lucznik") "lucznik" else if (u.typ == "jezdziec") "jezdziec" else "wlocznik"
        val rusza = u.sciezka.isNotEmpty() || u.dosun || (o != null && ((u.x - o[0]) * (u.x - o[0]) + (u.y - o[1]) * (u.y - o[1]) > 1e-5f))
        var anim = "idle"; var f = 0
        val mu = spr.jed[baza]
        if (mu != null) {
            if (!wojsko) {
                anim = if (rusza) "walk" // niesienie: zwykły chód + ładunek rysowany w kodzie (sprite „walk_berry” machał rękami)
                    else if (u.rozkaz == 6) "farm" else if (u.rozkaz == 3) "build"
                    else if (u.rozkaz == 2 && praca) when (u.typZ) {
                        "drewno" -> "chop"
                        "kamien", "zloto" -> "mine"
                        "ryby" -> "fish"
                        "jedzenie" -> "gather_berry"
                        "zwierzyna" -> if ((s.zasoby[u.cel]?.ile ?: 0f) < 146f) "gather_berry" else if ((SystemClock.uptimeMillis() + u.id * 211) % 4800 < 2400) "hunt" else "gather_berry"
                        else -> "gather_berry"
                    } else "idle"
            } else {
                anim = if (u.rozkaz == 4 && !rusza && u.cd > 0f) (if (u.typ == "lucznik") "shoot" else "attack") else if (rusza) "walk" else "idle"
            }
            val n = mu.anims[anim] ?: 1
            f = if (anim == "attack" || anim == "shoot") { val t = Osada.JEDN[u.typ]!!.tempo; ((1f - u.cd / t).coerceIn(0f, 0.999f) * n).toInt() } else klatka(n, u.id, if (anim == "idle") 220 else 100)
        }
        val jezdziec = false
        val skala = if (jezdziec) 1.15f else 1f
        val uy = if (jezdziec) fy - 9 * z else fy
        if (jezdziec) {
            p.style = Paint.Style.FILL; p.color = Color.rgb(112, 78, 46); rr.set(fx - 20 * z, fy - 12 * z, fx + 20 * z, fy + 4 * z); cv.drawOval(rr, p)
            p.color = Color.rgb(90, 62, 36); cv.drawCircle(fx + (if (kd in 0..2 || kd == 7) 18 else -18) * z, fy - 10 * z, 5 * z, p)
        }
        // pierscien zaznaczenia
        if (u.id in ids) { p.style = Paint.Style.STROKE; p.strokeWidth = 3f * d / 2.6f + 1.5f; p.color = Color.rgb(250, 214, 60); rr.set(fx - 15 * z, fy - 7 * z, fx + 15 * z, fy + 7 * z); cv.drawOval(rr, p) }
        val bm = if (mu != null) spr.pasek(baza, anim, SEKT[kd], u.dr == 1) else null
        var gora = fy - 40 * z
        val budowa = praca && !rusza && u.rozkaz == 3
        val ogrod = praca && !rusza && u.rozkaz == 6
        val zbieranie = false && praca && !rusza && mu != null && ((u.rozkaz == 2 && (u.typZ == "jedzenie" || u.typZ == "ryby")) || u.rozkaz == 3 || u.rozkaz == 6)
        val tsx = sxw(tgx, tgy); val tsy = syw(tgx, tgy)
        val strona = if (tsx >= fx) 1f else -1f
        val czas = SystemClock.uptimeMillis()
        // ładunek (kosz, drewno…) niesiony z przodu, na wysokości brzucha; gdy idzie tyłem do widza, rysujemy go PRZED postacią, żeby ciało go częściowo zasłaniało
        val niesie = u.ile > 0f && !wojsko && rusza
        val tzNiesie = if (u.nosi == "jedzenie") u.typZ else u.nosi
        val katN = Math.toRadians(kd * 45.0)
        val nxN = fx + Math.cos(katN).toFloat() * 7 * z; val nyN = fy - 21 * z + Math.sin(katN).toFloat() * 3 * z
        if (niesie && kd in 5..7) noszony(cv, tzNiesie, nxN, nyN, z)
        if (mu != null && bm != null) {
            src.set(f * mu.f, 0, (f + 1) * mu.f, mu.f)
            val l = fx - mu.ax * z * skala; val t = uy - mu.ay * z * skala
            rr.set(l, t, l + mu.f * z * skala, t + mu.f * z * skala)
            if (zbieranie) {
                // własna animacja: przysiad i schylenie (nogi ściśnięte, tułów obracany w biodrach), podniesienie, pauza
                val ph = ((czas + u.id * 211) % 1200) / 1200f
                val lowy = u.typZ == "zwierzyna" && !budowa && !ogrod && (czas + u.id * 211) % 3200 < 1500
                val b = if (lowy) 0f else if (budowa) 0.75f else if (ogrod) 0.5f else if (u.typZ == "ryby") 0.18f else (when { ph < 0.35f -> Math.sin(ph / 0.35f * Math.PI / 2).toFloat(); ph < 0.55f -> 1f; ph < 0.9f -> Math.cos((ph - 0.55f) / 0.35f * Math.PI / 2).toFloat(); else -> 0f }) * (if (u.typZ == "jedzenie") 0.45f else 1f)
                val k = z * skala; val lewo = fx - mu.ax * k
                val knee = 53f; val hip = 44f
                // kierunek schylania = w strone celu: bok ekranu -> obrot, do/od widza -> przysiad (kolana do przodu)
                val dxs = tsx - fx; val dys = tsy - fy; val dlen = Math.max(1f, Math.hypot(dxs.toDouble(), (dys * 2f).toDouble()).toFloat())
                val hf = Math.abs(dxs) / dlen
                val a1 = strona * (if (ogrod) 0.1f else 0.5f) * b * hf; val a2 = -strona * (if (ogrod) 0.25f else 1.0f) * b * hf; val a3 = strona * (3f + 40f * b) * hf
                val sq = if (ogrod) 1f - 0.1f * (1f - hf) else 1f - 0.34f * b * (1f - hf)
                val ls = (mu.ay - knee) * k; val lt = (knee - hip) * k
                val kx = fx + ls * Math.sin(a1.toDouble()).toFloat(); val ky = uy - ls * Math.cos(a1.toDouble()).toFloat()
                val hx2 = kx + lt * Math.sin(a2.toDouble()).toFloat(); val hy2 = ky - lt * Math.cos(a2.toDouble()).toFloat()
                cienOwal(cv, fx + 5 * z, fy, 14 * z, 5 * z, 60)
                // ręka sięgająca po krzak rysowana POD ciałem: jak druga ręka zza tułowia, nie dubluje ręki ze sprite'a
                if (!lowy && !ogrod && !budowa && !(u.typZ == "ryby" && u.rozkaz == 2) && b > 0.05f) {
                    val ra = Math.toRadians(a3.toDouble())
                    val sx = hx2 + 15 * k * Math.sin(ra).toFloat(); val sy = uy + (hy2 + 0f - 15 * k * Math.cos(ra).toFloat() - uy) * sq
                    var ex = fx + (tsx - fx) * 0.5f; var ey = fy + (tsy - fy) * 0.5f + 1 * z - (if (u.typZ == "jedzenie") 16 * z else 0f) // jagody rosną na wysokości piersi
                    val dl = Math.hypot((ex - sx).toDouble(), (ey - sy).toDouble()).toFloat(); val maks = 21 * k
                    if (dl > maks) { ex = sx + (ex - sx) * maks / dl; ey = sy + (ey - sy) * maks / dl }
                    val mx = (sx + ex) / 2f - strona * 2 * k * b; val my = (sy + ey) / 2f
                    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = 3.4f * k; p.color = Color.rgb(236, 238, 242); cv.drawLine(sx, sy, mx, my, p)
                    p.strokeWidth = 2.6f * k; p.color = Color.rgb(226, 178, 140); cv.drawLine(mx, my, ex, ey, p)
                    p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT; p.color = Color.rgb(226, 178, 140); cv.drawCircle(ex, ey, 1.9f * k, p)
                    if (b > 0.9f && u.typZ == "jedzenie") { p.color = Color.rgb(214, 36, 70); cv.drawCircle(ex, ey, 1.4f * k, p) }
                }
                cv.save(); cv.scale(1f, sq, fx, uy)
                val x0 = f * mu.f; val sz = 50
                // goleń: obrót w kostce
                src.set(x0, knee.toInt(), x0 + sz, mu.f); rr.set(lewo, uy + (knee - mu.ay) * k, lewo + sz * k, uy + (mu.f - mu.ay) * k)
                cv.save(); cv.rotate(Math.toDegrees(a1.toDouble()).toFloat(), fx, uy); cv.drawBitmap(bm, src, rr, pb); cv.restore()
                // udo: obrót w kolanie
                val k0y = uy + (knee - mu.ay) * k
                src.set(x0, hip.toInt(), x0 + sz, knee.toInt() + 2); rr.set(lewo, uy + (hip - mu.ay) * k, lewo + sz * k, k0y + 2 * k)
                cv.save(); cv.translate(kx - fx, ky - k0y); cv.rotate(Math.toDegrees(a2.toDouble()).toFloat(), fx, k0y); cv.drawBitmap(bm, src, rr, pb); cv.restore()
                // tułów i głowa: obrót w biodrach
                val h0y = uy + (hip - mu.ay) * k
                src.set(x0, 0, x0 + sz, hip.toInt() + 2); rr.set(lewo, uy - mu.ay * k, lewo + sz * k, h0y + 2 * k)
                cv.save(); cv.translate(hx2 - fx, hy2 - h0y); cv.rotate(a3, fx, h0y); cv.drawBitmap(bm, src, rr, pb); cv.restore()
                cv.restore()
                // ręka sięgająca po krzak / zwierzynę (jak u człowieka zbierającego jagody)
                if (lowy) {
                    // polowanie: wykrok, włócznia zamachem nad ramieniem i pchnięcie w stronę zwierzyny, druga ręka wyciągnięta
                    val sw = ((czas + u.id * 211) % 3200) / 1500f
                    val wyrzut = if (sw < 0.55f) sw / 0.55f else 1f - (sw - 0.55f) / 0.45f * 0.3f
                    val sx = fx + strona * 5 * k; val sy = uy - 30 * k
                    val dl = Math.max(1f, Math.hypot((tsx - fx).toDouble(), (tsy - fy).toDouble()).toFloat())
                    val ux = (tsx - fx) / dl; val uy2 = (tsy - fy) / dl
                    val bx = sx - ux * 12 * k * (1f - wyrzut) - strona * 3 * k; val by = sy - 10 * k * (1f - wyrzut) - uy2 * 6 * k
                    val tx = bx + ux * 34 * k; val ty = by + uy2 * 17 * k - 3 * k * (1f - wyrzut)
                    val hx = bx + ux * 8 * k; val hy = by + uy2 * 4 * k
                    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = 1.7f * k; p.color = Color.rgb(125, 84, 44); cv.drawLine(bx - ux * 14 * k, by - uy2 * 7 * k, tx, ty, p)
                    p.strokeWidth = 2.2f * k; p.color = Color.rgb(205, 208, 215); cv.drawLine(tx, ty, tx + ux * 5 * k, ty + uy2 * 2.5f * k, p)
                    p.strokeWidth = 3.2f * k; p.color = Color.rgb(226, 178, 140); cv.drawLine(sx, sy, hx, hy, p)
                    p.strokeWidth = 3.0f * k; cv.drawLine(fx - strona * 3 * k, uy - 30 * k, fx + strona * 12 * k, uy - 24 * k, p)
                    p.strokeCap = Paint.Cap.BUTT
                } else if (u.typZ == "ryby" && u.rozkaz == 2) {
                    // wędkarz: stoi na brzegu, lekko pochylony, wędka nad wodą ze spławikiem; co kilka sekund szarpnięcie
                    val ra = Math.toRadians(a3.toDouble())
                    val sx = hx2 + 14 * k * Math.sin(ra).toFloat(); val sy = uy + (hy2 - 14 * k * Math.cos(ra).toFloat() - uy) * sq
                    val dl = Math.max(1f, Math.hypot((tsx - fx).toDouble(), (tsy - fy).toDouble()).toFloat())
                    val ux = (tsx - fx) / dl; val uy2 = (tsy - fy) / dl
                    val cykl = ((czas + u.id * 311) % 5200) / 5200f
                    val szarp = if (cykl in 0.82f..0.92f) 1f else 0f
                    val hx0 = sx + ux * 9 * k; val hy0 = sy + uy2 * 4.5f * k + 3 * k
                    val tx = hx0 + ux * 22 * k; val ty = hy0 + uy2 * 11 * k - (20 - 8 * szarp) * k
                    val wx = tsx - ux * 4 * z; val wy = tsy + 2 * z + Math.sin(czas / 420.0 + u.id).toFloat() * 1.2f * z
                    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = 1.8f * k; p.color = Color.rgb(120, 82, 44); cv.drawLine(hx0 - ux * 5 * k, hy0 - uy2 * 2.5f * k + 2 * k, tx, ty, p)
                    p.strokeWidth = 3.2f * k; p.color = Color.rgb(236, 238, 242); cv.drawLine(sx, sy, hx0, hy0, p)
                    p.strokeWidth = 0.9f * k; p.color = Color.argb(200, 235, 235, 235); cv.drawLine(tx, ty, wx, wy, p)
                    p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
                    p.color = Color.rgb(226, 178, 140); cv.drawCircle(hx0, hy0, 1.9f * k, p)
                    p.color = Color.rgb(225, 45, 45); cv.drawCircle(wx, wy, 2.2f * k, p)
                    p.color = Color.WHITE; cv.drawCircle(wx, wy - 1.8f * k, 1.4f * k, p)
                } else if (ogrod) {
                    // ogrodnik: schylony, obiema rękami motyka, rąbie ziemię; słomkowy kapelusz
                    val ra = Math.toRadians(a3.toDouble())
                    val sx = hx2 + 14 * k * Math.sin(ra).toFloat(); val sy = uy + (hy2 - 14 * k * Math.cos(ra).toFloat() - uy) * sq
                    val sw = Math.sin((czas + u.id * 131) / 260.0).toFloat() * 0.5f + 0.5f
                    val ex = fx + strona * (16 + 6 * sw) * k; val ey = fy - (2 + 7 * (1 - sw)) * k
                    val gx = sx - strona * 4 * k; val gy = sy - (6 + 8 * (1 - sw)) * k
                    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = 1.8f * k; p.color = Color.rgb(120, 82, 44); cv.drawLine(gx, gy, ex, ey, p)
                    p.strokeWidth = 3.2f * k; p.color = Color.rgb(226, 178, 140); cv.drawLine(sx, sy, (sx + ex) / 2f, (sy + ey) / 2f, p)
                    p.strokeWidth = 2.2f * k; p.color = Color.rgb(80, 82, 88); cv.drawLine(ex, ey, ex + strona * 3 * k, ey + 1.5f * k, p)
                    p.style = Paint.Style.FILL; p.color = Color.rgb(222, 190, 110)
                    val hxk = hx2 + 33 * k * Math.sin(ra).toFloat(); val hyk = uy + (hy2 - 33 * k * Math.cos(ra).toFloat() - uy) * sq
                    cv.drawOval(hxk - 11 * k, hyk - 4 * k, hxk + 11 * k, hyk + 3 * k, p)
                    p.color = Color.rgb(200, 164, 86); cv.drawOval(hxk - 6 * k, hyk - 8 * k, hxk + 6 * k, hyk - 1 * k, p)
                    p.strokeCap = Paint.Cap.BUTT
                } else if (budowa) {
                    // kleczy na jednym kolanie, młotek unosi nad głowę i opuszcza w stronę budowy
                    val ra = Math.toRadians(a3.toDouble())
                    val sx = hx2 + 12 * k * Math.sin(ra).toFloat(); val sy = uy + (hy2 - 12 * k * Math.cos(ra).toFloat() - uy) * sq
                    val sw = Math.sin((czas + u.id * 97) / 140.0).toFloat() * 0.5f + 0.5f
                    val ex = sx + strona * (6 + 10 * (1 - sw)) * k; val ey = sy - (14 * sw - 2) * k
                    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = 3.4f * k; p.color = Color.rgb(236, 238, 242); cv.drawLine(sx, sy, ex, ey, p)
                    p.strokeWidth = 1.6f * k; p.color = Color.rgb(110, 75, 40); cv.drawLine(ex, ey, ex + strona * 5 * k, ey - 8 * k * (0.4f + 0.6f * sw), p)
                    p.style = Paint.Style.FILL; p.color = Color.rgb(90, 92, 98)
                    cv.drawRect(ex + strona * 5 * k - 3 * k, ey - 8 * k * (0.4f + 0.6f * sw) - 2 * k, ex + strona * 5 * k + 3 * k, ey - 8 * k * (0.4f + 0.6f * sw) + 1.5f * k, p)
                    p.strokeCap = Paint.Cap.BUTT
                }
            } else cv.drawBitmap(bm, src, rr, pb)
            gora = uy - (mu.ay - 22) * z * skala
        } else {
            p.style = Paint.Style.FILL; p.color = if (u.dr == 0) Color.rgb(50, 115, 235) else Color.rgb(225, 65, 60); cv.drawCircle(fx, fy - 12 * z, 10 * z, p)
        }
        if (praca && !rusza && !wojsko) { efektPracy(cv, u, fx, fy, tsx, tsy, strona, czas); if (fx > 0f && fx < width && fy > 0f && fy < height) graPracy(u) }
        if (niesie && kd !in 5..7) noszony(cv, tzNiesie, nxN, nyN, z) // idzie bokiem albo do widza: ładunek przed nim, na wierzchu
        if (false) { val tz = if (u.nosi == "jedzenie") u.typZ else u.nosi; if (tz == "zwierzyna") noszony(cv, tz, fx + 10 * z, gora + 40 * z, z) else if (tz == "ryby" || tz == "jedzenie" || tz == "zloto") noszony(cv, tz, fx + 12 * z, gora + 41 * z, z) else noszony(cv, tz, fx + 9 * z, gora + 21 * z, z) }
        val hpm = s.st(u.dr, u.typ, "hp")
        if (u.hp < hpm || ids.contains(u.id)) pasek(cv, fx - 14 * z, gora - 2 * z, 28 * z, u.hp / hpm)
        hitU.add(HU(u.id, RectF(fx - 15 * z, fy - 46 * z, fx + 15 * z, fy + 8 * z), u.dr))
    }

    /** Prosta proceduralna żaglówka (łódź) – kadłub + maszt + żagiel, bez spritów. */
    private fun rysujLodz(cv: Canvas, u: OJedn, s: OSwiat, fx: Float, fy: Float, z: Float) {
        val o = ost[u.id]
        var kd = kier[u.id] ?: (if (u.dr == 0) 2 else 6)
        if (o != null) { val dx = u.x - o[0]; val dy = u.y - o[1]; if (dx * dx + dy * dy > 1e-5f) kd = kierunek(dx, dy) }
        kier[u.id] = kd; ost[u.id] = floatArrayOf(u.x, u.y)
        val ang = kd * 45f
        val hull = if (u.dr == 0) Color.rgb(96, 70, 46) else Color.rgb(110, 50, 46)
        cienOwal(cv, fx, fy + 2 * z, 15 * z, 6 * z, 70)
        cv.save(); cv.rotate(ang, fx, fy)
        p.style = Paint.Style.FILL; p.color = hull
        path.reset(); path.moveTo(fx - 14 * z, fy); path.lineTo(fx + 14 * z, fy); path.lineTo(fx + 8 * z, fy + 7 * z); path.lineTo(fx - 8 * z, fy + 7 * z); path.close()
        cv.drawPath(path, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = Math.max(1f, 1.2f * z); p.color = Color.rgb(60, 42, 26); cv.drawPath(path, p)
        p.style = Paint.Style.FILL; p.color = Color.rgb(70, 50, 30); cv.drawRect(fx - 1f * z, fy - 26 * z, fx + 1f * z, fy, p)
        p.color = Color.rgb(240, 238, 230)
        path.reset(); path.moveTo(fx + 1f * z, fy - 25 * z); path.lineTo(fx + 1f * z, fy - 4 * z); path.lineTo(fx + 13 * z, fy - 8 * z); path.close()
        cv.drawPath(path, p)
        cv.restore()
        if (u.id in ids) { p.style = Paint.Style.STROKE; p.strokeWidth = 3f * d / 2.6f + 1.5f; p.color = Color.rgb(250, 214, 60); rr.set(fx - 16 * z, fy - 8 * z, fx + 16 * z, fy + 8 * z); cv.drawOval(rr, p); p.style = Paint.Style.FILL }
        val hpm = s.st(u.dr, u.typ, "hp")
        if (u.hp < hpm || ids.contains(u.id)) pasek(cv, fx - 14 * z, fy - 34 * z, 28 * z, u.hp / hpm)
        hitU.add(HU(u.id, RectF(fx - 16 * z, fy - 28 * z, fx + 16 * z, fy + 10 * z), u.dr))
    }

    // ------------------------------------------------------------ minimapa
    private val mw get() = 112f * d
    private val mk get() = mw / 96f
    private val mLewo get() = 6f * d
    private val mGora get() = height - 6f * d - mk * 48f

    private fun rysujMinimape(cv: Canvas, s: OSwiat) {
        val now = SystemClock.uptimeMillis()
        if (mini == null) mini = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        if (now - miniT > 350) {
            miniT = now; val b = mini!!
            for (y in 0 until 48) for (x in 0 until 48) {
                val c = s.i(x, y)
                b.setPixel(x, y, if (!s.odk[0][c]) Color.BLACK else when (s.ter[c].toInt()) { 1 -> Color.rgb(34, 82, 150); 2 -> Color.rgb(118, 118, 126); else -> if (s.zasId[c] != 0 && s.zasoby[s.zasId[c]]?.typ == "drewno") Color.rgb(30, 84, 40) else Color.rgb(66, 122, 52) })
            }
            for (bb in s.bud.values) { if (bb.dr != 0 && !s.odk[0][s.i(bb.x, bb.y)]) continue; for (a in bb.x until bb.x + bb.w) for (cc in bb.y until bb.y + bb.h) b.setPixel(a, cc, if (bb.dr == 0) Color.rgb(90, 150, 255) else Color.rgb(255, 90, 80)) }
            for (u in s.jedn.values) { val ux = u.x.toInt().coerceIn(0, 47); val uy = u.y.toInt().coerceIn(0, 47); if (u.dr != 0 && !s.wid[0][s.i(ux, uy)]) continue; b.setPixel(ux, uy, if (u.dr == 0) Color.rgb(170, 210, 255) else Color.rgb(255, 160, 150)) }
        }
        val k = mk; val cxm = mLewo + 48f * k; val top = mGora
        p.style = Paint.Style.FILL; p.color = Color.argb(160, 0, 0, 0)
        path.reset(); path.moveTo(cxm, top - 3); path.lineTo(cxm + 48f * k + 4, top + 24f * k); path.lineTo(cxm, top + 48f * k + 3); path.lineTo(cxm - 48f * k - 4, top + 24f * k); path.close(); cv.drawPath(path, p)
        miniM.setValues(floatArrayOf(k, -k, cxm, k / 2f, k / 2f, top, 0f, 0f, 1f)); pb.isFilterBitmap = false; cv.drawBitmap(mini!!, miniM, pb); pb.isFilterBitmap = true
        // pole widzenia
        val xs = floatArrayOf(0f, width.toFloat(), width.toFloat(), 0f); val ys = floatArrayOf(0f, 0f, height.toFloat(), height.toFloat())
        path.reset()
        for (i in 0..3) { val a = wx(xs[i], ys[i]).coerceIn(0f, 48f); val b = wy(xs[i], ys[i]).coerceIn(0f, 48f); val mx = cxm + (a - b) * k; val my = top + (a + b) * k / 2f; if (i == 0) path.moveTo(mx, my) else path.lineTo(mx, my) }
        path.close(); p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.WHITE; cv.drawPath(path, p)
    }

    private fun wMinimapie(sx: Float, sy: Float): Boolean {
        val k = mk; val cxm = mLewo + 48f * k; val top = mGora
        val a = (sx - cxm) / k; val b = (sy - top) / (k / 2f)
        val x = (a + b) / 2f; val y = (b - a) / 2f
        return x in 0f..48f && y in 0f..48f
    }


    // ------------------------------------------------------------ pad (Xbox One S i inne)
    var padAktywny = false
    private var kx = -1f; private var ky = -1f
    private var pLx = 0f; private var pLy = 0f; private var pRx = 0f; private var pRy = 0f; private var pLt = 0f; private var pRt = 0f
    private var padT = 0L
    private var padBiegnie = false

    private fun mart(v: Float) = if (Math.abs(v) < 0.2f) 0f else v

    private fun kursorSrodek() { kx = width / 2f; ky = height / 2f }

    private val padTick = object : Runnable {
        override fun run() {
            val now = System.nanoTime(); val dt = ((now - padT) / 1e9f).coerceIn(0f, 0.05f); padT = now
            if (kx < 0f) kursorSrodek()
            if (pLx != 0f || pLy != 0f) {
                kx = (kx + pLx * 650f * d * dt).coerceIn(0f, width - 1f); ky = (ky + pLy * 650f * d * dt).coerceIn(0f, height - 1f)
                val m = 36f * d; val vv = 520f * d * dt
                if (kx < m && pLx < 0f) ox += vv * -pLx
                if (kx > width - m && pLx > 0f) ox -= vv * pLx
                if (ky < m && pLy < 0f) oy += vv * -pLy
                if (ky > height - m && pLy > 0f) oy -= vv * pLy
            }
            if (pRx != 0f || pRy != 0f) { ox -= pRx * 700f * d * dt; oy -= pRy * 700f * d * dt }
            val zz = pRt - pLt
            if (zz != 0f) zoomWokol(zoom * (1f + zz * 1.4f * dt))
            ogranicz(); invalidate()
            if (pLx != 0f || pLy != 0f || pRx != 0f || pRy != 0f || zz != 0f) postOnAnimation(this) else padBiegnie = false
        }
    }

    private fun zoomWokol(nowy: Float) {
        val wxx = wx(kx, ky); val wyy = wy(kx, ky)
        zoom = nowy.coerceIn(0.6f, 2.6f)
        ox = kx - (wxx - wyy) * 32f * zoom; oy = ky - (wxx + wyy) * 16f * zoom
    }

    /** Drążki i spusty: lewy = kursor, prawy = przesuwanie mapy, LT/RT = zoom. Zwraca true, gdy zdarzenie było z pada. */
    fun padOs(e: MotionEvent): Boolean {
        pLx = mart(e.getAxisValue(MotionEvent.AXIS_X)); pLy = mart(e.getAxisValue(MotionEvent.AXIS_Y))
        pRx = mart(e.getAxisValue(MotionEvent.AXIS_Z)); pRy = mart(e.getAxisValue(MotionEvent.AXIS_RZ))
        pLt = mart(Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)))
        pRt = mart(Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)))
        if (pLx != 0f || pLy != 0f || pRx != 0f || pRy != 0f || pLt != 0f || pRt != 0f) {
            padAktywny = true
            if (!padBiegnie) { padBiegnie = true; padT = System.nanoTime(); postOnAnimation(padTick) }
        }
        return true
    }

    private fun wlasne() = (sw?.jedn?.values ?: emptyList<OJedn>()).filter { it.dr == 0 }.sortedBy { it.id }

    /** Przyciski pada na mapie. Zwraca true, gdy obsłużono. */
    fun padKlawisz(kod: Int): Boolean {
        val s = sw ?: return false
        padAktywny = true
        if (kx < 0f) kursorSrodek()
        when (kod) {
            KeyEvent.KEYCODE_BUTTON_A -> tap(kx, ky)
            KeyEvent.KEYCODE_BUTTON_B -> { ids.clear(); budWybr = 0; budowa = null; duchX = -1; trybRamka = false; naZmiana() }
            KeyEvent.KEYCODE_BUTTON_X -> { dx0 = kx; dy0 = ky; ruszono = false; dwa = false; dlugi = false; boxDlugi = false; dlugoNacisniety() }
            KeyEvent.KEYCODE_BUTTON_L1 -> zoomWokol(zoom / 1.2f)
            KeyEvent.KEYCODE_BUTTON_R1 -> zoomWokol(zoom * 1.2f)
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                ids.clear(); budWybr = 0
                for (u in wlasne()) if (sxw(u.x, u.y) in 0f..width.toFloat() && syw(u.x, u.y) in 0f..height.toFloat()) ids.add(u.id)
                naKomunikat("Zaznaczono: " + ids.size); naZmiana()
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val l = wlasne(); if (l.isEmpty()) return true
                val cur = ids.singleOrNull(); val i = l.indexOfFirst { it.id == cur }
                val n = if (kod == KeyEvent.KEYCODE_DPAD_RIGHT) (i + 1) % l.size else (if (i <= 0) l.size - 1 else i - 1)
                val u = l[n]; ids.clear(); ids.add(u.id); budWybr = 0; budowa = null; centruj(u.x, u.y); kursorSrodek(); naZmiana()
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                val l = s.bud.values.filter { it.dr == 0 }.sortedBy { it.id }; if (l.isEmpty()) return true
                val i = l.indexOfFirst { it.id == budWybr }
                val n = if (kod == KeyEvent.KEYCODE_DPAD_DOWN) (i + 1) % l.size else (if (i <= 0) l.size - 1 else i - 1)
                val b = l[n]; ids.clear(); budWybr = b.id; budowa = null; centruj(b.x + b.t.w / 2f, b.y + b.t.h / 2f); kursorSrodek(); naZmiana()
            }
            else -> return false
        }
        invalidate(); return true
    }

    override fun onDrawForeground(cv: Canvas) {
        super.onDrawForeground(cv)
        if (!padAktywny || kx < 0f) return
        val r = 13f * d
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f * d; p.color = Color.BLACK
        cv.drawCircle(kx, ky, r, p); cv.drawLine(kx - r * 1.6f, ky, kx + r * 1.6f, ky, p); cv.drawLine(kx, ky - r * 1.6f, kx, ky + r * 1.6f, p)
        p.strokeWidth = 2.5f * d; p.color = Color.WHITE
        cv.drawCircle(kx, ky, r, p); cv.drawLine(kx - r * 1.6f, ky, kx + r * 1.6f, ky, p); cv.drawLine(kx, ky - r * 1.6f, kx, ky + r * 1.6f, p)
    }

    // ------------------------------------------------------------ dotyk
    private fun dlugoNacisniety() {
        val s = sw ?: return
        if (ruszono || dwa || budowa != null) return
        val wlasna = trafJedn(dx0, dy0, false)
        if (wlasna != null) {   // dluzsze przytrzymanie wlasnej jednostki: dodaj/odejmij z zaznaczenia
            dlugi = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); budWybr = 0
            if (wlasna.id in ids) ids.remove(wlasna.id) else ids.add(wlasna.id)
            naKomunikat("Zaznaczono: " + ids.size); invalidate(); naZmiana(); return
        }
        if (ids.isEmpty()) {   // przytrzymanie pustego miejsca bez zaznaczenia: rysuj ramke przeciagnieciem
            trybRamka = true; boxDlugi = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            naKomunikat("Przeciągnij, aby zaznaczyć wiele postaci."); return
        }
        dlugi = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val x = wx(dx0, dy0).coerceIn(0.5f, 47.5f); val y = wy(dx0, dy0).coerceIn(0.5f, 47.5f)
        s.rozkazIdz(ids.toList(), x, y, true); markX = x; markY = y; markT = System.currentTimeMillis()
        naKomunikat("Atak-idź."); invalidate(); naZmiana()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        sw ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                padAktywny = false
                dx0 = e.x; dy0 = e.y; ruszono = false; dwa = false; dlugi = false; boxDlugi = false; rx0 = e.x; ry0 = e.y; rx1 = e.x; ry1 = e.y
                uchwyt.postDelayed(dlugiAkcja, 480)
            }
            MotionEvent.ACTION_POINTER_DOWN -> { uchwyt.removeCallbacks(dlugiAkcja); if (e.pointerCount == 2) { dwa = true; dystans0 = rozstaw(e); z0 = zoom } }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val ds = rozstaw(e)
                    if (dystans0 > 10f) {
                        val mx = (e.getX(0) + e.getX(1)) / 2; val my = (e.getY(0) + e.getY(1)) / 2
                        val wxx = wx(mx, my); val wyy = wy(mx, my)
                        zoom = (z0 * ds / dystans0).coerceIn(0.6f, 2.6f)
                        ox = mx - (wxx - wyy) * 32f * zoom; oy = my - (wxx + wyy) * 16f * zoom; ogranicz(); invalidate()
                    }
                } else if (!dwa) {
                    val dx = e.x - dx0; val dy = e.y - dy0
                    if (!ruszono && Math.hypot(dx.toDouble(), dy.toDouble()) > 14 * d) { ruszono = true; uchwyt.removeCallbacks(dlugiAkcja) }
                    if (ruszono && !dlugi) {
                        if (trybRamka) { rx1 = e.x; ry1 = e.y }
                        else { ox += e.x - rx1; oy += e.y - ry1; rx1 = e.x; ry1 = e.y; ogranicz() }
                        invalidate()
                    } else if (!ruszono) { rx1 = e.x; ry1 = e.y }
                }
            }
            MotionEvent.ACTION_UP -> {
                uchwyt.removeCallbacks(dlugiAkcja)
                if (dwa) { dwa = false; return true }
                if (dlugi) return true
                if (!ruszono) { if (boxDlugi) { trybRamka = false; boxDlugi = false; invalidate() } else tap(e.x, e.y) }
                else if (trybRamka) { ramka(); trybRamka = false; invalidate(); naZmiana() }
            }
            MotionEvent.ACTION_CANCEL -> uchwyt.removeCallbacks(dlugiAkcja)
        }
        return true
    }

    private fun rozstaw(e: MotionEvent) = Math.hypot((e.getX(0) - e.getX(1)).toDouble(), (e.getY(0) - e.getY(1)).toDouble()).toFloat()

    private fun ramka() {
        val s = sw ?: return
        val l = Math.min(rx0, rx1); val r = Math.max(rx0, rx1); val t = Math.min(ry0, ry1); val b = Math.max(ry0, ry1)
        ids.clear(); budWybr = 0
        for (u in s.jedn.values) if (u.dr == 0) { val fx = sxw(u.x, u.y); val fy = syw(u.x, u.y) - 14 * zoom; if (fx in l..r && fy in t..b) ids.add(u.id) }
    }

    private fun trafJedn(sx: Float, sy: Float, wrog: Boolean): HU? {
        val m = 10f * d
        var naj: HU? = null; var nd = 1e9f
        for (h in hitU) {
            if ((h.dr != 0) != wrog) continue
            val r = h.r
            if (sx >= r.left - m && sx <= r.right + m && sy >= r.top - m && sy <= r.bottom + m) {
                val dd = Math.hypot((sx - (r.left + r.right) / 2f).toDouble(), (sy - (r.top + r.bottom * 0.6f + r.top * 0.4f)).toDouble()).toFloat()
                if (dd < nd) { nd = dd; naj = h }
            }
        }
        return naj
    }

    private fun trafBud(sx: Float, sy: Float): HB? {
        for (i in hitB.indices.reversed()) {
            val h = hitB[i]
            if (h.bmp != null && h.r.contains(sx, sy)) {
                val px = ((sx - h.r.left) / zoom).toInt(); val py = ((sy - h.r.top) / zoom).toInt()
                if (px in 0 until h.bmp.width && py in 0 until h.bmp.height && (h.bmp.getPixel(px, py) ushr 24) > 40) return h
            }
            // podstawa (romb) - po wspolrzednych swiata
            val bud = sw?.bud?.get(h.id) ?: continue
            val wxp = wx(sx, sy); val wyp = wy(sx, sy)
            if (wxp >= bud.x && wxp < bud.x + bud.w && wyp >= bud.y && wyp < bud.y + bud.h) return h
        }
        return null
    }

    private fun zasobPod(sx: Float, sy: Float): OZas? {
        val s = sw ?: return null
        for (dy in floatArrayOf(0f, 12f * zoom, 24f * zoom, -8f * zoom)) {
            val x = wx(sx, sy + dy).toInt(); val y = wy(sx, sy + dy).toInt()
            if (!s.inBounds(x, y)) continue
            val z = s.zasoby[s.zasId[s.i(x, y)]] ?: continue
            if (s.odk[0][s.i(x, y)]) return z
        }
        return null
    }

    private fun potwierdz() { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    private fun tap(sx: Float, sy: Float) {
        val s = sw ?: return
        if (wMinimapie(sx, sy)) {
            val k = mk; val a = (sx - (mLewo + 48f * k)) / k; val b = (sy - mGora) / (k / 2f)
            centruj(((a + b) / 2f).coerceIn(0f, 48f), ((b - a) / 2f).coerceIn(0f, 48f)); invalidate(); return
        }
        val x = wx(sx, sy); val y = wy(sx, sy)
        val bt = budowa
        if (bt != null) {
            val t = Osada.BUD[bt]!!
            val gx = Math.round(x - t.w / 2f); val gy = Math.round(y - t.h / 2f)
            if (duchX >= 0 && x >= duchX && x < duchX + t.w && y >= duchY && y < duchY + t.h) {
                val blad = s.postaw(0, bt, duchX, duchY, ids.toList())
                if (blad != null) naKomunikat(blad) else { budowa = null; duchX = -1; naKomunikat(t.nazwa + ": budowa rozpoczęta."); potwierdz() }
            } else { duchX = gx; duchY = gy; naKomunikat("Dotknij zielonego pola, aby postawić (" + t.nazwa + ").") }
            invalidate(); naZmiana(); return
        }
        // wlasna jednostka
        val mine = trafJedn(sx, sy, false)
        if (mine != null) {
            val u = s.jedn[mine.id]
            if (u != null) {
                if (ids.size == 1 && u.id in ids) {
                    ids.clear()
                    for (w in s.jedn.values) if (w.dr == 0 && w.typ == u.typ && sxw(w.x, w.y) in 0f..width.toFloat() && syw(w.x, w.y) in 0f..height.toFloat()) ids.add(w.id)
                } else { ids.clear(); ids.add(u.id) }
                budWybr = 0; invalidate(); naZmiana(); return
            }
        }
        val l = ids.toList()
        // wrog
        if (l.isNotEmpty()) {
            val wr = trafJedn(sx, sy, true)
            if (wr != null) { val w = s.jedn[wr.id]; if (w != null && s.wid[0][s.i(w.x.toInt().coerceIn(0, 47), w.y.toInt().coerceIn(0, 47))]) { s.rozkazAtak(l, w.id, false); markX = w.x; markY = w.y; markT = System.currentTimeMillis(); potwierdz(); invalidate(); naZmiana(); return } }
        }
        val hb = trafBud(sx, sy)
        if (hb != null) {
            val b = s.bud[hb.id]
            if (b != null) {
                if (b.dr != 0) { if (l.isNotEmpty()) { s.rozkazAtak(l, b.id, true); markX = b.x + b.w / 2f; markY = b.y + b.h / 2f; markT = System.currentTimeMillis(); potwierdz() }; invalidate(); naZmiana(); return }
                val wies = l.any { s.jedn[it]?.typ == "wiesniak" }
                if (wies && !b.gotowy) { s.rozkazBuduj(l, b.id); potwierdz(); invalidate(); naZmiana(); return }
                if (wies && b.typ == "farma") { s.rozkazFarma(l, b.id); potwierdz(); invalidate(); naZmiana(); return }
                ids.clear(); budWybr = b.id; invalidate(); naZmiana(); return
            }
        }
        if (l.isNotEmpty()) {
            val z = zasobPod(sx, sy)
            if (z != null) {
                val wies = l.filter { s.jedn[it]?.typ == "wiesniak" }
                if (wies.isNotEmpty()) { s.rozkazZbieraj(wies, z.id); val inni = l.filter { it !in wies }; if (inni.isNotEmpty()) s.rozkazIdz(inni, z.x + 0.5f, z.y + 1.5f, false); markX = z.x + 0.5f; markY = z.y + 0.5f; markT = System.currentTimeMillis(); potwierdz(); invalidate(); naZmiana(); return }
            }
            val gx = x.coerceIn(0.5f, 47.5f); val gy = y.coerceIn(0.5f, 47.5f)
            s.rozkazIdz(l, gx, gy, trybAtak); markX = gx; markY = gy; markT = System.currentTimeMillis(); potwierdz()
        } else if (budWybr != 0) { budWybr = 0 }
        invalidate(); naZmiana()
    }
}
