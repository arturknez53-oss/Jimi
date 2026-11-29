package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/**
 * Kurs angielskiego dokładnie jak na CM5 (dane i zasady z eksportu): poziomy A1–B2, grupy wiekowe, blokada lekcji (70%),
 * Lekcja z 10 ćwiczeniami (słuchaj, tłumacz, klocki, luka, pary, wpisz), serca, XP, seria, odznaki, Powtórka, Fiszki, Quizy, Słuchanie.
 */
class AngielskiActivity : Activity() {

    private class Wp(val en: String, val pl: String, val z: String, val e: String)
    private class Lek(val id: String, val tytul: String, val grupa: String, val wpisy: List<Wp>)
    private class Poz(val id: String, val lek: List<Lek>)

    /** Jedno ćwiczenie. */
    private class Cw(val typ: String, val wp: Wp, val lek: Lek)

    private val poziomy = ArrayList<Poz>()
    private var komunikaty = JSONObject()
    private val rnd = java.util.Random()

    // postęp (jak angielski_postep.json na CM5)
    private var postep = JSONObject()
    private var slowka = JSONObject()
    private var gra = JSONObject()

    private var pi = 0
    private var li = 0
    private var tryb = "fiszki"
    private var ignorujSpinner = false

    // sesja lekcji / powtórki
    private var sesja: MutableList<Cw> = ArrayList()
    private var sesjaPoz = 0
    private var sesjaDobre = 0
    private var sesjaBezBledu = true
    private var serca = 3
    private var sesjaXp = 0
    private var sesjaPowtorka = false
    private var sesjaLek: Lek? = null
    private var poprzedniTyp = ""
    private var blokada = false

    private lateinit var spPoziom: Spinner
    private lateinit var spLekcja: Spinner
    private lateinit var spGrupa: Spinner
    private lateinit var opanowaneTxt: TextView
    private lateinit var graTxt: TextView
    private lateinit var pasek: ProgressBar
    private lateinit var tresc: LinearLayout
    private lateinit var dol: LinearLayout
    private lateinit var pominBlokade: CheckBox
    private val przyciskiTrybu = LinkedHashMap<String, TextView>()
    private val grupy = listOf("wszyscy" to "Wszyscy", "12-13" to "12–13 lat", "15-18" to "15–18 lat")

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    // ---------------- dane i postęp ----------------
    private fun wczytaj() {
        val o = JSONObject(assets.open("kurs.json").bufferedReader(Charsets.UTF_8).readText())
        komunikaty = o.getJSONObject("komunikaty")
        val pa = o.getJSONArray("poziomy")
        for (i in 0 until pa.length()) {
            val po = pa.getJSONObject(i)
            val la = po.getJSONArray("lekcje")
            val lek = ArrayList<Lek>()
            for (j in 0 until la.length()) {
                val lo = la.getJSONObject(j)
                val wa = lo.getJSONArray("w")
                val w = ArrayList<Wp>()
                for (k in 0 until wa.length()) {
                    val x = wa.getJSONObject(k)
                    w.add(Wp(x.getString("en"), x.getString("pl"), x.optString("z"), x.optString("e")))
                }
                lek.add(Lek(lo.getString("id"), lo.getString("t"), lo.getString("g"), w))
            }
            poziomy.add(Poz(po.getString("id"), lek))
        }
        postep = try { JSONObject(Ustawienia.pobierz(this, "ang_cm5").ifEmpty { "{}" }) } catch (e: Exception) { JSONObject() }
        slowka = postep.optJSONObject("slowka") ?: JSONObject().also { postep.put("slowka", it) }
        gra = postep.optJSONObject("gra") ?: JSONObject().also { postep.put("gra", it) }
        if (!gra.has("lekcje")) gra.put("lekcje", JSONObject())
        if (!gra.has("odznaki")) gra.put("odznaki", JSONObject())
        if (!gra.has("grupa")) gra.put("grupa", "wszyscy")
    }

    private fun zapisz() {
        Ustawienia.zapisz(this, "ang_cm5", postep.toString())
    }

    private fun kl(l: Lek, en: String) = l.id + ":" + en.lowercase()
    private fun dobrze(l: Lek, w: Wp) = slowka.optJSONObject(kl(l, w.en))?.optInt("dobrze", 0) ?: 0
    private fun zle(l: Lek, w: Wp) = slowka.optJSONObject(kl(l, w.en))?.optInt("zle", 0) ?: 0
    private fun opanowany(l: Lek, w: Wp) = dobrze(l, w) >= 3

    private fun ocen(l: Lek, w: Wp, ok: Boolean) {
        val k = kl(l, w.en)
        val o = slowka.optJSONObject(k) ?: JSONObject().also { slowka.put(k, it) }
        if (ok) o.put("dobrze", o.optInt("dobrze", 0) + 1)
        else { o.put("zle", o.optInt("zle", 0) + 1); o.put("dobrze", maxOf(0, o.optInt("dobrze", 0) - 1)) }
    }

    private fun stanLekcji(l: Lek): JSONObject = gra.getJSONObject("lekcje").optJSONObject(l.id) ?: JSONObject()
    private fun zaliczona(l: Lek) = stanLekcji(l).optBoolean("zaliczona", false)
    private fun ukonczona(l: Lek) = stanLekcji(l).optBoolean("ukonczona", false)
    private fun grupaAktualna() = gra.optString("grupa", "wszyscy")

    private fun lekcjeWidoczne(pp: Int): List<Lek> {
        val wszystkie = poziomy[pp].lek
        val g = grupaAktualna()
        if (g == "wszyscy") return wszystkie
        val f = wszystkie.filter { it.grupa == "wszyscy" || it.grupa == g }
        return if (f.isEmpty()) wszystkie else f
    }

    private fun odblokowana(idx: Int): Boolean {
        val lista = lekcjeWidoczne(pi)
        if (gra.optBoolean("pomin_blokade", false) || idx == 0) return true
        return zaliczona(lista[idx]) || zaliczona(lista[idx - 1])
    }

    private fun lek(): Lek = lekcjeWidoczne(pi)[li.coerceIn(0, lekcjeWidoczne(pi).size - 1)]

    private fun dzis(): String = LocalDate.now().toString()

    private fun notujNauke() {
        val ostatni = gra.optString("ostatni_dzien", "")
        val d = dzis()
        if (ostatni == d) return
        val wczoraj = LocalDate.now().minusDays(1).toString()
        gra.put("seria", if (ostatni == wczoraj) gra.optInt("seria", 0) + 1 else 1)
        gra.put("ostatni_dzien", d)
        if (gra.optInt("seria", 0) >= 5) odznaka("seria_5")
    }

    private fun odznaka(k: String) {
        val o = gra.getJSONObject("odznaki")
        if (!o.has(k)) o.put(k, dzis())
    }

    private fun seriaPokaz(): Int {
        val ost = gra.optString("ostatni_dzien", "")
        return if (ost == dzis() || ost == LocalDate.now().minusDays(1).toString()) gra.optInt("seria", 0) else 0
    }

    private fun dodajXp(n: Int) {
        gra.put("xp", gra.optInt("xp", 0) + n)
        if (gra.optInt("xp", 0) >= 100) odznaka("xp_100")
    }

    private fun komunikat(klucz: String, poprawna: String = ""): String {
        val a = komunikaty.optJSONArray(klucz) ?: return ""
        if (a.length() == 0) return ""
        return a.getString(rnd.nextInt(a.length())).replace("{poprawna}", poprawna)
    }

    // ---------------- UI pomocnicze ----------------
    private fun kolor(b: View, k: String) {
        val t = GradientDrawable()
        t.cornerRadius = dp(10).toFloat()
        t.setColor(Color.parseColor(k))
        b.background = t
    }

    private fun przycisk(t: String, wys: Int = 60, akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.textSize = 19f
        b.isAllCaps = false
        b.setOnClickListener { akcja() }
        b.minHeight = dp(wys)
        b.minimumHeight = dp(wys)
        b.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        return b
    }

    private fun tekst(t: String, rozmiar: Float, kolor: String = "#FFFFFF"): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(kolor))
        return v
    }

    private fun srodek(t: String, rozmiar: Float, k: String = "#FFFFFF"): TextView =
        tekst(t, rozmiar, k).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) }

    private fun adapter(elementy: List<String>): ArrayAdapter<String> = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, elementy) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(Color.WHITE)
            v.textSize = 17f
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

    private fun mow(t: String) = Mowa.powiedz(this, t, Locale.UK)

    // ---------------- ekran ----------------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wczytaj()
        val ostatnia = postep.optString("ostatnia_lekcja_id", "")
        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(10), dp(8), dp(10), dp(8))
        korzen.addView(przyciskWroc(this))

        val w1 = LinearLayout(this)
        w1.orientation = LinearLayout.HORIZONTAL
        w1.gravity = Gravity.CENTER_VERTICAL
        w1.addView(tekst("Poziom:", 16f, "#C9CDD4"))
        spPoziom = Spinner(this)
        spPoziom.adapter = adapter(poziomy.map { it.id })
        w1.addView(spPoziom)
        w1.addView(tekst(" Lekcja:", 16f, "#C9CDD4"))
        spLekcja = Spinner(this)
        w1.addView(spLekcja, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        korzen.addView(w1)

        val w2 = LinearLayout(this)
        w2.orientation = LinearLayout.HORIZONTAL
        w2.gravity = Gravity.CENTER_VERTICAL
        w2.addView(tekst("Dla kogo:", 16f, "#C9CDD4"))
        spGrupa = Spinner(this)
        spGrupa.adapter = adapter(grupy.map { it.second })
        spGrupa.setSelection(grupy.indexOfFirst { it.first == grupaAktualna() }.coerceAtLeast(0))
        w2.addView(spGrupa)
        pominBlokade = CheckBox(this)
        pominBlokade.text = "Pomiń blokadę"
        pominBlokade.setTextColor(Color.parseColor("#C9CDD4"))
        pominBlokade.isChecked = gra.optBoolean("pomin_blokade", false)
        w2.addView(pominBlokade)
        korzen.addView(w2)

        val w3 = LinearLayout(this)
        w3.orientation = LinearLayout.HORIZONTAL
        opanowaneTxt = tekst("", 16f)
        w3.addView(opanowaneTxt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        graTxt = tekst("", 16f)
        w3.addView(graTxt)
        korzen.addView(w3)

        val pasekTrybow = HorizontalScrollView(this)
        pasekTrybow.isHorizontalScrollBarEnabled = false
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        for ((id, nazwa) in listOf("lekcja" to "Lekcja ▶", "powtorka" to "Powtórka", "fiszki" to "Fiszki", "pl_en" to "Quiz PL→EN", "en_pl" to "Quiz EN→PL", "sluchanie" to "Słuchanie")) {
            val b = tekst(nazwa, 18f)
            b.setPadding(dp(14), dp(10), dp(14), dp(10))
            b.setOnClickListener { start(id) }
            przyciskiTrybu[id] = b
            rzad.addView(b)
        }
        pasekTrybow.addView(rzad)
        korzen.addView(pasekTrybow)

        pasek = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        korzen.addView(pasek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)))

        val sk = ScrollView(this)
        tresc = LinearLayout(this)
        tresc.orientation = LinearLayout.VERTICAL
        tresc.setPadding(dp(6), dp(10), dp(6), dp(10))
        sk.addView(tresc)
        korzen.addView(sk, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dol = LinearLayout(this)
        dol.orientation = LinearLayout.VERTICAL
        korzen.addView(dol)
        setContentView(korzen)

        // ostatnio wybrana lekcja
        if (ostatnia.isNotEmpty()) {
            for ((i, p) in poziomy.withIndex()) {
                val idx = lekcjeWidoczne(i).indexOfFirst { it.id == ostatnia }
                if (idx >= 0) { pi = i; li = idx; break }
            }
        }
        odswiezListy()

        spPoziom.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(pa: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner || pozycja == pi) return
                pi = pozycja; li = 0
                odswiezListy(); start(if (tryb == "lekcja" || tryb == "powtorka") "fiszki" else tryb)
            }
            override fun onNothingSelected(pa: AdapterView<*>?) {}
        }
        spLekcja.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(pa: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner || pozycja == li) return
                li = pozycja
                postep.put("ostatnia_lekcja_id", lek().id)
                zapisz()
                start(if (tryb == "lekcja" || tryb == "powtorka") "fiszki" else tryb)
            }
            override fun onNothingSelected(pa: AdapterView<*>?) {}
        }
        spGrupa.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(pa: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner) return
                val g = grupy[pozycja].first
                if (g == grupaAktualna()) return
                gra.put("grupa", g); zapisz()
                li = 0
                odswiezListy(); start("fiszki")
            }
            override fun onNothingSelected(pa: AdapterView<*>?) {}
        }
        pominBlokade.setOnCheckedChangeListener { _, c ->
            gra.put("pomin_blokade", c); zapisz(); odswiezListy()
        }
        start("fiszki")
    }

    private fun odswiezListy() {
        ignorujSpinner = true
        val lista = lekcjeWidoczne(pi)
        if (li >= lista.size) li = 0
        spLekcja.adapter = adapter(lista.indices.map { i ->
            val l = lista[i]
            (if (zaliczona(l)) "✓ " else if (!odblokowana(i)) "🔒 " else "") + l.tytul
        })
        spLekcja.setSelection(li)
        spPoziom.setSelection(pi)
        ignorujSpinner = false
    }

    private fun naglowek() {
        for ((id, v) in przyciskiTrybu) {
            val w = id == tryb
            v.setTextColor(Color.parseColor(if (w) "#4FC3F7" else "#FFFFFF"))
            v.setBackgroundColor(Color.parseColor(if (w) "#242A33" else "#121418"))
        }
        val l = lek()
        opanowaneTxt.text = "Opanowane: " + l.wpisy.count { opanowany(l, it) } + " / " + l.wpisy.size
        val sesjaTryb = tryb == "lekcja" || tryb == "powtorka"
        graTxt.text = (if (sesjaTryb && sesja.isNotEmpty()) "♥".repeat(serca) + "♡".repeat(3 - serca) + " " else "") +
            "⭐" + gra.optInt("xp", 0) + " 🔥" + seriaPokaz() + " 🏅" + gra.getJSONObject("odznaki").length()
        if (sesjaTryb && sesja.isNotEmpty()) { pasek.max = sesja.size; pasek.progress = sesjaPoz }
        else { pasek.max = l.wpisy.size; pasek.progress = l.wpisy.count { opanowany(l, it) } }
    }

    private fun czysc() {
        tresc.removeAllViews()
        dol.removeAllViews()
        blokada = false
    }

    private fun start(t: String) {
        tryb = t
        czysc()
        when (t) {
            "lekcja" -> startLekcji(false)
            "powtorka" -> startLekcji(true)
            "fiszki" -> { sesja = ArrayList(); fiszka() }
            "pl_en" -> { sesja = ArrayList(); quiz(true) }
            "en_pl" -> { sesja = ArrayList(); quiz(false) }
            "sluchanie" -> { sesja = ArrayList(); sluchanie() }
        }
        naglowek()
    }

    // ---------------- losowanie wpisów ----------------
    private fun losujWazony(l: Lek, wykluczony: Wp?): Wp {
        val kand = l.wpisy.filter { it !== wykluczony }.ifEmpty { l.wpisy }
        val wagi = kand.map { 1 + 3 * zle(l, it) + (if (!opanowany(l, it)) 4 else 0) }
        var r = rnd.nextInt(wagi.sum())
        for ((i, w) in wagi.withIndex()) { if (r < w) return kand[i]; r -= w }
        return kand.last()
    }

    // ---------------- fiszki ----------------
    private fun fiszka() {
        czysc()
        val l = lek()
        val w = losujWazony(l, null)
        tresc.addView(srodek("🇬🇧  " + (if (w.e.isNotEmpty()) w.e + " " else "") + w.en, 30f))
        val tl = srodek("", 22f, "#4FC3F7")
        tresc.addView(przycisk("🔊 Posłuchaj") { mow(w.en) })
        tresc.addView(przycisk("Pokaż tłumaczenie") { tl.text = w.pl + (if (w.z.isNotEmpty()) "\n\n" + w.z else "") })
        tresc.addView(tl)
        mow(w.en)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.addView(przycisk("Powtórz ✗") { ocen(l, w, false); zapisz(); odswiezListy(); fiszka(); naglowek() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(przycisk("Umiem ✓") { ocen(l, w, true); zapisz(); odswiezListy(); fiszka(); naglowek() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dol.addView(r)
    }

    // ---------------- quizy i słuchanie ----------------
    private fun opcje(l: Lek, w: Wp, pole: (Wp) -> String): List<String> {
        val poprawna = pole(w)
        val wynik = LinkedHashSet<String>()
        fun dodaj(lista: List<Wp>) {
            for (x in lista.shuffled(rnd)) {
                val v = pole(x)
                if (v.isNotBlank() && !v.equals(poprawna, true) && wynik.none { it.equals(v, true) }) wynik.add(v)
                if (wynik.size >= 3) return
            }
        }
        dodaj(l.wpisy)
        if (wynik.size < 3) dodaj(poziomy[pi].lek.flatMap { it.wpisy })
        if (wynik.size < 3) dodaj(poziomy.flatMap { p -> p.lek.flatMap { it.wpisy } })
        return (wynik.toList() + poprawna).shuffled(rnd)
    }

    private fun quiz(plEn: Boolean) {
        czysc()
        val l = lek()
        val w = losujWazony(l, null)
        tresc.addView(srodek(if (plEn) w.pl else w.en, 30f).apply { setTypeface(null, Typeface.BOLD) })
        if (!plEn) mow(w.en)
        val op = opcje(l, w) { if (plEn) it.en else it.pl }
        val poprawna = if (plEn) w.en else w.pl
        val przyciski = ArrayList<Button>()
        for (o in op) {
            val b = przycisk(o, 66) {}
            przyciski.add(b)
            b.setOnClickListener {
                if (blokada) return@setOnClickListener
                blokada = true
                val ok = o.equals(poprawna, true)
                kolor(b, if (ok) "#2E7D32" else "#C62828")
                if (!ok) przyciski.first { it.text.toString().equals(poprawna, true) }.let { kolor(it, "#2E7D32") }
                ocen(l, w, ok); zapisz(); odswiezListy(); naglowek()
                mow(w.en)
                tresc.addView(srodek(if (ok) "Dobrze! 🎉" else "Poprawnie: $poprawna", 20f))
                dol.removeAllViews()
                dol.addView(przycisk("Dalej ➤", 64) { quiz(plEn); naglowek() })
            }
            tresc.addView(b)
        }
    }

    private fun sluchanie() {
        czysc()
        val l = lek()
        val w = losujWazony(l, null)
        tresc.addView(srodek("🇬🇧  " + (if (w.e.isNotEmpty()) w.e + " " else "") + w.en, 30f))
        tresc.addView(srodek(w.pl, 24f, "#4FC3F7"))
        if (w.z.isNotEmpty()) tresc.addView(srodek(w.z, 20f, "#C9CDD4"))
        tresc.addView(przycisk("🔊 Słowo") { mow(w.en) })
        if (w.z.isNotEmpty()) tresc.addView(przycisk("🔊 Zdanie") { mow(w.z) })
        mow(w.en)
        dol.addView(przycisk("Dalej ➤", 64) { sluchanie() })
    }

    // ---------------- lekcja i powtórka ----------------
    private fun startLekcji(powtorka: Boolean) {
        val l = lek()
        sesjaPowtorka = powtorka
        serca = 3
        sesjaPoz = 0
        sesjaDobre = 0
        sesjaBezBledu = true
        sesjaXp = 0
        poprzedniTyp = ""
        val pary = ArrayList<Pair<Wp, Lek>>()
        if (powtorka) {
            val wszystkie = poziomy.flatMap { p -> p.lek }.filter { ukonczona(it) }
            if (wszystkie.isEmpty()) {
                czysc(); sesja = ArrayList()
                tresc.addView(srodek("Powtórka zbiera najsłabsze słówka z ukończonych lekcji. Przejdź najpierw jedną lekcję.", 20f))
                return
            }
            val kand = wszystkie.flatMap { lk -> lk.wpisy.map { Pair(it, lk) } }
                .filter { !(opanowany(it.second, it.first) && zle(it.second, it.first) == 0) }
                .sortedWith(compareBy({ opanowany(it.second, it.first) }, { -zle(it.second, it.first) }, { dobrze(it.second, it.first) }))
                .take(10)
            if (kand.isEmpty()) {
                czysc(); sesja = ArrayList()
                tresc.addView(srodek("Wszystko opanowane. Nie ma czego powtarzać 🎉", 22f))
                return
            }
            pary.addAll(kand)
            sesjaLek = null
        } else {
            if (!odblokowana(li)) {
                czysc(); sesja = ArrayList()
                tresc.addView(srodek("Zalicz poprzednią lekcję poziomu (min. 70% poprawnych) albo zaznacz „Pomiń blokadę”.", 20f))
                return
            }
            sesjaLek = l
            val st = stanLekcji(l)
            st.put("razy", st.optInt("razy", 0) + 1)
            gra.getJSONObject("lekcje").put(l.id, st)
            postep.put("ostatnia_lekcja_id", l.id)
            var ostatni: Wp? = null
            val kolej = ArrayList<Wp>()
            while (kolej.size < 10) {
                val runda = l.wpisy.shuffled(rnd).toMutableList()
                // waga: częściej słabe; sortuj losowo z wagą
                runda.sortBy { -(rnd.nextDouble() * (1 + 3 * zle(l, it) + (if (!opanowany(l, it)) 4 else 0))) }
                for (w in runda) {
                    if (kolej.size >= 10) break
                    if (w === ostatni) continue
                    kolej.add(w); ostatni = w
                }
            }
            for (w in kolej) pary.add(Pair(w, l))
        }
        sesja = ArrayList()
        for ((w, lk) in pary) sesja.add(Cw("", w, lk))
        zapisz()
        nastepneCw()
    }

    private val typy = listOf("sluchaj", "tlumacz", "klocki", "luka", "pary", "wpisz")

    private fun slowaZdania(z: String): List<String> = z.split(" ").map { it.trim { c -> !c.isLetterOrDigit() && c != '\'' } }.filter { it.isNotEmpty() }

    private fun mozna(typ: String, w: Wp, l: Lek): Boolean = when (typ) {
        "sluchaj" -> true
        "tlumacz" -> true
        "klocki" -> w.z.isNotEmpty() && slowaZdania(w.z).size in 3..12
        "luka" -> w.z.isNotEmpty() && znajdzWZdaniu(w).isNotEmpty()
        "pary" -> l.wpisy.size >= 3
        else -> true
    }

    private fun bezTo(s: String) = if (s.lowercase().startsWith("to ")) s.substring(3) else s

    private fun znajdzWZdaniu(w: Wp): String {
        val baza = bezTo(w.en)
        val warianty = listOf(baza, baza + "s", baza + "es", baza + "ed", baza + "d", baza + "ing", baza.removeSuffix("e") + "ing", baza.removeSuffix("y") + "ies", baza.removeSuffix("y") + "ied")
        for (v in warianty) {
            val m = Regex("(?<![A-Za-z'])" + Regex.escape(v) + "(?![A-Za-z'])", RegexOption.IGNORE_CASE).find(w.z)
            if (m != null) return m.value
        }
        return ""
    }

    private fun nastepneCw() {
        czysc()
        if (sesjaPoz >= sesja.size) { koniecSesji(false); return }
        val cw = sesja[sesjaPoz]
        val moze = typy.filter { mozna(it, cw.wp, cw.lek) }
        val wybor = moze.filter { it != poprzedniTyp }.ifEmpty { moze }
        val typ = if (wybor.isEmpty()) "wpisz" else wybor[rnd.nextInt(wybor.size)]
        poprzedniTyp = typ
        naglowek()
        pokazCw(typ, cw)
    }

    private fun wynikCw(cw: Cw, ok: Boolean, poprawna: String, czytaj: Boolean, liczOcena: Boolean = true) {
        if (liczOcena) ocen(cw.lek, cw.wp, ok)
        notujNauke()
        if (ok) { sesjaDobre++; sesjaXp += 10; dodajXp(10) } else { sesjaBezBledu = false; serca = maxOf(0, serca - 1) }
        zapisz()
        if (czytaj) mow(if (cw.wp.z.isNotEmpty()) cw.wp.z else cw.wp.en)
        tresc.addView(srodek(if (ok) komunikat("dobrze") else komunikat("zle", poprawna), 20f, if (ok) "#7CE38B" else "#FF8A80"))
        dol.removeAllViews()
        if (serca == 0) {
            dol.addView(przycisk("Dalej ➤", 64) { koniecSesji(true) })
        } else {
            sesjaPoz++
            dol.addView(przycisk("Dalej ➤", 64) { nastepneCw() })
        }
        naglowek()
    }

    private fun pokazCw(typ: String, cw: Cw) {
        val w = cw.wp
        val l = cw.lek
        when (typ) {
            "sluchaj" -> {
                tresc.addView(srodek("Słuchaj i wybierz znaczenie", 17f, "#4FC3F7"))
                tresc.addView(przycisk("🔊 Posłuchaj") { mow(w.en) })
                mow(w.en)
                opcjeWybor(cw, opcje(l, w) { it.pl }, w.pl, true)
            }
            "tlumacz" -> {
                tresc.addView(srodek("Wybierz angielskie słowo", 17f, "#4FC3F7"))
                tresc.addView(srodek(w.pl, 30f).apply { setTypeface(null, Typeface.BOLD) })
                opcjeWybor(cw, opcje(l, w) { it.en }, w.en, true)
            }
            "luka" -> {
                val znal = znajdzWZdaniu(w)
                val zl = Regex("(?<![A-Za-z'])" + Regex.escape(znal) + "(?![A-Za-z'])", RegexOption.IGNORE_CASE).replaceFirst(w.z, "_____")
                tresc.addView(srodek("Uzupełnij lukę", 17f, "#4FC3F7"))
                tresc.addView(srodek("🇬🇧  $zl", 26f))
                tresc.addView(srodek("(" + w.pl + ")", 16f, "#8A8F98"))
                val op = opcje(l, w) { bezTo(it.en) }.map { it }
                // poprawna odpowiedź w formie ze zdania
                val poprawna = znal
                val lista = (op.filter { !it.equals(bezTo(w.en), true) }.take(3) + poprawna).shuffled(rnd)
                opcjeWybor(cw, lista, poprawna, false)
            }
            "klocki" -> klocki(cw)
            "pary" -> pary(cw)
            else -> wpisz(cw)
        }
    }

    private fun opcjeWybor(cw: Cw, op: List<String>, poprawna: String, czytaj: Boolean) {
        val przyciski = ArrayList<Button>()
        for (o in op) {
            val b = przycisk(o, 64) {}
            przyciski.add(b)
            b.setOnClickListener {
                if (blokada) return@setOnClickListener
                blokada = true
                val ok = o.equals(poprawna, true)
                kolor(b, if (ok) "#2E7D32" else "#C62828")
                if (!ok) przyciski.first { it.text.toString().equals(poprawna, true) }.let { kolor(it, "#2E7D32") }
                wynikCw(cw, ok, poprawna, czytaj)
            }
            tresc.addView(b)
        }
    }

    private fun wpisz(cw: Cw) {
        tresc.addView(srodek("Wpisz po angielsku", 17f, "#4FC3F7"))
        tresc.addView(srodek(cw.wp.pl, 30f).apply { setTypeface(null, Typeface.BOLD) })
        val pole = EditText(this)
        pole.textSize = 24f
        pole.setTextColor(Color.WHITE)
        pole.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        pole.gravity = Gravity.CENTER
        tresc.addView(pole)
        tresc.addView(przycisk("Sprawdź", 64) {
            if (blokada) return@przycisk
            blokada = true
            val odp = pole.text.toString().trim().replace(Regex("\\s+"), " ")
            val ok = odp.equals(cw.wp.en.trim().replace(Regex("\\s+"), " "), true)
            wynikCw(cw, ok, cw.wp.en, true)
        })
    }

    private fun klocki(cw: Cw) {
        val slowa = slowaZdania(cw.wp.z)
        tresc.addView(srodek("Ułóż zdanie z klocków", 17f, "#4FC3F7"))
        tresc.addView(srodek("(" + cw.wp.pl + ")", 16f, "#8A8F98"))
        val ulozone = ArrayList<String>()
        val liniaOdp = srodek("", 24f, "#7CE38B")
        tresc.addView(liniaOdp)
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.VERTICAL
        val klocki = slowa.shuffled(rnd)
        val przyciski = ArrayList<Button>()
        val wiersz = android.widget.GridLayout(this)
        wiersz.columnCount = 2
        for (k in klocki) {
            val b = Button(this)
            b.text = k
            b.textSize = 20f
            b.isAllCaps = false
            przyciski.add(b)
            b.setOnClickListener {
                if (blokada) return@setOnClickListener
                ulozone.add(k)
                b.isEnabled = false
                liniaOdp.text = ulozone.joinToString(" ")
            }
            wiersz.addView(b, android.widget.GridLayout.LayoutParams().apply { width = 0; height = ViewGroup.LayoutParams.WRAP_CONTENT; columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f); setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        tresc.addView(wiersz)
        tresc.addView(przycisk("Cofnij", 56) {
            if (blokada || ulozone.isEmpty()) return@przycisk
            val ost = ulozone.removeAt(ulozone.size - 1)
            przyciski.firstOrNull { !it.isEnabled && it.text.toString() == ost }?.isEnabled = true
            liniaOdp.text = ulozone.joinToString(" ")
        })
        tresc.addView(przycisk("Sprawdź", 64) {
            if (blokada || ulozone.size < slowa.size) return@przycisk
            blokada = true
            val ok = ulozone == slowa
            wynikCw(cw, ok, slowa.joinToString(" "), false)
        })
    }

    private fun pary(cw: Cw) {
        val l = cw.lek
        val grupa = (listOf(cw.wp) + l.wpisy.filter { it !== cw.wp }.shuffled(rnd)).take(6)
        tresc.addView(srodek("Dobierz pary", 17f, "#4FC3F7"))
        val lewe = grupa.shuffled(rnd)
        val prawe = grupa.shuffled(rnd)
        var wybL: Int? = null
        var wybP: Int? = null
        var bledy = 0
        var zrobione = 0
        val bL = ArrayList<Button>()
        val bP = ArrayList<Button>()
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        val kolL = LinearLayout(this); kolL.orientation = LinearLayout.VERTICAL
        val kolP = LinearLayout(this); kolP.orientation = LinearLayout.VERTICAL
        fun sprawdz() {
            val a = wybL ?: return
            val b = wybP ?: return
            val ok = lewe[a] === prawe[b]
            if (ok) {
                kolor(bL[a], "#2E7D32"); kolor(bP[b], "#2E7D32")
                bL[a].isEnabled = false; bP[b].isEnabled = false
                ocen(l, lewe[a], true)
                zrobione++
            } else {
                bledy++
                serca = maxOf(0, serca - 1)
                ocen(l, lewe[a], false)
                kolor(bL[a], "#C62828"); kolor(bP[b], "#C62828")
                glownyOpoznij { bL[a].background = null; bP[b].background = null }
            }
            wybL = null; wybP = null
            naglowek()
            if (serca == 0 || zrobione == grupa.size) {
                blokada = true
                zapisz()
                val ok2 = bledy == 0
                notujNauke()
                if (ok2) { sesjaDobre++; sesjaXp += 10; dodajXp(10) } else sesjaBezBledu = false
                zapisz()
                tresc.addView(srodek(if (ok2) komunikat("dobrze") else "Nie wszystkie pary były dobrze.", 20f, if (ok2) "#7CE38B" else "#FF8A80"))
                dol.removeAllViews()
                if (serca == 0) dol.addView(przycisk("Dalej ➤", 64) { koniecSesji(true) })
                else { sesjaPoz++; dol.addView(przycisk("Dalej ➤", 64) { nastepneCw() }) }
                naglowek()
            }
        }
        for ((i, w) in lewe.withIndex()) {
            val b = Button(this); b.text = w.en; b.textSize = 18f; b.isAllCaps = false
            bL.add(b)
            b.setOnClickListener { if (blokada) return@setOnClickListener; wybL = i; mow(w.en); sprawdz() }
            kolL.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        for ((i, w) in prawe.withIndex()) {
            val b = Button(this); b.text = w.pl; b.textSize = 16f; b.isAllCaps = false
            bP.add(b)
            b.setOnClickListener { if (blokada) return@setOnClickListener; wybP = i; sprawdz() }
            kolP.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        rzad.addView(kolL, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        rzad.addView(kolP, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        tresc.addView(rzad)
    }

    private fun glownyOpoznij(akcja: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(akcja, 600)
    }

    private fun koniecSesji(bezSerc: Boolean) {
        czysc()
        val n = sesja.size
        val proc = if (n > 0) sesjaDobre * 100 / n else 0
        val lekcja = sesjaLek
        var tekstKoniec: String
        var bonus = 0
        if (!sesjaPowtorka && lekcja != null) {
            val st = stanLekcji(lekcja)
            if (!bezSerc) {
                st.put("ukonczona", true)
                st.put("data", dzis())
                st.put("najlepszy", maxOf(st.optInt("najlepszy", 0), proc))
                if (proc >= 70) {
                    st.put("zaliczona", true)
                    tekstKoniec = komunikat("koniec_ok")
                } else tekstKoniec = komunikat("koniec_slabo")
                if (sesjaBezBledu) {
                    st.put("bez_bledu", true)
                    bonus = 20
                    dodajXp(20)
                    odznaka("bez_bledu")
                }
                odznaka("pierwsza_lekcja")
                gra.getJSONObject("lekcje").put(lekcja.id, st)
                val widoczne = lekcjeWidoczne(pi)
                if (widoczne.all { zaliczona(it) }) odznaka("poziom_" + poziomy[pi].id)
            } else {
                gra.getJSONObject("lekcje").put(lekcja.id, st)
                tekstKoniec = komunikat("koniec_zycia")
            }
        } else {
            tekstKoniec = if (bezSerc) komunikat("koniec_zycia") else "Powtórka zakończona."
        }
        zapisz()
        tresc.addView(srodek("Podsumowanie", 26f, "#4FC3F7"))
        tresc.addView(srodek("Poprawne: $sesjaDobre / $n ($proc%)", 22f))
        tresc.addView(srodek("XP: +" + (sesjaXp + bonus) + (if (bonus > 0) "  (w tym bonus $bonus za lekcję bez błędu)" else ""), 20f, "#FFB300"))
        tresc.addView(srodek("🔥 seria: " + seriaPokaz() + " dni", 20f))
        tresc.addView(srodek(tekstKoniec, 20f, "#C9CDD4"))
        dol.addView(przycisk("Jeszcze raz", 64) { start(if (sesjaPowtorka) "powtorka" else "lekcja") })
        dol.addView(przycisk("Fiszki", 56) { start("fiszki") })
        odswiezListy()
        sesja = ArrayList()
        naglowek()
    }

    override fun onDestroy() {
        Mowa.cisza()
        super.onDestroy()
    }
}
