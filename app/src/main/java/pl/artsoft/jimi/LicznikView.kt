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

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val cy = h * 0.46f
        val r = minOf(w * 0.40f, h * 0.36f)
        val grub = r * 0.12f
        tlo.strokeWidth = grub
        luk.strokeWidth = grub
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, 135f, 270f, false, tlo)
        val o = (obroty ?: 0).coerceIn(0, 7000)
        if (o > 0) {
            luk.color = Color.parseColor("#4FC3F7")
            val doCzerwonej = minOf(o, 6000)
            c.drawArc(rect, 135f, 270f * doCzerwonej / 7000f, false, luk)
            if (o > 6000) {
                luk.color = Color.parseColor("#E53935")
                c.drawArc(rect, 135f + 270f * 6000 / 7000f, 270f * (o - 6000) / 7000f, false, luk)
            }
        }
        bialy.textSize = r * 0.2f
        for (i in 0..7) {
            val kat = Math.toRadians((135.0 + 270.0 * i / 7.0))
            val rr = r + grub * 1.3f
            val x = cx + (rr * Math.cos(kat)).toFloat()
            val y = cy + (rr * Math.sin(kat)).toFloat() + r * 0.07f
            bialy.color = if (i >= 6) Color.parseColor("#FF6E6E") else Color.WHITE
            c.drawText(i.toString(), x, y, bialy)
        }
        bialy.color = Color.WHITE

        niebieski.textSize = r * 0.17f
        c.drawText((if (obroty != null) obroty.toString() else "--") + " obr/min", cx, cy - r * 0.25f, niebieski)
        bialy.textSize = r * 0.62f
        c.drawText(if (predkosc != null) predkosc.toString() else "--", cx, cy + r * 0.25f, bialy)
        szary.textSize = r * 0.18f
        c.drawText("km/h", cx, cy + r * 0.5f, szary)

        val dol = cy + r * 0.95f
        bialy.textSize = r * 0.2f
        c.drawText("ø " + (srednieSpalanie?.let { String.format("%.1f", it) } ?: "--") + " l/100km", cx, dol, bialy)
        zolty.textSize = r * 0.17f
        c.drawText("chwilowe " + (chwiloweSpalanie?.let { String.format("%.1f", it) } ?: "--") + " l/100km", cx, dol + r * 0.25f, zolty)

        val pw = w * 0.27f
        val ph = h * 0.075f
        pole(c, 8f, 8f, pw, ph, (paliwoProc?.toString() ?: "--") + " %", "paliwo")
        pole(c, w - pw - 8f, 8f, pw, ph, String.format("%.1f km", dystansKm), "dystans")
        pole(c, w - pw - 8f, h - ph * 2.2f, pw, ph, (temperatura?.toString() ?: "--") + " °C", "silnik")
        pole(c, 8f, h - ph * 2.2f, pw, ph, (zasieg?.let { "~$it km" } ?: "--"), "zasięg" + (litry?.let { String.format(" (%.0f l)", it) } ?: ""))
    }
}
