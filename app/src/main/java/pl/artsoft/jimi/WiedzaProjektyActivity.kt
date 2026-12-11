package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Baza wiedzy: Projekty. Czytanie wpisów (Jimi, Nawigacja, serwer map, OBD, Miś), szukanie bez internetu
 * i „Zapytaj Jimiego” (odpowiedź tylko z wpisów bazy). Wpisy da się edytować. Duże litery, „Wróć” w każdym widoku. © Artur Knez
 */
class WiedzaProjektyActivity : Activity() {

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private lateinit var przewijanie: ScrollView
    private lateinit var kol: LinearLayout
    private var otwarty: WpisProjektu? = null
    private var ostatniePytanie: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        przewijanie = ScrollView(this)
        przewijanie.setBackgroundColor(Color.parseColor("#121418"))
        przewijanie.fitsSystemWindows = true
        kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        przewijanie.addView(kol)
        setContentView(przewijanie)
        pokazListe(null)
    }

    override fun onBackPressed() {
        if (otwarty != null) pokazListe(null) else super.onBackPressed()
    }

    override fun onDestroy() {
        Mowa.cisza()
        super.onDestroy()
    }

    // ---------- elementy wspólne ----------

    private fun przycisk(tekst: String, kolor: String = "#2A6FA8", rozmiar: Float = 20f, klik: () -> Unit): TextView {
        val b = TextView(this)
        b.text = tekst
        b.textSize = rozmiar
        b.setTypeface(null, Typeface.BOLD)
        b.setTextColor(Color.WHITE)
        b.setPadding(dp(14), dp(12), dp(14), dp(12))
        val tlo = GradientDrawable()
        tlo.setColor(Color.parseColor(kolor))
        tlo.cornerRadius = dp(12).toFloat()
        b.background = tlo
        b.setOnClickListener { klik() }
        return b
    }

    private fun dodaj(v: android.view.View, gora: Int = 8) {
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(gora)
        kol.addView(v, lp)
    }

    private fun naglowek(tytul: String, wroc: () -> Unit) {
        kol.removeAllViews()
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        val w = przycisk("←  Wróć", "#2A6FA8", 20f) { wroc() }
        rzad.addView(w, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val m = przycisk("⋮  Menu", "#3A3F4A", 20f) { menu() }
        val lpm = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lpm.leftMargin = dp(8)
        rzad.addView(m, lpm)
        kol.addView(rzad)
        val t = TextView(this)
        t.text = tytul
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(12), 0, dp(8))
        kol.addView(t)
    }

    private fun stopka() {
        val s = TextView(this)
        s.text = Wersja.napis(this)
        s.textSize = 13f
        s.setTextColor(Color.parseColor("#8A8F98"))
        s.setPadding(0, dp(16), 0, 0)
        kol.addView(s)
    }

    /** Menu programu; wpis „© Artur Knez” jest tu zawsze. */
    private fun menu() {
        val pozycje = arrayOf("Dodaj wpis", "Przywróć wersję z aplikacji", Wersja.PRAWA)
        AlertDialog.Builder(this)
            .setTitle("Baza wiedzy: Projekty")
            .setItems(pozycje) { _, i ->
                when (i) {
                    0 -> dodajWpis()
                    1 -> AlertDialog.Builder(this)
                        .setMessage("Przywrócić wpisy z aplikacji? Twoje zmiany zostaną usunięte.")
                        .setPositiveButton("Przywróć") { _, _ ->
                            WiedzaProjektyBaza.przywroc(this)
                            pokazListe(null)
                        }
                        .setNegativeButton("Anuluj", null)
                        .show()
                    else -> AlertDialog.Builder(this)
                        .setTitle(Wersja.PRAWA)
                        .setMessage(Wersja.napis(this))
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
            .show()
    }

    // ---------- lista, szukanie, pytanie ----------

    private fun pokazListe(wyniki: List<WpisProjektu>?) {
        otwarty = null
        Mowa.cisza()
        naglowek("Baza wiedzy: Projekty") { finish() }

        val pole = EditText(this)
        pole.hint = "Szukaj lub zapytaj (np. do czego jest Valhalla)"
        pole.textSize = 20f
        pole.setTextColor(Color.WHITE)
        pole.setHintTextColor(Color.parseColor("#8A8F98"))
        pole.setText(ostatniePytanie)
        pole.inputType = InputType.TYPE_CLASS_TEXT
        pole.imeOptions = EditorInfo.IME_ACTION_SEARCH
        pole.setOnEditorActionListener { _, akcja, _ ->
            if (akcja == EditorInfo.IME_ACTION_SEARCH) {
                szukaj(pole.text.toString())
                true
            } else false
        }
        dodaj(pole)

        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        val b1 = przycisk("🔍  Szukaj", "#2A6FA8", 20f) { szukaj(pole.text.toString()) }
        rzad.addView(b1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val b2 = przycisk("🧠  Zapytaj Jimiego", "#1E8A6E", 20f) { zapytajJimiego(pole.text.toString()) }
        val lp2 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp2.leftMargin = dp(8)
        rzad.addView(b2, lp2)
        dodaj(rzad)

        val lista = wyniki ?: WiedzaProjektyBaza.wpisy(this)
        if (wyniki != null) {
            val t = TextView(this)
            t.text = if (wyniki.isEmpty()) "Nie mam tego w bazie." else "Znalezione wpisy (${wyniki.size}):"
            t.textSize = 20f
            t.setTextColor(Color.parseColor("#C8CCD4"))
            t.setPadding(0, dp(12), 0, 0)
            kol.addView(t)
            dodaj(przycisk("Pokaż wszystkie wpisy", "#3A3F4A", 18f) { ostatniePytanie = ""; pokazListe(null) })
        }
        var czesc: String? = null
        for (w in lista) {
            if (wyniki == null && w.czesc != czesc) {
                czesc = w.czesc
                val h = TextView(this)
                h.text = w.czesc
                h.textSize = 16f
                h.setTypeface(null, Typeface.BOLD)
                h.setTextColor(Color.parseColor("#7FB8E8"))
                h.setPadding(0, dp(16), 0, dp(2))
                kol.addView(h)
            }
            dodaj(przycisk(w.tytul, "#262B34", 20f) { pokazWpis(w) })
        }
        stopka()
        przewijanie.scrollTo(0, 0)
    }

    private fun szukaj(pytanie: String) {
        ostatniePytanie = pytanie.trim()
        if (ostatniePytanie.isEmpty()) {
            pokazListe(null)
            return
        }
        pokazListe(WiedzaProjektyBaza.szukaj(this, ostatniePytanie))
    }

    /** Odpowiedź tylko z wpisów bazy. AI (jeśli jest i działa) składa odpowiedź z trafionych wpisów; bez AI pokazujemy najlepszy wpis. */
    private fun zapytajJimiego(pytanie: String) {
        ostatniePytanie = pytanie.trim()
        if (ostatniePytanie.isEmpty()) {
            Toast.makeText(this, "Wpisz pytanie.", Toast.LENGTH_SHORT).show()
            return
        }
        val trafione = WiedzaProjektyBaza.szukaj(this, ostatniePytanie, 3)
        otwarty = null
        naglowek("Pytanie do Jimiego") { pokazListe(null) }
        dodaj(tekst("Pytanie: $ostatniePytanie", 18f, "#C8CCD4"))
        if (trafione.isEmpty()) {
            dodaj(tekst("Nie mam tego w bazie. Nie zgaduję.", 22f, "#FFFFFF"))
            stopka()
            return
        }
        val odpowiedz = tekst("Szukam odpowiedzi we wpisach…", 22f, "#FFFFFF")
        dodaj(odpowiedz)
        val zrodla = trafione.joinToString(", ") { it.tytul }
        val dostawcy = Ustawienia.dostawcy(this)
        val awaria = WiedzaProjektyBaza.krotka(trafione[0])
        Thread {
            var wynik: String
            try {
                if (dostawcy.isEmpty()) throw IllegalStateException("brak dostawcy")
                val kontekst = trafione.joinToString("\n\n") { "## " + it.tytul + "\n" + it.tresc }.take(6000)
                val polecenie = "Odpowiedz krótko, po polsku, bez znaczników akcji, WYŁĄCZNIE na podstawie wpisów poniżej. " +
                    "Jeśli odpowiedzi w nich nie ma, napisz dokładnie: Nie mam tego w bazie.\n\n" +
                    kontekst + "\n\nPytanie: " + ostatniePytanie
                wynik = Ai.zapytaj(dostawcy, listOf(Wiad("user", polecenie))).tekst.trim()
            } catch (e: Exception) {
                wynik = awaria + "\n\n(Bez AI: pokazuję najlepszy wpis z bazy.)"
            }
            val gotowy = wynik
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                odpowiedz.text = gotowy
                dodaj(tekst("Źródła w bazie: $zrodla", 15f, "#8A8F98"))
                dodaj(przycisk("🔊  Przeczytaj na głos", "#2A6FA8", 20f) { Mowa.powiedz(this, WiedzaProjektyBaza.bezZnacznikow(gotowy)) })
                for (w in trafione) dodaj(przycisk("Otwórz wpis: " + w.tytul, "#262B34", 18f) { pokazWpis(w) })
                stopka()
            }
        }.start()
    }

    private fun tekst(t: String, rozmiar: Float, kolor: String): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(kolor))
        v.setTextIsSelectable(true)
        v.setPadding(0, dp(6), 0, dp(6))
        return v
    }

    // ---------- pojedynczy wpis ----------

    private fun pokazWpis(w: WpisProjektu) {
        otwarty = w
        naglowek(w.tytul) { pokazListe(null) }
        dodaj(tekst(w.czesc, 14f, "#7FB8E8"))
        dodaj(tekst(pokazTresc(w.tresc), 20f, "#FFFFFF"))
        val rzad = LinearLayout(this)
        rzad.orientation = LinearLayout.HORIZONTAL
        rzad.addView(przycisk("🔊  Czytaj", "#2A6FA8", 20f) { Mowa.powiedz(this, w.czysty()) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.leftMargin = dp(8)
        rzad.addView(przycisk("✏️  Edytuj", "#8A5A1E", 20f) { edytuj(w) }, lp)
        dodaj(rzad, 16)
        stopka()
        przewijanie.scrollTo(0, 0)
    }

    /** Treść do wyświetlenia: bez Markdownu, ale z podziałem na wiersze i znacznikami [CM5]/[SERWER], bo mówią, skąd wiadomo. */
    private fun pokazTresc(t: String): String =
        t.replace("**", "").replace("`", "").lines().joinToString("\n") { l ->
            if (l.trimStart().startsWith("- ")) "• " + l.trimStart().substring(2) else l
        }.trim()

    private fun edytuj(w: WpisProjektu) {
        val pole = EditText(this)
        pole.setText(w.tresc)
        pole.textSize = 16f
        pole.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        pole.setLines(12)
        pole.gravity = android.view.Gravity.TOP
        AlertDialog.Builder(this)
            .setTitle("Edycja: " + w.tytul)
            .setView(pole)
            .setPositiveButton("Zapisz") { _, _ ->
                if (WiedzaProjektyBaza.zapiszWpis(this, w.tytul, pole.text.toString())) {
                    Toast.makeText(this, "Zapisano.", Toast.LENGTH_SHORT).show()
                    pokazWpis(w)
                } else {
                    Toast.makeText(this, "Nie udało się zapisać.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    private fun dodajWpis() {
        val rama = LinearLayout(this)
        rama.orientation = LinearLayout.VERTICAL
        rama.setPadding(dp(16), dp(8), dp(16), 0)
        val tytul = EditText(this)
        tytul.hint = "Tytuł wpisu"
        tytul.textSize = 18f
        val tresc = EditText(this)
        tresc.hint = "Co to / Do czego u nas / Gdzie / Uwagi"
        tresc.textSize = 16f
        tresc.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        tresc.setLines(8)
        tresc.gravity = android.view.Gravity.TOP
        rama.addView(tytul)
        rama.addView(tresc)
        AlertDialog.Builder(this)
            .setTitle("Nowy wpis")
            .setView(rama)
            .setPositiveButton("Dodaj") { _, _ ->
                if (WiedzaProjektyBaza.dodajWpis(this, tytul.text.toString(), tresc.text.toString())) {
                    pokazListe(null)
                } else {
                    Toast.makeText(this, "Pusty albo istniejący tytuł.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }
}
