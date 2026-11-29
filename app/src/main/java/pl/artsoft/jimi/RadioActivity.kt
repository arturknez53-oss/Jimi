package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

class RadioActivity : Activity() {

    private lateinit var teraz: TextView
    private lateinit var wynik: TextView
    private lateinit var lista: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private var stacje: List<Stacja> = emptyList()
    private val sluchacz: () -> Unit = { odswiez() }

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val korzen = LinearLayout(this)
        korzen.orientation = LinearLayout.VERTICAL
        korzen.setBackgroundColor(Color.parseColor("#121418"))
        korzen.fitsSystemWindows = true
        korzen.setPadding(dp(12), dp(8), dp(12), dp(8))

        korzen.addView(przyciskWroc(this))
        val tytul = TextView(this)
        tytul.text = "📻 Radio"
        tytul.textSize = 26f
        tytul.setTypeface(null, Typeface.BOLD)
        tytul.setTextColor(Color.WHITE)
        korzen.addView(tytul)

        teraz = TextView(this)
        teraz.textSize = 20f
        teraz.setTextColor(Color.parseColor("#4FC3F7"))
        teraz.setPadding(0, dp(8), 0, dp(8))
        korzen.addView(teraz)

        val stop = Button(this)
        stop.text = "⏹ Stop"
        stop.textSize = 18f
        stop.setOnClickListener { Odtwarzacz.stop() }
        korzen.addView(stop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, ArrayList<String>()) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.textSize = 20f
                v.setTextColor(Color.WHITE)
                v.setPadding(dp(10), dp(14), dp(10), dp(14))
                return v
            }
        }
        lista = ListView(this)
        lista.adapter = adapter
        lista.setOnItemClickListener { _, _, pozycja, _ ->
            if (pozycja in stacje.indices) RadioModul.graj(this, stacje[pozycja])
        }
        lista.setOnItemLongClickListener { _, _, pozycja, _ ->
            if (pozycja in stacje.indices && stacje[pozycja].wlasna) {
                val s = stacje[pozycja]
                AlertDialog.Builder(this)
                    .setTitle("Usunąć stację?")
                    .setMessage(s.nazwa)
                    .setPositiveButton("Usuń") { _, _ ->
                        Stacje.usun(this, s)
                        odswiezListe()
                    }
                    .setNegativeButton("Nie", null)
                    .show()
            }
            true
        }
        korzen.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val adres = EditText(this)
        adres.hint = "Adres strumienia (http://…)"
        adres.setHintTextColor(Color.parseColor("#8A8F98"))
        adres.setTextColor(Color.WHITE)
        adres.textSize = 16f
        adres.setSingleLine(true)
        adres.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        korzen.addView(adres)

        val nazwa = EditText(this)
        nazwa.hint = "Nazwa stacji (może być pusta)"
        nazwa.setHintTextColor(Color.parseColor("#8A8F98"))
        nazwa.setTextColor(Color.WHITE)
        nazwa.textSize = 16f
        nazwa.setSingleLine(true)
        korzen.addView(nazwa)

        wynik = TextView(this)
        wynik.textSize = 14f
        wynik.setTextColor(Color.parseColor("#B0B5BD"))
        wynik.text = "Dodaj własną stację: wklej adres, a Jimi ją przetestuje."
        korzen.addView(wynik)

        val dodaj = Button(this)
        dodaj.text = "Testuj i dodaj"
        dodaj.textSize = 18f
        dodaj.setOnClickListener {
            val a = adres.text.toString().trim()
            val n = nazwa.text.toString().trim()
            if (a.isEmpty()) {
                wynik.text = "Wpisz adres strumienia."
                return@setOnClickListener
            }
            wynik.text = "Testuję…"
            Thread {
                val w = Stacje.testuj(a)
                runOnUiThread {
                    if (w.ok) {
                        val nazwaStacji = n.ifBlank { w.nazwa.ifBlank { "Moja stacja" } }
                        Stacje.dodaj(this, nazwaStacji, w.url, "PL")
                        wynik.text = "Dodano „" + nazwaStacji + "”: " + w.opis
                        adres.setText("")
                        nazwa.setText("")
                        odswiezListe()
                    } else {
                        wynik.text = "Test nieudany: " + w.opis
                    }
                }
            }.start()
        }
        korzen.addView(dodaj, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(korzen)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        odswiezListe()
    }

    override fun onStart() {
        super.onStart()
        Odtwarzacz.dodajSluchacza(sluchacz)
        odswiez()
    }

    override fun onStop() {
        Odtwarzacz.usunSluchacza(sluchacz)
        super.onStop()
    }

    private fun odswiezListe() {
        stacje = Stacje.lista(this)
        odswiez()
    }

    private fun odswiez() {
        teraz.text = when (Odtwarzacz.stan) {
            "gra" -> "▶ " + Odtwarzacz.stacja + (if (Odtwarzacz.teraz.isNotBlank()) "\n" + Odtwarzacz.teraz else "")
            "laduje" -> "Łączę z: " + Odtwarzacz.stacja + "…"
            "blad" -> "Błąd: " + Odtwarzacz.blad
            else -> "Radio wyłączone"
        }
        adapter.clear()
        for (s in stacje) {
            val flaga = if (s.kraj == "NL") "🇳🇱 " else "🇵🇱 "
            val gra = if (Odtwarzacz.stan != "stop" && s.nazwa == Odtwarzacz.stacja) "▶ " else ""
            adapter.add(gra + flaga + s.nazwa)
        }
        adapter.notifyDataSetChanged()
    }
}
