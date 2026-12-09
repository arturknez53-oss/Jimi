package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Button
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var lista: LinearLayout
    private lateinit var przewijanie: ScrollView
    private lateinit var pole: EditText
    private lateinit var przyciskCzytaj: TextView
    private lateinit var przyciskNasluch: TextView
    private var nasluch: Nasluch? = null
    private var tloWideo: TloWideo? = null
    private val zadanieUprawnien = 43
    private var reczneMikrofon = false
    private val historia = ArrayList<Wiad>()
    private var tts: TextToSpeech? = null
    private var ttsGotowy = false
    private var zajety = false
    private val zadanieMowy = 41

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private fun pokazAwarie() {
        val f = java.io.File(filesDir, "awaria.txt")
        if (!f.exists()) return
        val t = try { f.readText() } catch (e: Exception) { "" }
        f.delete()
        if (t.isEmpty()) return
        val tv = TextView(this); tv.text = t; tv.setTextIsSelectable(true); tv.textSize = 11f; tv.setPadding(24, 16, 24, 16)
        val sv = ScrollView(this); sv.addView(tv)
        AlertDialog.Builder(this).setTitle("Poprzednio wystąpił błąd").setView(sv)
            .setPositiveButton("Kopiuj") { _, _ -> (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("awaria", t)) }
            .setNegativeButton("Zamknij", null).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pokazAwarie()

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
        val kolTytul = LinearLayout(this)
        kolTytul.orientation = LinearLayout.VERTICAL
        kolTytul.addView(tytul)
        pasek.addView(kolTytul, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        przyciskNasluch = TextView(this)
        przyciskNasluch.textSize = 28f
        przyciskNasluch.setPadding(dp(14), dp(8), dp(14), dp(8))
        przyciskNasluch.setOnClickListener { przelaczNasluch() }
        pasek.addView(przyciskNasluch)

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

        // pasek postępu budowy bazy olejów (widoczny tylko gdy trwa)
        panelBazy = LinearLayout(this)
        panelBazy.orientation = LinearLayout.VERTICAL
        panelBazy.setPadding(dp(14), dp(8), dp(14), dp(8))
        panelBazy.setBackgroundColor(Color.parseColor("#CC1B2430"))
        tekstBazy = TextView(this)
        tekstBazy.setTextColor(Color.WHITE)
        tekstBazy.textSize = 17f
        pasekBazy = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        panelBazy.addView(tekstBazy)
        panelBazy.addView(pasekBazy, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)))
        panelBazy.visibility = View.GONE
        korzen.addView(panelBazy)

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

        val mikrofon = TextView(this)
        mikrofon.text = "🎤"
        mikrofon.textSize = 30f
        mikrofon.setPadding(dp(12), dp(6), dp(12), dp(6))
        mikrofon.setOnClickListener { sluchaj() }
        dol.addView(mikrofon)

        val wyslij = TextView(this)
        wyslij.text = "➤"
        wyslij.textSize = 30f
        wyslij.setTextColor(Color.parseColor("#4FC3F7"))
        wyslij.setPadding(dp(12), dp(6), dp(12), dp(6))
        wyslij.setOnClickListener { wyslijZPola() }
        dol.addView(wyslij)
        korzen.addView(dol)

        // tło: wideo za całym czatem, lekko przyciemnione, żeby tekst był czytelny
        korzen.setBackgroundColor(Color.TRANSPARENT)
        val tlo = TloWideo(this)
        tloWideo = tlo
        val scianka = android.widget.FrameLayout(this)
        scianka.setBackgroundColor(Color.parseColor("#121418"))
        scianka.addView(tlo, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val przyciemnienie = View(this)
        przyciemnienie.setBackgroundColor(Color.parseColor("#66000000"))
        scianka.addView(przyciemnienie, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        scianka.addView(korzen, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(scianka)
        odswiezPrzyciskCzytaj()
        LicznikDanych.planuj(this)
        nasluch = Nasluch(
            this,
            { komenda -> wyslij(komenda) },
            { runOnUiThread { odswiezNasluch() } },
            { runOnUiThread { dodajPodpis("Słucham."); mowKrotko("Słucham.") } },
            { runOnUiThread { dodajPodpis("Śpię."); mowKrotko("Śpię.") } }
        )
        odswiezNasluch()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
        }
        // do szukania telewizora w sieci Wi-Fi ("wyślij obraz na telewizor")
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.NEARBY_WIFI_DEVICES) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.NEARBY_WIFI_DEVICES), 43)
        }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("pl", "PL"))
                ttsGotowy = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { runOnUiThread { nasluch?.wznow() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { runOnUiThread { nasluch?.wznow() } }
                })
            }
        }

        if (Ustawienia.dostawcy(this).isEmpty()) {
            dodajBabelek(
                "Cześć! Żeby zacząć, dotknij ⚙ i wklej co najmniej jeden klucz API (Gemini, Groq lub OpenRouter). " +
                    "Klucze zostają tylko w tym telefonie.", false
            )
        } else {
            dodajBabelek("Cześć, tu Jimi. Napisz albo dotknij 🎤 i powiedz, o co chodzi.", false)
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

    /** Obraz w czacie (miniatura z Wikipedii); stuknięcie otwiera go w przeglądarce Jimiego z powiększaniem. */
    private fun dodajObraz(w: ObrazModul.Wynik) {
        val iv = android.widget.ImageView(this)
        iv.adjustViewBounds = true
        iv.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        val szer = (resources.displayMetrics.widthPixels * 0.85).toInt()
        val lp = LinearLayout.LayoutParams(szer, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6); lp.gravity = Gravity.START
        iv.setBackgroundColor(Color.parseColor("#2A2F38"))
        iv.minimumHeight = dp(120)
        lista.addView(iv, lp)
        dodajPodpis(w.opis.substringAfter("\n"))
        przewinNaDol()
        iv.setOnClickListener {
            startActivity(Intent(this, PrzegladarkaActivity::class.java).setData(android.net.Uri.parse(w.url)))
        }
        Thread {
            try {
                val c = java.net.URL(w.url).openConnection() as java.net.HttpURLConnection
                c.setRequestProperty("User-Agent", "Jimi/1.0 (asystent Artura Knez; Android)")
                val bm = android.graphics.BitmapFactory.decodeStream(c.inputStream)
                runOnUiThread { if (bm != null) { iv.setImageBitmap(bm); przewinNaDol() } }
            } catch (e: Exception) { runOnUiThread { dodajPodpis("Nie udało się pobrać obrazu.") } }
        }.start()
    }

    private val widokiWeb = ArrayList<android.webkit.WebView>()

    /** Film z YouTube w czacie: oficjalny odtwarzacz osadzony; podpis otwiera film w aplikacji YouTube. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun dodajFilm(f: YtModul.Film) {
        val wv = android.webkit.WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.mediaPlaybackRequiresUserGesture = true
        wv.setBackgroundColor(Color.BLACK)
        wv.webChromeClient = android.webkit.WebChromeClient()
        val szer = (resources.displayMetrics.widthPixels * 0.92).toInt()
        val lp = LinearLayout.LayoutParams(szer, szer * 9 / 16)
        lp.topMargin = dp(6); lp.gravity = Gravity.START
        lista.addView(wv, lp)
        widokiWeb.add(wv)
        val html = "<html><body style='margin:0;background:#000'><iframe width='100%' height='100%' style='border:0' " +
            "src='https://www.youtube.com/embed/${f.id}?playsinline=1&rel=0' allow='accelerometer; autoplay; encrypted-media; picture-in-picture' allowfullscreen></iframe></body></html>"
        wv.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null)
        val t = TextView(this)
        t.text = "▶ " + f.tytul + " (YouTube) · stuknij, by otworzyć w aplikacji"
        t.textSize = 13f; t.setTextColor(Color.parseColor("#8AB4F8")); t.setPadding(dp(6), dp(2), dp(6), 0)
        t.setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=" + f.id))) } catch (e: Exception) { } }
        lista.addView(t)
        przewinNaDol()
    }

    private fun wybierzMp3() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "audio/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try { startActivityForResult(i, 92) } catch (e: Exception) { Toast.makeText(this, "Brak wyboru plików", Toast.LENGTH_LONG).show() }
    }

    private fun nazwaPliku(u: android.net.Uri): String = try {
        contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null } ?: (u.lastPathSegment ?: "utwór")

    /** Prosty odtwarzacz w czacie: ⏮ ⏯ ⏭, tytuł i suwak. Gra także po wyjściu z aplikacji (usługa odtwarzania). */
    private fun dodajOdtwarzacz(uris: List<android.net.Uri>) {
        val app = applicationContext
        try { app.startService(Intent(app, PlayerService::class.java)) } catch (e: Exception) { }
        val p = Odtwarzacz.gracz(app)
        val pozycje = uris.map { it to nazwaPliku(it).removeSuffix(".mp3") }.sortedBy { it.second.lowercase() }
        p.setMediaItems(pozycje.map { (u, n) ->
            androidx.media3.common.MediaItem.Builder().setUri(u).setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(n).setArtist("Jimi").build()).build()
        })
        p.prepare(); p.playWhenReady = true
        val karta = LinearLayout(this); karta.orientation = LinearLayout.VERTICAL
        karta.setPadding(dp(14), dp(10), dp(14), dp(10))
        val tlo = GradientDrawable(); tlo.cornerRadius = dp(16).toFloat(); tlo.setColor(Color.parseColor("#2A2F38")); karta.background = tlo
        val tyt = TextView(this); tyt.setTextColor(Color.WHITE); tyt.textSize = 17f; tyt.text = "🎵 " + pozycje[0].second
        val suw = android.widget.SeekBar(this)
        val czas = TextView(this); czas.setTextColor(Color.parseColor("#B8C2CC")); czas.textSize = 13f
        val rzad = LinearLayout(this); rzad.orientation = LinearLayout.HORIZONTAL
        fun bt(t: String, k: () -> Unit): Button {
            val b = Button(this); b.text = t; b.textSize = 22f; b.setTextColor(Color.WHITE); b.isAllCaps = false
            val g = GradientDrawable(); g.setColor(Color.parseColor("#1F4E79")); g.cornerRadius = dp(12).toFloat(); b.background = g
            b.setOnClickListener { k() }
            rzad.addView(b, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(3), dp(4), dp(3), 0) }); return b
        }
        bt("⏮") { if (p.hasPreviousMediaItem() && p.currentPosition < 3000) p.seekToPreviousMediaItem() else p.seekTo(0) }
        val gra = bt("⏸") { if (p.isPlaying) p.pause() else p.play() }
        bt("⏭") { if (p.hasNextMediaItem()) p.seekToNextMediaItem() }
        karta.addView(tyt); karta.addView(suw); karta.addView(czas); karta.addView(rzad)
        val lp = LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.92).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6); lp.gravity = Gravity.START
        lista.addView(karta, lp); przewinNaDol()
        var przeciaga = false
        suw.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar, v: Int, u: Boolean) {}
            override fun onStartTrackingTouch(s: android.widget.SeekBar) { przeciaga = true }
            override fun onStopTrackingTouch(s: android.widget.SeekBar) { p.seekTo(s.progress * 1000L); przeciaga = false }
        })
        fun f(ms: Long) = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)
        val tyk = object : Runnable {
            override fun run() {
                if (!karta.isAttachedToWindow) return
                val ty = p.mediaMetadata.title?.toString()
                if (!ty.isNullOrEmpty()) tyt.text = "🎵 " + ty + "  (" + (p.currentMediaItemIndex + 1) + "/" + p.mediaItemCount + ")"
                gra.text = if (p.isPlaying) "⏸" else "▶"
                if (!przeciaga && p.duration > 0) { suw.max = (p.duration / 1000).toInt(); suw.progress = (p.currentPosition / 1000).toInt(); czas.text = f(p.currentPosition) + " / " + f(p.duration) }
                karta.postDelayed(this, 500)
            }
        }
        karta.post(tyk)
    }

    /** Przeglądarka katalogu w czacie: foldery wchodzą głębiej, pliki się otwierają, „⬆” wraca wyżej. Tylko odczyt. */
    private fun dodajPrzegladPobranych(start: java.io.File) {
        val korzen = PobraneModul.katalog()
        val karta = LinearLayout(this); karta.orientation = LinearLayout.VERTICAL
        karta.setPadding(dp(10), dp(8), dp(10), dp(8))
        val tlo = GradientDrawable(); tlo.cornerRadius = dp(16).toFloat(); tlo.setColor(Color.parseColor("#2A2F38")); karta.background = tlo
        val lp = LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.92).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6); lp.gravity = Gravity.START
        lista.addView(karta, lp)
        fun wiersz(t: String, kolor: String, k: () -> Unit) {
            val v = TextView(this); v.text = t; v.textSize = 17f; v.setTextColor(Color.parseColor(kolor)); v.setPadding(dp(8), dp(9), dp(8), dp(9))
            v.setOnClickListener { k() }; karta.addView(v)
        }
        fun pokaz(d: java.io.File) {
            karta.removeAllViews()
            val sciezka = "Pobrane" + d.path.removePrefix(korzen.path)
            val h = TextView(this); h.text = "📁 $sciezka"; h.textSize = 15f; h.setTextColor(Color.parseColor("#B8C2CC")); h.setPadding(dp(8), dp(4), dp(8), dp(6)); karta.addView(h)
            if (d.path != korzen.path && d.parentFile != null) wiersz("⬆  wyżej", "#8AB4F8") { pokaz(d.parentFile!!) }
            val wpisy = PobraneModul.lista(d)
            if (wpisy.isEmpty()) wiersz("(pusto)", "#8A8F98") { }
            for (w in wpisy.take(80)) {
                if (w.dir) wiersz("📁 " + w.plik.name + "  (" + w.liczba + " plików, " + PobraneModul.rozmiar(w.bajty) + ")", "#FFFFFF") { pokaz(w.plik) }
                else wiersz("📄 " + w.plik.name + "  (" + PobraneModul.rozmiar(w.bajty) + ")", "#E6E6E6") {
                    val roz = w.plik.extension.lowercase()
                    val tekst = PobraneModul.otworz(applicationContext, w.plik, true)
                    if (roz in setOf("txt", "md", "csv", "json", "log", "xml", "gpx", "html", "htm", "ini") || tekst.startsWith("Nie umiem")) dodajBabelek(tekst, false)
                }
            }
            if (wpisy.size > 80) wiersz("… i " + (wpisy.size - 80) + " więcej", "#8A8F98") { }
            przewinNaDol()
        }
        pokaz(start)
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
        wyslij(tekst)
    }

    @Volatile private var generacja = 0

    /** „Stop”: przerywa czytanie, trwające pytanie do AI, radio, TV i muzykę. */
    private fun stopWszystko() {
        generacja++
        tts?.stop()
        try { Odtwarzacz.stop() } catch (e: Exception) { }
        try {
            val a = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            if (a.isMusicActive) {
                a.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                a.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
            }
        } catch (e: Exception) { }
        if (zajety && historia.isNotEmpty() && historia.last().rola == "user") historia.removeAt(historia.size - 1)
        zajety = false
        nasluch?.wznow()
    }

    private fun wyslij(tekst: String) {
        if (tekst.isBlank()) return
        if (Nasluch.STOP.matches(Tekst.norm(tekst).trim().removePrefix("jimi "))) {
            dodajBabelek(tekst, true)
            dodajBabelek("Przerwano.", false)
            stopWszystko()
            return
        }
        if (zajety) {
            Toast.makeText(this, "Chwileczkę, jeszcze odpowiadam…", Toast.LENGTH_SHORT).show()
            return
        }
        tts?.stop()
        nasluch?.aktywnosc()
        dodajBabelek(tekst, true)
        if (!Ustawienia.notatkiDlaAi(this) && lokalnePolecenie(tekst)) return
        historia.add(Wiad("user", tekst))
        while (historia.size > 12) historia.removeAt(0)
        while (historia.isNotEmpty() && historia[0].rola != "user") historia.removeAt(0)

        nasluch?.sluchajStopu()
        val czekaj = dodajBabelek("…", false)
        zajety = true
        val dostawcy = Ustawienia.dostawcy(this)
        val kopia = ArrayList(historia)
        Ai.dodatek = if (Ustawienia.notatkiDlaAi(this)) Pamiec.kontekst(this) else ""

        val app = applicationContext
        val g = ++generacja
        Thread {
            try {
                // najpierw programy lokalne (radio, muzyka, TV, dowcipy, tłumacz, dane…), bez AI i bez limitów
                val lokalna = Moduly.sprobuj(app, tekst)
                if (lokalna != null) {
                    runOnUiThread {
                        if (g != generacja) { czekaj.text = "Przerwano."; return@runOnUiThread }
                        czekaj.text = lokalna
                        historia.add(Wiad("assistant", lokalna))
                        dodajPodpis("Wykonano w telefonie (bez AI)")
                        ObrazModul.oczekujacy?.let { ObrazModul.oczekujacy = null; dodajObraz(it) }
                        YtModul.oczekujacy?.let { YtModul.oczekujacy = null; dodajFilm(it) }
                        if (Mp3Modul.zadanie) { Mp3Modul.zadanie = false; wybierzMp3() }
                        PobraneModul.pokazWCzacie?.let { PobraneModul.pokazWCzacie = null; dodajPrzegladPobranych(it) }
                        if (!mow(lokalna)) nasluch?.wznow()
                        zajety = false
                    }
                    return@Thread
                }
                Ai.dodatek += try { WiedzaModul.kontekst(app, tekst) } catch (e: Exception) { "" }
                Ai.dodatek += Podrecznik.kontekst(app, tekst)
                Ai.dodatek += try { PobraneModul.kontekst(app, tekst) } catch (e: Exception) { "" }
                val o = Ai.zapytaj(dostawcy, kopia)
                val w = Akcje.wyodrebnij(o.tekst)
                val pokaz = if (w.tekst.isBlank() && w.akcje.isNotEmpty()) "Dobrze." else w.tekst
                runOnUiThread {
                    if (g != generacja) { czekaj.text = "Przerwano."; return@runOnUiThread }
                    czekaj.text = pokaz
                    historia.add(Wiad("assistant", pokaz))
                    var podpis = "Odpowiedział: " + o.dostawca
                    if (o.zrodla.isNotEmpty()) podpis += " · źródła: " + o.zrodla.joinToString(", ")
                    if (o.pominieto.isNotEmpty()) podpis += " (pominięto: " + o.pominieto.joinToString("; ") + ")"
                    dodajPodpis(podpis)
                    if (!mow(pokaz)) nasluch?.wznow()
                    zajety = false
                    for (a in w.akcje) wykonajAkcje(a)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (g != generacja) { czekaj.text = "Przerwano."; return@runOnUiThread }
                    czekaj.text = e.message ?: "Nie udało się uzyskać odpowiedzi."
                    if (historia.isNotEmpty() && historia.last().rola == "user") historia.removeAt(historia.size - 1)
                    zajety = false
                    nasluch?.wznow()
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

    /** Zwraca true, gdy zaczął czytać (wtedy nasłuch wznowi się po skończeniu czytania). */
    private fun mow(tekst: String): Boolean {
        if (ttsGotowy && Ustawienia.czytajNaglos(this)) {
            nasluch?.sluchajStopu()
            tts?.let { it.speak(Mowa.przygotuj(applicationContext, it, tekst), TextToSpeech.QUEUE_FLUSH, null, "jimi") }
            return true
        }
        return false
    }

    /** Krótkie potwierdzenie "Słucham." także przy wyciszonym czytaniu odpowiedzi nie jest czytane. */
    private fun mowKrotko(tekst: String) {
        if (!mow(tekst)) nasluch?.wznow()
    }

    /** Gdy notatki nie idą do AI: pokazuje je lokalnie na polecenie typu "pokaż notatki". */
    private fun lokalnePolecenie(tekst: String): Boolean {
        val odp = Pamiec.lokalnaOdpowiedz(this, tekst) ?: return false
        dodajBabelek(odp, false)
        dodajPodpis("Odpowiedź lokalna, nic nie poszło do AI.")
        if (!mow(odp)) nasluch?.wznow()
        return true
    }

    private fun przelaczNasluch() {
        if (Ustawienia.czuwanie(this)) {
            Ustawienia.ustawCzuwanie(this, false)
            nasluch?.stop()
            nasluch?.uspij()
            NasluchUsluga.stop(this)
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            odswiezNasluch()
            return
        }
        if (!Nasluch.dostepne(this)) {
            Toast.makeText(this, "Ten telefon nie ma rozpoznawania mowy.", Toast.LENGTH_LONG).show()
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val lista = if (android.os.Build.VERSION.SDK_INT >= 31)
                arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.BLUETOOTH_CONNECT)
            else arrayOf(android.Manifest.permission.RECORD_AUDIO)
            requestPermissions(lista, zadanieUprawnien)
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), zadanieUprawnien + 1)
        }
        Ustawienia.ustawCzuwanie(this, true)
        wlaczNasluch()
        dodajBabelek("Czuwam. Powiedz „Jimi”, a odpowiem. Po 3,5 minuty ciszy zasypiam.", false)
    }

    private fun wlaczNasluch() {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        nasluch?.start()
        odswiezNasluch()
    }

    private fun odswiezNasluch() {
        przyciskNasluch.text = when {
            !Ustawienia.czuwanie(this) -> "🔕"
            nasluch?.czuwa == true -> "👂"
            else -> "💤"
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == zadanieUprawnien) {
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Ustawienia.ustawCzuwanie(this, true)
                wlaczNasluch()
                dodajBabelek("Czuwam. Powiedz „Jimi”, a odpowiem. Po 3,5 minuty ciszy zasypiam.", false)
            } else {
                Toast.makeText(this, "Bez zgody na mikrofon nie usłyszę hasła.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private lateinit var panelBazy: LinearLayout
    private lateinit var tekstBazy: TextView
    private lateinit var pasekBazy: android.widget.ProgressBar
    private val tykBazy = object : Runnable {
        override fun run() {
            val teraz = System.currentTimeMillis()
            val z = Postep.lista().filter { teraz - it.start > 1500 }   // krótkie zadania nie migają
            panelBazy.removeAllViews()
            for (t in z) {
                val tx = TextView(this@MainActivity); tx.setTextColor(Color.WHITE); tx.textSize = 16f
                val sek = ((teraz - t.start) / 1000).toInt()
                tx.text = "⏳ " + t.tytul + (if (t.razem > 0) ": ${t.gotowe} z ${t.razem}" else "") + (if (t.opis.isNotEmpty()) "\n" + t.opis else "") + "  (${sek} s)"
                panelBazy.addView(tx)
                val pb = android.widget.ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal)
                if (t.razem > 0) { pb.isIndeterminate = false; pb.max = t.razem; pb.progress = t.gotowe } else pb.isIndeterminate = true
                panelBazy.addView(pb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)))
            }
            panelBazy.visibility = if (z.isEmpty()) View.GONE else View.VISIBLE
            panelBazy.postDelayed(this, 700)
        }
    }

    override fun onResume() {
        super.onResume()
        panelBazy.removeCallbacks(tykBazy); panelBazy.post(tykBazy)
        tloWideo?.wznow()
        NasluchUsluga.appWidoczna = true
        ZegarekMost.start(this)
        NasluchUsluga.stop(this)
        reczneMikrofon = false
        if (Ustawienia.czuwanie(this) &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            wlaczNasluch()
        } else {
            odswiezNasluch()
        }
    }

    override fun onPause() {
        panelBazy.removeCallbacks(tykBazy)
        tloWideo?.wstrzymaj()
        NasluchUsluga.appWidoczna = false
        nasluch?.stop()
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // po zgaszeniu ekranu lub wyjściu z aplikacji czuwanie przejmuje usługa w tle
        if (!reczneMikrofon && Ustawienia.czuwanie(this) &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            NasluchUsluga.start(this)
        }
        super.onPause()
    }

    private fun sluchaj() {
        tts?.stop()
        nasluch?.pauzuj()
        reczneMikrofon = true
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Słucham…")
        Mikrofon.uzyj(this, true)
        try {
            startActivityForResult(i, zadanieMowy)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Ten telefon nie ma rozpoznawania mowy.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 92 && resultCode == RESULT_OK && data != null) {
            val u = ArrayList<android.net.Uri>()
            data.clipData?.let { cd -> for (i in 0 until cd.itemCount) u.add(cd.getItemAt(i).uri) }
            if (u.isEmpty()) data.data?.let { u.add(it) }
            if (u.isNotEmpty()) dodajOdtwarzacz(u)
        }
        if (requestCode == zadanieMowy) Mikrofon.uzyj(this, false)
        if (requestCode == zadanieMowy && resultCode == RESULT_OK) {
            val wyniki = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val tekst = wyniki?.firstOrNull()
            if (!tekst.isNullOrBlank()) wyslij(tekst)
        }
    }

    override fun onDestroy() {
        for (w in widokiWeb) try { w.destroy() } catch (e: Exception) { }
        nasluch?.stop()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
