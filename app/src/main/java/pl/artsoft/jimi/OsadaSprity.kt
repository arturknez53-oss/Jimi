package pl.artsoft.jimi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject

/** Sprity 3D Osady (rendery z CM5-Jimi, zmniejszone do skali gry). © Artur Knez */
class OSprity(private val ctx: Context) {
    class MB(val w: Int, val h: Int, val ax: Float, val ay: Float)
    class MU(val f: Int, val ax: Float, val ay: Float, val anims: Map<String, Int>)

    val bud = HashMap<String, MB>()
    val jed = HashMap<String, MU>()
    val drz = HashMap<String, Pair<Float, Float>>()
    private val cache = HashMap<String, Bitmap?>()

    init {
        try {
            val j = JSONObject(ctx.assets.open("osada/meta.json").bufferedReader().readText())
            val b = j.getJSONObject("b")
            for (k in b.keys()) { val o = b.getJSONObject(k); bud[k] = MB(o.getInt("w"), o.getInt("h"), o.getDouble("ax").toFloat(), o.getDouble("ay").toFloat()) }
            val u = j.getJSONObject("u")
            for (k in u.keys()) {
                val o = u.getJSONObject(k); val an = o.getJSONObject("anims"); val m = HashMap<String, Int>()
                for (a in an.keys()) m[a] = an.getInt(a)
                jed[k] = MU(o.getInt("f"), o.getDouble("ax").toFloat(), o.getDouble("ay").toFloat(), m)
            }
            val t = j.getJSONObject("t")
            for (k in t.keys()) { val o = t.getJSONObject(k); drz[k] = Pair(o.getDouble("ax").toFloat(), o.getDouble("ay").toFloat()) }
        } catch (e: Exception) { }
    }

    private fun wczytaj(sciezka: String): Bitmap? {
        if (cache.containsKey(sciezka)) return cache[sciezka]
        val b = try { ctx.assets.open(sciezka).use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null }
        cache[sciezka] = b; return b
    }

    fun tekstura(nazwa: String): Bitmap? = wczytaj("osada/g/$nazwa.jpg")
    fun budynek(nazwa: String, red: Boolean): Bitmap? = wczytaj("osada/b/" + nazwa + (if (red) "_r" else "") + ".webp")
    fun drzewo(nazwa: String): Bitmap? = wczytaj("osada/t/$nazwa.webp")
    /** Pasek klatek (jedna animacja, jeden kierunek). Zwierzeta nie maja wariantu czerwonego. */
    fun pasek(jednostka: String, anim: String, kier: String, red: Boolean): Bitmap? {
        val r = red && jednostka in listOf("rolnik", "wlocznik", "lucznik")
        return wczytaj("osada/u/" + jednostka + "_" + anim + "_" + kier + (if (r) "_r" else "") + ".webp")
    }
}
