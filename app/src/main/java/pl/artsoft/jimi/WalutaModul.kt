package pl.artsoft.jimi

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Przelicznik walut: PLN <-> EUR/USD/GBP/CHF, po aktualnym kursie średnim NBP (Narodowy Bank Polski, dane publiczne, bez klucza).
 * Przy każdym pytaniu Jimi pobiera świeży kurs z internetu (bez zapamiętywania starego). © Artur Knez
 */
object WalutaModul : Modul {
    override val id = "waluta"
    override val nazwa = "Kursy walut"
    override val ikona = "💱"
    override val przyklady = listOf(
        "ile to będzie euro za 240 złotych",
        "przelicz 100 dolarów na złotówki",
        "jaki jest kurs euro"
    )
    override val naLiscieProgramow = false

    private val NAZWY = mapOf(
        "EUR" to listOf("euro", "eur"),
        "USD" to listOf("dolar", "usd"),
        "GBP" to listOf("funt", "gbp"),
        "CHF" to listOf("frank", "chf")
    )
    private val PLN = listOf("zlot", "zl", "pln")

    private fun kodWaluty(slowo: String): String? = NAZWY.entries.firstOrNull { (_, formy) -> formy.any { slowo.startsWith(it) } }?.key
    private fun jestZlotym(slowo: String): Boolean = PLN.any { slowo.startsWith(it) }

    /** Kurs średni NBP (tabela A) dla danego kodu, np. "EUR" -> 4.2567. Rzuca wyjątkiem przy braku internetu/danych. */
    private fun kursNbp(kod: String): Double {
        val u = URL("https://api.nbp.pl/api/exchangerates/rates/a/" + kod.lowercase() + "/?format=json").openConnection() as HttpURLConnection
        u.connectTimeout = 4000
        u.readTimeout = 5000
        u.setRequestProperty("User-Agent", "Jimi")
        val tekst = u.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val rate = JSONObject(tekst).getJSONArray("rates").getJSONObject(0)
        return rate.getDouble("mid")
    }

    private fun fmt(x: Double): String = String.format(Locale("pl", "PL"), "%.2f", x).replace(".", ",")

    /** (kwota, kod waluty obcej, czy kwota jest podana w złotych) albo null, gdy w zdaniu nie ma liczby i waluty razem. */
    private fun sparsuj(n: String): Triple<Double, String, Boolean>? {
        val slowa = n.split(" ")
        val idxLiczby = slowa.indexOfFirst { it.toDoubleOrNull() != null }
        if (idxLiczby < 0) return null
        val kwota = slowa[idxLiczby].toDoubleOrNull() ?: return null
        var kodObcy: String? = null
        var idxObcy = -1
        for ((i, s) in slowa.withIndex()) {
            val k = kodWaluty(s)
            if (k != null) { kodObcy = k; idxObcy = i; break }
        }
        if (kodObcy == null) return null
        val sasiadZlotego = (idxLiczby > 0 && jestZlotym(slowa[idxLiczby - 1])) || (idxLiczby + 1 < slowa.size && jestZlotym(slowa[idxLiczby + 1]))
        val sasiadObcej = idxObcy == idxLiczby - 1 || idxObcy == idxLiczby + 1
        val wZlotych = sasiadZlotego || !sasiadObcej
        return Triple(kwota, kodObcy, wZlotych)
    }

    // Wzorzec tylko wyłapuje, że pytanie dotyczy waluty (sam parsing kwoty i kierunku jest w sparsuj, na pełnym d.n).
    private const val W = "(?:euro|eur|dolar\\w*|usd|funt\\w*|gbp|frank\\w*|chf)"
    private const val Z = "(?:zlot\\w+|\\bzl\\b|\\bpln\\b)"
    private val WZORZEC = Regex("kurs\\w*.*$W|przelicz\\b.*$W|przelicz\\b.*$Z|$W\\b.*\\d|\\d.*$W")

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(WZORZEC) { c, d ->
            val n = d.n
            try {
                val kw = sparsuj(n)
                if (kw == null) {
                    // sam kurs, bez kwoty: "jaki jest kurs euro"
                    if (!n.contains("kurs")) return@Polecenie null
                    val slowo = n.split(" ").firstNotNullOfOrNull { kodWaluty(it) } ?: return@Polecenie null
                    val kurs = kursNbp(slowo)
                    return@Polecenie "Aktualny kurs NBP: 1 $slowo = " + fmt(kurs) + " zł."
                }
                val (kwota, kod, wZlotych) = kw
                val kurs = kursNbp(kod)
                if (wZlotych)
                    "${fmt(kwota)} zł to, po dzisiejszym kursie NBP (1 $kod = ${fmt(kurs)} zł), około ${fmt(kwota / kurs)} $kod."
                else
                    "${fmt(kwota)} $kod to, po dzisiejszym kursie NBP (1 $kod = ${fmt(kurs)} zł), około ${fmt(kwota * kurs)} zł."
            } catch (e: Exception) {
                "Nie udało się teraz pobrać aktualnego kursu z NBP. Sprawdź połączenie z internetem i spróbuj jeszcze raz."
            }
        }
    )
}
