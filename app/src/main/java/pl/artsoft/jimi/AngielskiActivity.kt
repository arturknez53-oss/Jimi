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
import java.util.Locale

/**
 * Kurs angielskiego jak na CM5: poziom, lekcja (z blokadą), tryby Lekcja / Powtórka / Fiszki / Quiz PL→EN / Quiz EN→PL,
 * opanowanie, XP i seria. Postęp zapisuje się w telefonie.
 */
class AngielskiActivity : Activity() {

    private class Slowko(val pl: String, val en: String)

    private val poziomy: List<Pair<String, List<Slowko>>> = listOf(
        "Podstawy" to listOf(
            Slowko("dzień dobry", "good morning"), Slowko("dobry wieczór", "good evening"), Slowko("dziękuję", "thank you"),
            Slowko("proszę", "please"), Slowko("przepraszam", "sorry"), Slowko("tak", "yes"), Slowko("nie", "no"),
            Slowko("woda", "water"), Slowko("chleb", "bread"), Slowko("mleko", "milk"), Slowko("kawa", "coffee"),
            Slowko("herbata", "tea"), Slowko("dom", "house"), Slowko("samochód", "car"), Slowko("pies", "dog"),
            Slowko("kot", "cat"), Slowko("książka", "book"), Slowko("telefon", "phone"), Slowko("pieniądze", "money"),
            Slowko("praca", "work"), Slowko("szkoła", "school"), Slowko("przyjaciel", "friend"), Slowko("rodzina", "family"),
            Slowko("dzisiaj", "today"), Slowko("jutro", "tomorrow"), Slowko("wczoraj", "yesterday")
        ),
        "Codzienne życie" to listOf(
            Slowko("Ile to kosztuje?", "How much is it?"), Slowko("Gdzie jest dworzec?", "Where is the station?"),
            Slowko("Nie rozumiem", "I do not understand"), Slowko("Mówisz po polsku?", "Do you speak Polish?"),
            Slowko("Chciałbym zapłacić kartą", "I would like to pay by card"), Slowko("Poproszę rachunek", "The bill, please"),
            Slowko("Jestem głodny", "I am hungry"), Slowko("Jestem zmęczony", "I am tired"),
            Slowko("Potrzebuję pomocy", "I need help"), Slowko("Która jest godzina?", "What time is it?"),
            Slowko("lodówka", "fridge"), Slowko("zakupy", "shopping"), Slowko("pociąg", "train"), Slowko("lotnisko", "airport"),
            Slowko("bilet", "ticket"), Slowko("bagaż", "luggage"), Slowko("apteka", "pharmacy"), Slowko("lekarz", "doctor")
        ),
        "Praca i szklarnia" to listOf(
            Slowko("szklarnia", "greenhouse"), Slowko("pomidor", "tomato"), Slowko("nasiona", "seeds"), Slowko("roślina", "plant"),
            Slowko("liść", "leaf"), Slowko("korzeń", "root"), Slowko("podlewać", "to water"), Slowko("zbierać", "to pick"),
            Slowko("laboratorium", "laboratory"), Slowko("rękawiczki", "gloves"), Slowko("zmiana (w pracy)", "shift"),
            Slowko("umowa", "contract"), Slowko("wynagrodzenie", "salary"), Slowko("kierownik", "supervisor"),
            Slowko("urlop", "holiday"), Slowko("Zaczynam o ósmej", "I start at eight"), Slowko("Skończyłem", "I have finished")
        )
    )


    private var lekcja = 0
    private var tryb = "lekcja"
    private var poz = 0
    private var pokazanoTlumaczenie = false
    private var zablokowane = false
    private var ignorujSpinner = false
    private val rnd = java.util.Random()
    private val opanowane = HashSet<String>()
    private var xp = 0
    private var seria = 0

    private lateinit var spLekcja: Spinner
    private lateinit var opanowaneTxt: TextView
    private lateinit var xpTxt: TextView
    private lateinit var pasek: ProgressBar
    private lateinit var tresc: LinearLayout
    private lateinit var dol: LinearLayout
    private lateinit var pominBlokade: CheckBox
    private val przyciskiTrybu = LinkedHashMap<String, TextView>()

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private fun klucz(l: Int, i: Int) = "${l}_$i"
    private fun opanowaneWLekcji(l: Int): Int = poziomy[l].second.indices.count { opanowane.contains(klucz(l, it)) }
    private fun odblokowana(l: Int): Boolean {
        if (l == 0 || pominBlokade.isChecked) return true
        val p = poziomy[l - 1].second.size
        return opanowaneWLekcji(l - 1) * 100 >= p * 70
    }

    private fun zapisz() {
        Ustawienia.zapisz(this, "ang_op", opanowane.joinToString(","))
        Ustawienia.zapisz(this, "ang_xp", xp.toString())
        Ustawienia.zapisz(this, "ang_seria", seria.toString())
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
        opanowane.addAll(Ustawienia.pobierz(this, "ang_op").split(",").filter { it.isNotEmpty() })
        xp = Ustawienia.pobierz(this, "ang_xp").toIntOrNull() ?: 0
        seria = Ustawienia.pobierz(this, "ang_seria").toIntOrNull() ?: 0

        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(10), dp(8), dp(10), dp(8))

        // poziom i lekcja
        val w1 = LinearLayout(this)
        w1.orientation = LinearLayout.HORIZONTAL
        w1.gravity = Gravity.CENTER_VERTICAL
        w1.addView(tekst("Poziom:", 17f, "#C9CDD4"))
        val spPoziom = Spinner(this)
        spPoziom.adapter = adapter(listOf("A1"))
        w1.addView(spPoziom)
        val l = tekst("  Lekcja:", 17f, "#C9CDD4")
        w1.addView(l)
        spLekcja = Spinner(this)
        w1.addView(spLekcja, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        korzen.addView(w1)

        // opanowanie, XP, seria
        val w2 = LinearLayout(this)
        w2.orientation = LinearLayout.HORIZONTAL
        w2.setPadding(0, dp(4), 0, dp(4))
        opanowaneTxt = tekst("", 17f)
        w2.addView(opanowaneTxt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        xpTxt = tekst("", 17f)
        w2.addView(xpTxt)
        korzen.addView(w2)

        // tryby
        val pasekTrybow = HorizontalScrollView(this)
        pasekTrybow.isHorizontalScrollBarEnabled = false
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        for ((id, nazwa) in listOf("lekcja" to "Lekcja ▶", "powtorka" to "Powtórka", "fiszki" to "Fiszki", "pl_en" to "Quiz PL→EN", "en_pl" to "Quiz EN→PL")) {
            val b = tekst(nazwa, 19f)
            b.setPadding(dp(16), dp(12), dp(16), dp(12))
            b.setOnClickListener { tryb = id; poz = 0; pokazanoTlumaczenie = false; odswiez() }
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

        spLekcja.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pozycja: Int, id: Long) {
                if (ignorujSpinner) return
                if (!odblokowana(pozycja)) {
                    Toast.makeText(this@AngielskiActivity, "Lekcja zablokowana: opanuj 70% poprzedniej lub zaznacz „Pomiń blokadę”.", Toast.LENGTH_LONG).show()
                    ignorujSpinner = true
                    spLekcja.setSelection(lekcja)
                    ignorujSpinner = false
                    return
                }
                lekcja = pozycja
                poz = 0
                pokazanoTlumaczenie = false
                odswiez()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        odswiezLekcje()
        odswiez()
    }

    private fun odswiezLekcje() {
        ignorujSpinner = true
        spLekcja.adapter = adapter(poziomy.indices.map { (if (odblokowana(it)) "" else "🔒 ") + poziomy[it].first })
        spLekcja.setSelection(lekcja)
        ignorujSpinner = false
    }

    private fun lista() = poziomy[lekcja].second

    private fun odswiez() {
        for ((id, v) in przyciskiTrybu) {
            val w = id == tryb
            v.setTextColor(Color.parseColor(if (w) "#4FC3F7" else "#FFFFFF"))
            v.setBackgroundColor(Color.parseColor(if (w) "#242A33" else "#121418"))
        }
        val n = lista().size
        val op = opanowaneWLekcji(lekcja)
        opanowaneTxt.text = "Opanowane: $op / $n"
        xpTxt.text = "☆ $xp XP   🔥 $seria"
        pasek.max = n
        pasek.progress = op
        zablokowane = false
        tresc.removeAllViews()
        dol.removeAllViews()
        when (tryb) {
            "lekcja" -> karta(poz.coerceIn(0, n - 1), false)
            "fiszki" -> karta(rnd.nextInt(n), true)
            "powtorka" -> {
                val do_powtorki = lista().indices.filter { !opanowane.contains(klucz(lekcja, it)) }
                if (do_powtorki.isEmpty()) tresc.addView(tekst("Wszystko w tej lekcji opanowane 🎉", 24f).apply { gravity = Gravity.CENTER; setPadding(0, dp(60), 0, 0) })
                else karta(do_powtorki[rnd.nextInt(do_powtorki.size)], true)
            }
            "pl_en" -> quiz(true)
            "en_pl" -> quiz(false)
        }
    }

    private fun karta(i: Int, ocena: Boolean) {
        val s = lista()[i]
        pokazanoTlumaczenie = false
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
            r.addView(przycisk("Nie wiem") {
                seria = 0
                zapisz()
                odswiez()
            }, LinearLayout.LayoutParams(0, dp(64), 1f))
            r.addView(przycisk("Wiem ✓") {
                opanowane.add(klucz(lekcja, i))
                seria++
                xp += 5
                zapisz()
                odswiezLekcje()
                odswiez()
            }, LinearLayout.LayoutParams(0, dp(64), 1f))
            dol.addView(r)
        } else {
            val ost = i >= lista().size - 1
            dol.addView(przycisk(if (ost) "Koniec lekcji – zrób quiz ➤" else "Dalej ➤") {
                xp += 2
                zapisz()
                if (ost) { tryb = "pl_en"; poz = 0 } else poz = i + 1
                odswiez()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        }
    }

    private fun quiz(plEn: Boolean) {
        val lis = lista()
        val i = rnd.nextInt(lis.size)
        val s = lis[i]
        val pyt = tekst(if (plEn) s.pl else s.en, 30f)
        pyt.setTypeface(null, Typeface.BOLD)
        pyt.gravity = Gravity.CENTER
        pyt.setPadding(dp(8), dp(24), dp(8), dp(24))
        tresc.addView(pyt)
        val zle = lis.filter { it !== s }.shuffled(rnd).take(3)
        val opcje = (zle + s).shuffled(rnd)
        val przyciski = ArrayList<Pair<Button, Slowko>>()
        for (o in opcje) {
            val b = Button(this)
            b.text = if (plEn) o.en else o.pl
            b.textSize = 22f
            b.isAllCaps = false
            przyciski.add(Pair(b, o))
            b.setOnClickListener {
                if (zablokowane) return@setOnClickListener
                zablokowane = true
                if (o === s) {
                    kolor(b, "#2E7D32")
                    opanowane.add(klucz(lekcja, i))
                    seria++
                    xp += 10
                    info("Dobrze! 🎉")
                } else {
                    kolor(b, "#C62828")
                    seria = 0
                    przyciski.first { it.second === s }.first.let { kolor(it, "#2E7D32") }
                    info("Poprawnie: " + (if (plEn) s.en else s.pl))
                }
                zapisz()
                opanowaneTxt.text = "Opanowane: " + opanowaneWLekcji(lekcja) + " / " + lis.size
                xpTxt.text = "☆ $xp XP   🔥 $seria"
                pasek.progress = opanowaneWLekcji(lekcja)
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
