package pl.artsoft.jimi

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** Kalendarz telefonu (odczyt, dodawanie, usuwanie własnych wpisów) z pomocą AI przy swobodnych poleceniach. */
object KalendarzModul : Modul {
    override val id = "kalendarz"
    override val nazwa = "Kalendarz"
    override val ikona = "📅"
    override val przyklady = listOf(
        "co mam dzisiaj / jutro / w piątek / w tym tygodniu",
        "kiedy mam dentystę",
        "dodaj do kalendarza dentysta jutro o 15:30",
        "dodaj do kalendarza spotkanie z Markiem w przyszły wtorek po południu (AI zrozumie datę)",
        "usuń z kalendarza dentysta (tylko wpisy dodane przez Jimiego)",
        "podsumuj mój tydzień / doradź, jak zaplanować jutro (AI)"
    )

    private const val ZNACZNIK = "[Jimi]"
    private val UPR = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    private fun ma(c: Context) = UPR.all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun poprosOUprawnienia(c: Context): String {
        c.startActivity(Intent(c, UprawnienieActivity::class.java).putExtra("uprawnienia", UPR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Potrzebuję uprawnienia do kalendarza. Zezwól na ekranie i powtórz polecenie."
    }

    private class Wydarzenie(val id: Long, val tytul: String, val start: Long, val koniec: Long, val caly: Boolean, val miejsce: String, val moje: Boolean)

    // ---------- odczyt ----------

    private fun wydarzenia(c: Context, od: Long, do_: Long): List<Wydarzenie> {
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(b, od)
        ContentUris.appendId(b, do_)
        val k = c.contentResolver.query(
            b.build(),
            arrayOf("event_id", "title", "begin", "end", "allDay", "eventLocation", "description"),
            null, null, "begin ASC"
        ) ?: return emptyList()
        val l = ArrayList<Wydarzenie>()
        k.use {
            while (it.moveToNext()) {
                val caly = it.getInt(4) == 1
                var s = it.getLong(2)
                var e = it.getLong(3)
                if (caly) { // wpisy całodniowe są zapisane w UTC: przesuwamy na lokalną północ
                    val off = TimeZone.getDefault().getOffset(s)
                    s -= off; e -= off
                }
                l.add(Wydarzenie(it.getLong(0), it.getString(1) ?: "(bez tytułu)", s, e, caly, it.getString(5) ?: "", (it.getString(6) ?: "").contains(ZNACZNIK)))
            }
        }
        return l
    }

    private fun poczatekDnia(c: Calendar): Calendar {
        val x = c.clone() as Calendar
        x.set(Calendar.HOUR_OF_DAY, 0); x.set(Calendar.MINUTE, 0); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0)
        return x
    }

    private fun godz(ms: Long): String {
        val c = Calendar.getInstance(); c.timeInMillis = ms
        return c.get(Calendar.HOUR_OF_DAY).toString() + ":" + String.format("%02d", c.get(Calendar.MINUTE))
    }

    private fun opis(w: Wydarzenie, zData: Boolean): String {
        val c = Calendar.getInstance(); c.timeInMillis = w.start
        val d = if (zData) CzasModul.dataTekst(c) + ", " else ""
        return d + (if (w.caly) "cały dzień " else "o " + godz(w.start) + " ") + w.tytul + (if (w.miejsce.isNotBlank()) ", " + w.miejsce else "")
    }

    private val DNI = mapOf(
        "poniedzialek" to Calendar.MONDAY, "wtorek" to Calendar.TUESDAY, "srode" to Calendar.WEDNESDAY, "sroda" to Calendar.WEDNESDAY,
        "czwartek" to Calendar.THURSDAY, "piatek" to Calendar.FRIDAY, "sobote" to Calendar.SATURDAY, "sobota" to Calendar.SATURDAY,
        "niedziele" to Calendar.SUNDAY, "niedziela" to Calendar.SUNDAY
    )

    /** Zakres [od, do) dla frazy typu „jutro”, „w piątek”, „w tym tygodniu”. Null = nie rozumiem. */
    private fun zakres(fraza: String): Triple<Calendar, Calendar, String>? {
        val f = fraza.trim()
        val dzis = poczatekDnia(Calendar.getInstance())
        fun dzien(przesun: Int, nazwa: String): Triple<Calendar, Calendar, String> {
            val a = dzis.clone() as Calendar; a.add(Calendar.DAY_OF_YEAR, przesun)
            val b = a.clone() as Calendar; b.add(Calendar.DAY_OF_YEAR, 1)
            return Triple(a, b, nazwa)
        }
        if (f.isEmpty() || f == "dzis" || f == "dzisiaj") return dzien(0, "Dzisiaj")
        if (f == "jutro") return dzien(1, "Jutro")
        if (f == "pojutrze") return dzien(2, "Pojutrze")
        if (f == "w tym tygodniu" || f == "tydzien" || f == "na tydzien" || f == "w tygodniu" || f == "ten tydzien") {
            val b = dzis.clone() as Calendar; b.add(Calendar.DAY_OF_YEAR, 7)
            return Triple(Calendar.getInstance(), b, "W ciągu tygodnia")
        }
        if (f == "w przyszlym tygodniu" || f == "przyszly tydzien") {
            val a = dzis.clone() as Calendar
            while (a.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY || a.timeInMillis <= dzis.timeInMillis) a.add(Calendar.DAY_OF_YEAR, 1)
            val b = a.clone() as Calendar; b.add(Calendar.DAY_OF_YEAR, 7)
            return Triple(a, b, "W przyszłym tygodniu")
        }
        val m = Regex("^(?:w |we |na )?(?:ten |te |ta |najblizsz\\w+ )?(poniedzialek|wtorek|srode|sroda|czwartek|piatek|sobote|sobota|niedziele|niedziela)$").find(f)
        if (m != null) {
            val cel = DNI[m.groupValues[1]]!!
            val a = dzis.clone() as Calendar
            a.add(Calendar.DAY_OF_YEAR, 1)
            while (a.get(Calendar.DAY_OF_WEEK) != cel) a.add(Calendar.DAY_OF_YEAR, 1)
            val b = a.clone() as Calendar; b.add(Calendar.DAY_OF_YEAR, 1)
            return Triple(a, b, CzasModul.dataTekst(a).replaceFirstChar { it.uppercase() })
        }
        return null
    }

    private fun czytaj(c: Context, fraza: String): String? {
        val z = zakres(fraza) ?: return null
        if (!ma(c)) return poprosOUprawnienia(c)
        val l = wydarzenia(c, z.first.timeInMillis, z.second.timeInMillis)
        if (l.isEmpty()) return z.third + " nie masz nic w kalendarzu."
        val wielu = (z.second.timeInMillis - z.first.timeInMillis) > 26 * 3600 * 1000L
        val tekst = l.take(8).joinToString("; ") { opis(it, wielu) }
        return z.third + " masz " + l.size + " " + (if (l.size == 1) "wydarzenie" else "wydarzeń") + ": " + tekst + "."
    }

    private fun kiedy(c: Context, co: String): String {
        if (!ma(c)) return poprosOUprawnienia(c)
        val teraz = System.currentTimeMillis()
        val q = Tekst.slowa(co)
        val trafione = wydarzenia(c, teraz, teraz + 365L * 24 * 3600 * 1000).filter { w ->
            val t = Tekst.slowa(w.tytul)
            q.isNotEmpty() && q.all { a -> t.any { b -> zgodne(a, b) } }
        }
        if (trafione.isEmpty()) return "Nie znalazłem w kalendarzu: $co."
        return trafione.take(3).joinToString("; ") { opis(it, true) } + "."
    }

    private fun zgodne(a: String, b: String): Boolean {
        val l = Math.min(a.length, b.length)
        if (l < 3) return a == b
        var i = 0
        while (i < l && a[i] == b[i]) i++
        return i >= Math.max(3, l - 2)
    }

    // ---------- dodawanie ----------

    private val MIES = listOf("stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca", "sierpnia", "września", "października", "listopada", "grudnia")

    private class Wpis(val tytul: String, val start: Calendar, val caly: Boolean, val minuty: Int)

    /** Własny parser polskich dat i godzin; null gdy brak jakiejkolwiek daty i godziny. */
    private fun parsuj(tekst: String): Wpis? {
        var t = " " + tekst.lowercase(java.util.Locale("pl", "PL")) + " "
        val dzis = poczatekDnia(Calendar.getInstance())
        var data: Calendar? = null
        fun wytnij(r: Regex): MatchResult? { val m = r.find(t) ?: return null; t = t.replaceRange(m.range, " "); return m }

        wytnij(Regex("\\s(?:na |w )?(?:dzisiaj|dziś|dzis)\\s"))?.let { data = dzis.clone() as Calendar }
        if (data == null) wytnij(Regex("\\s(?:na )?pojutrze\\s"))?.let { data = (dzis.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 2) } }
        if (data == null) wytnij(Regex("\\s(?:na )?jutro\\s"))?.let { data = (dzis.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) } }
        if (data == null) wytnij(Regex("\\s(\\d{1,2})\\s(" + MIES.joinToString("|") + ")(?:\\s(\\d{4}))?\\s"))?.let {
            val x = dzis.clone() as Calendar
            x.set(Calendar.MONTH, MIES.indexOf(it.groupValues[2])); x.set(Calendar.DAY_OF_MONTH, it.groupValues[1].toInt())
            if (it.groupValues[3].isNotEmpty()) x.set(Calendar.YEAR, it.groupValues[3].toInt())
            else if (x.before(dzis)) x.add(Calendar.YEAR, 1)
            data = x
        }
        if (data == null) wytnij(Regex("\\s(\\d{1,2})[./-](\\d{1,2})(?:[./-](\\d{2,4}))?\\s"))?.let {
            val x = dzis.clone() as Calendar
            x.set(Calendar.MONTH, it.groupValues[2].toInt() - 1); x.set(Calendar.DAY_OF_MONTH, it.groupValues[1].toInt())
            if (it.groupValues[3].isNotEmpty()) x.set(Calendar.YEAR, it.groupValues[3].toInt().let { y -> if (y < 100) 2000 + y else y })
            else if (x.before(dzis)) x.add(Calendar.YEAR, 1)
            data = x
        }
        if (data == null) wytnij(Regex("\\s(?:w |we |na )?(?:przyszł\\w+ |następn\\w+ |ten )?(poniedziałek|wtorek|środ[ęea]|czwartek|piątek|sobot[ęa]|niedziel[ęa])\\s"))?.let {
            val cel = DNI[Tekst.norm(it.groupValues[1])]!!
            val x = dzis.clone() as Calendar
            x.add(Calendar.DAY_OF_YEAR, 1)
            while (x.get(Calendar.DAY_OF_WEEK) != cel) x.add(Calendar.DAY_OF_YEAR, 1)
            data = x
        }
        var godzina = -1
        var minuta = 0
        wytnij(Regex("\\s(?:o|godz\\.?|godzinie)\\s(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s?(?:rano|wieczorem|po południu))?\\s"))?.let {
            godzina = it.groupValues[1].toInt()
            if (it.groupValues[2].isNotEmpty()) minuta = it.groupValues[2].toInt()
            if (it.value.contains("wieczorem") || it.value.contains("po południu")) { if (godzina < 12) godzina += 12 }
        }
        if (godzina !in -1..23 || minuta !in 0..59) return null
        if (data == null && godzina < 0) return null
        val d = data ?: (dzis.clone() as Calendar).also { x ->
            x.set(Calendar.HOUR_OF_DAY, godzina); x.set(Calendar.MINUTE, minuta)
            if (x.timeInMillis < System.currentTimeMillis()) x.add(Calendar.DAY_OF_YEAR, 1) // sama godzina: najbliższa
        }
        if (godzina >= 0) { d.set(Calendar.HOUR_OF_DAY, godzina); d.set(Calendar.MINUTE, minuta) }
        val tytul = t.replace(Regex("\\s+"), " ").trim().trim(',', '.').replace(Regex("^(?:na|w|we|o)\\s"), "")
        if (tytul.isBlank()) return null
        return Wpis(tytul.replaceFirstChar { it.uppercase() }, d, godzina < 0, 60)
    }

    /** AI wyciąga tytuł i termin ze swobodnej wypowiedzi. Null, gdy AI niedostępne lub niepewne. */
    private fun przezAi(c: Context, tekst: String): Wpis? {
        val dost = Ustawienia.dostawcy(c)
        if (dost.isEmpty()) return null
        val polecenie = "Wyciągnij wydarzenie do kalendarza z wypowiedzi: \"$tekst\". Odpowiedz WYŁĄCZNIE jednym obiektem JSON, bez żadnego innego tekstu: " +
            "{\"tytul\":\"krótki tytuł\",\"start\":\"RRRR-MM-DD GG:MM\",\"caly_dzien\":false,\"minuty\":60}. " +
            "Dla pory dnia bez godziny przyjmij: rano 9:00, po południu 15:00, wieczorem 19:00. Dla całego dnia caly_dzien=true i godzina 00:00. " +
            "Jeśli z wypowiedzi nie da się ustalić daty, odpowiedz {\"blad\":\"brak daty\"}."
        return try {
            val o = Ai.zapytaj(dost, listOf(Wiad("user", polecenie))).tekst
            val j = JSONObject(o.substring(o.indexOf('{'), o.lastIndexOf('}') + 1))
            if (j.has("blad")) return null
            val p = j.getString("start").split(" ", "-", ":").map { it.toInt() }
            val c2 = Calendar.getInstance()
            c2.set(p[0], p[1] - 1, p[2], p.getOrElse(3) { 0 }, p.getOrElse(4) { 0 }, 0)
            c2.set(Calendar.MILLISECOND, 0)
            val tytul = j.getString("tytul").trim()
            if (tytul.isEmpty()) null else Wpis(tytul, c2, j.optBoolean("caly_dzien", false), j.optInt("minuty", 60).coerceIn(5, 24 * 60))
        } catch (e: Exception) { null }
    }

    private fun kalendarzDoZapisu(c: Context): Long? {
        val k = c.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf("_id", "isPrimary", "calendar_access_level", "visible"),
            "calendar_access_level >= 500 AND visible = 1", null, null
        ) ?: return null
        k.use {
            var pierwszy: Long? = null
            while (it.moveToNext()) {
                if (it.getInt(1) == 1) return it.getLong(0)
                if (pierwszy == null) pierwszy = it.getLong(0)
            }
            return pierwszy
        }
    }

    private fun dodaj(c: Context, tekst: String): String {
        if (!ma(c)) return poprosOUprawnienia(c)
        var w = parsuj(tekst)
        var przezAi = false
        if (w == null) { w = przezAi(c, tekst); przezAi = w != null }
        if (w == null) return "Nie zrozumiałem terminu. Powiedz np.: dodaj do kalendarza dentysta jutro o 15:30."
        val kal = kalendarzDoZapisu(c) ?: return "Nie znalazłem kalendarza, do którego można zapisywać."
        val v = ContentValues()
        v.put(CalendarContract.Events.CALENDAR_ID, kal)
        v.put(CalendarContract.Events.TITLE, w.tytul)
        v.put(CalendarContract.Events.DESCRIPTION, ZNACZNIK)
        if (w.caly) {
            val s = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            s.clear(); s.set(w.start.get(Calendar.YEAR), w.start.get(Calendar.MONTH), w.start.get(Calendar.DAY_OF_MONTH))
            v.put(CalendarContract.Events.DTSTART, s.timeInMillis)
            v.put(CalendarContract.Events.DTEND, s.timeInMillis + 24 * 3600 * 1000L)
            v.put(CalendarContract.Events.ALL_DAY, 1)
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
        } else {
            v.put(CalendarContract.Events.DTSTART, w.start.timeInMillis)
            v.put(CalendarContract.Events.DTEND, w.start.timeInMillis + w.minuty * 60000L)
            v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val u = c.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) ?: return "Nie udało się zapisać wydarzenia."
        if (!w.caly) {
            val r = ContentValues()
            r.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(u))
            r.put(CalendarContract.Reminders.MINUTES, 15)
            r.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            try { c.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, r) } catch (e: Exception) { }
        }
        return "Dodałem do kalendarza: " + w.tytul + ", " + CzasModul.dataTekst(w.start) + (if (w.caly) ", cały dzień" else " o " + godz(w.start.timeInMillis)) +
            (if (przezAi) " (termin ustalił AI)." else ".")
    }

    private fun usun(c: Context, co: String): String {
        if (!ma(c)) return poprosOUprawnienia(c)
        val teraz = System.currentTimeMillis()
        val q = Tekst.slowa(co)
        val w = wydarzenia(c, teraz - 24 * 3600 * 1000L, teraz + 365L * 24 * 3600 * 1000).firstOrNull { x ->
            val t = Tekst.slowa(x.tytul)
            q.isNotEmpty() && q.all { a -> t.any { b -> zgodne(a, b) } }
        } ?: return "Nie znalazłem w kalendarzu: $co."
        if (!w.moje) return "„" + w.tytul + "” nie jest wpisem dodanym przez Jimiego, więc go nie usuwam. Usuń go w aplikacji Kalendarz."
        c.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, w.id), null, null)
        return "Usunąłem z kalendarza: " + w.tytul + "."
    }

    // ---------- AI ----------

    private fun zAi(c: Context, pytanie: String): String {
        if (!ma(c)) return poprosOUprawnienia(c)
        if (!Ustawienia.notatkiDlaAi(c)) return "Wysyłanie kalendarza do AI jest wyłączone w ustawieniach (notatki dla AI)."
        val dost = Ustawienia.dostawcy(c)
        if (dost.isEmpty()) return "Brak kluczy AI. Dodaj klucz w ustawieniach."
        val teraz = Calendar.getInstance()
        val lista = wydarzenia(c, teraz.timeInMillis - 3600000L, teraz.timeInMillis + 14L * 24 * 3600 * 1000)
        val ctx = if (lista.isEmpty()) "Kalendarz na najbliższe 14 dni jest pusty." else
            "Kalendarz użytkownika na najbliższe 14 dni:\n" + lista.take(60).joinToString("\n") { "- " + opis(it, true) }
        return try {
            val o = Ai.zapytaj(dost, listOf(Wiad("user", "$ctx\n\nPytanie użytkownika: $pytanie\nOdpowiedz krótko, po polsku, bez znaczników akcji, na podstawie tego kalendarza.")))
            Akcje.wyodrebnij(o.tekst).tekst.ifBlank { o.tekst }
        } catch (e: Exception) { "Nie mogę teraz zapytać AI: " + (e.message ?: "błąd") }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:podsumuj|ocen|doradz|przeanalizuj|zaplanuj mi|jak wyglada|jak wyglada moj|czy mam czas)(.*(?:tydzien|tygodnia|dzien|dnia|plan|kalendarz|jutro|dzis|dzisiaj|czas).*)$")) { c, d ->
            zAi(c, d.reszta(0).ifBlank { d.n })
        },
        Polecenie(Regex("^(?:jimi )?(?:dodaj do kalendarza|wpisz do kalendarza|zapisz w kalendarzu|dodaj wydarzenie|dodaj spotkanie|umow mnie na|zaplanuj) (.+)$")) { c, d ->
            dodaj(c, d.reszta(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:usun|skasuj) (?:z kalendarza|wydarzenie) (.+)$")) { c, d -> usun(c, d.reszta(1)) },
        Polecenie(Regex("^(?:jimi )?kiedy mam (.+)$")) { c, d ->
            val co = d.reszta(1)
            if (ma(c)) kiedy(c, co).takeIf { !it.startsWith("Nie znalazłem w kalendarzu") } else null
        },
        Polecenie(Regex("^(?:jimi )?(?:co mam|jakie mam plany|co mam zaplanowane|co jest zaplanowane|pokaz kalendarz|kalendarz|co w kalendarzu)(?: (?:na|w|we))? ?(.*?)(?: w kalendarzu)?$")) { c, d ->
            czytaj(c, d.grupa(1))
        },
        Polecenie(Regex("^(.*kalendarz.*)$")) { c, d -> zAi(c, d.reszta(1)) }
    )
}
