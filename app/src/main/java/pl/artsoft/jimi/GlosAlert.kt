package pl.artsoft.jimi

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Krótkie, samodzielne zapowiedzi ważnych zdarzeń (np. SMS od operatora o końcu danych lub ważności karty),
 * niezależne od głównego nasłuchu - działają, nawet gdy nikt akurat nie rozmawia z Jimim. © Artur Knez
 */
object GlosAlert {
    fun powiedz(c: Context, tekst: String) {
        val app = c.applicationContext
        var tts: TextToSpeech? = null
        tts = TextToSpeech(app) { status ->
            val t = tts
            if (status == TextToSpeech.SUCCESS && t != null) {
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { try { t.shutdown() } catch (e: Exception) { } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { try { t.shutdown() } catch (e: Exception) { } }
                })
                t.speak(Mowa.przygotuj(app, t, tekst), TextToSpeech.QUEUE_ADD, null, "jimi_alert_" + System.currentTimeMillis())
            } else {
                try { t?.shutdown() } catch (e: Exception) { }
            }
        }
    }
}
