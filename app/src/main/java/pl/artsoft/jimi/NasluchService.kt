package pl.artsoft.jimi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Nasłuch na hasło „Jimi”: usługa pierwszoplanowa z mikrofonem. Rozpoznawanie mowy w pętli szuka słowa „Jimi”;
 * po nim Jimi mówi „Słucham.”, bierze jedno polecenie i wykonuje je (najpierw moduły lokalne, potem AI).
 * To nie jest silnik słowa-klucza, więc zużywa więcej baterii i może piszczeć przy każdym cyklu.
 */
class NasluchService : Service() {

    private val glowny = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    private var czekaNaPolecenie = false
    private var dziala = false
    private var wyniki = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == AKCJA_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        zacznijPierwszoplanowo()
        if (!dziala) {
            dziala = true
            Ustawienia.zapisz(this, "naslich_wlaczony", "tak")
            glowny.post { sluchaj() }
        }
        return START_STICKY
    }

    private fun zacznijPierwszoplanowo() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Nasłuch na hasło Jimi", NotificationManager.IMPORTANCE_LOW))
        val otwarcie = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, NasluchService::class.java).setAction(AKCJA_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jimi słucha hasła „Jimi”")
            .setContentText("Dotknij, żeby otworzyć. Wyłączenie: przycisk poniżej.")
            .setContentIntent(otwarcie)
            .addAction(Notification.Action.Builder(null, "Wyłącz nasłuch", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(ID, n)
        }
    }

    private fun sluchaj() {
        if (!dziala) return
        if (Mowa.mowi()) {
            glowny.postDelayed({ sluchaj() }, 700)
            return
        }
        sr?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}

            override fun onResults(results: Bundle?) {
                val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                wyniki++
                if (!l.isNullOrEmpty()) obsluz(l)
                else ponow(400)
            }

            override fun onError(error: Int) {
                val opoznienie = when (error) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1500L
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        stopSelf()
                        return
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 4000L
                    else -> 400L
                }
                ponow(opoznienie)
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        r.startListening(i)
    }

    private fun ponow(po: Long) {
        glowny.postDelayed({ sluchaj() }, po)
    }

    private val haslo = Regex("(?:^| )(?:jimi|jimmy|jimy|dzimi|dzimmi|gimi|gimmy|dzimy)(?: |$)")

    private fun obsluz(alternatywy: List<String>) {
        if (czekaNaPolecenie) {
            czekaNaPolecenie = false
            Odtwarzacz.przyciszNaMowe(false)
            wykonaj(alternatywy[0])
            return
        }
        // szukamy hasła w najlepszej i w alternatywnych transkrypcjach
        for (t in alternatywy) {
            val n = Tekst.norm(t)
            val m = haslo.find(n) ?: continue
            val po = n.substring(m.range.last + 1).trim()
            if (po.isNotEmpty()) {
                wykonaj(po)
            } else {
                czekaNaPolecenie = true
                Odtwarzacz.przyciszNaMowe(true)
                Mowa.powiedz(this, "Słucham.")
                ponow(1200)
            }
            return
        }
        ponow(150)
    }

    private fun wykonaj(tekst: String) {
        val app = applicationContext
        Thread {
            var odp: String
            try {
                val lokalna = Moduly.sprobuj(app, tekst)
                if (lokalna != null) {
                    odp = lokalna
                } else {
                    val dostawcy = Ustawienia.dostawcy(app)
                    if (dostawcy.isEmpty()) {
                        odp = "Brak klucza API."
                    } else {
                        Ai.kontekst = Notatki.dlaAi(app)
                        val o = Ai.zapytaj(dostawcy, listOf(Wiad("user", tekst)))
                        val w = Akcje.wyodrebnij(o.tekst)
                        odp = if (w.tekst.isBlank() && w.akcje.isNotEmpty()) "Dobrze." else w.tekst
                        for (a in w.akcje) if (a.rodzaj != "otworz") Akcje.wykonaj(app, a)
                    }
                }
            } catch (e: Exception) {
                odp = e.message ?: "Nie udało się."
            }
            glowny.post {
                Mowa.powiedz(app, odp)
                ponow(1500)
            }
        }.start()
    }

    override fun onDestroy() {
        dziala = false
        Ustawienia.zapisz(this, "naslich_wlaczony", "nie")
        glowny.removeCallbacksAndMessages(null)
        sr?.destroy()
        sr = null
        Odtwarzacz.przyciszNaMowe(false)
        super.onDestroy()
    }

    companion object {
        const val KANAL = "naslich"
        const val ID = 4411
        const val AKCJA_STOP = "pl.artsoft.jimi.NASLUCH_STOP"

        fun wlacz(c: Context) {
            c.startForegroundService(Intent(c, NasluchService::class.java))
        }

        fun wylacz(c: Context) {
            c.stopService(Intent(c, NasluchService::class.java))
        }

        fun dziala(c: Context): Boolean = Ustawienia.pobierz(c, "naslich_wlaczony") == "tak"
    }
}
