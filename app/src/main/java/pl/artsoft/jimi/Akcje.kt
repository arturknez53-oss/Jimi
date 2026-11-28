package pl.artsoft.jimi

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import java.text.Normalizer
import java.util.Locale

/** Czynności na telefonie wywoływane znacznikami [[rodzaj: argument]] z odpowiedzi AI. */
object Akcje {

    class Akcja(val rodzaj: String, val argument: String)

    class Wynik(val tekst: String, val akcje: List<Akcja>)

    private val wzor = Regex("\\[\\[\\s*([a-z]+)\\s*:\\s*([^\\]]*?)\\s*\\]\\]")

    /** Oddziela znaczniki akcji od tekstu, który zostanie pokazany i przeczytany. */
    fun wyodrebnij(odpowiedz: String): Wynik {
        val akcje = ArrayList<Akcja>()
        for (m in wzor.findAll(odpowiedz)) {
            akcje.add(Akcja(m.groupValues[1], m.groupValues[2]))
        }
        val tekst = wzor.replace(odpowiedz, "").trim()
        return Wynik(tekst, akcje)
    }

    private fun norm(s: String): String {
        val d = Normalizer.normalize(s.lowercase(Locale("pl", "PL")), Normalizer.Form.NFD)
        return d.replace(Regex("\\p{M}+"), "").replace("ł", "l").replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
    }

    /** Wykonuje akcję bez pytania (aplikacje, timer, budzik, wyszukiwanie). Zwraca krótki opis wyniku. */
    fun wykonaj(c: Context, a: Akcja): String {
        return try {
            when (a.rodzaj) {
                "uruchom" -> uruchom(c, a.argument)
                "timer" -> timer(c, a.argument)
                "budzik" -> budzik(c, a.argument)
                "szukaj" -> szukaj(c, a.argument)
                "zapamietaj" -> {
                    Notatki.dodaj(c, a.argument)
                    "Zapamiętane."
                }
                "przypomnij" -> przypomnij(c, a.argument)
                else -> "Nieznana akcja: " + a.rodzaj
            }
        } catch (e: Exception) {
            "Nie udało się wykonać akcji (" + (e.message ?: a.rodzaj) + ")"
        }
    }

    /** Adres www wolno otworzyć tylko po potwierdzeniu użytkownika (ochrona przed poleceniami ze stron). */
    fun otworzAdres(c: Context, adres: String): String {
        var url = adres.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        val uri = Uri.parse(url)
        if (uri.scheme != "https" && uri.scheme != "http") return "Odrzucono adres."
        val i = Intent(Intent.ACTION_VIEW, uri)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Otwieram stronę."
    }

    private fun uruchom(c: Context, nazwa: String): String {
        val szukana = norm(nazwa)
        if (szukana.isEmpty()) return "Nie podano nazwy aplikacji."
        val pm = c.packageManager
        val glowny = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val lista = pm.queryIntentActivities(glowny, 0)
        var najlepszy: String? = null
        var najlepszaOcena = 0
        for (ri in lista) {
            val etykieta = norm(ri.loadLabel(pm).toString())
            if (etykieta.isEmpty()) continue
            val ocena = when {
                etykieta == szukana -> 3
                etykieta.startsWith(szukana) || szukana.startsWith(etykieta) -> 2
                etykieta.contains(szukana) || szukana.contains(etykieta) -> 1
                else -> 0
            }
            if (ocena > najlepszaOcena) {
                najlepszaOcena = ocena
                najlepszy = ri.activityInfo.packageName
            }
        }
        if (najlepszy == null) return "Nie znalazłem aplikacji: $nazwa."
        val intencja = pm.getLaunchIntentForPackage(najlepszy) ?: return "Nie mogę uruchomić: $nazwa."
        intencja.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intencja)
        return "Uruchamiam: $nazwa."
    }

    private fun timer(c: Context, arg: String): String {
        val czesci = arg.split("|", limit = 2)
        val sek = czesci[0].trim().toIntOrNull() ?: return "Nie zrozumiałem czasu minutnika."
        val opis = if (czesci.size > 1) czesci[1].trim() else "Jimi"
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, sek)
            .putExtra(AlarmClock.EXTRA_MESSAGE, opis)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Minutnik ustawiony na " + (sek / 60) + " min " + (sek % 60) + " s."
    }

    private fun budzik(c: Context, arg: String): String {
        val czesci = arg.split("|", limit = 2)
        val godz = czesci[0].trim().split(":")
        if (godz.size != 2) return "Nie zrozumiałem godziny budzika."
        val g = godz[0].trim().toIntOrNull() ?: return "Nie zrozumiałem godziny budzika."
        val m = godz[1].trim().toIntOrNull() ?: return "Nie zrozumiałem godziny budzika."
        if (g !in 0..23 || m !in 0..59) return "Zła godzina budzika."
        val opis = if (czesci.size > 1) czesci[1].trim() else "Jimi"
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, g)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, opis)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Budzik ustawiony na " + String.format(Locale.US, "%02d:%02d", g, m) + "."
    }

    private fun przypomnij(c: Context, arg: String): String {
        val czesci = arg.split("|", limit = 2)
        var czasOpt: Long? = null
        try {
            czasOpt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(czesci[0].trim())?.time
        } catch (e: Exception) {
            czasOpt = null
        }
        val czas: Long = czasOpt ?: return "Nie zrozumiałem terminu przypomnienia."
        if (czas <= System.currentTimeMillis()) return "Ten termin już minął."
        val tekst = if (czesci.size > 1) czesci[1].trim() else "Przypomnienie"
        val p = Przypomnienia.dodaj(c, czas, tekst)
        return "Przypomnę " + Przypomnienia.opis(p.czas) + "."
    }

    private fun szukaj(c: Context, fraza: String): String {
        if (fraza.isBlank()) return "Nie podano frazy."
        val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, fraza)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return "Szukam: $fraza."
    }
}
