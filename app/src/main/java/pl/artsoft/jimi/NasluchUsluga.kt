package pl.artsoft.jimi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Czuwanie w tle, także przy wyłączonym ekranie: słucha hasła "Jimi", odpowiada na głos
 * i wykonuje polecenia (minutnik, budzik, notatki, przypomnienia, uruchamianie aplikacji).
 * Działa, gdy okno Jimiego nie jest na ekranie; po otwarciu aplikacji nasłuch przejmuje MainActivity.
 */
class NasluchUsluga : Service() {

    companion object {
        private const val KANAL = "czuwanie"
        private const val ID = 77

        /** Czy usługa żyje w tym procesie (po zabiciu procesu wraca do false). */
        @Volatile var zyje = false

        /** Czy okno Jimiego jest na ekranie (wtedy nasłuch prowadzi MainActivity). */
        @Volatile var appWidoczna = false

        /** Chwila ostatniego startForegroundService: stopService przed startForeground() kończy się awarią systemu. */
        @Volatile private var startMs = 0L

        fun start(c: Context) {
            startMs = System.currentTimeMillis()
            try {
                val i = Intent(c, NasluchUsluga::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } catch (e: Exception) {
                // system nie pozwolił uruchomić usługi (np. aplikacja już nie jest na ekranie)
                Ustawienia.zapisz(c, "czuw_blad_startu", CzuwanieStraznik.czas() + " " + e.javaClass.simpleName)
            }
        }

        /** Start z tła (strażnik, restart telefonu). Zwraca false, gdy Android odmówił. */
        fun startZeStrazy(c: Context): Boolean {
            startMs = System.currentTimeMillis()
            return try {
                val i = Intent(c, NasluchUsluga::class.java)
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
                true
            } catch (e: Exception) {
                Ustawienia.zapisz(c, "czuw_blad_startu", CzuwanieStraznik.czas() + " " + e.javaClass.simpleName)
                false
            }
        }

        fun stop(c: Context) {
            // usługa jest dopiero uruchamiana (nie zdążyła wywołać startForeground): zatrzymujemy ją chwilę później
            val swiezy = !zyje && System.currentTimeMillis() - startMs < 6000
            val zatrzymaj = Runnable {
                try { c.stopService(Intent(c, NasluchUsluga::class.java)) } catch (e: Exception) { }
            }
            if (swiezy) Handler(Looper.getMainLooper()).postDelayed(zatrzymaj, 2500) else zatrzymaj.run()
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private var nasluch: Nasluch? = null
    private var tts: TextToSpeech? = null
    private var ttsGotowy = false
    private var zajety = false
    private val historia = ArrayList<Wiad>()

    override fun onBind(intent: Intent?): IBinder? = null

    private var blokada: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        // jeśli poprzednia instancja zniknęła bez onDestroy, system zabił proces
        if (Ustawienia.pobierz(this, "czuw_zywa", "") == "1") {
            Ustawienia.zapisz(this, "czuw_zabita", CzuwanieStraznik.czas())
            Ustawienia.zapisz(this, "czuw_zabita_ile", ((Ustawienia.pobierz(this, "czuw_zabita_ile", "0").toIntOrNull() ?: 0) + 1).toString())
        }
        Ustawienia.zapisz(this, "czuw_zywa", "1")
        zyje = true
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(KANAL, "Czuwanie Jimiego", NotificationManager.IMPORTANCE_LOW))
        }
        val otworz = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jimi czuwa")
            .setContentText("Powiedz „Jimi”, żeby go obudzić.")
            .setContentIntent(otworz)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(ID, n)
            }
        } catch (e: Exception) {
            Ustawienia.zapisz(this, "czuw_blad_startu", CzuwanieStraznik.czas() + " " + e.javaClass.simpleName)
            CzuwanieStraznik.powiadom(this)
            Ustawienia.zapisz(this, "czuw_zywa", "0")
            zyje = false
            stopSelf()
            return
        }
        // procesor nie zasypia między kolejnymi sesjami rozpoznawania (ustawienie w Czuwaniu, domyślnie włączone)
        if (Ustawienia.pobierz(this, "czuw_wakelock", "0") == "1") {
            try {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                blokada = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jimi:czuwanie").also { it.setReferenceCounted(false); it.acquire() }
            } catch (e: Exception) { }
        }
        CzuwanieStraznik.zaplanuj(this)
        ZegarekMost.start(this)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("pl", "PL"))
                ttsGotowy = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { oddajFokusMowy(); ui.post { nasluch?.wznow() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { oddajFokusMowy(); ui.post { nasluch?.wznow() } }
                })
            }
        }
        nasluch = Nasluch(this, { t -> obsluz(t) }, { }, { powiedz("Słucham.") }, { powiedz("Śpię.") })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        nasluch?.start()
        return START_STICKY
    }

    override fun onDestroy() {
        zyje = false
        Ustawienia.zapisz(this, "czuw_zywa", "0")
        try { blokada?.let { if (it.isHeld) it.release() } } catch (e: Exception) { }
        if (!appWidoczna) ZegarekMost.stop(this)
        nasluch?.stop()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    /** Gdyby mowa nie zgłosiła końca (błąd TTS), po 25 s i tak wracamy do słuchania, żeby Jimi nie ogłuchł. */
    private val wznowAwaryjnie = Runnable { if (nasluch?.wPauzie() == true) nasluch?.wznow() }

    private var fokusMowy: AudioFocusRequest? = null

    /**
     * Rozpoznawanie mowy (usługa systemowa/Google) czasem trzyma fokus audio jeszcze chwilę po
     * anulowaniu, przez co mowa Jimiego milczy, dopóki ktoś nie naciśnie fizycznie przycisku
     * głośności (co wymusza ponowną ocenę fokusu przez system). Żądanie WŁASNEGO fokusu tuż przed
     * mówieniem robi to samo programowo - powinno wyprzeć/zresetować ewentualnego "zawieszonego" posiadacza.
     */
    private fun zdobadzFokusMowy() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= 26) {
                val atrybuty = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(atrybuty)
                    .build()
                fokusMowy = f
                am.requestAudioFocus(f)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        } catch (e: Exception) { }
    }

    private fun oddajFokusMowy() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= 26) {
                fokusMowy?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (e: Exception) { }
    }

    private fun powiedz(tekst: String) {
        if (ttsGotowy) {
            // na czas mowy wyłączamy rozpoznawanie i odciszamy strumienie (rozpoznawanie je wyciszało, przez co głośnik milczał do naciśnięcia klawisza głośności)
            nasluch?.pauzuj()
            ui.removeCallbacks(wznowAwaryjnie)
            ui.postDelayed(wznowAwaryjnie, 25_000L)
            zdobadzFokusMowy()
            tts?.let { it.speak(Mowa.przygotuj(applicationContext, it, tekst), TextToSpeech.QUEUE_FLUSH, null, "jimi") }
        } else {
            nasluch?.wznow()
        }
    }

    /** Na chwilę zapala ekran, żeby uruchomiona aplikacja była widoczna. */
    @Suppress("DEPRECATION")
    private fun zapalEkran() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "jimi:ekran"
            )
            wl.acquire(8000)
        } catch (e: Exception) { }
    }

    private fun obsluz(tekst: String) {
        if (Nasluch.STOP.matches(Tekst.norm(tekst).trim().removePrefix("jimi "))) {
            tts?.stop()
            try { Odtwarzacz.stop() } catch (e: Exception) { }
            zajety = false
            nasluch?.wznow()
            return
        }
        if (zajety) return
        nasluch?.aktywnosc()
        if (!Ustawienia.notatkiDlaAi(this)) {
            val lokalna = Pamiec.lokalnaOdpowiedz(this, tekst)
            if (lokalna != null) {
                powiedz(lokalna)
                return
            }
        }
        zajety = true
        nasluch?.sluchajStopu()
        historia.add(Wiad("user", tekst))
        while (historia.size > 12) historia.removeAt(0)
        while (historia.isNotEmpty() && historia[0].rola != "user") historia.removeAt(0)
        val dostawcy = Ustawienia.dostawcy(this)
        val kopia = ArrayList(historia)
        Ai.dodatek = if (Ustawienia.notatkiDlaAi(this)) Pamiec.kontekst(this) else ""
        val app = applicationContext
        Thread {
            try {
                val lokalna = Moduly.sprobuj(app, tekst)
                if (lokalna != null) {
                    ui.post {
                        historia.add(Wiad("assistant", lokalna))
                        zajety = false
                        powiedz(lokalna)
                    }
                    return@Thread
                }
                Ai.dodatek += try { WiedzaModul.kontekst(app, tekst) } catch (e: Exception) { "" }
                Ai.dodatek += Podrecznik.kontekst(app, tekst)
                val o = Ai.zapytaj(dostawcy, kopia)
                val w = Akcje.wyodrebnij(o.tekst)
                val pokaz = if (w.tekst.isBlank() && w.akcje.isNotEmpty()) "Dobrze." else w.tekst
                ui.post {
                    historia.add(Wiad("assistant", pokaz))
                    zajety = false
                    val wyniki = ArrayList<String>()
                    for (a in w.akcje) {
                        if (a.rodzaj == "otworz") {
                            wyniki.add("Adresy www otwieram tylko w aplikacji.")
                        } else {
                            if (a.rodzaj == "uruchom" || a.rodzaj == "szukaj") zapalEkran()
                            wyniki.add(Akcje.wykonaj(this, a))
                        }
                    }
                    powiedz(pokaz)
                }
            } catch (e: Exception) {
                ui.post {
                    if (historia.isNotEmpty() && historia.last().rola == "user") historia.removeAt(historia.size - 1)
                    zajety = false
                    powiedz("Nie udało się uzyskać odpowiedzi.")
                }
            }
        }.start()
    }
}
