package pl.artsoft.jimi

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Usługa z powiadomieniem i sesją multimedialną: radio gra dalej po zablokowaniu ekranu. */
class PlayerService : MediaSessionService() {

    private var sesja: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        sesja = MediaSession.Builder(this, Odtwarzacz.gracz(this)).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesja

    override fun onDestroy() {
        sesja?.release()
        sesja = null
        super.onDestroy()
    }
}
