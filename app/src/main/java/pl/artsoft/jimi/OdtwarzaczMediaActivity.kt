package pl.artsoft.jimi

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Odtwarzacz plików mp3 i filmów (z telefonu albo z adresu w internecie: mp4, mp3, strumienie m3u8). Otwiera się poleceniem
 * „odtwórz mp3” / „film z internetu” albo z innej aplikacji („Otwórz za pomocą Jimi”). Linków YouTube nie odtwarza (otwiera je w YouTube). © Artur Knez
 */
class OdtwarzaczMediaActivity : Activity() {
    private var gracz: ExoPlayer? = null
    private var biezacyUri: Uri? = null
    private var proby = 0
    private val LIMIT_PROB = 8
    private lateinit var tytul: TextView
    private lateinit var czas: TextView
    private lateinit var suwak: SeekBar
    private lateinit var grajBt: Button
    private lateinit var powierzchnia: SurfaceView
    private lateinit var ramkaWideo: FrameLayout
    private lateinit var pasek: LinearLayout
    private lateinit var pasek2: LinearLayout
    private var wideoSzer = 0
    private var wideoWys = 0
    private val h = Handler(Looper.getMainLooper())
    private var przeciaga = false
    private val tyk = object : Runnable {
        override fun run() {
            val g = gracz
            if (g != null && !przeciaga && g.duration > 0) {
                suwak.max = (g.duration / 1000).toInt(); suwak.progress = (g.currentPosition / 1000).toInt()
                czas.text = fmt(g.currentPosition) + " / " + fmt(g.duration)
            }
            h.postDelayed(this, 500)
        }
    }
    private fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

    /** Ustawia rozmiar SurfaceView tak, by obraz miescil sie w ramce z zachowaniem proporcji (bez rozciagania). */
    private fun dopasujWideo() {
        val kw = ramkaWideo.width; val kh = ramkaWideo.height
        if (kw <= 0 || kh <= 0 || wideoSzer <= 0 || wideoWys <= 0) return
        val skala = minOf(kw.toFloat() / wideoSzer, kh.toFloat() / wideoWys)
        val nw = (wideoSzer * skala).toInt().coerceAtLeast(1)
        val nh = (wideoWys * skala).toInt().coerceAtLeast(1)
        val lp = powierzchnia.layoutParams as FrameLayout.LayoutParams
        if (lp.width != nw || lp.height != nh) {
            lp.width = nw; lp.height = nh; lp.gravity = Gravity.CENTER
            powierzchnia.layoutParams = lp
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dp = resources.displayMetrics.density
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setBackgroundColor(Color.BLACK)
        tytul = TextView(this); tytul.setTextColor(Color.WHITE); tytul.textSize = 18f; tytul.gravity = Gravity.CENTER
        tytul.setPadding((12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt()); tytul.text = "Odtwarzacz"
        root.addView(tytul)
        ramkaWideo = FrameLayout(this); ramkaWideo.setBackgroundColor(Color.BLACK)
        powierzchnia = SurfaceView(this)
        ramkaWideo.addView(powierzchnia, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        root.addView(ramkaWideo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        ramkaWideo.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() { dopasujWideo() }
        })
        czas = TextView(this); czas.setTextColor(Color.parseColor("#B8C2CC")); czas.textSize = 16f; czas.gravity = Gravity.CENTER; czas.text = "0:00 / 0:00"
        root.addView(czas)
        suwak = SeekBar(this)
        suwak.setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        suwak.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { if (u) czas.text = fmt(p * 1000L) }
            override fun onStartTrackingTouch(s: SeekBar) { przeciaga = true }
            override fun onStopTrackingTouch(s: SeekBar) { gracz?.seekTo(s.progress * 1000L); przeciaga = false }
        })
        root.addView(suwak)
        pasek = LinearLayout(this); pasek.orientation = LinearLayout.HORIZONTAL; pasek.setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), (6 * dp).toInt())
        fun bt(t: String, k: (Button) -> Unit): Button {
            val x = Button(this); x.text = t; x.textSize = 20f; x.setTextColor(Color.WHITE); x.isAllCaps = false
            val g = GradientDrawable(); g.setColor(Color.parseColor("#2B3440")); g.cornerRadius = 16 * dp; x.background = g
            x.setOnClickListener { k(x) }
            val lp = LinearLayout.LayoutParams(0, (60 * dp).toInt(), 1f); lp.setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
            pasek.addView(x, lp); return x
        }
        bt("⏪10") { gracz?.let { it.seekTo((it.currentPosition - 10000).coerceAtLeast(0)) } }
        grajBt = bt("⏸") { val g = gracz ?: return@bt; if (g.isPlaying) g.pause() else g.play() }
        bt("10⏩") { gracz?.let { it.seekTo(it.currentPosition + 10000) } }
        pasek2 = LinearLayout(this); pasek2.orientation = LinearLayout.HORIZONTAL; pasek2.setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), (10 * dp).toInt())
        root.addView(pasek)
        val lp2 = pasek2
        fun bt2(t: String, k: () -> Unit) {
            val x = Button(this); x.text = t; x.textSize = 18f; x.setTextColor(Color.WHITE); x.isAllCaps = false
            val g = GradientDrawable(); g.setColor(Color.parseColor("#1F4E79")); g.cornerRadius = 16 * dp; x.background = g
            x.setOnClickListener { k() }
            val lp = LinearLayout.LayoutParams(0, (56 * dp).toInt(), 1f); lp.setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
            lp2.addView(x, lp)
        }
        bt2("📂 Plik") { wybierz() }
        bt2("🌐 Adres") { pytajOAdres() }
        root.addView(pasek2)
        setContentView(root)
        h.post(tyk)
        val u = intent?.data
        if (u != null) graj(u) else wybierz()
        dopasujDoOrientacji(resources.configuration.orientation)
    }

    override fun onConfigurationChanged(nowa: Configuration) {
        super.onConfigurationChanged(nowa)
        dopasujDoOrientacji(nowa.orientation)
    }

    /** W poziomie: pelny ekran, bez paskow systemowych i bez naszego interfejsu - samo wideo. W pionie: normalny widok. */
    private fun dopasujDoOrientacji(orientacja: Int) {
        val poziomo = orientacja == Configuration.ORIENTATION_LANDSCAPE
        tytul.visibility = if (poziomo) View.GONE else View.VISIBLE
        czas.visibility = if (poziomo) View.GONE else View.VISIBLE
        suwak.visibility = if (poziomo) View.GONE else View.VISIBLE
        pasek.visibility = if (poziomo) View.GONE else View.VISIBLE
        pasek2.visibility = if (poziomo) View.GONE else View.VISIBLE
        val controller = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window.insetsController else null
        if (poziomo) {
            if (controller != null) {
                controller.hide(WindowInsets.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
            }
        } else {
            if (controller != null) {
                controller.show(WindowInsets.Type.systemBars())
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
        ramkaWideo.post { dopasujWideo() }
    }

    private fun gracz(): ExoPlayer {
        gracz?.let { return it }
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Jimi/1.0 (Android)")
            .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
        // Wiekszy bufor niz domyslny - przy dlugich (np. 3-godzinnych) plikach z pamieci telefonu
        // domyslne progi potrafily wywolywac falszywy alarm "stuck buffering and not loading".
        val bufor = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 120_000, 2_000, 5_000)
            .build()
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setLoadControl(bufor)
            .build()
        p.setVideoSurfaceView(powierzchnia)
        val zerujProby = Runnable { proby = 0 }
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // uwzgledniamy obrot (pixelWidthHeightRatio oraz orientacje z metadanych pliku)
                val obrocone = videoSize.unappliedRotationDegrees == 90 || videoSize.unappliedRotationDegrees == 270
                wideoSzer = if (obrocone) videoSize.height else (videoSize.width * videoSize.pixelWidthHeightRatio).toInt()
                wideoWys = if (obrocone) videoSize.width else videoSize.height
                dopasujWideo()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                grajBt.text = if (isPlaying) "⏸" else "▶"
                h.removeCallbacks(zerujProby)
                // po 20 s stabilnego grania dajemy znów pełen limit prób - rzadkie, pojedyncze zrywy nie powinny się sumować
                if (isPlaying) h.postDelayed(zerujProby, 20_000L)
            }
            override fun onPlayerError(e: PlaybackException) {
                h.removeCallbacks(zerujProby)
                val u = biezacyUri
                val pozycja = p.currentPosition
                // Wznawiamy tylko przy błędach sieci/wczytywania (np. chwilowa przerwa w internecie przy
                // strumieniu) - to jedyny przypadek, w którym ponowienie tej samej próby ma sens.
                val siecowy = e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    e.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    // wewnetrzny "watchdog" ExoPlayera - wykrywa, ze odtwarzacz utknal w buforowaniu
                    // i nic sie nie laduje (np. telefon na chwile zdlawil watek czytajacy duzy plik
                    // z pamieci w tle) - to przejsciowy zacior, nie problem z kodekiem/formatem
                    e.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK
                if (siecowy && u != null && proby < LIMIT_PROB) {
                    proby++
                    tytul.text = "Chwilowa przerwa, wznawiam… (próba $proby z $LIMIT_PROB)"
                    // rosnace opoznienie miedzy probami - przy kolejnych nieudanych probach dajemy
                    // telefonowi/odczytowi pliku wiecej czasu zamiast od razu walic ponownie
                    h.postDelayed({ wznow(u, pozycja) }, (1500L * proby).coerceAtMost(6000L))
                } else {
                    // Błąd dekodera/formatu/pliku - ponawianie nic nie da, pokazujemy od razu dokładny powód
                    // (nazwę kodu błędu i komunikat przyczyny), żeby było wiadomo czy to kodek, czy coś innego.
                    val przyczyna = e.cause?.message ?: e.message ?: "nieznany"
                    tytul.text = "Błąd odtwarzania (${e.errorCodeName}): $przyczyna"
                }
            }
        })
        gracz = p; return p
    }

    private fun graj(u: Uri) {
        val s = u.toString()
        if (s.contains("youtube.com") || s.contains("youtu.be")) {
            Toast.makeText(this, "YouTube otwieram w aplikacji YouTube", Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) { }
            return
        }
        biezacyUri = u
        proby = 0
        val g = gracz()
        g.setMediaItem(MediaItem.fromUri(u)); g.prepare(); g.play()
        tytul.text = u.lastPathSegment ?: s.take(60)
    }

    /** Po przejściowym błędzie: wznawia ten sam plik/strumień od ostatniej pozycji, bez resetowania licznika prób do zera. */
    private fun wznow(u: Uri, odPozycji: Long) {
        val g = gracz()
        g.setMediaItem(MediaItem.fromUri(u))
        g.prepare()
        g.seekTo(odPozycji)
        g.play()
    }

    private fun wybierz() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "*/*"
        i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
        try { startActivityForResult(i, 78) } catch (e: Exception) { Toast.makeText(this, "Brak wyboru plików", Toast.LENGTH_LONG).show() }
    }

    private fun pytajOAdres() {
        val pole = EditText(this)
        pole.hint = "https://…/film.mp4, plik.mp3 albo strumień .m3u8"
        val schowek = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""
        if (schowek.startsWith("http")) pole.setText(schowek)
        AlertDialog.Builder(this).setTitle("Adres filmu lub pliku mp3").setView(pole)
            .setPositiveButton("Odtwórz") { _, _ -> val t = pole.text.toString().trim(); if (t.startsWith("http")) graj(Uri.parse(t)) else Toast.makeText(this, "Adres musi zaczynać się od http", Toast.LENGTH_LONG).show() }
            .setNegativeButton("Anuluj", null).show()
    }

    override fun onActivityResult(rq: Int, rc: Int, d: Intent?) {
        super.onActivityResult(rq, rc, d)
        if (rq == 78 && rc == RESULT_OK) d?.data?.let { graj(it) }
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); gracz?.release(); gracz = null; super.onDestroy() }
}
