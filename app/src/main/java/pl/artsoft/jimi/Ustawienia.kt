package pl.artsoft.jimi

import android.content.Context

/** Klucze i modele zapisane tylko w prywatnej pamięci aplikacji na telefonie (nigdy w repozytorium). */
object Ustawienia {
    private const val PLIK = "jimi_ustawienia"

    // domyślne modele (można je zmienić w ustawieniach, bo dostawcy zmieniają nazwy)
    const val MODEL_CLAUDE = "claude-haiku-5-5"
    const val MODEL_GEMINI = "gemini-3.8-flash"
    const val MODEL_GROQ = "openai/gpt-oss-120b"
    const val MODEL_OPENROUTER = "openrouter/free"
    /** Domyślny adres Ollamy na serwerze domowym (hpserwer, przez Tailscale). Puste pole w ustawieniach = Ollama wyłączona. */
    const val OLLAMA_URL = "http://100.67.34.122:11434"

    private fun p(c: Context) = c.getSharedPreferences(PLIK, Context.MODE_PRIVATE)

    fun pobierz(c: Context, nazwa: String, domyslna: String = ""): String =
        p(c).getString(nazwa, domyslna) ?: domyslna

    fun maZapisane(c: Context, nazwa: String): Boolean = p(c).contains(nazwa)

    fun zapisz(c: Context, nazwa: String, wartosc: String) {
        p(c).edit().putString(nazwa, wartosc.trim()).apply()
    }

    fun czytajNaglos(c: Context): Boolean = p(c).getBoolean("czytaj", true)

    fun ustawCzytajNaglos(c: Context, v: Boolean) {
        p(c).edit().putBoolean("czytaj", v).apply()
    }

    /** Czy Jimi ma nasłuchiwać hasła "Jimi" (czuwanie). */
    fun czuwanie(c: Context): Boolean = p(c).getBoolean("czuwanie", false)

    fun ustawCzuwanie(c: Context, v: Boolean) {
        p(c).edit().putBoolean("czuwanie", v).apply()
    }

    /** Czy treść notatek i przypomnień może być wysyłana do dostawcy AI razem z pytaniem. */
    fun notatkiDlaAi(c: Context): Boolean = p(c).getBoolean("notatki_ai", true)

    fun ustawNotatkiDlaAi(c: Context, v: Boolean) {
        p(c).edit().putBoolean("notatki_ai", v).apply()
    }

    /** Czy Jimi ma słuchać przez mikrofon podłączonych słuchawek Bluetooth (domyślnie tak). */
    fun mikrofonSluchawek(c: Context): Boolean = p(c).getBoolean("mik_bt", true)

    fun ustawMikrofonSluchawek(c: Context, v: Boolean) {
        p(c).edit().putBoolean("mik_bt", v).apply()
    }

    /** Czy grupa poleceń sterowania telefonem (np. "apki", "dostep") jest włączona. Domyślnie tak. */
    fun sterWl(c: Context, grupa: String): Boolean = p(c).getBoolean("ster_$grupa", true)

    fun ustawSter(c: Context, grupa: String, v: Boolean) {
        p(c).edit().putBoolean("ster_$grupa", v).apply()
    }

    /** Wyłącznik dostawcy (do prac serwisowych): klucz zostaje, ale Jimi pomija dostawcę. */
    fun dostawcaWlaczony(c: Context, nazwaKlucza: String) = pobierz(c, "wl_$nazwaKlucza", "1") != "0"

    /** Kolejność: Claude (jeśli jest klucz), Groq, Gemini, OpenRouter, na końcu Ollama (albo na początku, gdy włączone „najpierw Ollama”). Dostawcy bez klucza są pomijani. */
    fun dostawcy(c: Context): List<Dostawca> {
        val lista = ArrayList<Dostawca>()
        val app = c.applicationContext
        Szukanie.app = app
        Ai.zapamietajModel = { m -> zapisz(app, "model_gemini_auto", m) }
        if (pobierz(c, "model_gemini").isBlank()) Ai.ustawModelAuto(pobierz(c, "model_gemini_auto"))
        val kClaude = pobierz(c, "klucz_claude")
        val kGemini = pobierz(c, "klucz_gemini")
        val kGroq = pobierz(c, "klucz_groq")
        val kOr = pobierz(c, "klucz_openrouter")
        if (kClaude.isNotBlank() && dostawcaWlaczony(c, "klucz_claude")) lista.add(
            Dostawca("Claude", Dostawca.Typ.ANTHROPIC, "https://api.anthropic.com/v1/messages", kClaude,
                pobierz(c, "model_claude", MODEL_CLAUDE).ifBlank { MODEL_CLAUDE })
        )
        if (kGroq.isNotBlank() && dostawcaWlaczony(c, "klucz_groq")) lista.add(
            Dostawca("Groq", Dostawca.Typ.OPENAI, "https://api.groq.com/openai/v1/chat/completions", kGroq,
                pobierz(c, "model_groq", MODEL_GROQ).ifBlank { MODEL_GROQ })
        )
        if (kGemini.isNotBlank() && dostawcaWlaczony(c, "klucz_gemini")) lista.add(
            Dostawca("Gemini", Dostawca.Typ.GEMINI, "https://generativelanguage.googleapis.com/v1beta/models/", kGemini,
                pobierz(c, "model_gemini", MODEL_GEMINI).ifBlank { MODEL_GEMINI })
        )
        if (kOr.isNotBlank() && dostawcaWlaczony(c, "klucz_openrouter")) lista.add(
            Dostawca("OpenRouter", Dostawca.Typ.OPENAI, "https://openrouter.ai/api/v1/chat/completions", kOr,
                pobierz(c, "model_openrouter", MODEL_OPENROUTER).ifBlank { MODEL_OPENROUTER })
        )
        // Ollama na serwerze domowym: bez klucza; model pusty = pierwszy zainstalowany na serwerze
        var adres = pobierz(c, "ollama_url", OLLAMA_URL).trim().trimEnd('/')
        if (adres.isNotBlank() && dostawcaWlaczony(c, "klucz_ollama")) {
            if (!adres.startsWith("http")) adres = "http://$adres"
            val baza = adres.substringBefore("/v1").substringBefore("/api").trimEnd('/')
            val o = Dostawca("Ollama", Dostawca.Typ.OPENAI, "$baza/v1/chat/completions", "", pobierz(c, "model_ollama").trim())
            if (pobierz(c, "ollama_pierwsza", "0") == "1") lista.add(0, o) else lista.add(o)
        }
        return lista
    }
}
