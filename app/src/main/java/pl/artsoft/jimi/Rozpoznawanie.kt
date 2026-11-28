package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Rozpoznawanie mowy w samej aplikacji (bez systemowego okna): na żywo pokazuje, co słyszy,
 * zapisuje alternatywy do dziennika, żeby dało się ustalić, czy błąd jest w rozpoznaniu, czy w rozumieniu.
 */
class Rozpoznawanie(
    private val a: Activity,
    private val naCzesciowy: (String) -> Unit,
    private val naWynik: (String, List<String>, FloatArray?) -> Unit,
    private val naKoniec: (String?) -> Unit
) {
    private var sr: SpeechRecognizer? = null

    fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(a)) {
            naKoniec("Ten telefon nie ma rozpoznawania mowy.")
            return
        }
        sr?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(a)
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                val l = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!l.isNullOrEmpty()) naCzesciowy(l[0])
            }

            override fun onResults(results: Bundle?) {
                val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val pewnosc = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                if (l.isNullOrEmpty()) {
                    naKoniec("Nic nie usłyszałem.")
                } else {
                    zapisz(a, l, pewnosc)
                    naWynik(l[0], l.drop(1), pewnosc)
                }
            }

            override fun onError(error: Int) {
                val opis = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nic nie usłyszałem."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Brak sieci do rozpoznawania mowy."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Brak zgody na mikrofon."
                    SpeechRecognizer.ERROR_AUDIO -> "Błąd mikrofonu."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Rozpoznawanie jest zajęte, spróbuj za chwilę."
                    else -> "Błąd rozpoznawania mowy (kod $error)."
                }
                naKoniec(opis)
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pl-PL")
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.packageName)
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        r.startListening(i)
    }

    /** Kończy nagrywanie i zwraca to, co już rozpoznano. */
    fun zatrzymaj() {
        sr?.stopListening()
    }

    fun zwolnij() {
        sr?.destroy()
        sr = null
    }

    companion object {
        private const val DZIENNIK = "rozpoznawanie.log"

        fun zapisz(c: Context, alt: List<String>, pewnosc: FloatArray?) {
            try {
                val f = File(c.filesDir, DZIENNIK)
                if (f.exists() && f.length() > 100_000) {
                    val ogon = f.readText().takeLast(40_000)
                    f.writeText(ogon)
                }
                val czas = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val p = if (pewnosc != null && pewnosc.isNotEmpty()) String.format(Locale.US, "%.2f", pewnosc[0]) else "?"
                f.appendText(czas + " | " + alt[0] + " (" + p + ")" + (if (alt.size > 1) " | inne: " + alt.drop(1).joinToString(" ; ") else "") + "\n")
            } catch (e: Exception) {
                // dziennik jest tylko pomocniczy
            }
        }

        fun ostatnie(c: Context, ile: Int): String {
            val f = File(c.filesDir, DZIENNIK)
            if (!f.exists()) return "Dziennik rozpoznawania jest pusty."
            return f.readLines().takeLast(ile).joinToString("\n")
        }
    }
}
