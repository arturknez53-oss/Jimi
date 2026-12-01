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
                        tts?.speak(o.first, TextToSpeech.QUEUE_FLUSH, null, "jimi-mowa")
                    }
                }
            }
        }
    }

    /** Ustawia język mówienia (angielski w trybie nauki) i zwraca tekst do przeczytania (bez polskiego tłumaczenia). */
    fun przygotuj(t: TextToSpeech, tekst: String): String {
        return if (Ai.trybJezyka == "en") {
            t.language = Locale.UK
            tekst.substringBefore("PL:").trim().ifEmpty { tekst }
        } else {
            t.language = Locale("pl", "PL")
            tekst
        }
    }

    @Synchronized
    fun cisza() {
        tts?.stop()
    }

    /** True, gdy trwa mówienie (nasłuch nie powinien wtedy łapać głosu Jimiego). */
    fun mowi(): Boolean = tts?.isSpeaking == true
}
