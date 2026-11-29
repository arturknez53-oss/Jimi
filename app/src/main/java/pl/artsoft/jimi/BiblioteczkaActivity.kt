package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Biblioteczka: książki (darmowe lektury z Wolnych Lektur, własne pliki txt; czytnik i czytanie na głos)
 * oraz filmy z telefonu (odtwarzane w domyślnym odtwarzaczu).
 */
class BiblioteczkaActivity : Activity() {

    private class Ksiazka(val slug: String, val tytul: String, val autor: String)
    private class Film(val tytul: String, val rozmiar: Long, val uri: Uri)

    private val katalog = listOf(
        Ksiazka("w-80-dni-dookola-swiata", "W 80 dni dookoła świata", "Juliusz Verne"),
        Ksiazka("verne-tajemnicza-wyspa", "Tajemnicza wyspa", "Juliusz Verne"),
        Ksiazka("20-000-mil-podmorskiej-zeglugi", "20 000 mil podmorskiej żeglugi", "Juliusz Verne"),
        Ksiazka("verne-promien-zielony", "Promień zielony", "Juliusz Verne"),
        Ksiazka("miasto-plywajace", "Miasto pływające", "Juliusz Verne"),
        Ksiazka("wyspa-skarbow", "Wyspa skarbów", "Robert Louis Stevenson"),
        Ksiazka("stevenson-porwany-za-mlodu", "Porwany za młodu", "Robert Louis Stevenson"),
        Ksiazka("aleksander-dumas-trzej-muszkieterowie", "Trzej muszkieterowie", "Aleksander Dumas (ojciec)"),
        Ksiazka("hrabia-monte-christo", "Hrabia Monte Christo", "Aleksander Dumas (ojciec)"),
        Ksiazka("kapitanowie-zuchy", "Kapitanowie zuchy", "Rudyard Kipling"),
        Ksiazka("sabatini-sokol-morski", "Sokół morski", "Rafael Sabatini"),
        Ksiazka("salgari-czarny-korsarz", "Czarny Korsarz", "Emilio Salgari"),
        Ksiazka("robinson-crusoe", "Robinson Crusoe", "Daniel Defoe"),
        Ksiazka("przygody-tomka-sawyera", "Przygody Tomka Sawyera", "Mark Twain")
    )

    /** Książki dołączone do aplikacji (z półki na CM5): pierwszy akapit właściwego tekstu, żeby pominąć stronę tytułową. */
    private val wbudowane = mapOf(
        "w-80-dni-dookola-swiata" to 15, "20-000-mil-podmorskiej-zeglugi" to 883, "wyspa-skarbow" to 15,
        "robinson-crusoe" to 14, "przygody-tomka-sawyera" to 15
    )

    private val glowny = Handler(Looper.getMainLooper())
    private lateinit var korzen: LinearLayout
    private var karta = "ksiazki"
    private val wlasne = ArrayList<Ksiazka>()
    private var zaznaczona = -1
    private val filmy = ArrayList<Film>()
    private var zaznaczonyFilm = -1

    private var tts: TextToSpeech? = null
    private var ttsGotowy = false
    private var czytaj = false
    private var kawalki: List<String> = emptyList()
    private var kawalekPoz = 0
    private var idSesji = 0
    private var otwartaSlug = ""
    private var czytnikTxt: TextView? = null
    private var rozmiarCzcionki = 20f

    private val zadanieDodaj = 71
    private val zadanieFilmy = 72

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()
    private fun katalogKsiazek() = File(filesDir, "biblioteczka").apply { mkdirs() }
    private fun plik(slug: String) = File(katalogKsiazek(), "$slug.txt")
    private fun wszystkie(): List<Ksiazka> = katalog + wlasne

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wczytajWlasne()
        kopiujWbudowane()
        tts = TextToSpeech(this) { st ->
            ttsGotowy = st == TextToSpeech.SUCCESS
            if (ttsGotowy) {
                tts?.language = Locale("pl", "PL")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { glowny.post { poKawalku(utteranceId) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { glowny.post { poKawalku(utteranceId) } }
                })
            }
        }
        korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        setContentView(korzen)
        lista()
    }

    private fun kopiujWbudowane() {
        for (slug in wbudowane.keys) {
            val f = plik(slug)
            if (f.exists()) continue
            try {
                assets.open("ksiazki/$slug.txt").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            } catch (e: Exception) { }
        }
    }

    override fun onPause() {
        zatrzymajCzytanie()
        super.onPause()
    }

    override fun onDestroy() {
        zatrzymajCzytanie()
        tts?.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (otwartaSlug.isNotEmpty()) { zatrzymajCzytanie(); otwartaSlug = ""; lista() } else super.onBackPressed()
    }

    // ---------- pomocnicze UI ----------
    private fun kolor(b: View, k: String) {
        val g = GradientDrawable()
        g.cornerRadius = dp(10).toFloat()
        g.setColor(Color.parseColor(k))
        b.background = g
    }

    private fun przycisk(t: String, k: String = "#2C2F36", akcja: () -> Unit): Button {
        val b = Button(this)
        b.text = t
        b.textSize = 17f
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.minHeight = dp(54)
        b.minimumHeight = dp(54)
        kolor(b, k)
        b.setOnClickListener { akcja() }
        return b
    }

    private fun rzad(vararg b: Button): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        for (x in b) r.addView(x, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
        return r
    }

    private fun tekst(t: String, rozmiar: Float, k: String = "#FFFFFF"): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = rozmiar
        v.setTextColor(Color.parseColor(k))
        return v
    }

    // ---------- ekran listy ----------
    private fun lista() {
        korzen.removeAllViews()
        korzen.addView(przyciskWroc(this))
        val karty = LinearLayout(this)
        karty.orientation = LinearLayout.HORIZONTAL
        for ((id, n) in listOf("ksiazki" to "Książki", "filmy" to "Filmy")) {
            val v = tekst(n, 20f, if (karta == id) "#4FC3F7" else "#FFFFFF")
            v.setPadding(dp(20), dp(14), dp(20), dp(14))
            v.setBackgroundColor(Color.parseColor(if (karta == id) "#242A33" else "#121418"))
            v.setOnClickListener { karta = id; lista() }
            karty.addView(v)
        }
        korzen.addView(karty)
        if (karta == "ksiazki") ksiazki() else filmyEkran()
    }

    private fun ksiazki() {
        val naPolce = wszystkie().count { plik(it.slug).exists() }
        korzen.addView(tekst("Na półce: $naPolce. Darmowe lektury z Wolnych Lektur (domena publiczna).", 15f, "#C9CDD4").apply { setPadding(dp(12), dp(8), dp(12), dp(8)) })
        val ks = wszystkie()
        val lv = ListView(this)
        lv.divider = null
        lv.adapter = object : ArrayAdapter<Ksiazka>(this, 0, ks) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val k = getItem(position)!!
                val w = LinearLayout(this@BiblioteczkaActivity)
                w.orientation = LinearLayout.VERTICAL
                w.setPadding(dp(12), dp(10), dp(12), dp(10))
                w.setBackgroundColor(Color.parseColor(if (position == zaznaczona) "#1565C0" else if (position % 2 == 0) "#1C1F26" else "#252932"))
                w.addView(tekst(k.tytul, 19f, "#FFFFFF").apply { setTypeface(null, Typeface.BOLD) })
                val stan = if (plik(k.slug).exists()) "✓ na półce" else "do pobrania"
                w.addView(tekst(k.autor + "  •  " + stan, 15f, "#C9CDD4"))
                return w
            }
        }
        lv.setOnItemClickListener { _, _, poz, _ -> zaznaczona = poz; (lv.adapter as ArrayAdapter<*>).notifyDataSetChanged() }
        korzen.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        fun wybrana(): Ksiazka? = ks.getOrNull(zaznaczona).also { if (it == null) Toast.makeText(this, "Najpierw dotknij książkę na liście.", Toast.LENGTH_SHORT).show() }
        korzen.addView(rzad(
            przycisk("Pobierz zaznaczoną") { wybrana()?.let { pobierz(listOf(it)) } },
            przycisk("Pobierz wszystkie") { pobierz(ks.filter { !plik(it.slug).exists() }) }
        ))
        korzen.addView(rzad(
            przycisk("📖 Czytaj", "#1565C0") { wybrana()?.let { otworz(it, false) } },
            przycisk("▶ Czytaj na głos", "#2E7D32") { wybrana()?.let { otworz(it, true) } }
        ))
        korzen.addView(rzad(
            przycisk("Dodaj z pliku…") { dodajZPliku() },
            przycisk("Dodaj z linku WL…") { dodajZLinku() }
        ))
        korzen.addView(rzad(
            przycisk("Usuń z półki") { wybrana()?.let { usun(it) } },
            przycisk("Zamknij") { finish() }
        ))
    }

    // ---------- pobieranie i półka ----------
    private fun pobierz(lista: List<Ksiazka>) {
        if (lista.isEmpty()) { Toast.makeText(this, "Nic do pobrania.", Toast.LENGTH_SHORT).show(); return }
        val d = AlertDialog.Builder(this).setTitle("Pobieram…").setMessage("0 / ${lista.size}").setCancelable(false).show()
        Thread {
            var ok = 0
            var blad = ""
            for ((i, k) in lista.withIndex()) {
                try {
                    val c = URL("https://wolnelektury.pl/media/book/txt/${k.slug}.txt").openConnection() as HttpURLConnection
                    c.connectTimeout = 10000
                    c.readTimeout = 30000
                    val tresc = c.inputStream.use { it.readBytes() }
                    if (tresc.size < 500) throw Exception("pusty plik")
                    plik(k.slug).writeBytes(tresc)
                    ok++
                } catch (e: Exception) {
                    blad = "Nie udało się: " + k.tytul + " (" + (e.message ?: "błąd") + ")"
                }
                val n = i + 1
                glowny.post { d.setMessage("$n / ${lista.size}") }
            }
            glowny.post {
                d.dismiss()
                Toast.makeText(this, "Pobrano: $ok" + (if (blad.isNotEmpty()) "\n$blad" else ""), Toast.LENGTH_LONG).show()
                lista()
            }
        }.start()
    }

    private fun usun(k: Ksiazka) {
        AlertDialog.Builder(this).setTitle("Usunąć z półki?").setMessage(k.tytul)
            .setPositiveButton("Usuń") { _, _ ->
                plik(k.slug).delete()
                if (wlasne.any { it.slug == k.slug }) { wlasne.removeAll { it.slug == k.slug }; zapiszWlasne() }
                zaznaczona = -1
                lista()
            }.setNegativeButton("Anuluj", null).show()
    }

    private fun wczytajWlasne() {
        wlasne.clear()
        for (l in Ustawienia.pobierz(this, "bib_wlasne").split("\n")) {
            val p = l.split("|")
            if (p.size >= 3) wlasne.add(Ksiazka(p[0], p[1], p[2]))
        }
    }

    private fun zapiszWlasne() {
        Ustawienia.zapisz(this, "bib_wlasne", wlasne.joinToString("\n") { it.slug + "|" + it.tytul + "|" + it.autor })
    }

    private fun dodajZPliku() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "text/*"
        startActivityForResult(i, zadanieDodaj)
    }

    private fun dodajZLinku() {
        val pole = EditText(this)
        pole.hint = "https://wolnelektury.pl/katalog/lektura/…"
        AlertDialog.Builder(this).setTitle("Dodaj z linku Wolnych Lektur").setView(pole)
            .setPositiveButton("Dodaj") { _, _ ->
                val m = Regex("wolnelektury\\.pl/katalog/lektura/([a-z0-9\\-]+)").find(pole.text.toString())
                if (m == null) { Toast.makeText(this, "To nie jest link do lektury na wolnelektury.pl.", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                val slug = m.groupValues[1]
                val k = Ksiazka(slug, slug.replace('-', ' ').replaceFirstChar { it.uppercase() }, "Wolne Lektury")
                if (wszystkie().none { it.slug == slug }) { wlasne.add(k); zapiszWlasne() }
                pobierz(listOf(wszystkie().first { it.slug == slug }))
            }.setNegativeButton("Anuluj", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == zadanieDodaj && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            try {
                var nazwa = "Książka"
                contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && i >= 0) nazwa = c.getString(i).substringBeforeLast(".")
                }
                val slug = "wlasna-" + System.currentTimeMillis()
                contentResolver.openInputStream(uri)?.use { ins -> plik(slug).outputStream().use { ins.copyTo(it) } }
                wlasne.add(Ksiazka(slug, nazwa, "z pliku"))
                zapiszWlasne()
                lista()
            } catch (e: Exception) {
                Toast.makeText(this, "Nie udało się dodać pliku.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- czytnik i czytanie na głos ----------
    private fun otworz(k: Ksiazka, odrazuNaGlos: Boolean) {
        val f = plik(k.slug)
        if (!f.exists()) { Toast.makeText(this, "Najpierw pobierz tę książkę.", Toast.LENGTH_SHORT).show(); return }
        otwartaSlug = k.slug
        val tresc = f.readText(Charsets.UTF_8)
        korzen.removeAllViews()
        korzen.addView(tekst(k.tytul, 20f, "#4FC3F7").apply { setTypeface(null, Typeface.BOLD); setPadding(dp(12), dp(10), dp(12), dp(6)) })
        val sk = ScrollView(this)
        val t = tekst(tresc, rozmiarCzcionki, "#E8EAED")
        t.setPadding(dp(14), dp(8), dp(14), dp(24))
        t.setLineSpacing(0f, 1.2f)
        czytnikTxt = t
        sk.addView(t)
        korzen.addView(sk, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val glosBtn = przycisk("▶ Czytaj na głos", "#2E7D32") {}
        glosBtn.setOnClickListener {
            if (czytaj) { zatrzymajCzytanie(); glosBtn.text = "▶ Czytaj na głos" }
            else { startCzytania(tresc, k.slug); glosBtn.text = "⏸ Zatrzymaj" }
        }
        korzen.addView(rzad(
            przycisk("A−") { rozmiarCzcionki = maxOf(14f, rozmiarCzcionki - 2); t.textSize = rozmiarCzcionki },
            przycisk("A+") { rozmiarCzcionki = minOf(40f, rozmiarCzcionki + 2); t.textSize = rozmiarCzcionki },
            przycisk("← Lista") { zatrzymajCzytanie(); otwartaSlug = ""; lista() }
        ))
        korzen.addView(rzad(glosBtn))
        if (odrazuNaGlos) glosBtn.performClick()
    }

    private fun startCzytania(tresc: String, slug: String) {
        if (!ttsGotowy) { Toast.makeText(this, "Mowa niegotowa.", Toast.LENGTH_SHORT).show(); return }
        val akapity = tresc.split(Regex("\n\\s*\n")).map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        val ch = ArrayList<String>()
        val poczatkiAkapitow = ArrayList<Int>()
        for (a in akapity) {
            poczatkiAkapitow.add(ch.size)
            var reszta = a
            while (reszta.length > 1500) {
                var ciecie = reszta.lastIndexOf(". ", 1500)
                if (ciecie < 200) ciecie = reszta.lastIndexOf(' ', 1500)
                if (ciecie < 1) ciecie = 1500
                ch.add(reszta.substring(0, ciecie + 1).trim())
                reszta = reszta.substring(ciecie + 1).trim()
            }
            if (reszta.isNotEmpty()) ch.add(reszta)
        }
        kawalki = ch
        val zapisana = Ustawienia.pobierz(this, "bib_poz_$slug").toIntOrNull()
        val start = zapisana ?: (wbudowane[slug]?.let { poczatkiAkapitow.getOrNull(it) } ?: 0)
        kawalekPoz = start.coerceIn(0, maxOf(0, ch.size - 1))
        czytaj = true
        idSesji++
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        mow()
    }

    private fun mow() {
        if (!czytaj || kawalekPoz >= kawalki.size) {
            zatrzymajCzytanie()
            return
        }
        tts?.setSpeechRate(0.95f)
        tts?.speak(kawalki[kawalekPoz], TextToSpeech.QUEUE_FLUSH, null, "b${idSesji}_$kawalekPoz")
    }

    private fun poKawalku(id: String?) {
        if (!czytaj || id == null || !id.startsWith("b${idSesji}_")) return
        kawalekPoz++
        if (otwartaSlug.isNotEmpty() && kawalekPoz % 5 == 0) Ustawienia.zapisz(this, "bib_poz_$otwartaSlug", kawalekPoz.toString())
        mow()
    }

    private fun zatrzymajCzytanie() {
        if (czytaj && otwartaSlug.isNotEmpty()) Ustawienia.zapisz(this, "bib_poz_$otwartaSlug", kawalekPoz.toString())
        czytaj = false
        idSesji++
        tts?.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // ---------- filmy ----------
    private fun filmyEkran() {
        val pot = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (checkSelfPermission(pot) != PackageManager.PERMISSION_GRANTED) {
            korzen.addView(tekst("Żeby pokazać filmy z telefonu, potrzebny jest dostęp do wideo.", 18f, "#C9CDD4").apply { setPadding(dp(12), dp(16), dp(12), dp(8)) })
            korzen.addView(rzad(przycisk("Zezwól na dostęp", "#1565C0") { requestPermissions(arrayOf(pot), zadanieFilmy) }))
            return
        }
        wczytajFilmy()
        korzen.addView(tekst("Filmy z telefonu: ${filmy.size}. Dwukrotne dotknięcie odtwarza w odtwarzaczu telefonu.", 15f, "#C9CDD4").apply { setPadding(dp(12), dp(8), dp(12), dp(8)) })
        val lv = ListView(this)
        lv.divider = null
        lv.adapter = object : ArrayAdapter<Film>(this, 0, filmy) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val f = getItem(position)!!
                val w = LinearLayout(this@BiblioteczkaActivity)
                w.orientation = LinearLayout.VERTICAL
                w.setPadding(dp(12), dp(10), dp(12), dp(10))
                w.setBackgroundColor(Color.parseColor(if (position == zaznaczonyFilm) "#1565C0" else if (position % 2 == 0) "#1C1F26" else "#252932"))
                w.addView(tekst(f.tytul, 18f).apply { maxLines = 2 })
                w.addView(tekst(rozmiar(f.rozmiar), 14f, "#C9CDD4"))
                return w
            }
        }
        lv.setOnItemClickListener { _, _, poz, _ ->
            if (zaznaczonyFilm == poz) odtworz(filmy[poz]) else { zaznaczonyFilm = poz; (lv.adapter as ArrayAdapter<*>).notifyDataSetChanged() }
        }
        korzen.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        korzen.addView(rzad(
            przycisk("▶ Odtwórz", "#2E7D32") { filmy.getOrNull(zaznaczonyFilm)?.let { odtworz(it) } ?: Toast.makeText(this, "Najpierw dotknij film.", Toast.LENGTH_SHORT).show() },
            przycisk("Odśwież") { lista() }
        ))
        korzen.addView(rzad(przycisk("Zamknij") { finish() }))
    }

    private fun rozmiar(b: Long): String = if (b >= 1_000_000_000L) String.format(Locale("pl", "PL"), "%.1f GB", b / 1e9) else (b / 1_000_000L).toString() + " MB"

    private fun wczytajFilmy() {
        filmy.clear()
        val kol = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.SIZE)
        try {
            contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, kol, null, null, MediaStore.Video.Media.DISPLAY_NAME + " ASC")?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    filmy.add(Film(c.getString(1).substringBeforeLast("."), c.getLong(2), ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)))
                }
            }
        } catch (e: Exception) { }
    }

    private fun odtworz(f: Film) {
        try {
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(f.uri, "video/*")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "Brak odtwarzacza wideo.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == zadanieFilmy) lista()
    }
}
