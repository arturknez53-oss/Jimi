package pl.artsoft.jimi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Zegary jak zakładka „Licznik” w OBDscan: obroty (0–7 ×1000), prędkość, paliwo, dystans, spalanie, temperatura silnika. */
class LicznikView(c: Context) : View(c) {
    var obroty: Int? = null
    var predkosc: Int? = null
    var paliwoProc: Int? = null
    var temperatura: Int? = null
    var dystansKm: Double = 0.0
    var srednieSpalanie: Double? = null
    var chwiloweSpalanie: Double? = null
    var litry: Double? = null
    var zasieg: Int? = null

    private val tlo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E232B"); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val luk = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val bialy = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val szary = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#8A8F98"); textAlign = Paint.Align.CENTER }
    private val niebieski = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4FC3F7"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val zolty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFB300"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val ramka = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#8A8F98"); style = Paint.Style.STROKE; strokeWidth = 3f }

    private fun pole(c: Canvas, x: Float, y: Float, w: Float, h: Float, tekst: String, podpis: String) {
        val r = RectF(x, y, x + w, y + h)
        c.drawRoundRect(r, 12f, 12f, ramka)
        bialy.textSize = h * 0.42f
        c.drawText(tekst, x + w / 2, y + h * 0.66f, bialy)
        szary.textSize = h * 0.26f
        c.drawText(podpis, x + w / 2, y + h + h * 0.32f, szary)
    }

    private val kreska = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pasek = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun kreskaKat(c: Canvas, cx: Float, cy: Float, kat: Double, r1: Float, r2: Float, kolor: Int, grubosc: Float) {
        kreska.color = kolor
        kreska.strokeWidth = grubosc
        val ck = Math.cos(Math.toRadians(kat)).toFloat()
        val sk = Math.sin(Math.toRadians(kat)).toFloat()
        c.drawLine(cx + r1 * ck, cy + r1 * sk, cx + r2 * ck, cy + r2 * sk, kreska)
    }

    private fun pasekPoziomy(c: Canvas, x: Float, y: Float, w: Float, hh: Float, udzial: Float, kolor: Int) {
        pasek.color = Color.parseColor("#2A2F38")
        c.drawRoundRect(RectF(x, y, x + w, y + hh), hh / 2, hh / 2, pasek)
        if (udzial > 0f) {
            pasek.color = kolor
            c.drawRoundRect(RectF(x, y, x + w * udzial.coerceIn(0f, 1f), y + hh), hh / 2, hh / 2, pasek)
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val cy = h * 0.46f
        val r = minOf(w * 0.40f, h * 0.36f)

        // --- zewnętrzny łuk: obroty 0–7 (×1000), czerwona strefa od 6 ---
        val grub = r * 0.10f
        tlo.strokeWidth = grub
        luk.strokeWidth = grub
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, 135f, 270f, false, tlo)
        val o = (obroty ?: 0).coerceIn(0, 7000)
        if (o > 0) {
            luk.color = Color.parseColor("#43C463")
            val doCzerwonej = minOf(o, 6000)
            c.drawArc(rect, 135f, 270f * doCzerwonej / 7000f, false, luk)
            if (o > 6000) {
                luk.color = Color.parseColor("#E53935")
                c.drawArc(rect, 135f + 270f * 6000 / 7000f, 270f * (o - 6000) / 7000f, false, luk)
            }
        }
        // podziałka obrotów: kreski co 500, cyfry co 1000
        for (i in 0..14) {
            val kat = 135.0 + 270.0 * i / 14.0
            val duza = i % 2 == 0
            val kol = if (i >= 12) Color.parseColor("#FF6E6E") else Color.parseColor("#9AA0A8")
            kreskaKat(c, cx, cy, kat, r - grub * 0.75f, r - grub * (if (duza) 1.5f else 1.15f), kol, if (duza) 3f else 2f)
        }
        bialy.textSize = r * 0.2f
        for (i in 0..7) {
            val kat = Math.toRadians((135.0 + 270.0 * i / 7.0))
            val rr = r + grub * 1.4f
            val x = cx + (rr * Math.cos(kat)).toFloat()
            val y = cy + (rr * Math.sin(kat)).toFloat() + r * 0.07f
            bialy.color = if (i >= 6) Color.parseColor("#FF6E6E") else Color.WHITE
            c.drawText(i.toString(), x, y, bialy)
        }
        bialy.color = Color.WHITE

        // --- wewnętrzny łuk: prędkość 0–200 km/h ---
        val r2 = r * 0.72f
        val grub2 = r * 0.07f
        tlo.strokeWidth = grub2
        luk.strokeWidth = grub2
        val rect2 = RectF(cx - r2, cy - r2, cx + r2, cy + r2)
        c.drawArc(rect2, 135f, 270f, false, tlo)
        val pr = (predkosc ?: 0).coerceIn(0, 200)
        if (pr > 0) {
            luk.color = if (pr > 140) Color.parseColor("#FF5252") else Color.parseColor("#E04848")
            c.drawArc(rect2, 135f, 270f * pr / 200f, false, luk)
        }
        for (i in 0..20) {
            val kat = 135.0 + 270.0 * i / 20.0
            val duza = i % 2 == 0
            kreskaKat(c, cx, cy, kat, r2 - grub2 * 0.9f, r2 - grub2 * (if (duza) 1.9f else 1.5f), Color.parseColor("#9AA0A8"), if (duza) 3f else 2f)
        }
        szary.textSize = r * 0.14f
        for (v in listOf(0, 40, 80, 120, 160, 200)) {
            val kat = Math.toRadians(135.0 + 270.0 * v / 200.0)
            val rr = r2 - grub2 * 3.0f
            val x = cx + (rr * Math.cos(kat)).toFloat()
            val y = cy + (rr * Math.sin(kat)).toFloat() + r * 0.05f
            c.drawText(v.toString(), x, y, szary)
        }

        // --- liczby w środku ---
        niebieski.textSize = r * 0.14f
        c.drawText((if (obroty != null) obroty.toString() else "--") + " obr/min", cx, cy - r * 0.22f, niebieski)
        bialy.textSize = r * 0.5f
        c.drawText(if (predkosc != null) predkosc.toString() else "--", cx, cy + r * 0.2f, bialy)
        szary.textSize = r * 0.16f
        c.drawText("km/h", cx, cy + r * 0.42f, szary)

        // --- spalanie ---
        val dol = cy + r * 0.95f
        bialy.textSize = r * 0.2f
        c.drawText("ø " + (srednieSpalanie?.let { String.format("%.1f", it) } ?: "--") + " l/100km", cx, dol, bialy)
        val sz = r * 0.9f
        pasekPoziomy(c, cx - sz / 2, dol + r * 0.08f, sz, r * 0.04f, ((chwiloweSpalanie ?: 0.0) / 20.0).toFloat(), Color.parseColor("#FFB300"))
        szary.textSize = r * 0.1f
        c.drawText("0", cx - sz / 2, dol + r * 0.26f, szary)
        c.drawText("10", cx, dol + r * 0.26f, szary)
        c.drawText("20", cx + sz / 2, dol + r * 0.26f, szary)
        zolty.textSize = r * 0.17f
        c.drawText("chwilowe " + (chwiloweSpalanie?.let { String.format("%.1f", it) } ?: "--") + " l/100km", cx, dol + r * 0.46f, zolty)

        szary.textSize = r * 0.11f
        c.drawText("skala obrotów ×1000 obr/min", cx, dol + r * 0.68f, szary)

        // --- pola w rogach ---
        val pw = w * 0.27f
        val ph = h * 0.075f
        pole(c, 8f, 8f, pw, ph, (paliwoProc?.toString() ?: "--") + " %", "")
        pasekPoziomy(c, 8f, 8f + ph + 8f, pw, 8f, (paliwoProc ?: 0) / 100f, if ((paliwoProc ?: 100) < 15) Color.parseColor("#E53935") else Color.parseColor("#43C463"))
        szary.textSize = ph * 0.26f
        szary.textAlign = Paint.Align.LEFT
        c.drawText("E", 8f, 8f + ph + 8f + ph * 0.45f, szary)
        szary.textAlign = Paint.Align.RIGHT
        c.drawText("F", 8f + pw, 8f + ph + 8f + ph * 0.45f, szary)
        szary.textAlign = Paint.Align.CENTER
        c.drawText("paliwo", 8f + pw / 2, 8f + ph + 8f + ph * 0.95f, szary)
        pole(c, w - pw - 8f, 8f, pw, ph, String.format("%.1f km", dystansKm), "dystans")
        pole(c, w - pw - 8f, h - ph * 2.2f, pw, ph, (temperatura?.toString() ?: "--") + " °C", "silnik")
        pole(c, 8f, h - ph * 2.2f, pw, ph, (zasieg?.let { "~$it km" } ?: "--"), "zasięg" + (litry?.let { String.format(" (%.0f l)", it) } ?: ""))
    }
}
