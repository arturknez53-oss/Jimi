package pl.artsoft.jimi

import android.content.Context
import java.io.File

/** Jeden wpis bazy wiedzy o projektach (sekcja „## ” z pliku wiedza_o_projektach.md). © Artur Knez */
class WpisProjektu(val czesc: String, val tytul: String, var tresc: String) {
    /** Tytuł i treść bez znaczników Markdown i [CM5]/[SERWER], do czytania na głos. */
    fun czysty(): String = WiedzaProjektyBaza.bezZnacznikow(tytul + ". " + tresc)
}

/**
 * Lokalna baza wiedzy o projektach (Jimi, Nawigacja, serwer map, OBD, Miś). Źródło: asset wiedza_o_projektach.md,
 * kopia robocza w filesDir (do edycji z okna programu). Szukanie lokalne, bez internetu. © Artur Knez
 */
object WiedzaProjektyBaza {
    private const val ASSET = "wiedza_o_projektach.md"
    private const val PLIK = "wiedza_o_projektach.md"
    private const val PREF = "wiedza_projekty"

    private val SLOWA_PUSTE = setOf(
        "jest", "jaki", "jaka", "jakie", "czym", "czego", "czemu", "dlaczego", "kiedy", "gdzie", "jak", "co",
        "to", "sie", "nam", "nasz", "nasza", "nasze", "naszym", "moim", "moj", "moja", "moje", "projekcie",
        "projekt", "projekty", "projektach", "sluzy", "robi", "dziala", "powiedz", "opowiedz", "mi", "o", "w", "z",
        "na", "do", "po", "dla", "jimi", "jimiego", "baza", "bazie", "wiedzy", "nie", "tak", "ile", "czy"
    )

    private fun pref(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun plik(c: Context) = File(c.filesDir, PLIK)

    @Volatile
    private var cache: List<WpisProjektu>? = null

    private fun zAssetu(c: Context): String = c.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** Kopia robocza: odświeżana z aplikacji po aktualizacji, o ile użytkownik nic w niej nie edytował. */
    private fun przygotujPlik(c: Context) {
        val f = plik(c)
        val wersja = Wersja.numer(c)
        val p = pref(c)
        val edytowane = p.getBoolean("edytowane", false)
        if (!f.exists() || (!edytowane && p.getString("wersja", "") != wersja)) {
            f.writeText(zAssetu(c))
            p.edit().putString("wersja", wersja).apply()
        }
    }

    fun tekst(c: Context): String {
        przygotujPlik(c)
        return plik(c).readText()
    }

    fun wpisy(c: Context): List<WpisProjektu> {
        cache?.let { return it }
        val l = parsuj(tekst(c))
        cache = l
        return l
    }

    /** Dzieli plik na wpisy: „# ” = część, „## ” = wpis. Wszystko przed pierwszą częścią (nagłówek meta) pomijamy. */
    fun parsuj(t: String): List<WpisProjektu> {
        val wynik = ArrayList<WpisProjektu>()
        var czesc = ""
        var tytul: String? = null
        val buf = StringBuilder()
        fun zamknij() {
            val tt = tytul
            if (tt != null) wynik.add(WpisProjektu(czesc, tt, buf.toString().trim()))
            tytul = null
            buf.setLength(0)
        }
        for (linia in t.lines()) {
            if (linia.startsWith("## ")) {
                zamknij()
                tytul = linia.substring(3).trim()
            } else if (linia.startsWith("# ")) {
                zamknij()
                czesc = linia.substring(2).trim()
            } else if (linia.trim() == "---") {
                zamknij()
            } else if (tytul != null) {
                buf.append(linia).append('\n')
            }
        }
        zamknij()
        return wynik
    }

    fun bezZnacznikow(s: String): String {
        var t = s
        t = t.replace(Regex("\\[(?:CM5|SERWER)[^\\]]*\\]"), "")
        t = t.replace("**", "").replace("`", "")
        t = t.replace(Regex("^\\s*[-•]\\s*", RegexOption.MULTILINE), "")
        t = t.replace(Regex("\\s+"), " ")
        return t.trim()
    }

    private fun zgodne(a: String, b: String): Boolean {
        val l = Math.min(a.length, b.length)
        if (l < 3) return a == b
        val need = Math.max(3, l - 2)
        var i = 0
        while (i < l && a[i] == b[i]) i++
        return i >= need
    }

    private fun slowaPytania(q: String): List<String> =
        Tekst.slowa(q).filter { it.length >= 3 && it !in SLOWA_PUSTE }

    /** Najlepsze wpisy dla pytania, od najlepszego. Pusta lista = nic nie pasuje. */
    fun szukaj(c: Context, pytanie: String, max: Int = 5): List<WpisProjektu> {
        val sl = slowaPytania(pytanie)
        if (sl.isEmpty()) return emptyList()
        val ocen = ArrayList<Pair<Int, WpisProjektu>>()
        for (w in wpisy(c)) {
            val tytulSlowa = Tekst.slowa(w.tytul)
            val trescSlowa = Tekst.slowa(w.tresc).toHashSet()
            var punkty = 0
            var trafione = 0
            for (s in sl) {
                var trafiony = false
                if (tytulSlowa.any { zgodne(it, s) }) { punkty += 8; trafiony = true }
                if (trescSlowa.any { zgodne(it, s) }) { punkty += 1; trafiony = true }
                if (trafiony) trafione++
            }
            if (trafione == 0) continue
            // Wymagamy trafienia w większość słów pytania, żeby nie zwracać przypadkowych wpisów.
            if (sl.size > 1 && trafione * 2 <= sl.size) continue
            punkty += trafione * 3
            ocen.add(Pair(punkty, w))
        }
        ocen.sortByDescending { it.first }
        return ocen.take(max).map { it.second }
    }

    /** Krótka odpowiedź głosowa z jednego wpisu: pola „Co to” i „Do czego u nas” (albo początek treści). */
    fun krotka(w: WpisProjektu): String {
        val wiersze = w.tresc.lines()
        fun pole(nazwa: String): String? {
            val l = wiersze.firstOrNull { it.contains("**$nazwa") } ?: return null
            val i = l.indexOf(":**")
            return if (i >= 0) l.substring(i + 3).trim() else null
        }
        val co = pole("Co to")
        val po = pole("Do czego u nas")
        val sklad = listOfNotNull(co, po).filter { it.isNotEmpty() }
        val t = if (sklad.isNotEmpty()) sklad.joinToString(" ") else w.tresc
        val czysty = bezZnacznikow(t)
        return if (czysty.length > 600) czysty.substring(0, 600).substringBeforeLast(' ') + "…" else czysty
    }

    /** Zapisuje nową treść wpisu o podanym tytule (edycja z okna). Zwraca true, gdy się udało. */
    fun zapiszWpis(c: Context, tytul: String, nowaTresc: String): Boolean {
        val lista = wpisy(c)
        val w = lista.firstOrNull { it.tytul == tytul } ?: return false
        w.tresc = nowaTresc.trim()
        return zapiszWszystko(c, lista)
    }

    fun dodajWpis(c: Context, tytul: String, tresc: String): Boolean {
        val t = tytul.trim()
        if (t.isEmpty()) return false
        val lista = ArrayList(wpisy(c))
        if (lista.any { it.tytul == t }) return false
        lista.add(WpisProjektu("CZĘŚĆ Z. Własne wpisy", t, tresc.trim()))
        return zapiszWszystko(c, lista)
    }

    private fun zapiszWszystko(c: Context, lista: List<WpisProjektu>): Boolean {
        return try {
            val sb = StringBuilder()
            sb.append("# Wiedza Jimiego o projektach Artura\n\n")
            sb.append("Plik edytowany w aplikacji (Programy → Baza wiedzy: Projekty).\n")
            var ostatniaCzesc: String? = null
            for (w in lista) {
                if (w.czesc != ostatniaCzesc) {
                    sb.append("\n---\n\n# ").append(w.czesc).append("\n\n")
                    ostatniaCzesc = w.czesc
                }
                sb.append("## ").append(w.tytul).append('\n').append(w.tresc).append("\n\n")
            }
            plik(c).writeText(sb.toString())
            pref(c).edit().putBoolean("edytowane", true).apply()
            cache = parsuj(sb.toString())
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Przywraca wersję z aplikacji (kasuje własne zmiany). */
    fun przywroc(c: Context) {
        plik(c).writeText(zAssetu(c))
        pref(c).edit().putBoolean("edytowane", false).putString("wersja", Wersja.numer(c)).apply()
        cache = null
    }
}
