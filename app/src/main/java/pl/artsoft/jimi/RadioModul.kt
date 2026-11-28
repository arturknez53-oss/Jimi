package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager

object RadioModul : Modul {
    override val id = "radio"
    override val nazwa = "Radio"
    override val ikona = "📻"
    override val przyklady = listOf(
        "włącz radio",
        "włącz radio RMF / włącz Eska Rock / włącz Radio Zet",
        "wyłącz radio",
        "następna stacja / poprzednia stacja",
        "głośniej / ciszej",
        "co teraz gra",
        "jakie mam stacje"
    )

    private val pomijane = setOf(
        "jimi", "radio", "radia", "radiu", "stacje", "stacja", "stacji", "mi", "prosze", "na", "w", "z",
        "moje", "to", "ta", "jakies", "jakis"
    )

    fun graj(c: Context, s: Stacja) {
        Odtwarzacz.graj(c, s.url, s.nazwa)
        Ustawienia.zapisz(c, "radio_ostatnia", s.nazwa)
    }

    private fun przesun(c: Context, kierunek: Int): String {
        val l = Stacje.lista(c)
        if (l.isEmpty()) return "Nie mam żadnych stacji."
        val i = l.indexOfFirst { it.nazwa == Odtwarzacz.stacja }
        val nowy = if (i < 0) (if (kierunek > 0) 0 else l.size - 1) else (i + kierunek + l.size) % l.size
        graj(c, l[nowy])
        return "Włączam: " + l[nowy].nazwa + "."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:wylacz|zatrzymaj|zgas|stop|koniec)\\b.*\\bradi")) { _, _ ->
            Odtwarzacz.stop()
            "Wyłączam radio."
        },
        Polecenie(Regex("^(?:stop|cisza|zatrzymaj)$")) { _, _ ->
            if (Odtwarzacz.stan != "stop") {
                Odtwarzacz.stop()
                "Zatrzymane."
            } else null
        },
        Polecenie(Regex("\\b(?:nastepna|kolejna|nastepne|zmien)\\b.*\\bstacj")) { c, _ -> przesun(c, 1) },
        Polecenie(Regex("\\bpoprzedni\\w*\\b.*\\bstacj")) { c, _ -> przesun(c, -1) },
        Polecenie(Regex("\\bco (?:teraz |to |sie )?(?:gra|leci)\\b|\\bjaki to (?:utwor|kawalek|piosenka)")) { _, _ ->
            when {
                Odtwarzacz.stan == "stop" -> "Radio teraz nie gra."
                Odtwarzacz.teraz.isNotBlank() -> "Na stacji " + Odtwarzacz.stacja + " gra: " + Odtwarzacz.teraz + "."
                else -> "Gra stacja " + Odtwarzacz.stacja + ", ale nie podaje tytułu utworu."
            }
        },
        Polecenie(Regex("\\b(?:glosniej|podglosnij|ciszej|sciszyj)\\b")) { c, d ->
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val gora = d.n.contains("glosniej") || d.n.contains("podglosnij")
            repeat(2) {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (gora) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
            }
            if (gora) "Głośniej." else "Ciszej."
        },
        Polecenie(Regex("\\b(?:jakie|lista|wymien|pokaz)\\b.*\\bstacj")) { c, _ ->
            "Mam stacje: " + Stacje.lista(c).joinToString(", ") { it.nazwa } + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:wlacz|wlaczyc|pusc|puscic|graj|zagraj|odtwarzaj|uruchom|odpal)\\s+(.*)$")) { c, d ->
            val wszystkie = Tekst.slowa(d.grupa(1))
            val maRadio = wszystkie.any { it == "radio" || it == "radia" || it == "stacje" || it == "stacja" }
            if (wszystkie.any { it == "tv" || it.startsWith("telewizj") || it.startsWith("telewizor") }) return@Polecenie null
            val slowa = wszystkie.filter { it !in pomijane }
            if (slowa.isEmpty()) {
                if (!maRadio) return@Polecenie null
                val s = Stacje.ostatnia(c) ?: return@Polecenie "Nie mam żadnych stacji."
                graj(c, s)
                "Włączam: " + s.nazwa + "."
            } else {
                val s = Stacje.znajdz(c, slowa)
                if (s != null) {
                    graj(c, s)
                    "Włączam: " + s.nazwa + "."
                } else if (maRadio) {
                    "Nie znalazłem stacji „" + slowa.joinToString(" ") + "”. Powiedz „jakie mam stacje”."
                } else null
            }
        }
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, RadioActivity::class.java))
    }
}
