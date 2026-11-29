package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** Garmin Connect w Jimim (jak w CM5): Ostatnia aktywność (mapa trasy) i Statystyki. Tylko odczyt. © Artur Knez */
class GarminActivity : Activity() {

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private val okresyAkt = listOf("Ostatni kwartał" to 90, "Ostatni rok" to 365, "Ostatnie 2 lata" to 730, "Ostatnie 3 lata" to 1095, "Ostatnie 5 lat" to 1825, "Wszystkie" to 3650)
    private val okresyStat = listOf("Ostatni tydzień" to 7, "Ostatni miesiąc" to 30, "Ostatni kwartał" to 90, "Ostatni rok" to 365)

    private var okresAkt = 1
    private var okresStat = 1
    private var akt: List<GarminKlient.Aktywnosc> = emptyList()
    private var wybrane: List<GarminKlient.Aktywnosc> = emptyList()
    private var opisDnia = "(pojedyncza aktywność)"
    private var opisWyboru = ""
    private var tekstStat = ""
    private var statTeraz: Garmin.Wskazniki? = null
    private var statPoprz: Garmin.Wskazniki? = null
    private var wykresNr = 0
    private var generacja = 0

    private lateinit var zakladkaAkt: TextView
    private lateinit var zakladkaStat: TextView
    private lateinit var trescAkt: LinearLayout
    private lateinit var trescStat: LinearLayout
    private lateinit var status: TextView
    private lateinit var tytulAkt: TextView
    private lateinit var ramka: LinearLayout
    private lateinit var tabelaDnia: LinearLayout
    private lateinit var legenda: LinearLayout
    private lateinit var ramkaL: TextView
    private lateinit var ramkaP: TextView

    private fun ustawRamke(t: String) {
        val l = t.split("\n")
        ramkaL.text = l.take(5).joinToString("\n")
        ramkaP.text = l.drop(5).joinToString("\n")
        ramka.visibility = if (t.isBlank()) View.GONE else View.VISIBLE
    }
    private lateinit var mapa: MapaView
    private lateinit var kafelOkresAkt: Button
    private lateinit var kafelDzien: Button
    private lateinit var kafelAktywnosc: Button
    private lateinit var kafelLogin: Button
    private lateinit var kafelOkresStat: Button
    private lateinit var kafelWykres: Button
    private lateinit var tekstStatView: TextView
    private lateinit var wykres: WykresSlupkowy

    // ------------------------------------------------------------------ kafle

    private fun kafel(tekst: String, waga: Boolean = true, akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = tekst
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f)
        b.isAllCaps = false
        b.maxLines = 1
        b.ellipsize = TextUtils.TruncateAt.END
        b.setTextColor(Color.parseColor("#EDEDED"))
        b.stateListAnimator = null
        b.setPadding(dp(8), 0, dp(8), 0)
        b.minHeight = dp(36)
        b.minimumHeight = dp(36)
        b.minWidth = 0
        b.minimumWidth = 0
        val tlo = GradientDrawable()
        tlo.setColor(Color.parseColor("#2E2F33"))
        tlo.setStroke(dp(1), Color.parseColor("#4B4D53"))
        tlo.cornerRadius = dp(5).toFloat()
        b.background = tlo
        val lp = if (waga) LinearLayout.LayoutParams(0, dp(40), 1f) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40))
        lp.rightMargin = dp(6)
        lp.bottomMargin = dp(6)
        b.layoutParams = lp
        b.setOnClickListener { akcja() }
        return b
    }

    private fun rzad(vararg v: View): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.isBaselineAligned = false
        for (x in v) r.addView(x)
        return r
    }

    private fun zakladka(t: String, akcja: () -> Unit): TextView {
        val v = TextView(this)
        v.text = t
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f)
        v.maxLines = 1
        v.setTextColor(Color.WHITE)
        v.gravity = Gravity.CENTER
        v.setPadding(dp(6), dp(7), dp(6), dp(7))
        v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        v.setOnClickListener { akcja() }
        return v
    }

    private fun podkresl(v: TextView, aktywna: Boolean) {
        if (!aktywna) { v.background = null; return }
        val pasek = GradientDrawable()
        pasek.setColor(Color.parseColor("#2F7FD0"))
        val ld = LayerDrawable(arrayOf(pasek))
        ld.setLayerGravity(0, Gravity.BOTTOM)
        ld.setLayerHeight(0, dp(3))
        v.background = ld
    }

    private fun pokazZakladke(nr: Int) {
        trescAkt.visibility = if (nr == 0) View.VISIBLE else View.GONE
        trescStat.visibility = if (nr == 1) View.VISIBLE else View.GONE
        podkresl(zakladkaAkt, nr == 0)
        podkresl(zakladkaStat, nr == 1)
        if (nr == 1 && tekstStat.isEmpty() && GarminKlient.zalogowany(this)) policzStatystyki()
    }

    // ------------------------------------------------------------------ budowa ekranu

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(10), dp(6), dp(10), dp(6))

        val gora = LinearLayout(this)
        gora.orientation = LinearLayout.HORIZONTAL
        gora.gravity = Gravity.CENTER_VERTICAL
        gora.addView(przyciskWroc(this, true))
        val nazwa = TextView(this)
        nazwa.text = "  Garmin Connect"
        nazwa.maxLines = 1
        nazwa.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 18f)
        nazwa.setTypeface(null, Typeface.BOLD)
        nazwa.setTextColor(Color.WHITE)
        gora.addView(nazwa)
        korzen.addView(gora)

        val paskiZakladek = LinearLayout(this)
        paskiZakladek.orientation = LinearLayout.HORIZONTAL
        paskiZakladek.setBackgroundColor(Color.parseColor("#2B2D31"))
        zakladkaAkt = zakladka("Ostatnia aktywność") { pokazZakladke(0) }
        zakladkaStat = zakladka("Statystyki") { pokazZakladke(1) }
        paskiZakladek.addView(zakladkaAkt)
        paskiZakladek.addView(zakladkaStat)
        korzen.addView(paskiZakladek)

        status = TextView(this)
        status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12f)
        status.maxLines = 2
        status.setTextColor(Color.parseColor("#8A8F98"))
        status.setPadding(0, dp(2), 0, dp(2))

        // --- zakładka 1
        trescAkt = LinearLayout(this)
        trescAkt.orientation = LinearLayout.VERTICAL
        kafelOkresAkt = kafel(okresyAkt[okresAkt].first) { wybierzOkresAkt() }
        val synch = kafel("Synchronizuj", false) { wczytaj() }
        kafelLogin = kafel(if (GarminKlient.zalogowany(this)) "Wyloguj" else "Zaloguj", false) { loginAlboWyloguj() }
        trescAkt.addView(rzad(kafelOkresAkt, synch, kafelLogin).also { it.setPadding(0, dp(6), 0, 0) })
        kafelDzien = kafel("Dzień ▾") { wybierzDzien() }
        kafelAktywnosc = kafel("Aktywność ▾") { wybierzAktywnosc() }
        trescAkt.addView(rzad(kafelDzien, kafelAktywnosc))
        tytulAkt = TextView(this)
        tytulAkt.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f)
        tytulAkt.maxLines = 1
        tytulAkt.ellipsize = TextUtils.TruncateAt.END
        tytulAkt.setTextColor(Color.WHITE)
        tytulAkt.setPadding(0, dp(2), 0, dp(2))
        trescAkt.addView(tytulAkt)
        val ramaMapy = FrameLayout(this)
        mapa = MapaView(this)
        ramaMapy.minimumHeight = dp(320)
        ramaMapy.addView(mapa, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        ramka = LinearLayout(this)
        ramka.orientation = LinearLayout.HORIZONTAL
        ramka.setPadding(dp(8), dp(5), dp(8), dp(5))
        val tloRamki = GradientDrawable()
        tloRamki.setColor(Color.parseColor("#66000000"))
        tloRamki.cornerRadius = dp(6).toFloat()
        ramka.background = tloRamki
        ramkaL = TextView(this)
        ramkaP = TextView(this)
        for (t in listOf(ramkaL, ramkaP)) {
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10.5f)
            t.setTextColor(Color.WHITE)
            t.setTypeface(Typeface.DEFAULT_BOLD)
            t.setLineSpacing(0f, 1.0f)
            t.includeFontPadding = false
        }
        ramkaP.setPadding(dp(14), 0, 0, 0)
        ramka.addView(ramkaL)
        ramka.addView(ramkaP)
        val lpRamki = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START)
        lpRamki.setMargins(dp(6), 0, 0, dp(22))
        ramaMapy.addView(ramka, lpRamki)
        legenda = LinearLayout(this)
        legenda.orientation = LinearLayout.VERTICAL
        legenda.setPadding(dp(4), dp(2), dp(4), dp(2))
        val tloLeg = GradientDrawable()
        tloLeg.setColor(Color.parseColor("#66000000"))
        tloLeg.cornerRadius = dp(6).toFloat()
        legenda.background = tloLeg
        legenda.visibility = View.GONE
        val lpLeg = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START)
        lpLeg.setMargins(dp(6), dp(6), 0, 0)
        ramaMapy.addView(legenda, lpLeg)
        trescAkt.addView(ramaMapy, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        tabelaDnia = LinearLayout(this)
        tabelaDnia.orientation = LinearLayout.VERTICAL
        tabelaDnia.setBackgroundColor(Color.parseColor("#0E1014"))
        tabelaDnia.visibility = View.GONE
        trescAkt.addView(tabelaDnia, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dol = rzad(kafel("+", false) { mapa.zmien(1) }, kafel("−", false) { mapa.zmien(-1) },
            kafel("Dopasuj do trasy", false) { mapa.dopasuj() })
        dol.setPadding(0, dp(6), 0, 0)
        trescAkt.addView(dol)
        korzen.addView(trescAkt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // --- zakładka 2
        trescStat = LinearLayout(this)
        trescStat.orientation = LinearLayout.VERTICAL
        kafelOkresStat = kafel("Okres: " + okresyStat[okresStat].first) { wybierzOkresStat() }
        trescStat.addView(rzad(kafelOkresStat, kafel("Odśwież") { policzStatystyki() }).also { it.setPadding(0, dp(6), 0, 0) })
        val przew = ScrollView(this)
        val wnetrze = LinearLayout(this)
        wnetrze.orientation = LinearLayout.VERTICAL
        tekstStatView = TextView(this)
        tekstStatView.typeface = Typeface.MONOSPACE
        tekstStatView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f)
        tekstStatView.setTextColor(Color.parseColor("#DDDDDD"))
        tekstStatView.setBackgroundColor(Color.parseColor("#0E1014"))
        tekstStatView.setPadding(dp(8), dp(8), dp(8), dp(8))
        wnetrze.addView(tekstStatView)
        kafelWykres = kafel("Wykres: " + nazwyWykresow[wykresNr]) { wybierzWykres() }
        val rw = rzad(kafelWykres)
        rw.setPadding(0, dp(8), 0, 0)
        wnetrze.addView(rw)
        wykres = WykresSlupkowy(this)
        wnetrze.addView(wykres, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        przew.addView(wnetrze)
        trescStat.addView(przew, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        korzen.addView(trescStat, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        korzen.addView(status)
        setContentView(korzen)
        pokazZakladke(0)
        if (GarminKlient.zalogowany(this)) wczytaj() else {
            status.text = "Zaloguj się do Garmin Connect (login i hasło zostają tylko w tym telefonie)."
            tytulAkt.text = "Nie zalogowano"
        }
    }

    private val nazwyWykresow = listOf("Kilometry wg aktywności", "Kalorie wg aktywności", "Czas wg aktywności", "Kroki – teraz vs poprzednio", "Tętno spoczynkowe – teraz vs poprzednio")

    // ------------------------------------------------------------------ praca w tle

    private fun wTle(praca: () -> Unit) {
        Thread {
            try {
                praca()
            } catch (e: GarminKlient.WymagaMfa) {
                runOnUiThread { pytajMfa() }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Błąd: " + (e.message ?: e.toString()) }
            }
        }.start()
    }

    // ------------------------------------------------------------------ logowanie

    private fun loginAlboWyloguj() {
        if (GarminKlient.zalogowany(this)) {
            GarminKlient.wyloguj(this)
            kafelLogin.text = "Zaloguj"
            akt = emptyList(); wybrane = emptyList(); tekstStat = ""
            mapa.ustawTrasy(emptyList()); ustawRamke(""); tytulAkt.text = "Wylogowano"
            kafelAktywnosc.text = "Aktywność ▾"
            tekstStatView.text = ""
            status.text = "Wylogowano. Dane logowania usunięte z telefonu."
        } else okienkoLogowania()
    }

    private fun okienkoLogowania() {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(20), dp(10), dp(20), 0)
        val e1 = EditText(this)
        e1.hint = "E-mail konta Garmin"
        e1.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        e1.setText(GarminKlient.login(this))
        val e2 = EditText(this)
        e2.hint = "Hasło"
        e2.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        l.addView(e1)
        l.addView(e2)
        AlertDialog.Builder(this).setTitle("Logowanie do Garmin Connect").setView(l)
            .setPositiveButton("Zaloguj") { _, _ ->
                val u = e1.text.toString().trim()
                val h = e2.text.toString()
                if (u.isEmpty() || h.isEmpty()) { status.text = "Wpisz e-mail i hasło."; return@setPositiveButton }
                status.text = "Loguję…"
                wTle {
                    GarminKlient.zaloguj(this, u, h)
                    runOnUiThread { kafelLogin.text = "Wyloguj"; status.text = "Zalogowano."; wczytaj() }
                }
            }
            .setNegativeButton("Anuluj", null).show()
    }

    private fun pytajMfa() {
        val e = EditText(this)
        e.hint = "Kod z e-maila / aplikacji"
        e.inputType = InputType.TYPE_CLASS_NUMBER
        AlertDialog.Builder(this).setTitle("Garmin prosi o kod").setView(e)
            .setPositiveButton("Potwierdź") { _, _ ->
                val k = e.text.toString()
                status.text = "Sprawdzam kod…"
                wTle {
                    GarminKlient.dokonczMfa(this, k)
                    runOnUiThread { kafelLogin.text = "Wyloguj"; status.text = "Zalogowano."; wczytaj() }
                }
            }
            .setNegativeButton("Anuluj", null).show()
    }

    // ------------------------------------------------------------------ Ostatnia aktywność

    private fun wczytaj() {
        if (!GarminKlient.zalogowany(this)) { okienkoLogowania(); return }
        val g = ++generacja
        status.text = "Pobieram aktywności z Garmin Connect…"
        val dni = okresyAkt[okresAkt].second
        wTle {
            val l = GarminKlient.aktywnosci(this, dni)
            runOnUiThread {
                if (g != generacja) return@runOnUiThread
                akt = l
                opisDnia = "(pojedyncza aktywność)"
                kafelDzien.text = "Dzień ▾"
                status.text = "Aktywności: ${l.size}."
                if (l.isEmpty()) {
                    tytulAkt.text = "Brak aktywności w tym okresie"
                    ustawRamke("")
                    mapa.ustawTrasy(emptyList())
                    kafelAktywnosc.text = "Aktywność ▾"
                } else pokaz(listOf(l[0]))
            }
        }
    }

    private fun wyroznij(nr: Int) {
        mapa.naWierzch(nr)
        for (j in 0 until tabelaDnia.childCount) tabelaDnia.getChildAt(j).setBackgroundColor(if (j == nr) Color.parseColor("#2A3140") else Color.TRANSPARENT)
        for (j in 0 until legenda.childCount) legenda.getChildAt(j).setBackgroundColor(if (j == nr) Color.parseColor("#55FFFFFF") else Color.TRANSPARENT)
    }

    private fun pokaz(lista: List<GarminKlient.Aktywnosc>) {
        wybrane = lista
        val g = ++generacja
        if (lista.size == 1) {
            val a = lista[0]
            tytulAkt.text = Garmin.tytulAktywnosci(a)
            ustawRamke(Garmin.opisAktywnosci(a))
            kafelAktywnosc.text = "Aktywność ▾"
        } else {
            tytulAkt.text = lista[0].dzien + " (" + mnoga(lista.size) + ")"
            ustawRamke(Garmin.opisDnia(lista))
            kafelAktywnosc.text = "Aktywność ▾"
        }
        legenda.visibility = View.GONE
        tabelaDnia.removeAllViews()
        tabelaDnia.visibility = View.GONE
        if (lista.size > 1) {
            legenda.removeAllViews()
            for ((i, x) in lista.withIndex()) {
                val sp = android.text.SpannableStringBuilder("■ ")
                sp.setSpan(android.text.style.ForegroundColorSpan(mapa.kolor(i)), 0, 1, 0)
                sp.append(x.start.substring(11, 16) + " " + (if (x.miejsce.isNotBlank()) x.miejsce + " " else "") + x.typPl())
                val v = TextView(this)
                v.text = sp
                v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11f)
                v.setTextColor(Color.WHITE)
                v.setPadding(dp(4), dp(3), dp(4), dp(3))
                v.setOnClickListener { wyroznij(i) }
                legenda.addView(v)
            }
            legenda.visibility = View.VISIBLE
            for ((i, x) in lista.withIndex()) {
                val w = LinearLayout(this)
                w.orientation = LinearLayout.HORIZONTAL
                w.setPadding(dp(6), dp(4), dp(6), dp(4))
                fun kom(t: CharSequence, waga: Float): TextView {
                    val v = TextView(this)
                    v.text = t
                    v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f)
                    v.setTextColor(Color.WHITE)
                    v.maxLines = 1
                    v.ellipsize = TextUtils.TruncateAt.END
                    v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, waga)
                    return v
                }
                val g = android.text.SpannableStringBuilder("■ " + x.start.substring(11, 16))
                g.setSpan(android.text.style.ForegroundColorSpan(mapa.kolor(i)), 0, 1, 0)
                w.addView(kom(g, 1.3f))
                w.addView(kom(x.typPl().let { (if (x.miejsce.isNotBlank()) x.miejsce + " " else "") + it + " (" + Garmin.typStat(x.typ) + ")" }, 3.2f))
                w.addView(kom(Garmin.f1(x.km) + " km", 1.2f))
                w.addView(kom(Garmin.czas(x.czasS), 1.5f))
                w.setOnClickListener { wyroznij(i) }
                tabelaDnia.addView(w)
            }
            tabelaDnia.visibility = View.VISIBLE
        }
        status.text = "Pobieram trasę…"
        mapa.ustawTrasy(emptyList())
        wTle {
            val trasy = lista.map { GarminKlient.trasa(this, it.id) }
            runOnUiThread {
                if (g != generacja) return@runOnUiThread
                mapa.ustawTrasy(trasy)
                status.text = if (trasy.all { it.isEmpty() }) "Ta aktywność nie ma zapisu GPS." else "Gotowe."
            }
        }
    }

    /** Lista wyboru z ciasnymi wierszami (mały tekst w dp, mały odstęp). */
    private fun lista(tytul: String, pozycje: List<String>, wybor: (Int) -> Unit) {
        val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, pozycje) {
            override fun getView(poz: Int, v: View?, rodzic: ViewGroup): View {
                val t = (v as? TextView) ?: TextView(context)
                t.text = getItem(poz)
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f)
                t.setTextColor(Color.WHITE)
                t.setPadding(dp(16), dp(7), dp(16), dp(7))
                t.minHeight = 0
                t.minimumHeight = 0
                return t
            }
        }
        val d = AlertDialog.Builder(this).setTitle(tytul).setAdapter(adapter) { _, i -> wybor(i) }.create()
        d.listView.divider = null
        d.listView.dividerHeight = 0
        d.show()
    }

    private fun wybierzOkresAkt() {
        lista("Okres", okresyAkt.map { it.first }) { i ->
                okresAkt = i
                kafelOkresAkt.text = okresyAkt[i].first
                wczytaj()
        }
    }

    private fun mnoga(n: Int): String = when {
        n == 1 -> "1 aktywność"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "$n aktywności"
        else -> "$n aktywności"
    }

    private fun wybierzDzien() {
        if (akt.isEmpty()) return
        val dni = akt.groupBy { it.dzien }.toList()
        val etykiety = listOf("(pojedyncza aktywność)") + dni.map { it.first + " (" + mnoga(it.second.size) + ")" }
        lista("Dzień", etykiety) { i ->
                if (i == 0) { opisDnia = etykiety[0]; kafelDzien.text = "Dzień ▾"; pokaz(listOf(akt[0])) }
                else { opisDnia = etykiety[i]; kafelDzien.text = "Dzień ▾"; pokaz(dni[i - 1].second.sortedBy { it.start }) }
        }
    }

    private fun wybierzAktywnosc() {
        if (akt.isEmpty()) return
        val ostatnie300 = akt.take(300)
        lista("Aktywność", ostatnie300.map { Garmin.etykietaListy(it) }) { i ->
                opisDnia = "(pojedyncza aktywność)"
                kafelDzien.text = "Dzień ▾"
                pokaz(listOf(ostatnie300[i]))
        }
    }

    // ------------------------------------------------------------------ Statystyki

    private fun wybierzOkresStat() {
        lista("Okres", okresyStat.map { it.first }) { i ->
                okresStat = i
                kafelOkresStat.text = "Okres: " + okresyStat[i].first
                policzStatystyki()
        }
    }

    private fun wybierzWykres() {
        lista("Pokaż na wykresie", nazwyWykresow) { i ->
                wykresNr = i
                kafelWykres.text = "Wykres: " + nazwyWykresow[i]
                rysujWykres()
        }
    }

    private fun probkaZdrowia(od: String, doDnia: String): List<GarminKlient.DzienZdrowia> {
        val n = Garmin.dniMiedzy(od, doDnia) + 1
        val krok = Math.max(1, n / 14)
        val dni = ArrayList<String>()
        var i = 0
        while (i < n) { dni.add(Garmin.dzienPo(od, i)); i += krok }
        val pula = Executors.newFixedThreadPool(4)
        try {
            val f = dni.map { d -> pula.submit<GarminKlient.DzienZdrowia?> { try { GarminKlient.zdrowie(this, d) } catch (e: Exception) { null } } }
            return f.mapNotNull { it.get() }
        } finally { pula.shutdown() }
    }

    private fun policzStatystyki() {
        if (!GarminKlient.zalogowany(this)) { okienkoLogowania(); return }
        val g = ++generacja
        val (nazwa, dni) = okresyStat[okresStat]
        status.text = "Liczę statystyki (to chwilę trwa)…"
        tekstStatView.text = "Pobieram dane z Garmin Connect…"
        wTle {
            val dzis = Garmin.dzisiaj()
            val od = Garmin.dzienTemu(dni - 1)
            val poprzDo = Garmin.dzienTemu(dni)
            val poprzOd = Garmin.dzienTemu(2 * dni - 1)
            val a = GarminKlient.aktywnosci(this, 2 * dni)
            val k = GarminKlient.kroki(this, poprzOd, dzis)
            val zT = probkaZdrowia(od, dzis)
            val zP = probkaZdrowia(poprzOd, poprzDo)
            val t = Garmin.policz(dni, od, dzis, a, k, zT)
            val p = Garmin.policz(dni, poprzOd, poprzDo, a, k, zP)
            val tekst = Garmin.tekstStatystyk(nazwa, od, dzis, t, p)
            runOnUiThread {
                if (g != generacja) return@runOnUiThread
                statTeraz = t; statPoprz = p; tekstStat = tekst
                tekstStatView.text = tekst
                status.text = "Gotowe."
                rysujWykres()
            }
        }
    }

    private val kolory = listOf("#3498DB", "#2ECC71", "#E67E22", "#9B59B6", "#E74C3C", "#1ABC9C")

    private fun rysujWykres() {
        val t = statTeraz ?: return
        val p = statPoprz ?: return
        val nazwa = nazwyWykresow[wykresNr]
        val s = ArrayList<WykresSlupkowy.Slupek>()
        when (wykresNr) {
            0 -> t.perTyp.entries.forEachIndexed { i, e -> s.add(WykresSlupkowy.Slupek(e.key, e.value.second, Garmin.f1(e.value.second) + " km", Color.parseColor(kolory[i % kolory.size]))) }
            1 -> t.kalPerTyp.entries.forEachIndexed { i, e -> s.add(WykresSlupkowy.Slupek(e.key, e.value, Math.round(e.value).toString() + " kcal", Color.parseColor(kolory[i % kolory.size]))) }
            2 -> t.perTyp.entries.forEachIndexed { i, e -> s.add(WykresSlupkowy.Slupek(e.key, e.value.third, Garmin.czas(e.value.third * 60), Color.parseColor(kolory[i % kolory.size]))) }
            3 -> {
                s.add(WykresSlupkowy.Slupek("Teraz", t.krokiDzien.toDouble(), Garmin.tys(t.krokiDzien) + "/dz.", Color.parseColor("#3498DB")))
                s.add(WykresSlupkowy.Slupek("Poprz.", p.krokiDzien.toDouble(), Garmin.tys(p.krokiDzien) + "/dz.", Color.parseColor("#7F8C8D")))
            }
            else -> {
                s.add(WykresSlupkowy.Slupek("Teraz", t.tetno, Math.round(t.tetno).toString() + " bpm", Color.parseColor("#E74C3C")))
                s.add(WykresSlupkowy.Slupek("Poprz.", p.tetno, Math.round(p.tetno).toString() + " bpm", Color.parseColor("#7F8C8D")))
            }
        }
        wykres.ustaw(nazwa, s)
    }
}
