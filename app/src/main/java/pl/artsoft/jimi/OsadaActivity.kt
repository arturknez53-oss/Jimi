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
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

/** Osada - RTS na telefon. © Artur Knez */
class OsadaActivity : Activity() {
    private lateinit var widok: OsadaView
    private lateinit var gora: TextView
    private lateinit var info: TextView
    private lateinit var wiersz1: LinearLayout
    private lateinit var wiersz2: LinearLayout
    private lateinit var wr: android.view.View
    private lateinit var hs1: HorizontalScrollView
    private lateinit var hs2: HorizontalScrollView
    private lateinit var stopka: TextView
    private var sw: OSwiat? = null
    private var poziom = "sredni"
    private var predkosc = 1
    private var pauza = false
    private var komunikat = ""
    private var komT = 0L
    private val h = Handler(Looper.getMainLooper())
    private var akum = 0f
    private var ostatni = 0L
    private val petla = object : Runnable {
        override fun run() {
            val s = sw
            val now = System.currentTimeMillis()
            try {
            if (s != null && !pauza && s.koniec == null) {
                akum += (now - ostatni) / 1000f * predkosc
                var k = 0
                while (akum >= Osada.DT && k < 12) { s.tik(); akum -= Osada.DT; k++ }
                if (akum > 1f) akum = 0f
            }
            ostatni = now
            odswiez()
            if (panel) oznaczPanel()
            widok.invalidate()
            } catch (e: Throwable) { JimiApp.zapiszBlad(this@OsadaActivity, e); pauza = true; komunikat = "Błąd: " + e.javaClass.simpleName + " " + (e.message ?: ""); komT = System.currentTimeMillis() + 60000 }
            h.postDelayed(this, 50)
        }
    }


    // ------------------------------------------------------------ pad (Xbox One S i inne)
    private var panel = false
    private var panRz = 0
    private var panKol = 0
    private var hatX = 0
    private var hatY = 0

    private fun wierszPanelu() = if (panRz == 0) wiersz1 else wiersz2

    private fun oznaczPanel() {
        for (w in arrayOf(wiersz1, wiersz2)) for (i in 0 until w.childCount) w.getChildAt(i).foreground = null
        if (!panel) return
        var w = wierszPanelu()
        if (w.childCount == 0) { panRz = 0; w = wiersz1 }
        if (w.childCount == 0) return
        panKol = panKol.coerceIn(0, w.childCount - 1)
        val v = w.getChildAt(panKol)
        v.foreground = android.graphics.drawable.ColorDrawable(0x77FFEB3B)
        (if (panRz == 0) hs1 else hs2).smoothScrollTo(Math.max(0, v.left - dp(40)), 0)
    }

    private fun padKlawisz(kod: Int): Boolean {
        if (kod == KeyEvent.KEYCODE_BUTTON_START) { menu(); return true }
        if (kod == KeyEvent.KEYCODE_BUTTON_Y) {
            panel = !panel; panRz = 0; panKol = 0
            komunikat = if (panel) "Panel: strzałki wybierają, A klika, B/Y wyjście." else "Mapa: lewy drążek = kursor, A = dotknij."; komT = System.currentTimeMillis()
            oznaczPanel(); return true
        }
        if (!panel) return widok.padKlawisz(kod)
        when (kod) {
            KeyEvent.KEYCODE_DPAD_LEFT -> panKol--
            KeyEvent.KEYCODE_DPAD_RIGHT -> panKol++
            KeyEvent.KEYCODE_DPAD_UP -> { panRz = 0; panKol = panKol.coerceAtMost(wiersz1.childCount - 1) }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (wiersz2.childCount > 0) { panRz = 1; panKol = panKol.coerceAtMost(wiersz2.childCount - 1) }
            KeyEvent.KEYCODE_BUTTON_A -> { val w = wierszPanelu(); if (panKol in 0 until w.childCount) w.getChildAt(panKol).performClick() }
            KeyEvent.KEYCODE_BUTTON_B -> panel = false
            else -> return false
        }
        oznaczPanel(); return true
    }

    private fun jestPad(src: Int) = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
        (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK || (src and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (jestPad(e.source) && e.keyCode != KeyEvent.KEYCODE_BACK) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && padKlawisz(e.keyCode)) return true
            if (e.action == KeyEvent.ACTION_UP && e.keyCode in intArrayOf(96, 97, 99, 100, 102, 103, 108, 109, 19, 20, 21, 22)) return true
        }
        return super.dispatchKeyEvent(e)
    }

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if ((e.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK && e.action == MotionEvent.ACTION_MOVE) {
            // krzyżak jako oś (część padów nie wysyła go jako klawisze)
            val hx = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X)); val hy = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y))
            if (hx != hatX) { hatX = hx; if (hx < 0) padKlawisz(KeyEvent.KEYCODE_DPAD_LEFT) else if (hx > 0) padKlawisz(KeyEvent.KEYCODE_DPAD_RIGHT) }
            if (hy != hatY) { hatY = hy; if (hy < 0) padKlawisz(KeyEvent.KEYCODE_DPAD_UP) else if (hy > 0) padKlawisz(KeyEvent.KEYCODE_DPAD_DOWN) }
            if (!panel) widok.padOs(e)
            return true
        }
        return super.dispatchGenericMotionEvent(e)
    }

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private val prefs get() = getSharedPreferences("osada", Context.MODE_PRIVATE)

    private fun kafel(t: String, kol: String = "#2E2F33", f: () -> Unit): TextView {
        val b = TextView(this)
        b.text = t
        b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        b.setTypeface(null, Typeface.BOLD)
        b.setTextColor(Color.WHITE)
        b.gravity = android.view.Gravity.CENTER
        b.maxLines = 2
        b.setPadding(dp(8), 0, dp(8), 0)
        val g = GradientDrawable(); g.setColor(Color.parseColor(kol)); g.setStroke(dp(1), Color.parseColor("#4B4D53")); g.cornerRadius = dp(6).toFloat()
        b.background = g
        b.setOnClickListener { f() }
        return b
    }

    private fun przewijany(w: LinearLayout): HorizontalScrollView {
        val hs = HorizontalScrollView(this); hs.isHorizontalScrollBarEnabled = false; hs.addView(w); return hs
    }

    private fun odepnij(v: android.view.View) { (v.parent as? ViewGroup)?.removeView(v) }

    /** Układ pionowy (plansza u góry, przyciski na dole) albo poziomy (plansza po lewej, panel sterowania po prawej). */
    private fun uklad() {
        val poziomo = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        for (v in listOf<android.view.View>(wr, gora, widok, info, hs1, hs2, stopka, wiersz1, wiersz2)) odepnij(v)
        hs1.removeAllViews(); hs2.removeAllViews(); hs1.addView(wiersz1); hs2.addView(wiersz2)
        info.setBackgroundColor(Color.TRANSPARENT); gora.setBackgroundColor(Color.TRANSPARENT); gora.setPadding(0, dp(4), 0, dp(4)); info.setPadding(0, dp(4), 0, dp(2)); info.minLines = 2; info.maxLines = Int.MAX_VALUE
        val kol = LinearLayout(this)
        kol.setBackgroundColor(Color.parseColor("#121418"))
        kol.fitsSystemWindows = true
        kol.setPadding(dp(6), dp(4), dp(6), dp(6))
        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        if (!poziomo) {
            kol.orientation = LinearLayout.VERTICAL
            kol.addView(wr); kol.addView(gora)
            kol.addView(widok, LinearLayout.LayoutParams(mp, 0, 1f))
            kol.addView(info)
            kol.addView(hs2, LinearLayout.LayoutParams(mp, dp(50)))
            kol.addView(hs1, LinearLayout.LayoutParams(mp, dp(50)).also { it.topMargin = dp(4) })
            kol.addView(stopka)
        } else {
            // poziomo: plansza na calym ekranie, nakladka u gory (Wroc + zasoby + opis), na dole jeden rzad kafli
            kol.orientation = LinearLayout.VERTICAL
            kol.setPadding(0, 0, 0, 0)
            val fl = android.widget.FrameLayout(this)
            fl.addView(widok, android.widget.FrameLayout.LayoutParams(mp, mp))
            val nak = LinearLayout(this); nak.orientation = LinearLayout.VERTICAL
            val gw = LinearLayout(this); gw.orientation = LinearLayout.HORIZONTAL; gw.gravity = android.view.Gravity.CENTER_VERTICAL
            gw.addView(wr)
            gora.setBackgroundColor(Color.parseColor("#99121418")); gora.setPadding(dp(8), dp(4), dp(8), dp(4))
            gw.addView(gora, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
            nak.addView(gw)
            info.setBackgroundColor(Color.parseColor("#99121418")); info.setPadding(dp(8), dp(2), dp(8), dp(2)); info.minLines = 1; info.maxLines = 2
            nak.addView(info, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(4) })
            fl.addView(nak, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(6); it.topMargin = dp(4) })
            kol.addView(fl, LinearLayout.LayoutParams(mp, 0, 1f))
            odepnij(wiersz1); odepnij(wiersz2)
            val jeden = LinearLayout(this); jeden.orientation = LinearLayout.HORIZONTAL
            jeden.addView(wiersz2); jeden.addView(wiersz1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
            val hs = HorizontalScrollView(this); hs.isHorizontalScrollBarEnabled = false; hs.addView(jeden)
            hs.setPadding(dp(6), dp(3), dp(6), dp(3))
            kol.addView(hs, LinearLayout.LayoutParams(mp, dp(56)))
        }
        setContentView(kol)
    }

    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        uklad()
        widok.invalidate()
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        poziom = prefs.getString("poziom", "sredni") ?: "sredni"
        wr = przyciskWroc(this, true)

        gora = TextView(this)
        gora.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); gora.setTextColor(Color.WHITE); gora.setTypeface(null, Typeface.BOLD)
        gora.setPadding(0, dp(4), 0, dp(4))
        gora.maxLines = 1
        gora.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_DIP)

        widok = OsadaView(this)
        widok.naZmiana = { przebuduj() }
        widok.naKomunikat = { komunikat = it; komT = System.currentTimeMillis() }

        info = TextView(this)
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); info.setTextColor(Color.parseColor("#C9CCD2"))
        info.setPadding(0, dp(4), 0, dp(2)); info.minLines = 2

        wiersz1 = LinearLayout(this); wiersz1.orientation = LinearLayout.HORIZONTAL; wiersz1.isBaselineAligned = false
        wiersz2 = LinearLayout(this); wiersz2.orientation = LinearLayout.HORIZONTAL; wiersz2.isBaselineAligned = false
        hs2 = przewijany(wiersz2); hs1 = przewijany(wiersz1)
        stopka = TextView(this); stopka.text = "© Artur Knez"; stopka.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f); stopka.setTextColor(Color.parseColor("#8A8D94"))
        uklad()
        nowa()
    }

    private fun nowa() {
        val seed = System.currentTimeMillis() % 100000
        sw = OSwiat(seed, poziom)
        widok.sw = sw; widok.wyczysc(); widok.centruj(6.5f, 8f)
        koniecPokazany = false; predkosc = 1; pauza = false; akum = 0f; komunikat = "Nowa gra. Poziom: " + Osada.POZIOMY[poziom]!!.nazwa + "."; komT = System.currentTimeMillis()
        przebuduj(); widok.invalidate()
    }

    private fun przebuduj() {
        val s = sw ?: return
        wiersz1.removeAllViews(); wiersz2.removeAllViews()
        fun dod(w: LinearLayout, v: TextView, szer: Int = 92) { val lp = LinearLayout.LayoutParams(dp(szer), ViewGroup.LayoutParams.MATCH_PARENT); lp.rightMargin = dp(5); w.addView(v, lp) }
        // wiersz 1: stale
        dod(wiersz1, kafel(if (pauza) "▶ Wznów" else "⏸ Pauza") { pauza = !pauza; przebuduj() })
        dod(wiersz1, kafel("Tempo ×$predkosc") { predkosc = if (predkosc >= 3) 1 else predkosc + 1; przebuduj() }, 84)
        dod(wiersz1, kafel("Ramka", if (widok.trybRamka) "#3A6A3A" else "#2E2F33") { widok.trybRamka = !widok.trybRamka; przebuduj() }, 80)
        dod(wiersz1, kafel("Atak-idź", if (widok.trybAtak) "#7A3A3A" else "#2E2F33") { widok.trybAtak = !widok.trybAtak; przebuduj() }, 90)
        dod(wiersz1, kafel("Wojsko") { widok.ids.clear(); for (u in s.jedn.values) if (u.dr == 0 && u.typ != "wiesniak") widok.ids.add(u.id); widok.budWybr = 0; widok.budowa = null; przebuduj(); widok.invalidate() }, 84)
        dod(wiersz1, kafel("Bezczynni") {
            widok.ids.clear(); widok.budWybr = 0; widok.budowa = null
            for (u in s.jedn.values) if (u.dr == 0 && u.typ == "wiesniak" && u.rozkaz == 0) widok.ids.add(u.id)
            przebuduj(); widok.invalidate()
        }, 90)
        dod(wiersz1, kafel("Ratusz") { val r = s.bud.values.firstOrNull { it.dr == 0 && it.typ == "ratusz" }; if (r != null) { widok.centruj(r.x + 1.5f, r.y + 1.5f); widok.invalidate() } }, 80)
        dod(wiersz1, kafel("Cele") { if (s.misja != null) celeDialog() else celGryDialog() }, 70)
        dod(wiersz1, kafel("Menu") { menu() }, 80)
        // wiersz 2: kontekstowe
        val bw = s.bud[widok.budWybr]
        val wyb = widok.ids.mapNotNull { s.jedn[it] }
        if (widok.budowa != null) {
            dod(wiersz2, kafel("✕ Anuluj", "#7A3A3A") { widok.budowa = null; widok.duchX = -1; przebuduj(); widok.invalidate() })
        } else if (bw != null && bw.gotowy) {
            for (t in bw.t.szkoli) { val j = Osada.JEDN[t]!!; val k = j.koszt.entries.joinToString(" ") { Osada.NAZWY[it.key]!!.substring(0, 1).uppercase() + it.value }
                val zab = (Epoki.JEDN_EPOKA[t] ?: 0) > s.era[0]
                dod(wiersz2, kafel((if (zab) "🔒 " else "") + s.nazwaJ(0, t) + "\n" + k, if (zab) "#3A2A2A" else "#2E2F33") { val e = s.szkol(0, bw.id, t); if (e != null) { komunikat = e; komT = System.currentTimeMillis() }; przebuduj() }, 110) }
            if (bw.typ == "ratusz") {
                val ra = s.badania[0]["ratusz"]
                if (s.era[0] < 3) {
                    val kk = Epoki.AWANS_KOSZT[s.era[0]].entries.joinToString(" ") { Osada.NAZWY[it.key]!!.substring(0, 1).uppercase() + it.value }
                    dod(wiersz2, kafel("Awans: " + Epoki.NAZWY[s.era[0] + 1] + "\n" + kk, "#4A4A2A") { val e = s.awansuj(0); if (e != null) { komunikat = e; komT = System.currentTimeMillis() }; przebuduj() }, 130)
                }
            }
            if (bw.typ in Epoki.BUDYNKI_BADAN) for (uid in Epoki.dostepne(bw.typ, s.zbadane[0])) {
                val u = Epoki.ULEP[uid]!!; val kk = u.koszt.entries.joinToString(" ") { Osada.NAZWY[it.key]!!.substring(0, 1).uppercase() + it.value }
                val zab = u.epoka > s.era[0]
                dod(wiersz2, kafel((if (zab) "🔒 " else "") + u.nazwa + "\n" + kk, if (zab) "#3A2A2A" else "#2A3A4A") { val e = s.zbadaj(0, uid); komunikat = e ?: ("Badanie: " + u.nazwa + " – " + u.opis); komT = System.currentTimeMillis(); przebuduj() }, 130)
            }
        } else if (wyb.isNotEmpty()) {
            if (wyb.any { it.typ == "wiesniak" }) for (t in Osada.MENU_BUDOWY) {
                val b = Osada.BUD[t]!!; val k = b.koszt.entries.joinToString(" ") { Osada.NAZWY[it.key]!!.substring(0, 1).uppercase() + it.value }
                dod(wiersz2, kafel(b.nazwa + "\n" + k, if (s.stac(0, b.koszt)) "#2E2F33" else "#3A2A2A") { widok.budowa = t; widok.duchX = -1; komunikat = "Dotknij mapy, gdzie postawić: " + b.nazwa; komT = System.currentTimeMillis(); przebuduj(); widok.invalidate() }, 96)
            }
            dod(wiersz2, kafel("Stop") { s.stop(widok.ids.toList()); przebuduj() }, 70)
        }
    }

    private fun zapisz() {
        val s = sw ?: return
        prefs.edit().putString("zapis", s.doJson()).apply()
        komunikat = "Gra zapisana."; komT = System.currentTimeMillis()
    }

    private fun wczytaj() {
        val txt = prefs.getString("zapis", null)
        val s = if (txt != null) osadaZJson(txt) else null
        if (s == null) { komunikat = "Brak zapisu."; komT = System.currentTimeMillis(); return }
        sw = s; poziom = s.poziom; widok.sw = s; widok.wyczysc(); pauza = false; akum = 0f; koniecPokazany = s.koniec != null
        val r = s.bud.values.firstOrNull { it.dr == 0 && it.typ == "ratusz" }
        if (r != null) widok.centruj(r.x + 1.5f, r.y + 1.5f)
        komunikat = "Gra wczytana."; komT = System.currentTimeMillis(); przebuduj(); widok.invalidate()
    }

    private var koniecPokazany = false

    private fun postep(id: String) = prefs.getInt("k_" + id, 0)   // 0 brak, 1..3 gwiazdki

    private fun kampaniaMenu() {
        val l = Kampania.MISJE
        val nazwy = Array(l.size) { i ->
            val m = l[i]; val g = postep(m.id)
            val odbl = i == 0 || postep(l[i - 1].id) > 0
            (if (odbl) "" else "🔒 ") + (i + 1) + ". " + m.tytul + (if (g > 0) "  " + "★".repeat(g) + "☆".repeat(3 - g) else "")
        }
        AlertDialog.Builder(this).setTitle("Kampania").setItems(nazwy) { _, i ->
            if (i > 0 && postep(l[i - 1].id) == 0) { komunikat = "Najpierw ukończ poprzednią misję."; komT = System.currentTimeMillis(); pauza = false; przebuduj() }
            else misjaStart(l[i])
        }.setNegativeButton("Anuluj") { _, _ -> pauza = false; przebuduj() }.show()
    }

    private fun misjaStart(m: OMisja) {
        val cele = m.cele.joinToString("\n") { "• " + Kampania.opis(it) }
        AlertDialog.Builder(this).setTitle(m.tytul).setMessage(m.wstep + "\n\nCele:\n" + cele + (if (m.czasMax > 0) "\n\nLimit czasu: ${m.czasMax} min." else ""))
            .setPositiveButton("Start") { _, _ ->
                val s = osadaMisja(m.id, poziom)
                sw = s; widok.sw = s; widok.wyczysc(); widok.centruj(6.5f, 8f)
                predkosc = 1; pauza = false; akum = 0f; koniecPokazany = false
                komunikat = "Misja: " + m.tytul; komT = System.currentTimeMillis(); przebuduj(); widok.invalidate()
            }.setNegativeButton("Anuluj") { _, _ -> pauza = false; przebuduj() }.setOnCancelListener { pauza = false; przebuduj() }.show()
    }

    /** Cel gry i opis planszy: dla misji kampanii opis i cele, dla zwykłej gry zasady zwycięstwa. */
    private fun celGryDialog() {
        val s = sw ?: return
        val m = Kampania.misja(s.misja)
        val txt = if (m != null) {
            m.wstep + "\n\nCele:\n" + s.opisCelow().joinToString("\n") { (if (it.second) "✔ " else "☐ ") + it.first + "  (" + it.third + ")" } +
                (if (m.czasMax > 0) "\n\nLimit czasu: ${m.czasMax} min." else "")
        } else if (s.spokojny) "Tryb spokojny, bez wroga.\n\nCel: rozwijać osadę przez kolejne epoki aż do żelaznej."
        else "Cel: zniszczyć wszystkie budynki komputera.\n\nPlansza: zwykła mapa z lasami, jagodami, kamieniem, złotem i zwierzyną. Zaczynasz z ratuszem i wieśniakami, wróg buduje własną osadę."
        AlertDialog.Builder(this).setTitle(m?.tytul ?: "Cel gry").setMessage(txt).setPositiveButton("OK", null).show()
    }

    private fun celeDialog() {
        val s = sw ?: return
        val m = Kampania.misja(s.misja)
        if (m == null) { komunikat = "To nie jest misja kampanii."; komT = System.currentTimeMillis(); return }
        val txt = s.opisCelow().joinToString("\n") { (if (it.second) "✔ " else "☐ ") + it.first + "  (" + it.third + ")" }
        AlertDialog.Builder(this).setTitle(m.tytul).setMessage(txt + (if (m.czasMax > 0) "\n\nLimit czasu: ${m.czasMax} min." else "")).setPositiveButton("OK", null).show()
    }

    private fun koniecDialog(s: OSwiat) {
        val m = Kampania.misja(s.misja)
        if (m == null) {
            AlertDialog.Builder(this).setTitle(if (s.koniec == "wygrana") "🏆 Wygrana!" else "💀 Przegrana")
                .setMessage(if (s.spokojny && s.koniec == "wygrana") "Osada osiągnęła epokę żelazną – wszystkie etapy rozwoju za Tobą." else if (s.koniec == "wygrana") "Zniszczyłeś osadę komputera." else "Stracono wszystkie budynki.").setPositiveButton("OK", null).show()
            return
        }
        if (s.koniec == "wygrana") {
            val g = Kampania.gwiazdki(m, s.czas)
            if (g > postep(m.id)) prefs.edit().putInt("k_" + m.id, g).apply()
            val nast = Kampania.MISJE.getOrNull(Kampania.numer(m.id) + 1)
            val b = AlertDialog.Builder(this).setTitle("🏆 " + m.tytul + "  " + "★".repeat(g) + "☆".repeat(3 - g))
                .setMessage(m.koniec + "\n\nCzas: " + (s.czas / 60).toInt() + " min " + (s.czas % 60).toInt() + " s (wzorzec " + m.parMin + " min).")
            if (nast != null) b.setPositiveButton("Następna misja") { _, _ -> misjaStart(nast) }.setNegativeButton("Zamknij", null) else b.setPositiveButton("OK", null)
            b.show()
        } else {
            AlertDialog.Builder(this).setTitle("💀 Misja nieudana").setMessage(s.powod).setPositiveButton("Spróbuj ponownie") { _, _ -> misjaStart(m) }.setNegativeButton("Zamknij", null).show()
        }
    }

    private fun menu() {
        pauza = true; przebuduj()
        AlertDialog.Builder(this).setTitle("Osada").setItems(arrayOf("Wróć do gry", "Zapisz grę", "Wczytaj grę", "Nowa gra", "Kampania", "Jak grać", "O programie", if (prefs.getBoolean("muzyka", true)) "Muzyka: włączona (wyłącz)" else "Muzyka: wyłączona (włącz)", if (prefs.getBoolean("dzwieki", true)) "Dźwięki: włączone (wyłącz)" else "Dźwięki: wyłączone (włącz)", "Cel gry i opis planszy", "Wyjdź z gry")) { _, i ->
            when (i) {
                0 -> { pauza = false; przebuduj() }
                1 -> { zapisz(); pauza = false; przebuduj() }
                2 -> wczytaj()
                3 -> nowaZPytaniem()
                4 -> kampaniaMenu()
                5 -> { AlertDialog.Builder(this).setTitle("Jak grać").setMessage(
                    "Cel: zniszczyć wszystkie budynki komputera.\n\n• Dotknij wieśniaka, potem drzewo/jagody/kamień/złoto – zbiera.\n• Wieśniak + przycisk budynku, dotknij mapy, potem zielone pole – buduje.\n• Dotknij budynku – szkolenie, awans epoki, badania.\n• Wojsko: dotknij, potem wroga lub miejsce. Atak-idź = atakuje po drodze.\n• Włócznik bije jeźdźca, jeździec łucznika, łucznik włócznika.\n• Przeciągnij mapę, szczypnij – zoom; minimapa w rogu.\n• Dom zwiększa limit ludności.\n\nPAD (Xbox):\n• Lewy drążek – kursor, prawy – przesuwanie mapy, LT/RT lub LB/RB – zoom.\n• A – dotknięcie w miejscu kursora (zaznacz, rozkaz, zbieraj, buduj).\n• X – dodaj/odejmij z zaznaczenia lub atak-idź. B – odznacz/anuluj. View – zaznacz wszystkich na ekranie.\n• Krzyżak lewo/prawo – kolejna jednostka, góra/dół – kolejny budynek.\n• Y – panel dolnych przycisków (krzyżak wybiera, A klika, B/Y wyjście). Start – menu.").setPositiveButton("OK") { _, _ -> pauza = false; przebuduj() }.show() }
                7 -> { prefs.edit().putBoolean("muzyka", !prefs.getBoolean("muzyka", true)).apply(); muzyka(true); pauza = false; przebuduj() }
                8 -> { prefs.edit().putBoolean("dzwieki", !prefs.getBoolean("dzwieki", true)).apply(); widok.dzwieki = prefs.getBoolean("dzwieki", true); odglosyLasu(true); pauza = false; przebuduj() }
                9 -> { pauza = false; przebuduj(); celGryDialog() }
                10 -> AlertDialog.Builder(this).setTitle("Wyjść z gry?")
                    .setMessage("Możesz zapisać grę przed wyjściem i wrócić do niej później przez „Wczytaj grę”.")
                    .setPositiveButton("Zapisz i wyjdź") { _, _ -> zapisz(); finish() }
                    .setNeutralButton("Wyjdź bez zapisu") { _, _ -> finish() }
                    .setNegativeButton("Anuluj") { _, _ -> pauza = false; przebuduj() }
                    .setOnCancelListener { pauza = false; przebuduj() }.show()
                6 -> { AlertDialog.Builder(this).setTitle("O programie").setMessage(
                    "Osada – strategia czasu rzeczywistego\n\nAutor: Artur Knez\n© Artur Knez. Wszelkie prawa zastrzeżone.\n\nGrafika (licencje): zwierzęta i budynki Quaternius (CC0), elementy przyrody Kenney (CC0), tekstura trawy (CC BY 3.0, OpenGameArt), drzewa i krzaki: Designed by Freepik.\n\nSzczegóły w pliku docs/CREDITS.md w repozytorium projektu.")
                    .setPositiveButton("OK") { _, _ -> pauza = false; przebuduj() }.setOnCancelListener { pauza = false; przebuduj() }.show() }
            }
        }.setOnCancelListener { pauza = false; przebuduj() }.show()
    }

    private fun nowaZPytaniem() {
        val nazwy = arrayOf("🕊 Spokojny (bez wroga, rozwój do epoki żelaznej)", "Łatwy", "Średni", "Trudny"); val kl = arrayOf("", "latwy", "sredni", "trudny")
        AlertDialog.Builder(this).setTitle("Nowa gra").setItems(nazwy) { _, i ->
            if (i == 0) {
                val s = osadaSpokojna(System.currentTimeMillis() % 100000)
                sw = s; widok.sw = s; widok.wyczysc(); widok.centruj(6.5f, 8f)
                koniecPokazany = false; predkosc = 1; pauza = false; akum = 0f
                komunikat = "Tryb spokojny: rozwijaj osadę przez kolejne epoki (Narzędziowa → Brązowa → Żelazna)."; komT = System.currentTimeMillis(); przebuduj(); widok.invalidate()
            } else { poziom = kl[i]; prefs.edit().putString("poziom", poziom).apply(); nowa() }
        }.setNegativeButton("Anuluj", null).show()
    }

    private var ostPrzeb = 0
    private fun odswiez() {
        val s = sw ?: return
        if (s.koniec != null && !koniecPokazany) { koniecPokazany = true; koniecDialog(s) }
        val k = s.kasa[0]
        gora.text = "🍖${k[0].toInt()}  🪵${k[1].toInt()}  🪨${k[2].toInt()}  🪙${k[3].toInt()}   👥${s.ludnosc(0)}/${s.limit(0)}  E${s.era[0] + 1}  ⏱${(s.czas / 60).toInt()}:${"%02d".format((s.czas % 60).toInt())}"
        val wyb = widok.ids.mapNotNull { s.jedn[it] }
        widok.ids.retainAll(s.jedn.keys)
        val bw = s.bud[widok.budWybr]
        var t = ""
        if (s.koniec == "wygrana") t = if (s.spokojny) "🏆 WYGRAŁEŚ! Epoka żelazna osiągnięta." else "🏆 WYGRAŁEŚ! Zniszczyłeś osadę komputera."
        else if (s.koniec == "przegrana") t = "💀 Przegrałeś – stracono wszystkie budynki."
        else if (System.currentTimeMillis() - komT < 4000 && komunikat.isNotEmpty()) t = komunikat
        else if (s.komunikaty.isNotEmpty()) t = s.komunikaty.last()
        else if (bw != null && s.badania[0][bw.typ] != null) { val r = s.badania[0][bw.typ]!!; t = bw.t.nazwa + ": badanie " + (if (r.uid == "era") "epoki" else Epoki.ULEP[r.uid]!!.nazwa) + " " + ((1f - r.ile / r.caly) * 100).toInt() + "%" }
        else if (bw != null) t = bw.t.nazwa + " " + bw.hp.toInt() + "/" + bw.hpmax.toInt() + " – " + bw.t.opis + (if (bw.kolejka.isNotEmpty()) " (kolejka: " + bw.kolejka.size + ")" else "")
        else if (wyb.isNotEmpty()) { val m = wyb.groupBy { it.typ }.entries.joinToString(", ") { s.nazwaJ(0, it.key) + " ×" + it.value.size }; t = "Zaznaczono: $m"
            if (wyb.size == 1) { val u = wyb[0]; t = s.nazwaJ(0, u.typ) + "  HP " + u.hp.toInt() + "/" + s.st(0, u.typ, "hp").toInt() + "   ⚔" + s.st(0, u.typ, "atak").toInt() + "  🛡" + s.st(0, u.typ, "obrona").toInt() + "  🎯" + s.st(0, u.typ, "zasieg") } }
        else t = "Dotknij jednostki lub budynku. Przeciągnij – mapa, szczypnij – zoom."
        info.text = t
        if (pauza) info.text = "⏸ PAUZA   " + t
        // odswiez przyciski kontekstowe co chwile (koszty, selekcja)
        val sig = widok.ids.size * 1000 + widok.budWybr + (if (widok.budowa != null) 7 else 0)
        if (sig != ostPrzeb) { ostPrzeb = sig; przebuduj() }
    }

    private var muz: android.media.MediaPlayer? = null; private var muzNr = 0
    private var las: android.media.MediaPlayer? = null
    private fun odglosyLasu(wl: Boolean) {
        try {
            if (!wl || !prefs.getBoolean("dzwieki", true)) { las?.pause(); return }
            if (las == null) { las = android.media.MediaPlayer.create(this, R.raw.osada_las)?.also { it.isLooping = true; it.setVolume(0.55f, 0.55f) } }
            las?.start()
        } catch (_: Exception) {}
    }

    private fun muzyka(wl: Boolean) {
        widok.dzwieki = prefs.getBoolean("dzwieki", true)
        odglosyLasu(wl)
        if (!wl || !prefs.getBoolean("muzyka", true)) { try { muz?.pause() } catch (_: Exception) {}; return }
        try {
            if (muz == null) {
                val m = android.media.MediaPlayer.create(this, intArrayOf(R.raw.osada_muz1, R.raw.osada_muz2, R.raw.osada_muz3, R.raw.osada_muz4)[muzNr % 4]) ?: return
                m.setVolume(0.45f, 0.45f); m.setOnCompletionListener { it.release(); muz = null; muzNr++; muzyka(true) }; muz = m
            }
            muz?.start()
        } catch (_: Exception) {}
    }
    override fun onResume() { super.onResume(); ostatni = System.currentTimeMillis(); h.post(petla); muzyka(true) }
    override fun onDestroy() { super.onDestroy(); try { muz?.release() } catch (_: Exception) {}; muz = null; try { las?.release() } catch (_: Exception) {}; las = null }
    override fun onPause() { super.onPause(); muzyka(false); h.removeCallbacks(petla); val s = sw; if (s != null && s.koniec == null) prefs.edit().putString("auto", s.doJson()).apply() }
}
