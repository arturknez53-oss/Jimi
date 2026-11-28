package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var lista: LinearLayout
    private lateinit var przewijanie: ScrollView
    private lateinit var pole: EditText
    private lateinit var przyciskCzytaj: TextView
    private lateinit var przyciskMik: TextView
    private val historia = ArrayList<Wiad>()
    private var tts: TextToSpeech? = null
    private var ttsGotowy = false
    private var zajety = false
    private var slucha = false
    private var rozp: Rozpoznawanie? = null
    private val zadanieMikrofonu = 41
    private val zadaniePowiadomien = 43

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true

        // pasek górny
        val pasek = LinearLayout(this)
        pasek.orientation = LinearLayout.HORIZONTAL
        pasek.gravity = Gravity.CENTER_VERTICAL
        pasek.setPadding(dp(16), dp(8), dp(8), dp(8))
        val tytul = TextView(this)
        tytul.text = "Jimi"
        tytul.textSize = 26f
        tytul.setTypeface(null, Typeface.BOLD)
        tytul.setTextColor(Color.WHITE)
        val podtytul = TextView(this)
        podtytul.text = Wersja.numer(this) + " · " + Wersja.PRAWA
        podtytul.textSize = 11f
        podtytul.setTextColor(Color.parseColor("#8A8F98"))
        val kolTytul = LinearLayout(this)
        kolTytul.orientation = LinearLayout.VERTICAL
        kolTytul.addView(tytul)
        kolTytul.addView(podtytul)
        pasek.addView(kolTytul, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        przyciskCzytaj = TextView(this)
        przyciskCzytaj.textSize = 28f
        przyciskCzytaj.setPadding(dp(14), dp(8), dp(14), dp(8))
        przyciskCzytaj.setOnClickListener {
            val nowe = !Ustawienia.czytajNaglos(this)
            Ustawienia.ustawCzytajNaglos(this, nowe)
            if (!nowe) tts?.stop()
            odswiezPrzyciskCzytaj()
        }
        pasek.addView(przyciskCzytaj)

        val nasluch = TextView(this)
        nasluch.text = "👂"
        nasluch.textSize = 28f
        nasluch.setPadding(dp(14), dp(8), dp(14), dp(8))
        nasluch.alpha = if (NasluchService.dziala(this)) 1f else 0.4f
        nasluch.setOnClickListener {
            if (NasluchService.dziala(this)) {
                NasluchService.wylacz(this)
                nasluch.alpha = 0.4f
                Toast.makeText(this, "Nasłuch wyłączony", Toast.LENGTH_SHORT).show()
            } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), zadanieMikrofonu)
            } else {
                NasluchService.wlacz(this)
                nasluch.alpha = 1f
                Toast.makeText(this, "Nasłuch włączony: powiedz „Jimi”", Toast.LENGTH_LONG).show()
            }
        }
        pasek.addView(nasluch)

        val programy = TextView(this)
        programy.text = "☰"
        programy.textSize = 28f
        programy.setTextColor(Color.WHITE)
        programy.setPadding(dp(14), dp(8), dp(14), dp(8))
        programy.setOnClickListener { startActivity(Intent(this, ProgramyActivity::class.java)) }
        pasek.addView(programy)

        val ustaw = TextView(this)
        ustaw.text = "⚙"
        ustaw.textSize = 28f
        ustaw.setTextColor(Color.WHITE)
        ustaw.setPadding(dp(14), dp(8), dp(14), dp(8))
        ustaw.setOnClickListener { startActivity(Intent(this, UstawieniaActivity::class.java)) }
        pasek.addView(ustaw)
        korzen.addView(pasek)

        // rozmowa
        przewijanie = ScrollView(this)
        lista = LinearLayout(this)
        lista.orientation = LinearLayout.VERTICAL
        lista.setPadding(dp(10), dp(6), dp(10), dp(10))
        przewijanie.addView(lista)
        korzen.addView(przewijanie, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // dół: pole, mikrofon, wyślij
        val dol = LinearLayout(this)
        dol.orientation = LinearLayout.HORIZONTAL
        dol.gravity = Gravity.CENTER_VERTICAL
        dol.setPadding(dp(8), dp(6), dp(8), dp(8))

        pole = EditText(this)
        pole.hint = "Napisz lub powiedz…"
        pole.setHintTextColor(Color.parseColor("#8A8F98"))
        pole.setTextColor(Color.WHITE)
        pole.textSize = 18f
        pole.maxLines = 4
        pole.imeOptions = EditorInfo.IME_ACTION_SEND
        pole.setHorizontallyScrolling(false)
        pole.setOnEditorActionListener { _, akcja, _ ->
            if (akcja == EditorInfo.IME_ACTION_SEND) {
                wyslijZPola()
                true
            } else false
        }
        dol.addView(pole, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        przyciskMik = TextView(this)
        przyciskMik.text = "🎤"
        przyciskMik.textSize = 30f
        przyciskMik.setPadding(dp(12), dp(6), dp(12), dp(6))
        przyciskMik.setOnClickListener { sluchaj() }
        przyciskMik.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("Ostatnie rozpoznania mowy")
                .setMessage(Rozpoznawanie.ostatnie(this, 15))
                .setPositiveButton("OK", null)
                .show()
            true
        }
        dol.addView(przyciskMik)

        val wyslij = TextView(this)
        wyslij.text = "➤"
        wyslij.textSize = 30f
        wyslij.setTextColor(Color.parseColor("#4FC3F7"))
        wyslij.setPadding(dp(12), dp(6), dp(12), dp(6))
        wyslij.setOnClickListener { wyslijZPola() }
        dol.addView(wyslij)
        korzen.addView(dol)

        setContentView(korzen)
        odswiezPrzyciskCzytaj()
        LicznikDanych.planuj(this)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("pl", "PL"))
                ttsGotowy = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            Ustawienia.pobierz(this, "pytano_powiadomienia") != "tak"
        ) {
            Ustawienia.zapisz(this, "pytano_powiadomienia", "tak")
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), zadaniePowiadomien)
        }

        if (Ustawienia.dostawcy(this).isEmpty()) {
            dodajBabelek(
                "Cześć! Żeby zacząć, dotknij ⚙ i wklej co najmniej jeden klucz API (Gemini, Groq lub OpenRouter). " +
                    "Klucze zostają tylko w tym telefonie. Radio, muzyka, dowcipy, notatki i przypomnienia działają bez klucza (☰).", false
            )
        } else {
            dodajBabelek("Cześć, tu Jimi. Napisz albo dotknij 🎤 i powiedz, o co chodzi. Lista programów pod ☰.", false)
        }
    }

    private fun odswiezPrzyciskCzytaj() {
        przyciskCzytaj.text = if (Ustawienia.czytajNaglos(this)) "🔊" else "🔇"
    }

    private fun dodajBabelek(tekst: String, uzytkownik: Boolean): TextView {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 18f
        t.setTextColor(Color.WHITE)
        t.setTextIsSelectable(true)
        t.maxWidth = (resources.displayMetrics.widthPixels * 0.85).toInt()
        t.setPadding(dp(14), dp(10), dp(14), dp(10))
        val tlo = GradientDrawable()
        tlo.cornerRadius = dp(16).toFloat()
        tlo.setColor(Color.parseColor(if (uzytkownik) "#1E6FA8" else "#2A2F38"))
        t.background = tlo
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6)
        lp.gravity = if (uzytkownik) Gravity.END else Gravity.START
        lista.addView(t, lp)
        przewinNaDol()
        return t
    }

    private fun dodajPodpis(tekst: String) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 12f
        t.setTextColor(Color.parseColor("#8A8F98"))
        t.setPadding(dp(6), dp(2), dp(6), 0)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.START
        lista.addView(t, lp)
        przewinNaDol()
    }

    private fun przewinNaDol() {
        przewijanie.post { przewijanie.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun wyslijZPola() {
        val tekst = pole.text.toString().trim()
        if (tekst.isEmpty()) return
        pole.setText("")
        wyslij(tekst, null)
    }

    private fun wyslij(tekst: String, podpisRozpoznania: String?) {
        if (tekst.isBlank()) return
        if (zajety) {
            Toast.makeText(this, "Chwileczkę, jeszcze odpowiadam…", Toast.LENGTH_SHORT).show()
            return
        }
        tts?.stop()
        dodajBabelek(tekst, true)
        if (podpisRozpoznania != null) dodajPodpis(podpisRozpoznania)
        historia.add(Wiad("user", tekst))
        while (historia.size > 12) historia.removeAt(0)
        while (historia.isNotEmpty() && historia[0].rola != "user") historia.removeAt(0)

        val czekaj = dodajBabelek("…", false)
        zajety = true
        val dostawcy = Ustawienia.dostawcy(this)
        val kopia = ArrayList(historia)
        val app = applicationContext

        Thread {
            try {
                // najpierw polecenia lokalne (radio, muzyka, TV, dowcipy, notatki…), bez AI i bez limitów
                val lokalna = Moduly.sprobuj(app, tekst)
                if (lokalna != null) {
                    runOnUiThread {
                        czekaj.text = lokalna
                        historia.add(Wiad("assistant", lokalna))
                        dodajPodpis("Wykonano w telefonie (bez AI)")
                        mow(lokalna)
                        zajety = false
                    }
                    return@Thread
                }
                Ai.kontekst = Notatki.dlaAi(app)
                val o = Ai.zapytaj(dostawcy, kopia)
                val w = Akcje.wyodrebnij(o.tekst)
                val pokaz = if (w.tekst.isBlank() && w.akcje.isNotEmpty()) "Dobrze." else w.tekst
                runOnUiThread {
                    czekaj.text = pokaz
                    historia.add(Wiad("assistant", pokaz))
                    var podpis = "Odpowiedział: " + o.dostawca
                    if (o.zrodla.isNotEmpty()) podpis += " · źródła: " + o.zrodla.joinToString(", ")
                    if (o.pominieto.isNotEmpty()) podpis += " (pominięto: " + o.pominieto.joinToString("; ") + ")"
                    dodajPodpis(podpis)
                    mow(pokaz)
                    zajety = false
                    for (a in w.akcje) wykonajAkcje(a)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    czekaj.text = e.message ?: "Nie udało się uzyskać odpowiedzi."
                    if (historia.isNotEmpty() && historia.last().rola == "user") historia.removeAt(historia.size - 1)
                    zajety = false
                }
            }
        }.start()
    }

    private fun wykonajAkcje(a: Akcje.Akcja) {
        if (a.rodzaj == "otworz") {
            // adres z odpowiedzi AI otwieramy tylko po potwierdzeniu
            AlertDialog.Builder(this)
                .setTitle("Otworzyć stronę?")
                .setMessage(a.argument)
                .setPositiveButton("Otwórz") { _, _ ->
                    dodajPodpis("▶ " + Akcje.otworzAdres(this, a.argument))
                }
                .setNegativeButton("Nie", null)
                .show()
        } else {
            dodajPodpis("▶ " + Akcje.wykonaj(this, a))
        }
    }

    private fun mow(tekst: String) {
        if (ttsGotowy && Ustawienia.czytajNaglos(this)) {
            tts?.speak(tekst, TextToSpeech.QUEUE_FLUSH, null, "jimi")
        }
    }

    private fun koniecSluchania() {
        slucha = false
        przyciskMik.text = "🎤"
        Odtwarzacz.przyciszNaMowe(false)
    }

    private fun sluchaj() {
        if (slucha) {
            rozp?.zatrzymaj()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), zadanieMikrofonu)
            return
        }
        tts?.stop()
        Odtwarzacz.przyciszNaMowe(true)
        slucha = true
        przyciskMik.text = "🔴"
        pole.setText("")
        if (rozp == null) {
            rozp = Rozpoznawanie(
                this,
                { czesciowy ->
                    pole.setText(czesciowy)
                    pole.setSelection(czesciowy.length)
                },
                { najlepszy, inne, pewnosc ->
                    koniecSluchania()
                    pole.setText("")
                    val p = if (pewnosc != null && pewnosc.isNotEmpty()) pewnosc[0] else -1f
                    val podpis = if (inne.isNotEmpty() || (p in 0f..0.8f)) {
                        "Rozpoznano" + (if (p >= 0f) " (" + (p * 100).toInt() + "%)" else "") +
                            (if (inne.isNotEmpty()) " · inne możliwości: " + inne.take(3).joinToString(" | ") else "")
                    } else null
                    wyslij(najlepszy, podpis)
                },
                { komunikat ->
                    koniecSluchania()
                    pole.setText("")
                    if (komunikat != null) Toast.makeText(this, komunikat, Toast.LENGTH_SHORT).show()
                }
            )
        }
        rozp?.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == zadanieMikrofonu) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) sluchaj()
            else Toast.makeText(this, "Bez zgody na mikrofon nie usłyszę poleceń.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        rozp?.zwolnij()
        Odtwarzacz.przyciszNaMowe(false)
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
