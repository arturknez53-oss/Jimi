package pl.artsoft.jimi

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor

/**
 * Nagrywa z mikrofonu słuchawek Bluetooth i podaje dźwięk rozpoznawaniu mowy przez potok (EXTRA_AUDIO_SOURCE, Android 13+).
 * Dzięki temu rozpoznawanie nie zależy od tego, który mikrofon wybierze system.
 */
class MikrofonBt private constructor(val odczyt: ParcelFileDescriptor, private val rec: AudioRecord, private val wyjscie: ParcelFileDescriptor.AutoCloseOutputStream) {
    @Volatile private var dziala = true
    private var watek: Thread? = null

    private fun start() {
        watek = Thread {
            val bufor = ByteArray(3200)
            try {
                rec.startRecording()
                while (dziala) {
                    val n = rec.read(bufor, 0, bufor.size)
                    if (n <= 0) break
                    wyjscie.write(bufor, 0, n)
                }
            } catch (e: Exception) {
            } finally {
                try { rec.stop() } catch (e: Exception) { }
                try { rec.release() } catch (e: Exception) { }
                try { wyjscie.close() } catch (e: Exception) { }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun zamknij() {
        dziala = false
        try { odczyt.close() } catch (e: Exception) { }
    }

    companion object {
        const val PROBKI = 16000

        @android.annotation.SuppressLint("MissingPermission")
        fun otworz(c: Context): MikrofonBt? {
            val dev = Mikrofon.urzadzenie(c) ?: return null
            return try {
                val min = AudioRecord.getMinBufferSize(PROBKI, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val rec = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(
                        AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(PROBKI)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
                    )
                    .setBufferSizeInBytes(Math.max(min, 6400))
                    .build()
                if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
                rec.setPreferredDevice(dev)
                val rura = ParcelFileDescriptor.createPipe()
                val s = MikrofonBt(rura[0], rec, ParcelFileDescriptor.AutoCloseOutputStream(rura[1]))
                s.start()
                s
            } catch (e: Exception) { null }
        }
    }
}
