package pl.artsoft.jimi

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView

/** Zapętlone, wyciszone wideo jako tło czatu (wypełnia ekran, przycięte do środka). © Artur Knez */
class TloWideo(private val c: Context) : TextureView(c), TextureView.SurfaceTextureListener {
    private var mp: MediaPlayer? = null
    private var powierzchnia: Surface? = null
    private var szer = 0
    private var wys = 0
    private var wstrzymane = false

    init { surfaceTextureListener = this }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        powierzchnia = Surface(st)
        zacznij()
    }

    private fun zacznij() {
        val s = powierzchnia ?: return
        zwolnij()
        try {
            val afd = c.resources.openRawResourceFd(R.raw.tlo_czatu)
            val p = MediaPlayer()
            p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            p.setSurface(s)
            p.setVolume(0f, 0f)
            p.isLooping = true
            p.setOnVideoSizeChangedListener { _, vw, vh -> szer = vw; wys = vh; dopasuj() }
            p.setOnPreparedListener { if (!wstrzymane) it.start() }
            p.prepareAsync()
            mp = p
        } catch (e: Exception) { mp = null }
    }

    private fun dopasuj() {
        if (szer == 0 || wys == 0 || width == 0 || height == 0) return
        val sx = width.toFloat() / szer
        val sy = height.toFloat() / wys
        val k = Math.max(sx, sy)
        val m = Matrix()
        m.setScale(k * szer / width, k * wys / height, width / 2f, height / 2f)
        setTransform(m)
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { dopasuj() }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        zwolnij()
        powierzchnia?.release()
        powierzchnia = null
        return true
    }

    fun wstrzymaj() {
        wstrzymane = true
        try { mp?.pause() } catch (e: Exception) { }
    }

    fun wznow() {
        wstrzymane = false
        try { mp?.start() } catch (e: Exception) { }
    }

    private fun zwolnij() {
        try { mp?.release() } catch (e: Exception) { }
        mp = null
    }
}
