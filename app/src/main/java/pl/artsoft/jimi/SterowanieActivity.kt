package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/**
 * Dotykowy panel sterowania telefonem: te same czynności co polecenia głosowe, jako duże kafelki i suwaki.
 * Każdy kafelek wykonuje polecenie przez [Moduly.sprobuj], więc działają te same grupy i zgody. © Artur Knez
 */
class SterowanieActivity : Activity() {

    private class Kafel(val ikona: String, val napis: String, val polecenie: String)
    private class Sekcja(val tytul: String, val kafle: List<Kafel>)

    private val SEKCJE = listOf(
        Sekcja("Przełączniki", listOf(
            Kafel("📶", "Wi-Fi", "przełącz wifi"), Kafel("🔵", "Bluetooth", "przełącz bluetooth"),
            Kafel("✈", "Tryb samolotowy", "przełącz tryb samolotowy"), Kafel("📡", "Dane mobilne", "przełącz dane mobilne"),
            Kafel("📍", "Lokalizacja", "przełącz lokalizację"), Kafel("🔕", "Nie przeszkadzać", "przełącz nie przeszkadzać"),
            Kafel("📲", "Hotspot", "przełącz hotspot"), Kafel("🔋", "Oszczędzanie energii", "przełącz oszczędzanie energii"),
            Kafel("🌙", "Tryb ciemny", "przełącz tryb ciemny"), Kafel("🔦", "Latarka", "włącz latarkę"),
            Kafel("🔦", "Wyłącz latarkę", "wyłącz latarkę"), Kafel("🔄", "Autoobrót wł.", "włącz autoobrót")
        )),
        Sekcja("Dźwięk i ekran", listOf(
            Kafel("📳", "Wibracje", "tryb wibracji"), Kafel("🤫", "Tryb cichy", "tryb cichy"),
            Kafel("🔔", "Z dźwiękiem", "włącz tryb normalny"), Kafel("🔊", "Maksymalna głośność", "głośność na maksa"),
            Kafel("☀", "Jaśniej", "jaśniej"), Kafel("🌘", "Ciemniej", "ciemniej"),
            Kafel("🅰", "Jasność auto", "automatyczna jasność"), Kafel("🔄", "Autoobrót wył.", "wyłącz autoobrót")
        )),
        Sekcja("Przyciski systemu", listOf(
            Kafel("◀", "Wstecz", "wróć"), Kafel("🏠", "Ekran główny", "ekran główny"),
            Kafel("▦", "Ostatnie aplikacje", "ostatnie aplikacje"), Kafel("🔔", "Panel powiadomień", "pokaż powiadomienia"),
            Kafel("⚡", "Szybkie ustawienia", "szybkie ustawienia"), Kafel("📸", "Zrzut ekranu", "zrzut ekranu"),
            Kafel("🔒", "Zablokuj ekran", "zablokuj ekran"), Kafel("⏻", "Menu zasilania", "menu zasilania")
        )),
        Sekcja("Powiadomienia i połączenia", listOf(
            Kafel("🗣", "Przeczytaj powiadomienia", "przeczytaj powiadomienia"), Kafel("🧹", "Wyczyść powiadomienia", "wyczyść powiadomienia"),
            Kafel("📞", "Odbierz", "odbierz"), Kafel("📵", "Rozłącz", "rozłącz"),
            Kafel("👥", "Kontakty", "pokaż kontakty"), Kafel("🕘", "Historia połączeń", "pokaż historię połączeń")
        )),
        Sekcja("Aparat i media", listOf(
            Kafel("📷", "Zdjęcie", "zrób zdjęcie"), Kafel("🤳", "Selfie", "zrób selfie"),
            Kafel("🎥", "Film", "nagraj film"), Kafel("🎙", "Dyktafon", "nagraj dźwięk"),
            Kafel("🖼", "Galeria", "otwórz galerię")
        )),
        Sekcja("Aplikacje i zegar", listOf(
            Kafel("🧮", "Kalkulator", "otwórz kalkulator"), Kafel("🗺", "Mapy", "otwórz mapy"),
            Kafel("🌐", "Przeglądarka", "otwórz przeglądarkę"), Kafel("✉", "Poczta", "otwórz pocztę"),
            Kafel("💬", "SMS", "otwórz sms"), Kafel("🛒", "Sklep Play", "otwórz sklep play"),
            Kafel("⏰", "Budziki", "pokaż budziki"), Kafel("⏱", "Minutnik 5 min", "minutnik na 5 minut"),
            Kafel("⏱", "Minutnik 10 min", "minutnik na 10 minut"), Kafel("⏱", "Minutnik 30 min", "minutnik na 30 minut"),
            Kafel("🧠", "Zwolnij pamięć", "zwolnij pamięć"), Kafel("📝", "Nowy e-mail", "napisz e-mail")
        )),
        Sekcja("Informacje", listOf(
            Kafel("🔋", "Bateria", "ile mam baterii"), Kafel("💾", "Wolne miejsce", "ile mam miejsca"),
            Kafel("🧩", "Pamięć RAM", "ile mam ram"), Kafel("🌐", "Czy jest internet", "czy mam internet"),
            Kafel("📱", "Jaki to telefon", "jaki mam telefon"), Kafel("🌡", "Temperatura baterii", "jaka temperatura baterii"),
            Kafel("📊", "Zużycie danych", "ile mam danych")
        )),
        Sekcja("Ustawienia systemu", listOf(
            Kafel("⚙", "Ustawienia", "otwórz ustawienia"), Kafel("📶", "Wi-Fi", "otwórz ustawienia wifi"),
            Kafel("🔵", "Bluetooth", "otwórz ustawienia bluetooth"), Kafel("📡", "Sieć komórkowa", "otwórz ustawienia dane mobilne"),
            Kafel("🔊", "Dźwięk", "otwórz ustawienia dźwięku"), Kafel("📺", "Ekran", "otwórz ustawienia ekranu"),
            Kafel("🔋", "Bateria", "otwórz ustawienia baterii"), Kafel("💽", "Pamięć", "otwórz ustawienia pamięci"),
            Kafel("📦", "Aplikacje", "otwórz ustawienia aplikacji"), Kafel("📍", "Lokalizacja", "otwórz ustawienia lokalizacji"),
            Kafel("♿", "Dostępność", "otwórz ustawienia dostępności"), Kafel("🕒", "Data i godzina", "otwórz ustawienia data i godzina"),
            Kafel("🌍", "Język", "otwórz ustawienia języka"), Kafel("🔐", "Bezpieczeństwo", "otwórz ustawienia bezpieczeństwa"),
            Kafel("ℹ", "O telefonie", "otwórz informacje o telefonie"), Kafel("🛠", "Opcje programisty", "otwórz ustawienia opcji programisty"),
            Kafel("🎛", "Ustawienia Jimiego", "otwórz ustawienia jimiego")
        ))
    )

    private val TLO = Color.parseColor("#121418")
    private val KAFEL = Color.parseColor("#1E2330")
    private val AKCENT = Color.parseColor("#4FC3F7")
    private lateinit var wynik: TextView

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private fun tlo(k: Int): GradientDrawable = GradientDrawable().apply { setColor(k); cornerRadius = dp(14).toFloat() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sv = ScrollView(this)
        sv.setBackgroundColor(TLO)
        sv.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(14), dp(10), dp(14), dp(24))
        sv.addView(kol)
        kol.addView(przyciskWroc(this))

        val t = TextView(this)
        t.text = "🎛  Sterowanie telefonem"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(8), 0, dp(6))
        kol.addView(t)

        wynik = TextView(this)
        wynik.text = "Dotknij kafelka. Te same czynności wykonasz głosem."
        wynik.textSize = 16f
        wynik.setTextColor(Color.parseColor("#B0B5BD"))
        wynik.setPadding(dp(14), dp(12), dp(14), dp(12))
        wynik.background = tlo(KAFEL)
        kol.addView(wynik, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        naglowek(kol, "Suwaki")
        suwakDzwieku(kol, "🔊  Głośność multimediów", AudioManager.STREAM_MUSIC)
        suwakDzwieku(kol, "🔔  Głośność dzwonka", AudioManager.STREAM_RING)
        suwakDzwieku(kol, "⏰  Głośność alarmu", AudioManager.STREAM_ALARM)
        suwakJasnosci(kol)

        for (s in SEKCJE) {
            naglowek(kol, s.tytul)
            var wiersz: LinearLayout? = null
            for ((i, k) in s.kafle.withIndex()) {
                if (i % 2 == 0) {
                    wiersz = LinearLayout(this)
                    wiersz.orientation = LinearLayout.HORIZONTAL
                    wiersz.isBaselineAligned = false
                    val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    lp.topMargin = dp(8)
                    kol.addView(wiersz, lp)
                }
                wiersz!!.addView(kafelek(k), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i % 2 == 0) rightMargin = dp(4) else leftMargin = dp(4)
                })
                if (i == s.kafle.size - 1 && i % 2 == 0) {
                    wiersz.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = dp(4) })
                }
            }
        }
        val pr = TextView(this)
        pr.text = Wersja.PRAWA
        pr.textSize = 13f
        pr.setTextColor(Color.parseColor("#7A7F88"))
        pr.setPadding(0, dp(16), 0, 0)
        kol.addView(pr)
        setContentView(sv)
    }

    private fun naglowek(kol: LinearLayout, tekst: String) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 20f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(AKCENT)
        t.setPadding(0, dp(18), 0, dp(2))
        kol.addView(t)
    }

    private fun kafelek(k: Kafel): LinearLayout {
        val w = LinearLayout(this)
        w.orientation = LinearLayout.VERTICAL
        w.gravity = Gravity.CENTER
        w.setPadding(dp(8), dp(14), dp(8), dp(14))
        w.background = tlo(KAFEL)
        w.minimumHeight = dp(88)
        val i = TextView(this)
        i.text = k.ikona
        i.textSize = 28f
        i.gravity = Gravity.CENTER
        w.addView(i)
        val n = TextView(this)
        n.text = k.napis
        n.textSize = 15f
        n.setTypeface(null, Typeface.BOLD)
        n.setTextColor(Color.WHITE)
        n.gravity = Gravity.CENTER
        w.addView(n)
        w.setOnClickListener { uruchom(k) }
        return w
    }

    private fun uruchom(k: Kafel) {
        wynik.text = k.ikona + "  " + k.napis + "…"
        val app = applicationContext
        Thread {
            val w = try {
                Moduly.sprobuj(app, k.polecenie)
            } catch (e: Exception) {
                "Błąd: " + (e.message ?: "nieznany")
            }
            runOnUiThread { wynik.text = k.ikona + "  " + (w ?: "Tego nie umiem wykonać lokalnie.") }
        }.start()
    }

    private fun suwakDzwieku(kol: LinearLayout, tytul: String, strumien: Int) {
        val a = getSystemService(AUDIO_SERVICE) as AudioManager
        val max = a.getStreamMaxVolume(strumien)
        val t = TextView(this)
        t.text = tytul
        t.textSize = 16f
        t.setTextColor(Color.WHITE)
        t.setPadding(dp(4), dp(10), 0, 0)
        kol.addView(t)
        val sb = SeekBar(this)
        sb.max = max
        sb.progress = a.getStreamVolume(strumien)
        sb.setPadding(dp(8), dp(10), dp(8), dp(10))
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, z: Boolean) {
                if (!z) return
                try {
                    a.setStreamVolume(strumien, p, 0)
                } catch (e: SecurityException) {
                    wynik.text = "Android blokuje zmianę (tryb Nie przeszkadzać)."
                }
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        kol.addView(sb)
    }

    private fun suwakJasnosci(kol: LinearLayout) {
        val t = TextView(this)
        t.text = "💡  Jasność ekranu"
        t.textSize = 16f
        t.setTextColor(Color.WHITE)
        t.setPadding(dp(4), dp(10), 0, 0)
        kol.addView(t)
        val sb = SeekBar(this)
        sb.max = 100
        sb.progress = try {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255
        } catch (e: Exception) {
            50
        }
        sb.setPadding(dp(8), dp(10), dp(8), dp(10))
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, z: Boolean) {}
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                val v = s?.progress ?: return
                val app = applicationContext
                Thread {
                    val w = try {
                        Moduly.sprobuj(app, "jasność na $v procent")
                    } catch (e: Exception) {
                        "Błąd: " + e.message
                    }
                    runOnUiThread { wynik.text = "💡  " + (w ?: "") }
                }.start()
            }
        })
        kol.addView(sb)
    }
}
