package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Stol pasjansa: rysowanie kart i dotyk. © Artur Knez */
class PasjansView(c: Context) : View(c) {
    var gra = Pasjans(0L, 1)
    var naZmiana: (String) -> Unit = {}

    // zrodlo zaznaczenia: "" brak, "odrz", "kol" (z, ile), "baza" (kolor)
    private var zrodlo = ""
    private var zA = 0
    private var zB = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cw = 0f
    private var ch = 0f
    private val luka get() = 6f * resources.displayMetrics.density
    private var yKol = 0f

    fun ustawZrodlo(z: String, a: Int = 0, b: Int = 0) { zrodlo = z; zA = a; zB = b; invalidate() }
    fun czysc() = ustawZrodlo("")

    private fun x(kol: Int) = luka + kol * (cw + luka)

    private fun geometria() {
        cw = (width - 8 * luka) / 7f
        ch = cw * 1.4f
        yKol = luka * 2 + ch
    }

    /** Pozycje y kart w kolumnie i (ciasniejsze, gdy kolumna nie miesci sie w oknie). */
    private fun ys(i: Int): FloatArray {
        val k = gra.kolumny[i]
        val n = k.size
        val out = FloatArray(n)
        if (n == 0) return out
        val zak = Math.max(luka * 0.6f, ch * 0.12f)
        val odk = Math.max(luka * 1.4f, ch * 0.30f)
        val u = gra.ukryte[i]
        val dostepne = height - yKol - ch - luka
        var potrzeba = u * zak + (n - 1 - u).coerceAtLeast(0) * odk
        var zk = zak; var ok = odk
        if (potrzeba > dostepne && potrzeba > 0) { val f = dostepne / potrzeba; zk *= f; ok *= f }
        var y = yKol
        for (j in 0 until n) { out[j] = y; y += if (j < u) zk else ok }
        return out
    }

    private fun karta(cv: Canvas, k: Int, x: Float, y: Float, zazn: Boolean, wysokosc: Float = ch) {
        val r = RectF(x, y, x + cw, y + wysokosc)
        p.style = Paint.Style.FILL; p.color = Color.rgb(250, 250, 244)
        cv.drawRoundRect(r, 6f, 6f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = if (zazn) 5f else 2f; p.color = if (zazn) Color.rgb(250, 214, 60) else Color.rgb(60, 60, 60)
        cv.drawRoundRect(r, 6f, 6f, p)
        val kolor = if (Pasjans.czerwona(k)) Color.rgb(196, 30, 40) else Color.rgb(24, 24, 28)
        p.style = Paint.Style.FILL; p.color = kolor; p.isFakeBoldText = true
        p.textSize = cw * 0.32f
        cv.drawText(Pasjans.RANGI[Pasjans.ranga(k)] + Pasjans.ZNAKI[Pasjans.kolor(k)], x + cw * 0.08f, y + cw * 0.34f, p)
        if (wysokosc > ch * 0.6f) { p.textSize = cw * 0.6f; p.textAlign = Paint.Align.CENTER; cv.drawText(Pasjans.ZNAKI[Pasjans.kolor(k)], x + cw / 2, y + wysokosc * 0.72f, p); p.textAlign = Paint.Align.LEFT }
        p.isFakeBoldText = false
    }

    private fun rewers(cv: Canvas, x: Float, y: Float, wysokosc: Float = ch) {
        val r = RectF(x, y, x + cw, y + wysokosc)
        p.style = Paint.Style.FILL; p.color = Color.rgb(36, 72, 150); cv.drawRoundRect(r, 6f, 6f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.rgb(150, 175, 230)
        cv.drawRoundRect(RectF(x + 5, y + 5, x + cw - 5, y + wysokosc - 5), 4f, 4f, p)
    }

    private fun puste(cv: Canvas, x: Float, y: Float, tekst: String = "") {
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.rgb(120, 190, 150)
        cv.drawRoundRect(RectF(x, y, x + cw, y + ch), 6f, 6f, p)
        if (tekst.isNotEmpty()) { p.style = Paint.Style.FILL; p.textSize = cw * 0.5f; p.textAlign = Paint.Align.CENTER; cv.drawText(tekst, x + cw / 2, y + ch * 0.62f, p); p.textAlign = Paint.Align.LEFT }
    }

    override fun onDraw(cv: Canvas) {
        geometria()
        cv.drawColor(Color.rgb(24, 94, 62))
        val y0 = luka
        // talia
        if (gra.talia.isNotEmpty()) { rewers(cv, x(0), y0); p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textSize = cw * 0.4f; p.textAlign = Paint.Align.CENTER; cv.drawText(gra.talia.size.toString(), x(0) + cw / 2, y0 + ch * 0.6f, p); p.textAlign = Paint.Align.LEFT }
        else puste(cv, x(0), y0, if (gra.odrzucone.isNotEmpty()) "↺" else "")
        // odrzucone (wachlarz do 3)
        if (gra.odrzucone.isEmpty()) puste(cv, x(1), y0)
        else {
            val ile = Math.min(3, gra.odrzucone.size)
            for (j in 0 until ile) {
                val k = gra.odrzucone[gra.odrzucone.size - ile + j]
                karta(cv, k, x(1) + j * cw * 0.22f, y0, zrodlo == "odrz" && j == ile - 1)
            }
        }
        // bazy
        for (b in 0 until 4) {
            val xx = x(3 + b)
            if (gra.bazy[b].isEmpty()) puste(cv, xx, y0, Pasjans.ZNAKI[b])
            else karta(cv, gra.bazy[b].last(), xx, y0, zrodlo == "baza" && zA == b)
        }
        // kolumny
        for (i in 0 until 7) {
            val k = gra.kolumny[i]
            if (k.isEmpty()) { puste(cv, x(i), yKol); continue }
            val y = ys(i)
            for (j in k.indices) {
                val wys = if (j == k.size - 1) ch else Math.max(y[j + 1] - y[j] + 2f, 8f)
                if (j < gra.ukryte[i]) rewers(cv, x(i), y[j], wys)
                else karta(cv, k[j], x(i), y[j], zrodlo == "kol" && zA == i && j >= k.size - zB, wys)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_UP) return true
        geometria()
        if (gra.wygrana()) return true
        val ex = e.x; val ey = e.y
        val kol = ((ex - luka / 2) / (cw + luka)).toInt().coerceIn(0, 6)
        if (ey < yKol - luka / 2) { gora(kol); return true }
        // kolumna: znajdz kliknieta karte
        val k = gra.kolumny[kol]
        var j = -1
        if (k.isNotEmpty()) {
            val y = ys(kol)
            for (q in k.indices) { val dol = if (q == k.size - 1) y[q] + ch else y[q + 1]; if (ey >= y[q] && ey < dol) { j = q; break } }
            if (j < 0 && ey >= y[k.size - 1]) j = k.size - 1
        }
        kolumna(kol, j)
        return true
    }

    private fun gora(kol: Int) {
        when {
            kol == 0 -> { czysc(); wykonaj(PRuch("dobierz"), "Brak kart do dobrania.") }
            kol == 1 -> {
                if (zrodlo == "odrz") { if (gra.legalny(PRuch("odrz_baza"))) wykonaj(PRuch("odrz_baza"), "") else czysc() }
                else if (gra.odrzucone.isNotEmpty()) ustawZrodlo("odrz") else naZmiana("Brak odrzuconych kart.")
            }
            kol >= 3 -> {
                val b = kol - 3
                when (zrodlo) {
                    "odrz" -> if (gra.legalny(PRuch("odrz_baza")) && Pasjans.kolor(gra.odrzucone.last()) == b) wykonaj(PRuch("odrz_baza"), "") else { naZmiana("Ta karta nie pasuje na tę bazę."); czysc() }
                    "kol" -> if (zB == 1 && gra.kolumny[zA].isNotEmpty() && Pasjans.kolor(gra.kolumny[zA].last()) == b && gra.legalny(PRuch("kol_baza", zA))) wykonaj(PRuch("kol_baza", zA), "") else { naZmiana("Ta karta nie pasuje na tę bazę."); czysc() }
                    "baza" -> czysc()
                    else -> if (gra.bazy[b].isNotEmpty()) ustawZrodlo("baza", b)
                }
            }
            else -> czysc()
        }
    }

    private fun kolumna(i: Int, j: Int) {
        val k = gra.kolumny[i]
        if (zrodlo.isNotEmpty() && !(zrodlo == "kol" && zA == i)) {
            val r = when (zrodlo) { "odrz" -> PRuch("odrz_kol", i); "kol" -> PRuch("kol_kol", zA, zB, i); else -> PRuch("baza_kol", zA, i) }
            if (gra.legalny(r)) { wykonaj(r, ""); return }
            if (j < 0 || j < gra.ukryte[i]) { naZmiana("Tego ruchu nie można wykonać."); czysc(); return }
        }
        if (j < 0) { czysc(); return }
        if (j < gra.ukryte[i]) { naZmiana("Zakryta karta – odkryje się, gdy zdejmiesz karty nad nią."); czysc(); return }
        val ile = k.size - j
        if (zrodlo == "kol" && zA == i && zB == ile) {
            if (ile == 1 && gra.legalny(PRuch("kol_baza", i))) wykonaj(PRuch("kol_baza", i), "") else czysc()
            return
        }
        ustawZrodlo("kol", i, ile)
    }

    private fun wykonaj(r: PRuch, brak: String) {
        if (!gra.legalny(r)) { if (brak.isNotEmpty()) naZmiana(brak); czysc(); return }
        gra.wykonaj(r); czysc()
        naZmiana(if (gra.wygrana()) "Wygrałeś! Wszystkie bazy pełne." else "")
    }
}
