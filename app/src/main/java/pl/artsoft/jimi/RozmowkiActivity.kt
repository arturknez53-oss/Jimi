package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Rozmówki angielsko-łotewsko-polskie (z repozytorium English-Latvian-polish-Phrasebook): ponad 2700 zdań i słów,
 * 14 kategorii, poziomy A2–C2. Słuchanie zdań (EN, potem tłumaczenie), słuchanie ciągłe i quiz z punktami.
 */
class RozmowkiActivity : Activity() {

    private class Zd(val kat: String, val poziom: String, val en: String, val lv: String, val pl: String)

    private val kategorie = listOf(
        "words" to "Najpopularniejsze słówka (1000)", "greenhouse" to "Szklarnia (praca przy pomidorach)",
        "lab" to "Laboratorium (analizy nasion)", "work" to "Praca", "interview" to "Rozmowa rekrutacyjna",
        "travel" to "Podróż", "shop" to "Sklep i zakupy", "school" to "Szkoła", "transport" to "Transport i komunikacja",
        "health" to "Lekarz, apteka, szpital", "food" to "Restauracja i jedzenie", "hotel" to "Hotel i nocleg",
        "office" to "Urząd i bank", "daily" to "Życie codzienne"
    )
    private val poziomy = listOf("", "A2", "B1", "B2", "C1", "C2")
    private val tempa = listOf(0.7f to "wolno", 0.85f to "normalnie", 1.0f to "szybko")
    private val jezykiTl = listOf("polski", "łotewski", "polski + łotewski")

    private val wszystkie = ArrayList<Zd>()
    private val glowny = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsGotowy = false
    private var brakLv = false
    private var sesja = 0

    private var tl = 0
    private var poziom = ""
    private var tempo = 1
    private var punkty = 0
    private var seria = 0
    private var ekran = "dom"
    private var aktywnaKat: String? = null
    @Volatile private var ciagle = false

    private lateinit var korzen: LinearLayout
    private val PL = Locale("pl", "PL")
    private val LV = Locale("lv", "LV")

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        punkty = Ustawienia.pobierz(this, "roz_pkt").toIntOrNull() ?: 0
        tl = Ustawienia.pobierz(this, "roz_tl").toIntOrNull() ?: 0
        poziom = Ustawienia.pobierz(this, "roz_poz")
        tempo = Ustawienia.pobierz(this, "roz_tempo").toIntOrNull() ?: 1
        wczytaj()
        tts = TextToSpeech(this) { status ->
            ttsGotowy = status == TextToSpeech.SUCCESS
            if (ttsGotowy) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { glowny.post { poSlowie(utteranceId) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { glowny.post { poSlowie(utteranceId) } }
                })
                val r = tts?.isLanguageAvailable(LV)
                brakLv = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
        korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        setContentView(korzen)
        pokazDom()
    }

    override fun onDestroy() {
        stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onPause() {
        stop()
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (ekran == "dom") super.onBackPressed() else { stop(); pokazDom() }
    }

    private fun wczytaj() {
        for ((id, _) in kategorie) {
            try {
                assets.open("rozmowki/$id.tsv").bufferedReader(Charsets.UTF_8).useLines { linie ->
                    for (l in linie) {
                        if (l.isBlank() || l.startsWith("#")) continue
                        val p = l.split("\t")
                        if (p.size >= 3) wszystkie.add(Zd(id, p[0].trim(), p[1].trim(), p[2].trim(), if (p.size >= 4) p[3].trim() else p[1].trim()))
                    }
                }
            } catch (e: Exception) { }
        }
    }

    private fun zbior(kat: String?): List<Zd> = wszystkie.filter { (kat == null || it.kat == kat) && (poziom.isEmpty() || it.poziom == poziom) }

    private fun kody(): List<String> = when (tl) { 0 -> listOf("pl"); 1 -> listOf("lv"); else -> listOf("pl", "lv") }
    private fun tlum(z: Zd, k: String) = if (k == "pl") z.pl else z.lv

    // ---------- mowa ----------
    private var kolejka: List<Pair<String, Locale>> = emptyList()
    private var kolejkaPoz = 0
    private var poKolejce: (() -> Unit)? = null
    private var idSesji = 0

    private fun graj(lista: List<Pair<String, Locale>>, po: (() -> Unit)? = null) {
        val e = tts
        if (e == null || !ttsGotowy) {
            Toast.makeText(this, "Mowa niegotowa. Zainstaluj silnik mowy z głosami EN/PL/LV.", Toast.LENGTH_SHORT).show()
            return
        }
        e.stop()
        idSesji++
        kolejka = lista.filter { !(it.second == LV && brakLv) }
        if (brakLv && lista.any { it.second == LV }) Toast.makeText(this, "Brak łotewskiego głosu w telefonie (ustawienia mowy).", Toast.LENGTH_SHORT).show()
        kolejkaPoz = 0
        poKolejce = po
        nastepna()
    }

    private fun nastepna() {
        val e = tts ?: return
        if (kolejkaPoz >= kolejka.size) {
            val p = poKolejce
            poKolejce = null
            p?.invoke()
            return
        }
        val (t, l) = kolejka[kolejkaPoz]
        e.setLanguage(l)
        e.setSpeechRate(tempa[tempo].first)
        e.speak(t, TextToSpeech.QUEUE_FLUSH, null, "s${idSesji}_$kolejkaPoz")
    }

    private fun poSlowie(id: String?) {
        if (id == null || !id.startsWith("s${idSesji}_")) return
        kolejkaPoz++
        nastepna()
    }

    private fun stop() {
        ciagle = false
        idSesji++
        poKolejce = null
        glowny.removeCallbacksAndMessages(null)
        tts?.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun zdanie(z: Zd): List<Pair<String, Locale>> {
        val l = ArrayList<Pair<String, Locale>>()
        l.add(Pair(z.en, Locale.UK))
        for (k in kody()) l.add(Pair(tlum(z, k), if (k == "pl") PL else LV))
        return l
    }

    // ---------- UI pomocnicze ----------
    private fun kolor(b: View, k: String) {
        val g = GradientDrawable()
        g.cornerRadius = dp(10).toFloat()
        g.setColor(Color.parseColor(k))
        b.background = g
    }

    private fun przycisk(t: String, wys: Int = 60, k: String = "#2C2F36", akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.textSize = 18f
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        kolor(b, k)
        b.setOnClickListener { akcja() }
        b.minHeight = dp(wys)
        b.minimumHeight = dp(wys)
        b.setPadding(dp(12), dp(8), dp(12), dp(8))
        b.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        return b
    }

    private fun tekst(t: String, rozmiar: Float, k: String = "#FFFFFF", gruby: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(k))
        if (gruby) v.setTypeface(null, Typeface.BOLD)
        return v
    }

    private fun nowyEkran(nazwa: String, tytul: String): LinearLayout {
        ekran = nazwa
        korzen.removeAllViews()
        val gora = tekst(tytul, 22f, "#4FC3F7", true)
        gora.setPadding(dp(16), dp(12), dp(16), dp(8))
        korzen.addView(gora)
        val sk = ScrollView(this)
        val tresc = LinearLayout(this)
        tresc.orientation = LinearLayout.VERTICAL
        tresc.setPadding(dp(16), 0, dp(16), dp(16))
        sk.addView(tresc)
        korzen.addView(sk, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return tresc
    }

    // ---------- ekrany ----------
    private fun pokazDom() {
        val t = nowyEkran("dom", "📖 Rozmówki EN–LV–PL")
        t.addView(tekst("Punkty: $punkty   🔥 serie: $seria", 17f, "#C9CDD4"))
        t.addView(przycisk("Tłumaczenie: " + jezykiTl[tl]) { tl = (tl + 1) % 3; Ustawienia.zapisz(this, "roz_tl", tl.toString()); pokazDom() })
        t.addView(przycisk("Poziom: " + (if (poziom.isEmpty()) "wszystkie" else poziom)) {
            poziom = poziomy[(poziomy.indexOf(poziom) + 1) % poziomy.size]
            Ustawienia.zapisz(this, "roz_poz", poziom)
            pokazDom()
        })
        t.addView(przycisk("Tempo mowy: " + tempa[tempo].second) { tempo = (tempo + 1) % 3; Ustawienia.zapisz(this, "roz_tempo", tempo.toString()); pokazDom() })
        t.addView(przycisk("🎯 Quiz ze wszystkich kategorii", 60, "#1565C0") { quiz(null) })
        t.addView(tekst("Kategorie", 18f, "#8A8F98").apply { setPadding(0, dp(14), 0, dp(4)) })
        for ((id, nazwa) in kategorie) {
            val n = zbior(id).size
            t.addView(przycisk("$nazwa  ($n)") { kategoria(id) })
        }
        t.addView(tekst("Zdania pochodzą z projektu English-Latvian-polish-Phrasebook.\n© Artur Knez", 13f, "#8A8F98").apply { setPadding(0, dp(16), 0, 0) })
    }

    private fun kategoria(id: String) {
        aktywnaKat = id
        val nazwa = kategorie.first { it.first == id }.second
        nowyEkran("kat", nazwa)
        val lista = zbior(id)
        val gora = LinearLayout(this)
        gora.orientation = LinearLayout.HORIZONTAL
        gora.setPadding(dp(16), 0, dp(16), 0)
        val aktualne = tekst("", 16f, "#FFB300")
        gora.addView(przycisk("▶ Ciągłe", 52, "#2E7D32") { if (ciagle) { stop(); aktualne.text = "" } else startCiagle(lista, aktualne) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(6) })
        gora.addView(przycisk("🎯 Quiz", 52, "#1565C0") { quiz(id) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        korzen.addView(gora, 1)
        korzen.addView(aktualne, 2)
        if (lista.isEmpty()) {
            korzen.addView(tekst("Brak zdań na tym poziomie.", 18f).apply { setPadding(dp(16), dp(16), dp(16), 0) })
            return
        }
        val lv = ListView(this)
        lv.divider = null
        lv.adapter = object : ArrayAdapter<Zd>(this, 0, lista) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val z = getItem(position)!!
                val k = LinearLayout(this@RozmowkiActivity)
                k.orientation = LinearLayout.VERTICAL
                k.setPadding(dp(16), dp(10), dp(16), dp(10))
                k.setBackgroundColor(Color.parseColor(if (position % 2 == 0) "#1C1F26" else "#252932"))
                k.addView(tekst(z.en, 20f, "#FFFFFF", true))
                for (kd in kody()) k.addView(tekst(tlum(z, kd), 17f, if (kd == "pl") "#4FC3F7" else "#FFB300"))
                return k
            }
        }
        lv.setOnItemClickListener { _, _, poz, _ ->
            if (!ciagle) graj(zdanie(lista[poz]))
        }
        korzen.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun startCiagle(lista: List<Zd>, podglad: TextView) {
        if (lista.isEmpty()) return
        ciagle = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        var i = 0
        fun krok() {
            if (!ciagle) return
            val z = lista[i % lista.size]
            podglad.text = "▶ " + z.en
            graj(zdanie(z)) {
                i++
                glowny.postDelayed({ krok() }, 800)
            }
        }
        krok()
    }

    private fun quiz(kat: String?) {
        stop()
        val pula = zbior(kat)
        if (pula.size < 4) {
            Toast.makeText(this, "Za mało zdań na tym poziomie.", Toast.LENGTH_SHORT).show()
            return
        }
        val t = nowyEkran("quiz", "🎯 Quiz")
        val z = pula[(Math.random() * pula.size).toInt()]
        val kd = if (tl == 1) "lv" else "pl"
        val info = tekst("Punkty: $punkty   🔥 $seria", 17f, "#C9CDD4")
        t.addView(info)
        t.addView(tekst(z.en, 28f, "#FFFFFF", true).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(12)) })
        t.addView(przycisk("🔊 Posłuchaj") { graj(listOf(Pair(z.en, Locale.UK))) })
        graj(listOf(Pair(z.en, Locale.UK)))
        val zle = pula.filter { it !== z && tlum(it, kd) != tlum(z, kd) }.shuffled().take(3)
        val opcje = (zle + z).shuffled()
        var zablokowane = false
        val wynik = tekst("", 20f).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(8)) }
        val przyciski = ArrayList<Pair<Button, Zd>>()
        for (o in opcje) {
            val b = przycisk(tlum(o, kd), 68) {}
            b.textSize = 20f
            przyciski.add(Pair(b, o))
            b.setOnClickListener {
                if (zablokowane) return@setOnClickListener
                zablokowane = true
                if (o === z) {
                    kolor(b, "#2E7D32")
                    seria++
                    punkty += 10 + minOf(seria, 10)
                    wynik.text = "Dobrze! 🎉"
                } else {
                    kolor(b, "#C62828")
                    seria = 0
                    przyciski.first { it.second === z }.first.let { kolor(it, "#2E7D32") }
                    wynik.text = "Poprawnie: " + tlum(z, kd)
                }
                Ustawienia.zapisz(this, "roz_pkt", punkty.toString())
                info.text = "Punkty: $punkty   🔥 $seria"
            }
            t.addView(b)
        }
        t.addView(wynik)
        t.addView(przycisk("Dalej ➤", 64, "#1565C0") { quiz(kat) })
        t.addView(przycisk("Wróć do kategorii") { if (kat == null) pokazDom() else kategoria(kat) })
    }
}
