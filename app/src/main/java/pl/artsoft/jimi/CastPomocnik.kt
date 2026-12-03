package pl.artsoft.jimi

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener

/**
 * Wysyłanie zdjęć na telewizor (Android TV/Chromecast) w tej samej sieci Wi-Fi: samo znajduje
 * telewizor, łączy się i wczytuje obraz - bez dotykania telefonu. Trwa to kilka-kilkanaście sekund
 * (wyszukiwanie w sieci), więc działa w tle, a wynik Jimi mówi na głos przez GlosAlert, gdy skończy.
 * © Artur Knez
 */
object CastPomocnik {
    private val ui = Handler(Looper.getMainLooper())
    private const val LIMIT_SZUKANIA_MS = 10_000L
    private const val LIMIT_LACZENIA_MS = 10_000L

    fun wyslijObraz(c: Context, url: String, tytul: String) {
        val app = c.applicationContext
        ui.post { wyszukajIWyslij(app, url, tytul) }
    }

    private fun selektor(): MediaRouteSelector =
        MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
            .build()

    private fun wyszukajIWyslij(c: Context, url: String, tytul: String) {
        val ctx = try { CastContext.getSharedInstance(c) } catch (e: Exception) {
            GlosAlert.powiedz(c, "Nie mam usług Google Play do rzutowania na telewizor.")
            return
        }
        val router = MediaRouter.getInstance(c)
        val selector = selektor()

        var zrobione = false
        lateinit var wycofaj: () -> Unit
        val limit = Runnable {
            if (zrobione) return@Runnable
            zrobione = true
            wycofaj()
            GlosAlert.powiedz(c, "Nie znalazłem telewizora w sieci Wi-Fi.")
        }

        fun wybierz(route: MediaRouter.RouteInfo) {
            if (zrobione) return
            zrobione = true
            wycofaj()
            router.selectRoute(route)
            polaczSesje(c, ctx, url, tytul)
        }

        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(r: MediaRouter, route: MediaRouter.RouteInfo) {
                if (route.matchesSelector(selector) && route.isEnabled) wybierz(route)
            }
            override fun onRouteChanged(r: MediaRouter, route: MediaRouter.RouteInfo) {
                if (route.matchesSelector(selector) && route.isEnabled) wybierz(route)
            }
        }
        wycofaj = { ui.removeCallbacks(limit); router.removeCallback(callback) }
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        ui.postDelayed(limit, LIMIT_SZUKANIA_MS)

        // telewizor mógł już być widoczny (znaleziony wcześniej) - nie czekamy wtedy na "nowy" wpis
        val juzWidoczny = router.routes.firstOrNull { it.matchesSelector(selector) && it.isEnabled }
        if (juzWidoczny != null) wybierz(juzWidoczny)
    }

    private fun polaczSesje(c: Context, ctx: CastContext, url: String, tytul: String) {
        val mgr = ctx.sessionManager
        val juz = mgr.currentCastSession
        if (juz != null && juz.isConnected) { zaladujObraz(c, juz, url, tytul); return }

        var zrobione = false
        val limit = Runnable {
            if (zrobione) return@Runnable
            zrobione = true
            GlosAlert.powiedz(c, "Nie udało się połączyć z telewizorem.")
        }

        val listener = object : SessionManagerListener<CastSession> {
            private fun koniec(sesja: CastSession?) {
                if (zrobione) return
                zrobione = true
                ui.removeCallbacks(limit)
                mgr.removeSessionManagerListener(this, CastSession::class.java)
                if (sesja != null) zaladujObraz(c, sesja, url, tytul)
                else GlosAlert.powiedz(c, "Nie udało się połączyć z telewizorem.")
            }
            override fun onSessionStarted(session: CastSession, sessionId: String) = koniec(session)
            override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = koniec(session)
            override fun onSessionStartFailed(session: CastSession, error: Int) = koniec(null)
            override fun onSessionResumeFailed(session: CastSession, error: Int) = koniec(null)
            override fun onSessionEnded(session: CastSession, error: Int) {}
            override fun onSessionSuspended(session: CastSession, reason: Int) {}
            override fun onSessionStarting(session: CastSession) {}
            override fun onSessionEnding(session: CastSession) {}
            override fun onSessionResuming(session: CastSession, sessionId: String) {}
        }
        mgr.addSessionManagerListener(listener, CastSession::class.java)
        ui.postDelayed(limit, LIMIT_LACZENIA_MS)
    }

    private fun zaladujObraz(c: Context, session: CastSession, url: String, tytul: String) {
        val client = session.remoteMediaClient
        if (client == null) { GlosAlert.powiedz(c, "Telewizor się połączył, ale nie mogę wysłać obrazu."); return }
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_PHOTO)
        metadata.putString(MediaMetadata.KEY_TITLE, tytul)
        val info = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_NONE)
            .setContentType("image/jpeg")
            .setMetadata(metadata)
            .build()
        client.load(MediaLoadRequestData.Builder().setMediaInfo(info).build())
        GlosAlert.powiedz(c, "Wysłałem obraz na telewizor.")
    }
}
