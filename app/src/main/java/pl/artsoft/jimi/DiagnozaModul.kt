package pl.artsoft.jimi

import android.content.Context

/** „Test dostawców AI”: każdy dostawca dostaje krótkie pytanie, a wynik (czas, model, błąd) trafia do odpowiedzi. */
object DiagnozaModul : Modul {
    override val id = "diagnoza"
    override val nazwa = "Test dostawców AI"
    override val ikona = "🩺"
    override val przyklady = listOf("test dostawców AI", "test gemini", "test groq")

    private fun testuj(c: Context, tylko: String?): String {
        val wszyscy = Ustawienia.dostawcy(c)
        val lista = if (tylko == null) wszyscy else wszyscy.filter { it.nazwa.lowercase().contains(tylko) }
        if (lista.isEmpty()) return "Brak skonfigurowanych dostawców" + (if (tylko != null) " o nazwie $tylko" else "") + "."
        val wiersze = ArrayList<String>()
        for (d in lista) {
            val t0 = System.currentTimeMillis()
            val wynik = try {
                val o = Ai.zapytaj(listOf(d), listOf(Wiad("user", "Odpowiedz jednym słowem: działa.")))
                "OK, " + o.tekst.take(30).replace("\n", " ")
            } catch (e: Exception) {
                "BŁĄD: " + (e.message ?: "nieznany").replace(Regex("\\s+"), " ").take(200)
            }
            val s = (System.currentTimeMillis() - t0) / 1000.0
            val model = if (d.nazwa == "Gemini") (Ai.modelAuto() ?: d.model) else d.model.ifBlank { "auto" }
            wiersze.add(d.nazwa + " [" + model + "] " + String.format("%.1f", s) + " s: " + wynik)
        }
        return wiersze.joinToString("\n")
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:test|sprawdz) (?:nasluchu|nasluchiwania|slyszenia)$")) { _, _ -> Nasluch.biezacy?.opis() ?: "Słuchanie nie jest uruchomione. Włącz czuwanie (👂)." },
        Polecenie(Regex("^(?:jimi )?(?:test|sprawdz) (?:mikrofon|mikrofonu|mikrofonow|sluchawek)$")) { c, _ -> Mikrofon.opis(c) },
        Polecenie(Regex("^(?:jimi )?(?:test|testuj|sprawdz) (?:program|programu|programy) ?(?:tv|tvn|telewizyjny)?$")) { _, _ -> Szukanie.testTvn() },
        Polecenie(Regex("^(?:jimi )?(?:test|testuj|sprawdz) (?:dostawc\\w*(?: ai)?|ai|polaczenie z ai)$")) { c, _ -> testuj(c, null) },
        Polecenie(Regex("^(?:jimi )?(?:test|testuj|sprawdz) (gemini|groq|openrouter|claude|ollama)$")) { c, d -> testuj(c, d.grupa(1)) }
    )
}
