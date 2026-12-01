package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.net.URL

/** Widok obrazu z powiększaniem dwoma palcami, przesuwaniem i dwukrotnym stuknięciem (dopasuj). */
class ZoomView(c: Context) : android.widget.ImageView(c) {
    private val m = Matrix()
    private var skala = 1f
    private var bazowa = 1f
    private var lx = 0f
    private var ly = 0f
    private val sd = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val nowa = (skala * d.scaleFactor).coerceIn(bazowa * 0.9f, bazowa * 8f)
            val f = nowa / skala; skala = nowa
            m.postScale(f, f, d.focusX, d.focusY); imageMatrix = m; return true
        }
    })
    private val gd = android.view.GestureDetector(c, object : android.view.GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean { dopasuj(); return true }
    })
    init { scaleType = ScaleType.MATRIX }
    fun ustaw(b: Bitmap) { setImageBitmap(b); post { dopasuj() } }
    fun dopasuj() {
        val d = drawable ?: return
        if (width == 0) return
        bazowa = minOf(width.toFloat() / d.intrinsicWidth, height.toFloat() / d.intrinsicHeight)
        skala = bazowa
        m.reset(); m.postScale(bazowa, bazowa)
        m.postTranslate((width - d.intrinsicWidth * bazowa) / 2f, (height - d.intrinsicHeight * bazowa) / 2f)
        imageMatrix = m
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); dopasuj() }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        gd.onTouchEvent(e); sd.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y }
            MotionEvent.ACTION_MOVE -> if (!sd.isInProgress && e.pointerCount == 1) {
                m.postTranslate(e.x - lx, e.y - ly); imageMatrix = m; lx = e.x; ly = e.y
            } else if (e.pointerCount > 1) { lx = e.x; ly = e.y }
        }
        return true
    }
}

/**
 * Przeglądarka obrazów (jpg, png, webp) i plików PDF (strona po stronie, powiększanie). Otwiera się poleceniem „pokaż pdf / zdjęcie”,
 * z wyboru pliku albo z innej aplikacji („Otwórz za pomocą Jimi”). © Artur Knez
 */
class PrzegladarkaActivity : Activity() {
    private lateinit var widok: ZoomView
    private lateinit var tytul: TextView
    private var pdf: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var strona = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val dp = resources.displayMetrics.density
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setBackgroundColor(Color.parseColor("#101418"))
        tytul = TextView(this); tytul.setTextColor(Color.WHITE); tytul.textSize = 18f; tytul.gravity = Gravity.CENTER
        tytul.setPadding((12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt()); tytul.text = "Przeglądarka"
        root.addView(tytul)
        widok = ZoomView(this)
        root.addView(widok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val pasek = LinearLayout(this); pasek.orientation = LinearLayout.HORIZONTAL; pasek.setPadding((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt())
        fun bt(t: String, k: () -> Unit) {
            val x = Button(this); x.text = t; x.textSize = 20f; x.setTextColor(Color.WHITE); x.isAllCaps = false
            val g = GradientDrawable(); g.setColor(Color.parseColor("#2B3440")); g.cornerRadius = 16 * dp; x.background = g
            x.setOnClickListener { k() }
            val lp = LinearLayout.LayoutParams(0, (60 * dp).toInt(), 1f); lp.setMargins((4 * dp).toInt(), 0, (4 * dp).toInt(), 0)
            pasek.addView(x, lp)
        }
        bt("◀") { idz(strona - 1) }
        bt("📂 Plik") { wybierz() }
        bt("▶") { idz(strona + 1) }
        root.addView(pasek)
        setContentView(root)
        val u = intent?.data ?: (intent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        if (u != null) otworz(u) else wybierz()
    }

    private fun wybierz() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "*/*"
        i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
        try { startActivityForResult(i, 77) } catch (e: Exception) { Toast.makeText(this, "Brak wyboru plików", Toast.LENGTH_LONG).show() }
    }

    override fun onActivityResult(rq: Int, rc: Int, d: Intent?) {
        super.onActivityResult(rq, rc, d)
        if (rq == 77 && rc == RESULT_OK) d?.data?.let { otworz(it) }
    }

    private fun otworz(u: Uri) {
        tytul.text = "Wczytuję…"
        Thread {
            val internet = u.scheme == "http" || u.scheme == "https"
            if (internet) Postep.start("plik", "Pobieram plik")
            try {
                val tmp = File(cacheDir, "przegladarka.bin")
                if (u.scheme == "http" || u.scheme == "https") URL(u.toString()).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                else contentResolver.openInputStream(u)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                val glowa = ByteArray(5); tmp.inputStream().use { it.read(glowa) }
                runOnUiThread {
                    zamknijPdf()
                    if (String(glowa, Charsets.ISO_8859_1).startsWith("%PDF")) {
                        pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
                        pdf = PdfRenderer(pfd!!); idz(0)
                    } else {
                        val o = BitmapFactory.Options(); o.inSampleSize = 1
                        BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeFile(tmp.path, this); o.inSampleSize = maxOf(1, maxOf(outWidth, outHeight) / 3000) })
                        val bm = BitmapFactory.decodeFile(tmp.path, o)
                        if (bm == null) tytul.text = "To nie jest obraz ani PDF" else { widok.ustaw(bm); tytul.text = "Obraz" }
                    }
                }
            } catch (e: Exception) { runOnUiThread { tytul.text = "Nie udało się otworzyć: " + (e.message ?: "błąd") } }
            finally { Postep.koniec("plik") }
        }.start()
    }

    private fun idz(n: Int) {
        val p = pdf ?: return
        strona = n.coerceIn(0, p.pageCount - 1)
        val st = p.openPage(strona)
        val w = (resources.displayMetrics.widthPixels * 2.5f).toInt().coerceAtMost(3000)
        val h = (w.toFloat() * st.height / st.width).toInt()
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bm.eraseColor(Color.WHITE)
        st.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); st.close()
        widok.ustaw(bm)
        tytul.text = "PDF: strona ${strona + 1} z ${p.pageCount}"
    }

    private fun zamknijPdf() { try { pdf?.close(); pfd?.close() } catch (e: Exception) { }; pdf = null; pfd = null }
    override fun onDestroy() { zamknijPdf(); super.onDestroy() }
}
