package pl.artsoft.jimi

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class UstawieniaActivity : Activity() {

    private class Pole(val nazwa: String, val pole: EditText)

    private val pola = ArrayList<Pole>()

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val przewijanie = ScrollView(this)
        przewijanie.setBackgroundColor(Color.parseColor("#121418"))
        przewijanie.fitsSystemWindows = true
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        przewijanie.addView(kol)

        naglowek(kol, "Ustawienia Jimiego", 24f)
        opis(
            kol,
            "Klucze API zapisują się tylko w tym telefonie (prywatna pamięć aplikacji). " +
                "Jimi pyta dostawców w kolejności: Claude, Groq, Gemini, OpenRouter, Mistral. " +
                "Dostawca bez klucza jest pomijany, a gdy jednemu skończy się limit, Jimi przechodzi do następnego."
        )

        sekcja(kol, "Claude (płatny, opcjonalny)", "klucz_claude", "model_claude", Ustawienia.MODEL_CLAUDE)
        sekcja(kol, "Groq", "klucz_groq", "model_groq", Ustawienia.MODEL_GROQ)
        sekcja(kol, "Gemini (Google AI Studio)", "klucz_gemini", "model_gemini", Ustawienia.MODEL_GEMINI)
        sekcja(kol, "OpenRouter", "klucz_openrouter", "model_openrouter", Ustawienia.MODEL_OPENROUTER)
        sekcja(kol, "Mistral", "klucz_mistral", "model_mistral", Ustawienia.MODEL_MISTRAL)

        opis(
            kol,
            "Nazwy modeli możesz zmienić, gdy dostawca je zmieni. Puste pole oznacza model domyślny. " +
                "Nie wysyłaj do darmowych dostawców haseł ani danych wrażliwych."
        )

        naglowek(kol, "Prywatność notatek", 18f)
        val notatkiAi = CheckBox(this)
        notatkiAi.text = "Wysyłaj notatki i przypomnienia do AI (pozwala pytać: co zapamiętałeś?)"
        notatkiAi.setTextColor(Color.WHITE)
        notatkiAi.textSize = 15f
        notatkiAi.isChecked = Ustawienia.notatkiDlaAi(this)
        kol.addView(notatkiAi)
        opis(
            kol,
            "Po wyłączeniu notatki zostają tylko w telefonie i nie są dołączane do pytań. " +
                "Zobaczysz je po poleceniu „pokaż notatki”, które Jimi wykona lokalnie. " +
                "Treść notatki trafia do AI tylko raz, gdy każesz ją zapamiętać."
        )

        naglowek(kol, "Mikrofon", 18f)
        val mikBt = CheckBox(this)
        mikBt.text = "Słuchaj przez mikrofon słuchawek Bluetooth, gdy są podłączone"
        mikBt.setTextColor(Color.WHITE)
        mikBt.textSize = 15f
        mikBt.isChecked = Ustawienia.mikrofonSluchawek(this)
        kol.addView(mikBt)
        opis(kol, "Po wyłączeniu Jimi słucha mikrofonem telefonu. W czasie słuchania słuchawki grają jakością rozmowy telefonicznej.")

        naglowek(kol, "Czuwanie przy wyłączonym ekranie", 18f)
        opis(
            kol,
            "Żeby Jimi słyszał hasło „Jimi”, gdy ekran jest wyłączony lub używasz innej aplikacji, " +
                "włącz czuwanie (👂 na górze ekranu) i nadaj dwa uprawnienia poniżej. " +
                "Bez nich system Samsunga może wyłączyć nasłuch w tle."
        )
        val nakladka = Button(this)
        nakladka.text = "Zezwól na wyświetlanie nad innymi aplikacjami"
        nakladka.setOnClickListener {
            startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:$packageName")
                )
            )
        }
        kol.addView(nakladka)
        val bateria = Button(this)
        bateria.text = "Nie ograniczaj baterii dla Jimiego"
        bateria.setOnClickListener {
            try {
                startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        kol.addView(bateria)

        naglowek(kol, "Aplikacje na telefonie", 18f)
        kol.addView(nowePole("nazwa_nawigacji", "Nazwa aplikacji nawigacji (domyślnie: Nawigacja)", false, ""))
        kol.addView(nowePole("pakiet_muzyki", "Pakiet odtwarzacza muzyki (domyślnie: com.sec.android.app.music)", false, ""))

        val zapisz = Button(this)
        zapisz.text = "Zapisz"
        zapisz.textSize = 18f
        zapisz.setOnClickListener {
            for (p in pola) Ustawienia.zapisz(this, p.nazwa, p.pole.text.toString())
            Ustawienia.ustawNotatkiDlaAi(this, notatkiAi.isChecked)
            Ustawienia.ustawMikrofonSluchawek(this, mikBt.isChecked)
            finish()
        }
        kol.addView(zapisz, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        opis(kol, Wersja.napis(this))

        setContentView(przewijanie)
    }

    private fun naglowek(kol: LinearLayout, tekst: String, rozmiar: Float) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = rozmiar
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(10), 0, dp(6))
        kol.addView(t)
    }

    private fun opis(kol: LinearLayout, tekst: String) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 14f
        t.setTextColor(Color.parseColor("#B0B5BD"))
        t.setPadding(0, dp(6), 0, dp(10))
        kol.addView(t)
    }

    private fun sekcja(kol: LinearLayout, tytul: String, nazwaKlucza: String, nazwaModelu: String, domyslnyModel: String) {
        naglowek(kol, tytul, 18f)
        kol.addView(nowePole(nazwaKlucza, "Klucz API", true, ""))
        kol.addView(nowePole(nazwaModelu, "Model (domyślnie $domyslnyModel)", false, domyslnyModel))
    }

    private fun nowePole(nazwa: String, podpowiedz: String, tajne: Boolean, domyslna: String): EditText {
        val e = EditText(this)
        e.hint = podpowiedz
        e.setHintTextColor(Color.parseColor("#8A8F98"))
        e.setTextColor(Color.WHITE)
        e.textSize = 16f
        e.setSingleLine(true)
        e.isEnabled = true
        e.isFocusable = true
        e.isFocusableInTouchMode = true
        e.isClickable = true
        e.setOnClickListener {
            e.requestFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(e, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        e.inputType = if (tajne) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val zapisane = Ustawienia.pobierz(this, nazwa, "")
        e.setText(zapisane)
        pola.add(Pole(nazwa, e))
        return e
    }
}
