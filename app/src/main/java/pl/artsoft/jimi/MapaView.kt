package pl.artsoft.jimi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Mapa OpenStreetMap z trasą: przeciąganie, szczypanie, przyciski +/-, dopasowanie do trasy. © Artur Knez */
class MapaView(c: Context) : View(c) {

    private val gestosc = c.resources.displayMetrics.density
    private val skala = gestosc * 0.8f           // piksele na 1 piksel kafelka (kafelek ma 256 px)
    private var zoom = 13
    private var srodekX = 0.0                    // środek widoku we współrzędnych świata (piksele kafelka przy bieżącym zoomie)
    private var srodekY = 0.0
    private var trasy: List<List<Pair<Double, Double>>> = emptyList()

    private var wierzch = -1

    /** Wybrana trasa jest rysowana na wierzchu i grubiej (-1 = bez wyróżnienia). */
    fun naWierzch(nr: Int) { wierzch = nr; invalidate() }

    fun kolor(nr: Int): Int = paleta[nr % paleta.size]

    private val pamiec = object : LruCache<String, Bitmap>(120) {}
    private val pobierane = HashSet<String>()
    private val watki = Executors.newFixedThreadPool(4)
    private val tlo = Paint().apply { color = Color.parseColor("#E6E2D8") }
    private val linia = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E53935"); strokeWidth = 4f * gestosc; style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val kropka = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paleta = intArrayOf(Color.parseColor("#D32F2F"), Color.parseColor("#1E4FBF"), Color.parseColor("#2E7D32"), Color.parseColor("#F57C00"), Color.parseColor("#7B1FA2"), Color.parseColor("#00838F"))
    private val podpis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#444444"); textSize = 10f * gestosc }

    private val szczypanie = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        private var sumaSkali = 1f
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean { sumaSkali = 1f; return true }
        override fun onScale(d: ScaleGestureDetector): Boolean {
            sumaSkali *= d.scaleFactor
            if (sumaSkali > 1.6f) { zmien(1); sumaSkali = 1f } else if (sumaSkali < 0.62f) { zmien(-1); sumaSkali = 1f }
            return true
        }
    })
    private var ostX = 0f
    private var ostY = 0f

    private fun swiat(): Double = 256.0 * (1 shl zoom)
    private fun sx(lon: Double, z: Int = zoom): Double = (lon + 180.0) / 360.0 * 256.0 * (1 shl z)
    private fun sy(lat: Double, z: Int = zoom): Double {
        val r = Math.toRadians(lat)
        return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0 * 256.0 * (1 shl z)
    }

    fun ustawTrasy(t: List<List<Pair<Double, Double>>>) {
        wierzch = -1
        trasy = t.filter { it.isNotEmpty() }
        dopasuj()
    }

    fun dopasuj() {
        val wsz = trasy.flatten()
        if (wsz.isEmpty() || width == 0) { invalidate(); return }
        val minLa = wsz.minOf { it.first }; val maxLa = wsz.maxOf { it.first }
        val minLo = wsz.minOf { it.second }; val maxLo = wsz.maxOf { it.second }
        var z = 17
        while (z > 3) {
            val w = (sx(maxLo, z) - sx(minLo, z)) * skala
            val h = (sy(minLa, z) - sy(maxLa, z)) * skala
            if (w < width * 0.85 && h < height * 0.85) break
            z--
        }
        zoom = z
        srodekX = (sx(minLo, z) + sx(maxLo, z)) / 2.0
        srodekY = (sy(minLa, z) + sy(maxLa, z)) / 2.0
        invalidate()
    }

    fun zmien(d: Int) {
        val nz = (zoom + d).coerceIn(3, 18)
        if (nz == zoom) return
        val k = Math.pow(2.0, (nz - zoom).toDouble())
        srodekX *= k; srodekY *= k
        zoom = nz
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (trasy.isNotEmpty() && ow == 0) dopasuj()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        szczypanie.onTouchEvent(e)
        if (szczypanie.isInProgress) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { ostX = e.x; ostY = e.y }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount == 1) {
                srodekX -= (e.x - ostX) / skala
                srodekY -= (e.y - ostY) / skala
                ostX = e.x; ostY = e.y
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> { ostX = e.x; ostY = e.y }
        }
        return true
    }

    private fun kafelek(z: Int, x: Int, y: Int): Bitmap? {
        val klucz = "$z/$x/$y"
        pamiec.get(klucz)?.let { return it }
        synchronized(pobierane) {
            if (!pobierane.add(klucz)) return null
        }
        watki.execute {
            try {
                val p = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
                p.setRequestProperty("User-Agent", "Jimi/1.0 (Android; Artur Knez)")
                p.connectTimeout = 8000
                p.readTimeout = 8000
                val b = BitmapFactory.decodeStream(p.inputStream)
                if (b != null) { pamiec.put(klucz, b); postInvalidate() }
            } catch (ex: Exception) {
            } finally {
                synchronized(pobierane) { pobierane.remove(klucz) }
            }
        }
        return null
    }

    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tlo)
        if (width == 0) return
        val n = 1 shl zoom
        val bok = 256 * skala
        val lewy = srodekX - width / 2.0 / skala
        val gorny = srodekY - height / 2.0 / skala
        val x0 = Math.floor(lewy / 256.0).toInt()
        val x1 = Math.floor((lewy + width / skala) / 256.0).toInt()
        val y0 = Math.floor(gorny / 256.0).toInt()
        val y1 = Math.floor((gorny + height / skala) / 256.0).toInt()
        for (ty in y0..y1) {
            if (ty < 0 || ty >= n) continue
            for (tx in x0..x1) {
                val b = kafelek(zoom, ((tx % n) + n) % n, ty) ?: continue
                val px = ((tx * 256.0 - lewy) * skala).toFloat()
                val py = ((ty * 256.0 - gorny) * skala).toFloat()
                c.drawBitmap(b, null, android.graphics.RectF(px, py, px + bok, py + bok), null)
            }
        }
        val kolejnosc = trasy.indices.sortedBy { if (it == wierzch) 1 else 0 }
        for (nr in kolejnosc) {
            val t = trasy[nr]
            val kol = paleta[nr % paleta.size]
            linia.color = kol
            linia.strokeWidth = (if (nr == wierzch) 6f else 4f) * gestosc
            val sciezka = Path()
            var pierwszy = true
            for ((la, lo) in t) {
                val px = ((sx(lo) - lewy) * skala).toFloat()
                val py = ((sy(la) - gorny) * skala).toFloat()
                if (pierwszy) { sciezka.moveTo(px, py); pierwszy = false } else sciezka.lineTo(px, py)
            }
            c.drawPath(sciezka, linia)
            val a = t.first(); val z = t.last()
            kropka.color = Color.WHITE
            val ax = ((sx(a.second) - lewy) * skala).toFloat(); val ay = ((sy(a.first) - gorny) * skala).toFloat()
            val zx = ((sx(z.second) - lewy) * skala).toFloat(); val zy = ((sy(z.first) - gorny) * skala).toFloat()
            val r = 7f * gestosc
            c.drawRect(ax - r - 2, ay - r - 2, ax + r + 2, ay + r + 2, kropka)
            c.drawCircle(zx, zy, r + 2, kropka)
            kropka.color = kol
            c.drawRect(ax - r, ay - r, ax + r, ay + r, kropka)
            c.drawCircle(zx, zy, r, kropka)
        }
        c.drawText("© OpenStreetMap", 6f * gestosc, height - 6f * gestosc, podpis)
    }
}
