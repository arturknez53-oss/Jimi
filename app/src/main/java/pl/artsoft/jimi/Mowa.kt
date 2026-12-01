package pl.artsoft.jimi

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Czytanie tekstu głosem w dowolnym języku, także poza oknem aplikacji (usługa nasłuchu, tłumacz, kurs). */
object Mowa {
    private var tts: TextToSpeech? = null
    private var gotowy = false
    private var oczekujace: Pair<String, Locale>? = null

    @Synchronized
    fun powiedz(c: Context, tekst: String, jezyk: Locale = Locale("pl", "PL")) {
        val t = tts
        if (t != null && gotowy) {
            t.language = jezyk
            zastosujGlos(c, t)
            t.speak(tekst, TextToSpeech.QUEUE_FLUSH, null, "jimi-mowa")
            return
        }
        oczekujace = Pair(tekst, jezyk)
        if (t == null) {
            tts = TextToSpeech(c.applicationContext) { status ->
                synchronized(this) {
                    gotowy = status == TextToSpeech.SUCCESS
                    val o = oczekujace
                    oczekujace = null
                    if (gotowy && o != null) {
                        tts?.language = o.second
                        tts?.let { zastosujGlos(c.applicationContext, it) }
                        tts?.speak(o.first, TextToSpeech.QUEUE_FLUSH, null, "jimi-mowa")
                    }
                }
            }
        }
    }

    /** Ustawia język mówienia (angielski w trybie nauki) i zwraca tekst do przeczytania (bez polskiego tłumaczenia). */
    fun przygotuj(c: Context, t: TextToSpeech, tekst: String): String {
        return if (Ai.trybJezyka == "en") {
            t.language = Locale.UK
            zastosujGlos(c, t)
            tekst.substringBefore("PL:").trim().ifEmpty { tekst }
        } else {
            t.language = Locale("pl", "PL")
            zastosujGlos(c, t)
            tekst
        }
    }

    private fun pref(c: Context) = c.getSharedPreferences("jimi_glos", Context.MODE_PRIVATE)

    /** Wybrany głos (numer na liście zainstalowanych głosów danego języka); -1 = domyślny systemowy. */
    private fun glosy(t: TextToSpeech, lang: String) =
        try { (t.voices ?: emptySet()).filter { it.locale.language == lang && !it.features.contains("notInstalled") }.sortedBy { it.name } } catch (e: Exception) { emptyList() }

    /** Wysokość głosu: 1.0 = normalna, niżej = brzmi bardziej męsko. */
    fun wysokosc(c: Context): Float = pref(c).getFloat("pitch", 1.0f)
    fun ustawWysokosc(c: Context, p: Float): Float {
        val w = p.coerceIn(0.5f, 1.5f)
        pref(c).edit().putFloat("pitch", w).apply()
        return w
    }

    fun zastosujGlos(c: Context, t: TextToSpeech) {
        try { t.setPitch(wysokosc(c)) } catch (e: Exception) { }
        try {
            val lang = t.language?.language ?: return
            val idx = pref(c).getInt("idx_$lang", -1)
            if (idx < 0) return
            val l = glosy(t, lang)
            if (l.isNotEmpty()) t.voice = l[idx % l.size]
        } catch (e: Exception) { }
    }

    /** Następny głos dla języka [lang] (pl/en); zwraca jego numer (od 1). Wywołanie bez listy zmienia tylko licznik. */
    fun nastepnyGlos(c: Context, lang: String): Int {
        val n = pref(c).getInt("idx_$lang", -1) + 1
        pref(c).edit().putInt("idx_$lang", n).apply()
        return n + 1
    }

    fun domyslnyGlos(c: Context) { pref(c).edit().clear().apply() }

    @Synchronized
    fun cisza() {
        tts?.stop()
    }

    /** True, gdy trwa mówienie (nasłuch nie powinien wtedy łapać głosu Jimiego). */
    fun mowi(): Boolean = tts?.isSpeaking == true
}
