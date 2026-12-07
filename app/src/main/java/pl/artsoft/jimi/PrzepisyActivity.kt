package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.Normalizer

/** Przepisy kulinarne (dane w plikach txt w katalogu assets/przepisy, własne sformułowania). */
class PrzepisyActivity : Activity() {

    private class Przepis(
        val nazwa: String, val kuchnia: String, val pora: String, val produkt: String,
        val czas: String, val porcje: String,
        val skladniki: MutableList<String> = mutableListOf(),
        val kroki: MutableList<String> = mutableListOf(),
        var wskazowka: String = ""
    )

    private val wszystkie = mutableListOf<Przepis>()
    private lateinit var root: LinearLayout
    private lateinit var scroll: ScrollView
    private val stos = ArrayList<() -> Unit>()
    private val d by lazy { resources.displayMetrics.density }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        wczytaj()
        scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(18, 20, 28)) }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (24 * d).toInt()) }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val glowna = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(18, 20, 28)) }
        val wroc = Button(this).apply {
            text = "←  Wróć"; isAllCaps = false; textSize = 18f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.rgb(28, 100, 170)); cornerRadius = 14 * d }
            setOnClickListener { onBackPressed() }
        }
        val lpw = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (48 * d).toInt()); lpw.setMargins((12 * d).toInt(), (30 * d).toInt(), 0, (4 * d).toInt())
        glowna.addView(wroc, lpw)
        glowna.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(glowna)
        val q = intent.getStringExtra("szukaj")
        if (!q.isNullOrBlank()) pokazWyniki("Wyniki: $q", szukaj(q)) else pokazStart()
    }

    private fun wczytaj() {
        for (plik in listOf("polska.txt", "polska2.txt", "swiat.txt", "swiat2.txt", "swiat3.txt", "polska3.txt")) {
            var cur: Przepis? = null
            try {
                assets.open("przepisy/$plik").bufferedReader().useLines { ls ->
                    for (l in ls) {
                        val t = l.trim()
                        if (t.startsWith("@")) {
                            val p = t.substring(1).split("|").map { it.trim() }
                            if (p.size >= 6) { cur = Przepis(p[0], p[1], p[2], p[3], p[4], p[5]); wszystkie.add(cur!!) }
                        } else if (t.startsWith("+")) cur?.skladniki?.add(t.substring(1).trim())
                        else if (t.startsWith(">")) cur?.kroki?.add(t.substring(1).trim())
                        else if (t.startsWith("?")) cur?.wskazowka = t.substring(1).trim()
                    }
                }
            } catch (_: Exception) { }
        }
    }

    private fun norm(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace('ł', 'l')

    private fun szukaj(q: String): List<Przepis> {
        val slowa = norm(q).split(" ").filter { it.length >= 3 }.map { if (it.length > 5) it.dropLast(2) else it }
        if (slowa.isEmpty()) return emptyList()
        return wszystkie.filter { p ->
            val txt = norm(p.nazwa + " " + p.kuchnia + " " + p.produkt + " " + p.skladniki.joinToString(" "))
            slowa.all { txt.contains(it) }
        }
    }


    private var biezacy: (() -> Unit)? = null
    private fun idz(f: () -> Unit) { biezacy?.let { stos.add(it) }; biezacy = f; f() }

    override fun onBackPressed() {
        if (stos.isNotEmpty()) { val f = stos.removeAt(stos.size - 1); biezacy = f; f() } else super.onBackPressed()
    }

    private fun tytul(t: String) {
        root.addView(TextView(this).apply { text = t; textSize = 22f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, (10 * d).toInt()) })
    }

    private fun przycisk(t: String, podtytul: String = "", akcja: () -> Unit) {
        val bt = Button(this).apply {
            text = if (podtytul.isEmpty()) t else "$t\n$podtytul"; isAllCaps = false; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.START or Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { setColor(Color.rgb(40, 48, 66)); cornerRadius = 14 * d }
            setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
            setOnClickListener { akcja() }
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.bottomMargin = (8 * d).toInt()
        root.addView(bt, lp)
    }

    private fun tekst(t: String, rozm: Float = 16f, kolor: Int = Color.rgb(224, 228, 236), pogrub: Boolean = false) {
        root.addView(TextView(this).apply { text = t; textSize = rozm; setTextColor(kolor); if (pogrub) typeface = Typeface.DEFAULT_BOLD; setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt()) })
    }

    private fun czysc() { root.removeAllViews(); scroll.scrollTo(0, 0) }

    private fun pokazStart() {
        czysc(); tytul("🍲 Przepisy")
        tekst("${wszystkie.size} przepisów", 14f, Color.rgb(150, 160, 180))
        val pol = wszystkie.count { it.kuchnia == "Polska" }
        przycisk("🇵🇱 Kuchnia polska", "$pol przepisów") { idz { pokazWyniki("Kuchnia polska", wszystkie.filter { it.kuchnia == "Polska" }, true) } }
        przycisk("🌍 Kuchnie świata", "wybierz kraj lub region") { idz { pokazGrupy("Kuchnie świata", wszystkie.filter { it.kuchnia != "Polska" }.groupBy { it.kuchnia }) } }
        przycisk("🕐 Pory dnia", "śniadanie, obiad, kolacja, deser") {
            idz { pokazGrupy("Pory dnia", wszystkie.groupBy { it.pora }, listOf("Śniadanie", "Obiad", "Kolacja", "Deser")) }
        }
        przycisk("🥩 Produkty główne", "mięso, ryby, warzywa, nabiał…") { idz { pokazGrupy("Produkty główne", wszystkie.groupBy { it.produkt }) } }
        val et = EditText(this).apply { hint = "Szukaj (np. kurczak, bigos, ser)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); inputType = InputType.TYPE_CLASS_TEXT; setSingleLine() }
        root.addView(et)
        przycisk("🔍 Szukaj") { val q = et.text.toString(); if (q.isNotBlank()) idz { pokazWyniki("Wyniki: $q", szukaj(q)) } }
        tekst("Przepisy opracowane własnymi słowami na podstawie ogólnie znanych metod. Proporcje ciast, pieczywa i deserów sprawdzono w kilku źródłach; resztę dań przejrzano pod kątem rozsądnych proporcji, ale nie każdą porównano ze źródłami; dopraw do smaku.", 12f, Color.rgb(120, 130, 150))
    }

    private fun pokazGrupy(t: String, g: Map<String, List<Przepis>>, kolejnosc: List<String> = emptyList()) {
        czysc(); tytul(t)
        val klucze = if (kolejnosc.isNotEmpty()) kolejnosc.filter { g.containsKey(it) } else g.keys.sorted()
        for (k in klucze) { val l = g[k] ?: continue; przycisk(k, "${l.size}") { idz { pokazWyniki("$t: $k", l.sortedBy { it.nazwa }) } } }
    }

    private fun pokazWyniki(t: String, l: List<Przepis>, polska: Boolean = false) {
        czysc(); tytul(t)
        if (l.isEmpty()) { tekst("Nic nie znaleziono."); return }
        if (polska) {
            for (pora in listOf("Śniadanie", "Obiad", "Kolacja", "Deser")) {
                val s = l.filter { it.pora == pora }.sortedBy { it.nazwa }; if (s.isEmpty()) continue
                tekst(pora, 15f, Color.rgb(240, 200, 90), true)
                for (p in s) przycisk(p.nazwa, "${p.czas} · ${p.porcje} porcji · ${p.produkt}") { idz { pokazPrzepis(p) } }
            }
        } else for (p in l.sortedBy { it.nazwa }) przycisk(p.nazwa, "${p.kuchnia} · ${p.pora} · ${p.czas}") { idz { pokazPrzepis(p) } }
    }

    private fun pokazPrzepis(p: Przepis) {
        czysc(); tytul(p.nazwa)
        tekst("${p.kuchnia} · ${p.pora} · ${p.produkt}\n⏱ ${p.czas}   🍽 porcje: ${p.porcje}", 14f, Color.rgb(150, 160, 180))
        tekst("Składniki", 18f, Color.rgb(240, 200, 90), true)
        for (s in p.skladniki) tekst("• $s")
        tekst("Przygotowanie", 18f, Color.rgb(240, 200, 90), true)
        p.kroki.forEachIndexed { i, k -> tekst("${i + 1}. $k") }
        if (p.wskazowka.isNotEmpty()) { tekst("Wskazówka", 16f, Color.rgb(240, 200, 90), true); tekst(p.wskazowka) }
        przycisk("←  Wróć do listy") { onBackPressed() }
    }
}
