package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import java.util.Calendar

/** Pamięć Jimiego: notatki („zapamiętaj…”) i przypomnienia („przypomnij za 10 minut…”, „przypomnij jutro o 8…”). */
object PamiecModul : Modul {
    override val id = "pamiec"
    override val nazwa = "Notatki i przypomnienia"
    override val ikona = "📝"
    override val przyklady = listOf(
        "zapamiętaj, że zaparkowałem na poziomie 2",
        "co zapamiętałeś / pokaż notatki",
        "zapomnij o parkingu (usuwa pasujące notatki)",
        "usuń wszystkie notatki",
        "przypomnij za 20 minut o praniu",
        "przypomnij jutro o 8:30 zadzwonić do brata",
        "jakie mam przypomnienia",
        "anuluj przypomnienia"
    )

    private fun czysc(t: String): String {
        var w = t.trim()
        for (p in listOf("że ", "ze ", "żebym ", "zebym ", "o ", "to ", ": ", "żeby ", "zeby ")) {
            if (w.lowercase().startsWith(p)) {
                w = w.substring(p.length).trim()
                break
            }
        }
        return w.trim(' ', ',', ':')
    }

    private fun kiedy(c: Context, czas: Long, tekst: String): String {
        val p = Przypomnienia.dodaj(c, czas, tekst)
        return "Przypomnę Ci " + Przypomnienia.opis(p.czas) + ": " + p.tekst + "."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:zapamietaj|zapisz|zanotuj|notuj)\\s+(?:ze\\s+|to\\s+)?(.+)$")) { c, d ->
            val t = czysc(d.reszta(1))
            if (t.isEmpty()) "Co mam zapamiętać?" else {
                Notatki.dodaj(c, t)
                "Zapamiętałem: $t."
            }
        },
        Polecenie(Regex("\\bco (?:zapamietales|pamietasz|zapisales|mam zapisane|mam w notatkach)\\b|\\b(?:pokaz|odczytaj|jakie mam|wymien) (?:moje )?notatki\\b")) { c, _ ->
            val l = Notatki.lista(c)
            if (l.isEmpty()) "Nie mam żadnych notatek."
            else "Mam " + l.size + " notatek: " + l.mapIndexed { i, n -> (i + 1).toString() + ". " + n.tekst }.joinToString(" ")
        },
        Polecenie(Regex("^(?:jimi )?(?:usun|skasuj|wyczysc|zapomnij)\\s+(?:wszystkie|wszystko)(?:\\s+notatki)?$")) { c, _ ->
            "Usunąłem notatki: " + Notatki.wyczysc(c) + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:zapomnij|usun notatke|usun z pamieci|skasuj notatke)\\s+(?:o\\s+|ze\\s+)?(.+)$")) { c, d ->
            val n = Notatki.usun(c, d.grupa(1))
            if (n == 0) "Nie znalazłem takiej notatki." else "Usunąłem notatki: $n."
        },
        Polecenie(Regex("^(?:jimi )?przypomnij(?:\\s+mi)?\\s+za\\s+(\\d+)\\s+(sekund\\w*|minut\\w*|godzin\\w*)\\s*(.*)$")) { c, d ->
            val ile = d.grupa(1).toLong()
            val jednostka = d.grupa(2)
            val ms = when {
                jednostka.startsWith("sek") -> ile * 1000L
                jednostka.startsWith("min") -> ile * 60_000L
                else -> ile * 3_600_000L
            }
            kiedy(c, System.currentTimeMillis() + ms, czysc(d.reszta(3)))
        },
        Polecenie(Regex("^(?:jimi )?przypomnij(?:\\s+mi)?\\s+(?:(dzis|jutro|pojutrze)\\s+)?o\\s+(\\d{1,2})(?:\\s+(\\d{2}))?\\s*(.*)$")) { c, d ->
            val g = d.grupa(2).toInt()
            val m = if (d.grupa(3).isEmpty()) 0 else d.grupa(3).toInt()
            if (g !in 0..23 || m !in 0..59) return@Polecenie "Nie zrozumiałem godziny."
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, g)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            when (d.grupa(1)) {
                "jutro" -> cal.add(Calendar.DAY_OF_YEAR, 1)
                "pojutrze" -> cal.add(Calendar.DAY_OF_YEAR, 2)
                else -> if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            kiedy(c, cal.timeInMillis, czysc(d.reszta(4)))
        },
        Polecenie(Regex("\\b(?:jakie mam|pokaz|wymien) (?:moje )?przypomnienia\\b|\\bco mi masz przypomniec\\b")) { c, _ ->
            val l = Przypomnienia.lista(c)
            if (l.isEmpty()) "Nie mam żadnych przypomnień."
            else "Przypomnienia: " + l.joinToString("; ") { Przypomnienia.opis(it.czas) + " – " + it.tekst }
        },
        Polecenie(Regex("^(?:jimi )?(?:anuluj|usun|skasuj)\\s+(?:wszystkie\\s+)?przypomnienia$")) { c, _ ->
            "Anulowałem przypomnienia: " + Przypomnienia.usunWszystkie(c) + "."
        }
    )

    override fun otworz(a: Activity) {
        val n = Notatki.lista(a)
        val p = Przypomnienia.lista(a)
        val sb = StringBuilder()
        sb.append("Notatki:\n")
        if (n.isEmpty()) sb.append("(brak)\n") else for (x in n) sb.append("• ").append(x.tekst).append("\n")
        sb.append("\nPrzypomnienia:\n")
        if (p.isEmpty()) sb.append("(brak)\n") else for (x in p) sb.append("• ").append(Przypomnienia.opis(x.czas)).append(" – ").append(x.tekst).append("\n")
        sb.append("\nPowiedz np.: „zapamiętaj, że…”, „przypomnij jutro o 8 …”.")
        AlertDialog.Builder(a).setTitle(ikona + " " + nazwa).setMessage(sb.toString()).setPositiveButton("OK", null).show()
    }
}
