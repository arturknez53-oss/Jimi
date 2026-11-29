package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Krzyzowka z opisami (po polsku), port z CM5-Jimi. Litery wpisujesz klawiatura na ekranie (A = Ą itd.). © Artur Knez */
class KrzyzowkaActivity : Activity() {
    private lateinit var widok: KrzyzowkaView
    private lateinit var opis: TextView
    private lateinit var status: TextView
    private lateinit var tytul: TextView
    private val prefs get() = getSharedPreferences("krzyzowka", Context.MODE_PRIVATE)
    private var hasla: List<KDane> = emptyList()
    private var rozmiar = "mala"
    private var kategoria = "wszystkie"
    private var poziom = 0
    private val tik = Handler(Looper.getMainLooper())
    private var zakonczonaLiczona = false
    private var generuje = false

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun kafel(t: String, sp: Float = 15f, f: () -> Unit): TextView {
        val b = TextView(this)
        b.text = t
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp)
        b.setTypeface(null, Typeface.BOLD)
        b.setTextColor(Color.WHITE)
        b.gravity = android.view.Gravity.CENTER
        b.maxLines = 1
        b.setPadding(dp(2), 0, dp(2), 0)
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 18, 1, TypedValue.COMPLEX_UNIT_DIP)
        val g = GradientDrawable(); g.setColor(Color.parseColor("#2E2F33")); g.setStroke(dp(1), Color.parseColor("#4B4D53")); g.cornerRadius = dp(6).toFloat()
        b.background = g
        b.setOnClickListener { f() }
        return b
    }

    private fun ukonczone(): MutableMap<String, MutableSet<Int>> {
        val m = HashMap<String, MutableSet<Int>>()
        for (r in Krz.KOLEJNOSC) m[r] = (prefs.getString("ok_$r", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()
        return m
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        hasla = try { Krz.wczytaj(this) } catch (e: Exception) { emptyList() }
        rozmiar = prefs.getString("rozmiar", "mala") ?: "mala"
        kategoria = prefs.getString("kat", "wszystkie") ?: "wszystkie"
        poziom = prefs.getInt("poz", 0)

        val sv = ScrollView(this)
        sv.setBackgroundColor(Color.parseColor("#121418")); sv.fitsSystemWindows = true
        val kol = LinearLayout(this); kol.orientation = LinearLayout.VERTICAL; kol.setPadding(dp(6), dp(6), dp(6), dp(10))
        sv.addView(kol)
        val gora = LinearLayout(this); gora.orientation = LinearLayout.HORIZONTAL; gora.gravity = android.view.Gravity.CENTER_VERTICAL
        gora.addView(przyciskWroc(this, true))
        tytul = TextView(this); tytul.setTextColor(Color.WHITE); tytul.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f); tytul.setTypeface(null, Typeface.BOLD); tytul.setPadding(dp(12), 0, 0, 0)
        gora.addView(tytul)
        kol.addView(gora)

        opis = TextView(this)
        opis.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f); opis.setTextColor(Color.WHITE); opis.setTypeface(null, Typeface.BOLD)
        opis.setBackgroundColor(Color.rgb(34, 52, 92)); opis.setPadding(dp(10), dp(8), dp(10), dp(8)); opis.minLines = 2
        kol.addView(opis, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(6); it.bottomMargin = dp(6) })

        widok = KrzyzowkaView(this)
        widok.naZmiana = { odswiezOpis() }
        kol.addView(widok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        status = TextView(this); status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); status.setTextColor(Color.parseColor("#C8CCD4")); status.setPadding(0, dp(6), 0, dp(4))
        kol.addView(status)

        // klawiatura
        val rzedy = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
        for ((i, r) in rzedy.withIndex()) {
            val w = LinearLayout(this); w.orientation = LinearLayout.HORIZONTAL; w.gravity = android.view.Gravity.CENTER
            for (ch in r) { val b = kafel(ch.toString(), 18f) { litera(ch) }; w.addView(b, LinearLayout.LayoutParams(0, dp(46), 1f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }) }
            if (i == 2) { val b = kafel("⌫", 18f) { kasuj() }; w.addView(b, LinearLayout.LayoutParams(0, dp(46), 1.5f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }) }
            kol.addView(w)
        }
        val a = LinearLayout(this); a.orientation = LinearLayout.HORIZONTAL; a.isBaselineAligned = false
        fun dod(row: LinearLayout, v: TextView) { row.addView(v, LinearLayout.LayoutParams(0, dp(44), 1f).also { it.setMargins(dp(2), dp(3), dp(2), dp(1)) }) }
        dod(a, kafel("◀ Hasło", 14f) { krok(-1) }); dod(a, kafel("Hasło ▶", 14f) { krok(1) }); dod(a, kafel("Sprawdź", 14f) { sprawdz() }); dod(a, kafel("Cofnij", 14f) { if (widok.gra?.cofnij() == true) { widok.invalidate(); odswiezOpis() } })
        kol.addView(a)
        val b2 = LinearLayout(this); b2.orientation = LinearLayout.HORIZONTAL; b2.isBaselineAligned = false
        dod(b2, kafel("Litera", 14f) { podp(false) }); dod(b2, kafel("Podp. hasła", 14f) { podp(true) }); dod(b2, kafel("Więcej…", 14f) { wiecej() }); dod(b2, kafel("Następna ▶", 14f) { nastepna() })
        kol.addView(b2)
        val copy = TextView(this); copy.text = "© Artur Knez"; copy.setTextColor(Color.parseColor("#8A8F98")); copy.textSize = 11f; copy.setPadding(0, dp(6), 0, 0)
        kol.addView(copy)
        setContentView(sv)

        val z = prefs.getString("gra", null)
        val g = if (z != null) kgraZJson(z) else null
        if (g != null) pokaz(g) else nowa(rozmiar, Krz.pierwszaNieukonczona(ukonczone(), rozmiar))
    }

    override fun onResume() { super.onResume(); tik.post(zegar) }
    override fun onPause() { tik.removeCallbacks(zegar); widok.gra?.let { prefs.edit().putString("gra", it.doJson()).apply() }; super.onPause() }

    private val zegar = object : Runnable {
        override fun run() { widok.gra?.let { if (it.start && !it.zakonczona()) { it.sekundy++; odswiezTytul() } }; tik.postDelayed(this, 1000) }
    }

    private fun odswiezTytul() { val g = widok.gra ?: return; tytul.text = Krz.etykieta(g.uklad) + "   " + Krz.czas(g.sekundy) + "   podp. " + g.podpowiedzi }

    private fun pokaz(g: KGra) {
        widok.gra = g; zakonczonaLiczona = g.zakonczona()
        widok.kursor = -1
        widok.requestLayout()
        val h = g.hasla[0]
        widok.naPoczatekHasla(0)
        odswiezOpis(); odswiezTytul(); widok.invalidate()
    }

    private fun nowa(r: String, numer: Int) {
        if (generuje) return
        generuje = true; status.text = "Układam krzyżówkę…"
        rozmiar = r; prefs.edit().putString("rozmiar", r).apply()
        val pary = hasla.filter { (kategoria == "wszystkie" || it.kategoria == kategoria) && (poziom == 0 || it.poziom == poziom) }.map { it.haslo to it.opis }
        Thread {
            val u = Krz.generuj(pary, r, numer.toLong())
            runOnUiThread {
                generuje = false
                if (isFinishing) return@runOnUiThread
                if (u == null) { status.text = "Za mało haseł dla tych filtrów. Zmień kategorię lub poziom (Więcej → Wybór)."; return@runOnUiThread }
                u.numer = numer
                pokaz(KGra(u)); status.text = ""
            }
        }.start()
    }

    private fun odswiezOpis() {
        val g = widok.gra ?: return
        val i = widok.aktywneHaslo()
        if (i < 0) { opis.text = "Dotknij pola w siatce."; return }
        val h = g.hasla[i]
        opis.text = h.nr.toString() + (if (h.kier == 0) " poziomo" else " pionowo") + " (" + h.slowo.length + "): " + h.opis
        if (g.ukonczona() && !zakonczonaLiczona) {
            zakonczonaLiczona = true
            val uk = ukonczone(); uk[g.uklad.rozmiar]?.add(g.uklad.numer)
            val e = prefs.edit()
            e.putString("ok_" + g.uklad.rozmiar, uk[g.uklad.rozmiar]!!.joinToString(","))
            if (g.podpowiedzi == 0) {
                val klucz = "best_" + g.uklad.rozmiar + "_" + g.uklad.numer
                val stare = prefs.getInt(klucz, 0)
                if (stare == 0 || g.sekundy < stare) e.putInt(klucz, g.sekundy)
            }
            e.apply()
            status.text = "Brawo! Krzyżówka rozwiązana w " + Krz.czas(g.sekundy) + ", podpowiedzi: " + g.podpowiedzi + "."
        }
    }

    private fun litera(c: Char) {
        val g = widok.gra ?: return
        if (widok.kursor < 0) return
        if (g.wpisz(widok.kursor, c)) { status.text = ""; naprzod() }
        widok.invalidate(); odswiezOpis()
    }

    private fun naprzod() {
        val g = widok.gra ?: return
        val i = widok.aktywneHaslo(); if (i < 0) return
        val k = g.komorkiHasla(g.hasla[i]); val poz = k.indexOf(widok.kursor)
        if (poz in 0 until k.size - 1) { widok.kursor = k[poz + 1] }
    }

    private fun kasuj() {
        val g = widok.gra ?: return
        if (widok.kursor < 0) return
        if (g.wpis[widok.kursor] == null) {
            val i = widok.aktywneHaslo(); if (i >= 0) { val k = g.komorkiHasla(g.hasla[i]); val poz = k.indexOf(widok.kursor); if (poz > 0) widok.kursor = k[poz - 1] }
        }
        g.usun(widok.kursor); widok.invalidate(); odswiezOpis()
    }

    private fun krok(d: Int) {
        val g = widok.gra ?: return
        val i = widok.aktywneHaslo(); val n = g.hasla.size
        widok.naPoczatekHasla(((if (i < 0) 0 else i) + d + n) % n)
    }

    private fun sprawdz() {
        val g = widok.gra ?: return
        val n = g.sprawdz(); widok.invalidate()
        status.text = if (g.ukonczona()) "Wszystko wypełnione i poprawne." else if (n > 0) "Błędne litery zaznaczone na czerwono: $n." else "Litery poprawne; zostało pól: " + (g.rozw.size - g.wpis.size) + "."
    }

    private fun podp(haslo: Boolean) {
        val g = widok.gra ?: return
        if (widok.kursor < 0) return
        if (haslo) { val i = widok.aktywneHaslo(); if (i >= 0) g.podpowiedzHaslo(i) } else g.podpowiedzLitere(widok.kursor)
        widok.invalidate(); odswiezOpis(); odswiezTytul()
    }

    private fun nastepna() {
        val g = widok.gra ?: return
        val n = Krz.nastepna(ukonczone(), g.uklad.rozmiar, g.uklad.numer)
        if (n == null) { status.text = "Wszystkie krzyżówki ukończone."; return }
        nowa(n.first, n.second)
    }

    private fun wiecej() {
        val g = widok.gra ?: return
        val poz = arrayOf("Wybór krzyżówki…", "◀ Poprzednia krzyżówka", "Lista opisów", "Pokaż rozwiązanie", "Wyczyść", "Powtórz układ")
        AlertDialog.Builder(this).setItems(poz) { _, i ->
            when (i) {
                0 -> wybor()
                1 -> nowa(g.uklad.rozmiar, if (g.uklad.numer <= 1) Krz.W_PROGU else g.uklad.numer - 1)
                2 -> lista()
                3 -> AlertDialog.Builder(this).setMessage("Pokazać rozwiązanie? Nie liczy się jako ukończenie.").setPositiveButton("Pokaż") { _, _ -> g.pokazRozwiazanie(); widok.invalidate(); odswiezOpis() }.setNegativeButton("Nie", null).show()
                4 -> { g.wyczysc(); widok.invalidate(); odswiezOpis() }
                5 -> nowa(g.uklad.rozmiar, g.uklad.numer)
            }
        }.show()
    }

    private fun lista() {
        val g = widok.gra ?: return
        val sb = StringBuilder("POZIOMO\n")
        for (h in g.hasla.filter { it.kier == 0 }) sb.append(h.nr).append(". (").append(h.slowo.length).append(") ").append(h.opis).append("\n")
        sb.append("\nPIONOWO\n")
        for (h in g.hasla.filter { it.kier == 1 }) sb.append(h.nr).append(". (").append(h.slowo.length).append(") ").append(h.opis).append("\n")
        AlertDialog.Builder(this).setTitle("Opisy").setMessage(sb.toString()).setPositiveButton("OK", null).show()
    }

    private fun wybor() {
        val rozm = arrayOf("Łatwa (8 haseł)", "Średnia (12 haseł)", "Trudna (16 haseł)")
        AlertDialog.Builder(this).setTitle("Wielkość").setItems(rozm) { _, i ->
            val r = Krz.KOLEJNOSC[i]
            val kats = listOf("wszystkie") + hasla.map { it.kategoria }.distinct()
            AlertDialog.Builder(this).setTitle("Kategoria").setItems(kats.toTypedArray()) { _, j ->
                kategoria = kats[j]
                val poz = arrayOf("Wszystkie poziomy", "Poziom 1", "Poziom 2", "Poziom 3", "Poziom 4")
                AlertDialog.Builder(this).setTitle("Poziom haseł").setItems(poz) { _, k ->
                    poziom = k
                    prefs.edit().putString("kat", kategoria).putInt("poz", poziom).apply()
                    nowa(r, Krz.pierwszaNieukonczona(ukonczone(), r))
                }.show()
            }.show()
        }.show()
    }
}
