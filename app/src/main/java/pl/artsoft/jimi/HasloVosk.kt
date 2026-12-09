package pl.artsoft.jimi

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Lokalne wykrywanie hasła „Jimi” (Vosk, bez internetu i bez Google) - oszczędna alternatywa dla pętli
 * rozpoznawania mowy Google. Nasłuchuje tylko hasła; po jego usłyszeniu Nasluch przejmuje zwykłe rozpoznawanie poleceń.
 * Oszczędność: gdy w pokoju jest cicho, dźwięk nie jest w ogóle analizowany (procesor odpoczywa).
 * Model (angielski, mały, ok. 40 MB) pobiera się raz po włączeniu tej opcji. © Artur Knez
 */
class HasloVosk(private val ctx: Context) {
    companion object {
        const val URL_MODELU = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
        private const val PROBKI = 16000
        private const val PORCJA = 1600 // 100 ms
        // słowa, które uznajemy za hasło (angielski model czyta „Jimi” jak „Jimmy”)
        private val SLOWA = listOf("jimi", "jimmy", "jimmie")
        // hasło ma być całą wypowiedzią (np. "jimmy", "hey jimmy"): dłuższe zdania ignorujemy
        private const val MAX_SLOW = 3

        private fun katalog(c: Context) = File(c.filesDir, "vosk_model")
        fun gotowy(c: Context): Boolean = File(katalog(c), "am/final.mdl").exists()

        /** Pobiera i rozpakowuje model. Wołać z wątku w tle. Zwraca null, gdy się udało, albo opis błędu. */
        fun pobierzModel(c: Context, postep: (Int) -> Unit): String? {
            return try {
                val zip = File(c.cacheDir, "vosk_model.zip")
                val pol = URL(URL_MODELU).openConnection() as HttpURLConnection
                pol.connectTimeout = 20000
                pol.readTimeout = 30000
                if (pol.responseCode != 200) return "Serwer modelu odpowiedział kodem " + pol.responseCode
                val razem = pol.contentLengthLong
                pol.inputStream.use { we ->
                    FileOutputStream(zip).use { wy ->
                        val buf = ByteArray(64 * 1024)
                        var suma = 0L
                        var ostatni = -1
                        while (true) {
                            val n = we.read(buf)
                            if (n < 0) break
                            wy.write(buf, 0, n)
                            suma += n
                            if (razem > 0) {
                                val p = (suma * 100 / razem).toInt()
                                if (p != ostatni) { ostatni = p; postep(p) }
                            }
                        }
                    }
                }
                val cel = katalog(c)
                cel.deleteRecursively()
                cel.mkdirs()
                ZipInputStream(zip.inputStream().buffered()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        // pomijamy pierwszy człon ścieżki (folder główny w archiwum)
                        val w = e.name.substringAfter('/', "")
                        if (w.isEmpty()) continue
                        val plik = File(cel, w)
                        if (!plik.canonicalPath.startsWith(cel.canonicalPath)) continue // ochrona przed ../
                        if (e.isDirectory) { plik.mkdirs(); continue }
                        plik.parentFile?.mkdirs()
                        FileOutputStream(plik).use { wy -> z.copyTo(wy) }
                    }
                }
                zip.delete()
                if (gotowy(c)) null else "Archiwum modelu ma nieoczekiwaną zawartość"
            } catch (e: Exception) {
                "Pobieranie nie powiodło się: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private var model: Model? = null
    @Volatile private var watek: Thread? = null
    @Volatile private var dziala = false
    @Volatile var ostatniBlad: String = ""
        private set
    @Volatile var wykryc = 0
        private set

    fun pracuje(): Boolean = dziala

    /** Startuje nasłuch hasła. naHaslo i naBlad są wołane na wątku głównym. */
    fun start(naHaslo: () -> Unit, naBlad: (String) -> Unit) {
        if (dziala) return
        if (!gotowy(ctx)) { naBlad("Brak modelu Vosk"); return }
        dziala = true
        val t = Thread {
            var rec: AudioRecord? = null
            var r: Recognizer? = null
            try {
                if (model == null) {
                    LibVosk.setLogLevel(LogLevel.WARNINGS)
                    model = Model(katalog(ctx).absolutePath)
                }
                // bez ograniczonej gramatyki: przy niej każde słowo bywa naciągane na hasło i Jimi budził się na cokolwiek
                r = Recognizer(model, PROBKI.toFloat())
                val minBuf = AudioRecord.getMinBufferSize(PROBKI, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(MediaRecorder.AudioSource.MIC, PROBKI, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, PORCJA * 4))
                if (rec.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("mikrofon niedostępny")
                rec.startRecording()
                val porcja = ShortArray(PORCJA)
                // krótki zapas dźwięku sprzed wybudzenia, żeby nie uciąć początku słowa
                val zapas = ArrayList<ShortArray>()
                var szum = 200.0
                var aktywny = 0 // ile jeszcze porcji analizujemy po ostatnim głośniejszym dźwięku
                while (dziala) {
                    val n = rec.read(porcja, 0, PORCJA)
                    if (n <= 0) { if (n < 0) throw IllegalStateException("odczyt mikrofonu: $n"); continue }
                    var suma = 0.0
                    for (i in 0 until n) suma += porcja[i].toDouble() * porcja[i]
                    val rms = Math.sqrt(suma / n)
                    val glosno = rms > 250 && rms > szum * 2.5
                    if (!glosno && aktywny == 0) {
                        szum = szum * 0.98 + rms * 0.02
                        zapas.add(porcja.copyOf(n))
                        if (zapas.size > 4) zapas.removeAt(0)
                        continue
                    }
                    if (glosno) {
                        if (aktywny == 0) {
                            r.reset()
                            for (z in zapas) r.acceptWaveForm(z, z.size)
                            zapas.clear()
                        }
                        aktywny = 15 // 1,5 s po ostatnim głośnym fragmencie
                    } else {
                        aktywny--
                    }
                    val koniec = r.acceptWaveForm(porcja, n)
                    val tekst = try {
                        if (koniec) JSONObject(r.result).optString("text") else JSONObject(r.partialResult).optString("partial")
                    } catch (e: Exception) { "" }
                    val slowa = tekst.split(" ").filter { it.isNotEmpty() }
                    if (slowa.isNotEmpty() && slowa.size <= MAX_SLOW && slowa.any { it in SLOWA }) {
                        wykryc++
                        dziala = false
                        ui.post(naHaslo)
                        break
                    }
                    if (aktywny == 0) r.reset()
                }
            } catch (e: Throwable) {
                ostatniBlad = e.javaClass.simpleName + ": " + (e.message ?: "")
                if (dziala) { dziala = false; ui.post { naBlad(ostatniBlad) } }
            } finally {
                try { rec?.stop() } catch (e: Exception) { }
                try { rec?.release() } catch (e: Exception) { }
                try { r?.close() } catch (e: Exception) { }
                dziala = false
            }
        }
        watek = t
        t.start()
    }

    /** Zatrzymuje nasłuch i czeka (krótko), aż mikrofon zostanie zwolniony - zanim wystartuje rozpoznawanie Google. */
    fun stop() {
        dziala = false
        val t = watek
        if (t != null && t !== Thread.currentThread()) {
            try { t.join(800) } catch (e: Exception) { }
        }
        watek = null
    }

    fun zwolnij() {
        stop()
        try { model?.close() } catch (e: Exception) { }
        model = null
    }
}
