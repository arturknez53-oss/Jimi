package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Ekran OBD: połączenie z adapterem, dane na żywo, odczyt i kasowanie błędów (z potwierdzeniem). */
class ObdActivity : Activity() {

    private val glowny = Handler(Looper.getMainLooper())
    private lateinit var stan: TextView
    private lateinit var dane: TextView
    private lateinit var bledyTekst: TextView
    @Volatile private var odswiezaj = false
    private val zadanieBt = 61

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    private fun przycisk(kol: LinearLayout, tekst: String, akcja: () -> Unit) {
        val b = Button(this)
        b.text = tekst
        b.textSize = 20f
        b.isAllCaps = false
        b.setOnClickListener { akcja() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64))
        lp.topMargin = dp(8)
        kol.addView(b, lp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val przewijanie = ScrollView(this)
        przewijanie.setBackgroundColor(Color.parseColor("#121418"))
        przewijanie.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        przewijanie.addView(kol)

        val t = TextView(this)
        t.text = "🚗 OBD"
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        kol.addView(t)

        stan = TextView(this)
        stan.textSize = 18f
        stan.setTextColor(Color.parseColor("#4FC3F7"))
        stan.setPadding(0, dp(8), 0, dp(8))
        kol.addView(stan)

        przycisk(kol, "Wybierz adapter i połącz") { wybierz() }
        przycisk(kol, "Rozłącz") {
            odswiezaj = false
            Thread { Obd.rozlacz(); glowny.post { odswiezStan(); dane.text = "" } }.start()
        }

        dane = TextView(this)
        dane.textSize = 26f
        dane.setTextColor(Color.WHITE)
        dane.setPadding(0, dp(16), 0, dp(8))
        kol.addView(dane)

        przycisk(kol, "Odczytaj błędy") { odczytajBledy() }
        przycisk(kol, "Skasuj błędy…") { potwierdzKasowanie() }

        bledyTekst = TextView(this)
        bledyTekst.textSize = 20f
        bledyTekst.setTextColor(Color.WHITE)
        bledyTekst.setPadding(0, dp(12), 0, 0)
        bledyTekst.setTextIsSelectable(true)
        kol.addView(bledyTekst)

        setContentView(przewijanie)
        odswiezStan()
    }

    private fun odswiezStan() {
        stan.text = if (Obd.polaczony) "Połączono: " + Obd.nazwa else "Nie połączono"
    }

    private fun wybierz() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), zadanieBt)
            return
        }
        val lista = Obd.sparowane(this)
        if (lista.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Brak sparowanych urządzeń")
                .setMessage("Najpierw sparuj adapter OBD (ELM327) w ustawieniach Bluetooth telefonu (zwykle kod 1234 lub 0000).")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Który to adapter?")
            .setItems(lista.map { it.nazwa + "\n" + it.adres }.toTypedArray()) { _, i -> polacz(lista[i].adres) }
            .show()
    }

    private fun polacz(adres: String) {
        stan.text = "Łączę…"
        val app = applicationContext
        Thread {
            val blad = Obd.polacz(app, adres)
            glowny.post {
                if (blad != null) {
                    stan.text = blad
                } else {
                    odswiezStan()
                    zacznijOdswiezanie()
                }
            }
        }.start()
    }

    private fun zacznijOdswiezanie() {
        if (odswiezaj) return
        odswiezaj = true
        Thread {
            while (odswiezaj && Obd.polaczony) {
                val o = Obd.obroty()
                val p = Obd.predkosc()
                val ts = Obd.temperaturaSilnika()
                val ob = Obd.obciazenie()
                val nap = Obd.napiecie()
                val tekst = "Obroty: " + (o?.toString() ?: "–") + " /min\n" +
                    "Prędkość: " + (p?.toString() ?: "–") + " km/h\n" +
                    "Temp. silnika: " + (ts?.toString() ?: "–") + " °C\n" +
                    "Obciążenie: " + (ob?.toString() ?: "–") + " %\n" +
                    "Napięcie: " + (nap ?: "–") + " V"
                glowny.post { dane.text = tekst }
                try { Thread.sleep(700) } catch (e: InterruptedException) { break }
            }
            odswiezaj = false
            glowny.post { odswiezStan() }
        }.start()
    }

    private fun odczytajBledy() {
        bledyTekst.text = "Czytam…"
        val app = applicationContext
        Thread {
            val blad = Obd.zapewnij(app)
            val wynik = if (blad != null) blad else {
                val k = Obd.bledy()
                if (k.isEmpty()) "Brak zapisanych błędów." else "Kody błędów:\n" + k.joinToString("\n")
            }
            glowny.post { bledyTekst.text = wynik; odswiezStan() }
        }.start()
    }

    private fun potwierdzKasowanie() {
        AlertDialog.Builder(this)
            .setTitle("Skasować błędy?")
            .setMessage("Skasuje zapisane kody usterek i zgasi kontrolkę Check Engine. Zapamiętaj lub zapisz kody wcześniej. Tego nie da się cofnąć.")
            .setPositiveButton("Skasuj") { _, _ ->
                val app = applicationContext
                Thread {
                    val blad = Obd.zapewnij(app)
                    val wynik = blad ?: if (Obd.skasujBledy()) "Błędy skasowane." else "Samochód nie potwierdził kasowania."
                    glowny.post { bledyTekst.text = wynik }
                }.start()
            }
            .setNegativeButton("Anuluj", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == zadanieBt && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) wybierz()
    }

    override fun onResume() {
        super.onResume()
        odswiezStan()
        if (Obd.polaczony) zacznijOdswiezanie()
    }

    override fun onPause() {
        odswiezaj = false
        super.onPause()
    }
}
