package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.util.Locale

/**
 * Kurs angielskiego jak na CM5: poziomy A1–B2, lekcje (12–14 zdań) z blokadą, tryby Lekcja / Powtórka / Fiszki /
 * Quiz PL→EN / Quiz EN→PL, ćwiczenie „Uzupełnij lukę”, opanowanie, XP, serca i seria. Postęp zapisuje się w telefonie.
 */
class AngielskiActivity : Activity() {

    private class Zd(val en: String, val pl: String)
    private class Lek(val nazwa: String, val zd: List<Zd>)
    private class Poz(val id: String, val lek: List<Lek>)

    private val poziomy = ArrayList<Poz>()
    private var p = 0
    private var l = 0
    private var tryb = "lekcja"
    private var faza = "karty"
    private var poz = 0
    private var kolejkaLuk: MutableList<Int> = ArrayList()
    private var zablokowane = false
    private var ignorujSpinner = false
    private val rnd = java.util.Random()
    private val opanowane = HashSet<String>()
    private var xp = 0
    private var seria = 0
    private var serca = 3
    private var sercaCzas = 0L

    private lateinit var spPoziom: Spinner
    private lateinit var spLekcja: Spinner
    private lateinit var opanowaneTxt: TextView
    private lateinit var xpTxt: TextView
    private lateinit var pasek: ProgressBar
    private lateinit var tresc: LinearLayout
    private lateinit var dol: LinearLayout
    private lateinit var pominBlokade: CheckBox
    private val przyciskiTrybu = LinkedHashMap<String, TextView>()

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()
    private fun klucz(pp: Int, ll: Int, i: Int) = "${poziomy[pp].id}:$ll:$i"
    private fun lekcja() = poziomy[p].lek[l]
    private fun opanowaneWLekcji(pp: Int, ll: Int): Int = poziomy[pp].lek[ll].zd.indices.count { opanowane.contains(klucz(pp, ll, it)) }

    private fun odblokowana(pp: Int, ll: Int): Boolean {
        if (ll == 0 || pominBlokade.isChecked) return true
        return opanowaneWLekcji(pp, ll - 1) * 100 >= poziomy[pp].lek[ll - 1].zd.size * 70
    }

    private fun zapisz() {
        Ustawienia.zapisz(this, "ang_op2", opanowane.joinToString(","))
        Ustawienia.zapisz(this, "ang_xp", xp.toString())
        Ustawienia.zapisz(this, "ang_seria", seria.toString())
        Ustawienia.zapisz(this, "ang_serca", serca.toString())
        Ustawienia.zapisz(this, "ang_serca_t", sercaCzas.toString())
    }

    private fun odnowSerca() {
        val teraz = System.currentTimeMillis()
        if (serca >= 3) { sercaCzas = teraz; return }
        val minelo = ((teraz - sercaCzas) / (15 * 60 * 1000L)).toInt()
        if (minelo > 0) {
            serca = minOf(3, serca + minelo)
            sercaCzas = if (serca >= 3) teraz else sercaCzas + minelo * 15 * 60 * 1000L
        }
    }

    private fun stracSerce() {
        if (serca == 3) sercaCzas = System.currentTimeMillis()
        serca = maxOf(0, serca - 1)
    }

    private fun wczytaj() {
        val txt = assets.open("kurs.json").bufferedReader(Charsets.UTF_8).readText()
        val arr = JSONObject(txt).getJSONArray("poziomy")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lekcje = ArrayList<Lek>()
            val la = o.getJSONArray("lekcje")
            for (j in 0 until la.length()) {
                val lo = la.getJSONObject(j)
                val za = lo.getJSONArray("zdania")
                val zd = ArrayList<Zd>()
                for (k in 0 until za.length()) zd.add(Zd(za.getJSONObject(k).getString("en"), za.getJSONObject(k).getString("pl")))
                lekcje.add(Lek(lo.getString("nazwa"), zd))
            }
            poziomy.add(Poz(o.getString("id"), lekcje))
        }
    }

    private fun przycisk(t: String, akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.textSize = 18f
        b.isAllCaps = false
        b.setOnClickListener { akcja() }
        return b
    }

    private fun tekst(t: String, rozmiar: Float, kolor: String = "#FFFFFF"): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(kolor))
        return v
    }

    private fun adapter(elementy: List<String>): ArrayAdapter<String> = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, elementy) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(Color.WHITE)
            v.textSize = 18f
            return v
        }
        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getDropDownView(position, convertView, parent) as TextView
            v.setTextColor(Color.WHITE)
            v.setBackgroundColor(Color.parseColor("#252932"))
            v.textSize = 18f
            v.setPadding(dp(14), dp(14), dp(14), dp(14))
            return v
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wczytaj()
        opanowane.addAll(Ustawienia.pobierz(this, "ang_op2").split(",").filter { it.isNotEmpty() })
        xp = Ustawienia.pobierz(this, "ang_xp").toIntOrNull() ?: 0
        seria = Ustawienia.pobierz(this, "ang_seria").toIntOrNull() ?: 0
        serca = Ustawienia.pobierz(this, "ang_serca").toIntOrNull() ?: 3
        sercaCzas = Ustawienia.pobierz(this, "ang_serca_t").toLongOrNull() ?: System.currentTimeMillis()
        odnowSerca()

        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(10), dp(8), dp(10), dp(8))

        val w1 = LinearLayout(this)
        w1.orientation = LinearLayout.HORIZONTAL
        w1.gravity = Gravity.CENTER_VERTICAL
        w1.addView(tekst("Poziom:", 17f, "#C9CDD4"))
        spPoziom = Spinner(this)
        spPoziom.adapter = adapter(poziomy.map { it.id })
        w1.addView(spPoziom)
        w1.addView(tekst("  Lekcja:", 17f, "#C9CDD4"))
        spLekcja = Spinner(this)
        w1.addView(spLekcja, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        korzen.addView(w1)

        val w2 = LinearLayout(this)
        w2.orientation = LinearLayout.HORIZONTAL
        w2.setPadding(0, dp(4), 0, dp(4))
        opanowaneTxt = tekst("", 17f)
        w2.addView(opanowaneTxt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        xpTxt = tekst("", 17f)
        w2.addView(xpTxt)
        korzen.addView(w2)

        val pasekTrybow = HorizontalScrollView(this)
        pasekTrybow.isHorizontalScrollBarEnabled = false
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        for ((id, nazwa) in listOf("lekcja" to "Lekcja ▶", "powtorka" to "Powtórka", "fiszki" to "Fiszki", "pl_en" to "Quiz PL→EN", "en_pl" to "Quiz EN→PL")) {
            val b = tekst(nazwa, 19f)
            b.setPadding(dp(16), dp(12), dp(16), dp(12))
            b.setOnClickListener { tryb = id; faza = "karty"; poz = 0; kolejkaLuk.clear(); odswiez() }
            przyciskiTrybu[id] = b
            rzad.addView(b)
        }
        pasekTrybow.addView(rzad)
        korzen.addView(pasekTrybow)

        pominBlokade = CheckBox(this)
        pominBlokade.text = "Pomiń blokadę lekcji"
        pominBlokade.setTextColor(Color.parseColor("#C9CDD4"))
        pominBlokade.setOnCheckedChangeListener { _, _ -> odswiezLekcje() }
        korzen.addView(pominBlokade)

        pasek = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        korzen.addView(pasek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)))

        val przewijanie = ScrollView(this)
        tresc = LinearLayout(this)
        tresc.orientation = LinearLayout.VERTICAL
        tresc.setPadding(dp(8), dp(12), dp(8), dp(12))
        przewijanie.addView(tresc)
        korzen.addView(przewijanie, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        dol = LinearLayout(this)
        dol.orientation = LinearLayout.VERTICAL
        korzen.addView(dol)
        setContentView(korzen)

        spPoziom.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(pa: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner || pozycja == p) return
                p = pozycja
                l = 0
                faza = "karty"; poz = 0
                odswiezLekcje()
                odswiez()
            }
            override fun onNothingSelected(pa: AdapterView<*>?) {}
        }
        spLekcja.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(pa: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner || pozycja == l) return
                if (!odblokowana(p, pozycja)) {
                    Toast.makeText(this@AngielskiActivity, "Lekcja zablokowana: opanuj 70% poprzedniej lub zaznacz „Pomiń blokadę”.", Toast.LENGTH_LONG).show()
                    ignorujSpinner = true
                    spLekcja.setSelection(l)
                    ignorujSpinner = false
                    return
                }
                l = pozycja
                faza = "karty"; poz = 0; kolejkaLuk.clear()
                odswiez()
            }
            override fun onNothingSelected(pa: AdapterView<*>?) {}
        }
        odswiezLekcje()
        odswiez()
    }

    private fun odswiezLekcje() {
        ignorujSpinner = true
        spLekcja.adapter = adapter(poziomy[p].lek.indices.map { (if (odblokowana(p, it)) "" else "🔒 ") + poziomy[p].lek[it].nazwa })
        spLekcja.setSelection(l)
        spPoziom.setSelection(p)
        ignorujSpinner = false
    }

    private fun gora() {
        val n = lekcja().zd.size
        val op = opanowaneWLekcji(p, l)
        opanowaneTxt.text = "Opanowane: $op / $n"
        xpTxt.text = "♥".repeat(serca) + "♡".repeat(3 - serca) + "   ☆ $xp   🔥$seria"
        pasek.max = n
        pasek.progress = op
    }

    private fun odswiez() {
        odnowSerca()
        for ((id, v) in przyciskiTrybu) {
            val w = id == tryb
            v.setTextColor(Color.parseColor(if (w) "#4FC3F7" else "#FFFFFF"))
            v.setBackgroundColor(Color.parseColor(if (w) "#242A33" else "#121418"))
        }
        gora()
        zablokowane = false
        tresc.removeAllViews()
        dol.removeAllViews()
        val n = lekcja().zd.size
        when (tryb) {
            "lekcja" -> if (faza == "karty") karta(poz.coerceIn(0, n - 1), false) else luka()
            "fiszki" -> karta(rnd.nextInt(n), true)
            "powtorka" -> {
                val doPowt = lekcja().zd.indices.filter { !opanowane.contains(klucz(p, l, it)) }
                if (doPowt.isEmpty()) tresc.addView(tekst("Wszystko w tej lekcji opanowane 🎉", 24f).apply { gravity = Gravity.CENTER; setPadding(0, dp(60), 0, 0) })
                else karta(doPowt[rnd.nextInt(doPowt.size)], true)
            }
            "pl_en" -> if (sercaOk()) quiz(true)
            "en_pl" -> if (sercaOk()) quiz(false)
        }
    }

    private fun sercaOk(): Boolean {
        if (serca > 0) return true
        val min = 15 - ((System.currentTimeMillis() - sercaCzas) / 60000L).toInt().coerceIn(0, 14)
        tresc.addView(tekst("💔 Brak serc.\nKolejne za ok. $min min.\nW tym czasie możesz ćwiczyć w trybach Lekcja (karty), Fiszki i Powtórka.", 20f).apply { gravity = Gravity.CENTER; setPadding(0, dp(50), 0, 0) })
        return false
    }

    private fun karta(i: Int, ocena: Boolean) {
        val s = lekcja().zd[i]
        val flaga = tekst("🇬🇧  " + s.en, 28f)
        flaga.gravity = Gravity.CENTER
        flaga.setPadding(0, dp(40), 0, dp(24))
        tresc.addView(flaga)
        val tlum = tekst("", 24f, "#4FC3F7")
        tlum.gravity = Gravity.CENTER
        tlum.setPadding(0, dp(16), 0, 0)
        tresc.addView(przycisk("🔊 Posłuchaj") { Mowa.powiedz(this, s.en, Locale.US) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)))
        tresc.addView(przycisk("Pokaż tłumaczenie") { tlum.text = s.pl }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)))
        tresc.addView(tlum)
        Mowa.powiedz(this, s.en, Locale.US)
        if (ocena) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.addView(przycisk("Nie wiem") { seria = 0; zapisz(); odswiez() }, LinearLayout.LayoutParams(0, dp(64), 1f))
            r.addView(przycisk("Wiem ✓") {
                opanowane.add(klucz(p, l, i))
                seria++
                xp += 5
                zapisz()
                odswiezLekcje()
                odswiez()
            }, LinearLayout.LayoutParams(0, dp(64), 1f))
            dol.addView(r)
        } else {
            val ost = i >= lekcja().zd.size - 1
            dol.addView(przycisk(if (ost) "Ćwiczenia ➤" else "Dalej ➤") {
                xp += 2
                zapisz()
                if (ost) {
                    faza = "luki"
                    kolejkaLuk = lekcja().zd.indices.shuffled(rnd).toMutableList()
                } else poz = i + 1
                odswiez()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        }
    }

    private val rzadkie = setOf("the", "and", "you", "are", "was", "for", "this", "that", "with", "have", "from", "what", "your")

    /** Ćwiczenie „Uzupełnij lukę”: brakujące słowo z zdania, cztery odpowiedzi ze słów lekcji. */
    private fun luka() {
        if (!sercaOk()) return
        if (kolejkaLuk.isEmpty()) {
            tresc.addView(tekst("Lekcja ukończona! 🎉", 26f).apply { gravity = Gravity.CENTER; setPadding(0, dp(50), 0, dp(10)) })
            tresc.addView(tekst("Opanowane: " + opanowaneWLekcji(p, l) + " / " + lekcja().zd.size, 20f, "#C9CDD4").apply { gravity = Gravity.CENTER })
            dol.addView(przycisk("Zrób quiz ➤") { tryb = "pl_en"; odswiez() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
            return
        }
        val i = kolejkaLuk[0]
        val s = lekcja().zd[i]
        val slowa = Regex("[A-Za-z']+").findAll(s.en).map { it.value }.toList()
        val kandydaci = slowa.withIndex().filter { it.index > 0 && it.value.length >= 3 && it.value.lowercase() !in rzadkie }
        val cel = (if (kandydaci.isNotEmpty()) kandydaci.maxByOrNull { it.value.length }!!.value else slowa.maxByOrNull { it.length } ?: s.en)
        val zdanieZLuka = Regex("\\b" + Regex.escape(cel) + "\\b").replaceFirst(s.en, "____")
        val inne = lekcja().zd.flatMap { z -> Regex("[A-Za-z']+").findAll(z.en).map { it.value }.toList() }
            .filter { it.length >= 3 && !it.equals(cel, true) }.distinctBy { it.lowercase() }
        val zle = inne.sortedBy { Math.abs(it.length - cel.length) * 10 + rnd.nextInt(10) }.take(6).shuffled(rnd).take(3)
        val opcje = (zle + cel).shuffled(rnd)

        tresc.addView(tekst(lekcja().nazwa + " – ćwiczenie", 14f, "#8A8F98").apply { gravity = Gravity.CENTER })
        tresc.addView(tekst("Uzupełnij lukę", 17f, "#4FC3F7").apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(10)) })
        tresc.addView(tekst("🇬🇧  $zdanieZLuka", 26f).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10)) })
        tresc.addView(tekst("Znaczenie: " + s.pl, 16f, "#8A8F98").apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(10)) })
        val wynik = tekst("", 20f).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(8)) }
        val przyciski = ArrayList<Pair<Button, String>>()
        for (o in opcje) {
            val b = Button(this)
            b.text = o
            b.textSize = 22f
            b.isAllCaps = false
            przyciski.add(Pair(b, o))
            b.setOnClickListener {
                if (zablokowane) return@setOnClickListener
                zablokowane = true
                if (o.equals(cel, true)) {
                    kolor(b, "#2E7D32")
                    opanowane.add(klucz(p, l, i))
                    kolejkaLuk.removeAt(0)
                    seria++
                    xp += 10
                    wynik.text = "Dobrze! 🎉"
                } else {
                    kolor(b, "#C62828")
                    przyciski.first { it.second.equals(cel, true) }.first.let { kolor(it, "#2E7D32") }
                    seria = 0
                    stracSerce()
                    kolejkaLuk.removeAt(0)
                    kolejkaLuk.add(i)
                    wynik.text = "Poprawnie: $cel"
                }
                zapisz()
                gora()
                Mowa.powiedz(this, s.en, Locale.US)
                dol.removeAllViews()
                dol.addView(przycisk("Dalej ➤") { odswiezLekcje(); odswiez() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
            lp.topMargin = dp(8)
            tresc.addView(b, lp)
        }
        tresc.addView(wynik)
    }

    private fun quiz(plEn: Boolean) {
        val lis = lekcja().zd
        val i = rnd.nextInt(lis.size)
        val s = lis[i]
        val pyt = tekst(if (plEn) s.pl else s.en, 28f)
        pyt.setTypeface(null, Typeface.BOLD)
        pyt.gravity = Gravity.CENTER
        pyt.setPadding(dp(8), dp(24), dp(8), dp(24))
        tresc.addView(pyt)
        val zle = lis.filter { it !== s }.shuffled(rnd).take(3)
        val opcje = (zle + s).shuffled(rnd)
        val przyciski = ArrayList<Pair<Button, Zd>>()
        for (o in opcje) {
            val b = Button(this)
            b.text = if (plEn) o.en else o.pl
            b.textSize = 20f
            b.isAllCaps = false
            przyciski.add(Pair(b, o))
            b.setOnClickListener {
                if (zablokowane) return@setOnClickListener
                zablokowane = true
                if (o === s) {
                    kolor(b, "#2E7D32")
                    opanowane.add(klucz(p, l, i))
                    seria++
                    xp += 10
                    info("Dobrze! 🎉")
                } else {
                    kolor(b, "#C62828")
                    seria = 0
                    stracSerce()
                    przyciski.first { it.second === s }.first.let { kolor(it, "#2E7D32") }
                    info("Poprawnie: " + (if (plEn) s.en else s.pl))
                }
                zapisz()
                gora()
                Mowa.powiedz(this, s.en, Locale.US)
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68))
            lp.topMargin = dp(8)
            tresc.addView(b, lp)
        }
        dol.addView(przycisk("Dalej ➤") { odswiezLekcje(); odswiez() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
    }

    private fun info(t: String) {
        val v = tekst(t, 20f)
        v.gravity = Gravity.CENTER
        v.setPadding(0, dp(16), 0, dp(8))
        tresc.addView(v)
    }

    private fun kolor(b: Button, kolor: String) {
        val t = GradientDrawable()
        t.cornerRadius = dp(10).toFloat()
        t.setColor(Color.parseColor(kolor))
        b.background = t
    }

    override fun onDestroy() {
        Mowa.cisza()
        super.onDestroy()
    }
}
