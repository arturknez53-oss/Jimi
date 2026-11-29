package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Wspólny odtwarzacz strumieni (radio, później także miś, TV i muzyka z gier).
 * Jeden ExoPlayer na cały proces; metody można wołać z dowolnego wątku.
 */
object Odtwarzacz {

    private val glowny = Handler(Looper.getMainLooper())
    private var gracz: ExoPlayer? = null
    private val sluchacze = ArrayList<() -> Unit>()

    @Volatile var stacja: String = ""
    @Volatile var teraz: String = ""
    @Volatile var stan: String = "stop" // stop, laduje, gra, blad

    /** Radio gra albo się ładuje (także gdy system chwilowo je wstrzymał). */
    fun graRadio(): Boolean = stan == "gra" || stan == "laduje"
    @Volatile var blad: String = ""

    /** Tylko z wątku głównego. */
    fun gracz(c: Context): ExoPlayer {
        gracz?.let { return it }
        val app = c.applicationContext
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Jimi/1.0 (Android)")
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
        val p = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(app, http)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> if (p.playWhenReady) stan = "laduje"
                    Player.STATE_READY -> if (p.playWhenReady) stan = "gra"
                    Player.STATE_ENDED -> stan = "stop"
                    else -> {}
                }
                powiadom()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // pauza z powiadomienia lub przyciskiem to koniec grania; chwilowa utrata fokusu nim nie jest
                if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS &&
                    reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                ) stan = "stop"
                powiadom()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    stan = "gra"
                    blad = ""
                }
                powiadom()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val t = mediaMetadata.title?.toString() ?: ""
                teraz = if (t.isNotBlank() && t != stacja) t else ""
                powiadom()
            }

            override fun onPlayerError(error: PlaybackException) {
                stan = "blad"
                blad = "stacja nie odpowiada (" + error.errorCodeName + ")"
                powiadom()
            }
        })
        gracz = p
        return p
    }

    fun graj(c: Context, url: String, nazwa: String) {
        val app = c.applicationContext
        glowny.post {
            try {
                app.startService(Intent(app, PlayerService::class.java))
            } catch (e: Exception) {
                // bez usługi gra dalej, tylko bez powiadomienia
            }
            // nasłuch mógł wyciszyć strumień muzyki (żeby nie piszczał) - radio musi go odblokować
            try {
                val am = app.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                if (am.isStreamMute(android.media.AudioManager.STREAM_MUSIC))
                    am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_UNMUTE, 0)
            } catch (e: Exception) { }
            val p = gracz(app)
            stacja = nazwa
            teraz = ""
            stan = "laduje"
            blad = ""
            val meta = MediaMetadata.Builder().setTitle(nazwa).setArtist("Jimi").build()
            p.setMediaItem(MediaItem.Builder().setUri(url).setMediaMetadata(meta).build())
            p.prepare()
            p.playWhenReady = true
            powiadom()
        }
    }

    fun stop() {
        glowny.post {
            gracz?.let {
                it.stop()
                it.clearMediaItems()
            }
            stacja = ""
            teraz = ""
            stan = "stop"
            blad = ""
            powiadom()
        }
    }

    /** Ścisza radio na czas mówienia użytkownika. */
    fun przyciszNaMowe(tak: Boolean) {
        glowny.post { gracz?.volume = if (tak) 0.2f else 1f }
    }

    fun dodajSluchacza(f: () -> Unit) {
        sluchacze.add(f)
    }

    fun usunSluchacza(f: () -> Unit) {
        sluchacze.remove(f)
    }

    private fun powiadom() {
        for (s in ArrayList(sluchacze)) s()
    }
}
