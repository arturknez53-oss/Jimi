package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Quiz słówek: polskie słowo na górze, cztery angielskie odpowiedzi. Duże litery, jeden ekran. */
class AngielskiActivity : Activity() {

    private class Slowko(val pl: String, val en: String)

    private val poziomy: List<Pair<String, List<Slowko>>> = listOf(
        "Poziom 1: podstawy" to listOf(
            Slowko("dzień dobry", "good morning"), Slowko("dobry wieczór", "good evening"), Slowko("dziękuję", "thank you"),
            Slowko("proszę", "please"), Slowko("przepraszam", "sorry"), Slowko("tak", "yes"), Slowko("nie", "no"),
            Slowko("woda", "water"), Slowko("chleb", "bread"), Slowko("mleko", "milk"), Slowko("kawa", "coffee"),
            Slowko("herbata", "tea"), Slowko("dom", "house"), Slowko("samochód", "car"), Slowko("pies", "dog"),
            Slowko("kot", "cat"), Slowko("książka", "book"), Slowko("telefon", "phone"), Slowko("pieniądze", "money"),
            Slowko("praca", "work"), Slowko("szkoła", "school"), Slowko("przyjaciel", "friend"), Slowko("rodzina", "family"),
            Slowko("dzisiaj", "today"), Slowko("jutro", "tomorrow"), Slowko("wczoraj", "yesterday")
        ),
        "Poziom 2: codzienne życie" to listOf(
            Slowko("Ile to kosztuje?", "How much is it?"), Slowko("Gdzie jest dworzec?", "Where is the station?"),
            Slowko("Nie rozumiem", "I do not understand"), Slowko("Mówisz po polsku?", "Do you speak Polish?"),
            Slowko("Chciałbym zapłacić kartą", "I would like to pay by card"), Slowko("Poproszę rachunek", "The bill, please"),
            Slowko("Jestem głodny", "I am hungry"), Slowko("Jestem zmęczony", "I am tired"),
            Slowko("Potrzebuję pomocy", "I need help"), Slowko("Która jest godzina?", "What time is it?"),
            Slowko("lodówka", "fridge"), Slowko("zakupy", "shopping"), Slowko("pociąg", "train"), Slowko("lotnisko", "airport"),
            Slowko("bilet", "ticket"), Slowko("bagaż", "luggage"), Slowko("apteka", "pharmacy"), Slowko("lekarz", "doctor")
        ),
        "Poziom 3: praca i szklarnia" to listOf(
            Slowko("szklarnia", "greenhouse"), Slowko("pomidor", "tomato"), Slowko("nasiona", "seeds"), Slowko("roślina", "plant"),
            Slowko("liść", "leaf"), Slowko("korzeń", "root"), Slowko("podlewać", "to water"), Slowko("zbierać", "to pick"),
            Slowko("laboratorium", "laboratory"), Slowko("rękawiczki", "gloves"), Slowko("zmiana (w pracy)", "shift"),
            Slowko("umowa", "contract"), Slowko("wynagrodzenie", "salary"), Slowko("kierownik", "supervisor"),
            Slowko("urlop", "holiday"), Slowko("Zaczynam o ósmej", "I start at eight"), Slowko("Skończyłem", "I have finished")
        )
    )

    private var poziom = 0
    private var licznik = 0
    private var dobre = 0
    private var obecne: Slowko? = null
    private var zablokowane = false
    private val rnd = java.util.Random()

    private lateinit var tytul: TextView
    private lateinit var pytanie: TextView
    private lateinit var wynik: TextView
    private lateinit var kolOdp: LinearLayout
    private lateinit var tekstOdp: TextView

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(8))

        tytul = TextView(this)
        tytul.textSize = 20f
        tytul.setTypeface(null, Typeface.BOLD)
        tytul.setTextColor(Color.parseColor("#4FC3F7"))
        tytul.setOnClickListener {
            poziom = (poziom + 1) % poziomy.size
            licznik = 0
            dobre = 0
            nowe()
        }
        kol.addView(tytul)

        val podpowiedz = TextView(this)
        podpowiedz.text = "(dotknij nazwy poziomu, żeby zmienić)"
        podpowiedz.textSize = 12f
        podpowiedz.setTextColor(Color.parseColor("#8A8F98"))
        kol.addView(podpowiedz)

        wynik = TextView(this)
        wynik.textSize = 18f
        wynik.setTextColor(Color.WHITE)
        wynik.setPadding(0, dp(8), 0, dp(8))
        kol.addView(wynik)

        pytanie = TextView(this)
        pytanie.textSize = 32f
        pytanie.setTypeface(null, Typeface.BOLD)
        pytanie.setTextColor(Color.WHITE)
        pytanie.gravity = Gravity.CENTER
        pytanie.setPadding(dp(8), dp(24), dp(8), dp(24))
        kol.addView(pytanie)

        kolOdp = LinearLayout(this)
        kolOdp.orientation = LinearLayout.VERTICAL
        kol.addView(kolOdp)

        tekstOdp = TextView(this)
        tekstOdp.textSize = 20f
        tekstOdp.setTextColor(Color.WHITE)
        tekstOdp.gravity = Gravity.CENTER
        tekstOdp.setPadding(0, dp(16), 0, dp(8))
        kol.addView(tekstOdp)

        val dalej = Button(this)
        dalej.text = "Dalej ➤"
        dalej.textSize = 22f
        dalej.isAllCaps = false
        dalej.setOnClickListener { nowe() }
        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        val przewijanie = ScrollView(this)
        przewijanie.addView(kol)
        korzen.addView(przewijanie, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val lpDalej = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
        lpDalej.setMargins(dp(16), dp(4), dp(16), dp(12))
        korzen.addView(dalej, lpDalej)

        setContentView(korzen)
        nowe()
    }

    private fun nowe() {
        val lista = poziomy[poziom].second
        tytul.text = poziomy[poziom].first
        wynik.text = "Dobrze: $dobre z $licznik"
        tekstOdp.text = ""
        zablokowane = false
        val s = lista[rnd.nextInt(lista.size)]
        obecne = s
        pytanie.text = s.pl
        val zle = ArrayList(lista.filter { it.en != s.en }).apply { shuffle(rnd) }.take(3)
        val opcje = (zle + s).shuffled(rnd)
        kolOdp.removeAllViews()
        for (o in opcje) {
            val b = Button(this)
            b.text = o.en
            b.textSize = 22f
            b.isAllCaps = false
            b.setOnClickListener { odpowiedz(b, o, s) }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68))
            lp.topMargin = dp(8)
            kolOdp.addView(b, lp)
        }
    }

    private fun kolor(b: Button, kolor: String) {
        val t = GradientDrawable()
        t.cornerRadius = dp(10).toFloat()
        t.setColor(Color.parseColor(kolor))
        b.background = t
    }

    private fun odpowiedz(b: Button, wybrane: Slowko, dobra: Slowko) {
        if (zablokowane) return
        zablokowane = true
        licznik++
        if (wybrane.en == dobra.en) {
            dobre++
            kolor(b, "#2E7D32")
            tekstOdp.text = "Dobrze! 🎉"
        } else {
            kolor(b, "#C62828")
            tekstOdp.text = "Poprawnie: " + dobra.en
            for (i in 0 until kolOdp.childCount) {
                val inny = kolOdp.getChildAt(i) as Button
                if (inny.text.toString() == dobra.en) kolor(inny, "#2E7D32")
            }
        }
        wynik.text = "Dobrze: $dobre z $licznik"
        Mowa.powiedz(this, dobra.en, Locale.US)
    }

    override fun onDestroy() {
        Mowa.cisza()
        super.onDestroy()
    }
}
