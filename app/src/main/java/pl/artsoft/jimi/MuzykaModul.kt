package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/** Muzyka z telefonu: otwiera Samsung Music i steruje odtwarzaniem klawiszami multimedialnymi. */
object MuzykaModul : Modul {
    override val id = "muzyka"
    override val nazwa = "Muzyka"
    override val ikona = "🎵"
    override val przyklady = listOf(
        "puść muzykę (otwiera Samsung Music i włącza odtwarzanie)",
        "pauza / zatrzymaj muzykę",
        "wznów muzykę",
        "następny utwór",
        "poprzedni utwór"
    )

    /** Pakiet odtwarzacza (domyślnie Samsung Music); można zmienić w ustawieniach. */
    private const val SAMSUNG_MUSIC = "com.sec.android.app.music"

    private val glowny = Handler(Looper.getMainLooper())

    fun klawisz(c: Context, kod: Int) {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, kod))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, kod))
    }

    private fun pakiet(c: Context): String =
        Ustawienia.pobierz(c, "pakiet_muzyki", SAMSUNG_MUSIC).ifBlank { SAMSUNG_MUSIC }

    private fun wlacz(c: Context): String {
        val app = c.applicationContext
        Odtwarzacz.stop() // radio internetowe nie gra razem z muzyką
        val pm = app.packageManager
        val intencja = pm.getLaunchIntentForPackage(pakiet(app))
            ?: return "Nie widzę aplikacji Samsung Music na tym telefonie. Pakiet można zmienić w ustawieniach."
        intencja.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intencja)
        // po chwili wysyłamy „odtwarzaj”; jeśli nic nie gra, próbujemy jeszcze raz
        glowny.postDelayed({ klawisz(app, KeyEvent.KEYCODE_MEDIA_PLAY) }, 1800)
        glowny.postDelayed({
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (!am.isMusicActive) klawisz(app, KeyEvent.KEYCODE_MEDIA_PLAY)
        }, 3800)
        return "Włączam muzykę w Samsung Music."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(
            Regex("^(?:jimi )?(?:wlacz|pusc|graj|zagraj|odtworz|odpal|uruchom)\\s+(?:mi\\s+)?(?:jakas\\s+|troche\\s+|moja\\s+)?(?:muzyke|muzyczke|piosenke|piosenki|utwory|mp3|samsung music|odtwarzacz muzyki|odtwarzacz)$")
        ) { c, _ -> wlacz(c) },
        Polecenie(Regex("^(?:jimi )?(?:pauza|zapauzuj|zatrzymaj muzyke|wylacz muzyke|zgas muzyke|stop muzyka)$")) { c, _ ->
            klawisz(c, KeyEvent.KEYCODE_MEDIA_PAUSE)
            "Pauza."
        },
        Polecenie(Regex("^(?:jimi )?(?:wznow|wznow muzyke|graj dalej|kontynuuj)$")) { c, _ ->
            klawisz(c, KeyEvent.KEYCODE_MEDIA_PLAY)
            "Wznawiam."
        },
        Polecenie(Regex("\\b(?:nastepny|nastepna|kolejny|kolejna|nastepne)\\b.*\\b(?:utwor|piosenk\\w*|kawalek|numer)\\b")) { c, _ ->
            klawisz(c, KeyEvent.KEYCODE_MEDIA_NEXT)
            "Następny utwór."
        },
        Polecenie(Regex("\\b(?:poprzedni|poprzednia|poprzednie)\\b.*\\b(?:utwor|piosenk\\w*|kawalek|numer)\\b")) { c, _ ->
            klawisz(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "Poprzedni utwór."
        }
    )

    override fun otworz(a: Activity) {
        wlacz(a)
    }
}
