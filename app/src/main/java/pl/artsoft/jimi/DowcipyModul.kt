package pl.artsoft.jimi

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Dowcipy: baza pobierana jednorazowo z Hugging Face (licencja MIT), potem działa offline. */
object DowcipyModul : Modul {
    override val id = "dowcipy"
    override val nazwa = "Dowcipy"
    override val ikona = "😄"
    override val przyklady = listOf(
        "opowiedz dowcip / kawał / żart",
        "rozśmiesz mnie",
        "jeszcze / kolejny / następny (zaraz po dowcipie)",
        "pobierz dowcipy (jednorazowo, ok. 1–2 min, potrzebny internet)"
    )

    private const val PLIK = "dowcipy.json"
    private const val ZRODLO = "JonaszPotoniec/dowcipy-polish-jokes-dataset"
    private val glowny = Handler(Looper.getMainLooper())

    private var talia = ArrayList<String>()
    @Volatile private var ostatniDowcip = 0L
    @Volatile private var pobieranie = false

    // rdzenie słów odsiewanych (bez ogonków); baza ma być odpowiednia dla całej rodziny
    private val rdzenieWszedzie = listOf("kurw", "jeb", "pierd", "pizd", "chuj", "huj", "spierd", "dziwk", "burdel", "dupek", "cipa", "cipk")
    private val poczatkiSlow = listOf(
        "seks", "sex", "erot", "porn", "gwalt", "zabij", "zabic", "morder", "hitler", "holokaust", "zyd", "cygan",
        "murzyn", "murzyn", "rusek", "arab", "turek", "pedal", "lesb", "gej", "sperm", "penis", "wagin", "piersi",
        "cyc", "narkot", "samobojs", "wisielc", "trup", "nekrolog", "pogrzeb", "kutas", "fiut"
    )

    private fun czysty(tekst: String): Boolean {
        val n = Tekst.norm(tekst)
        if (rdzenieWszedzie.any { n.contains(it) }) return false
        val slowa = n.split(" ")
        return slowa.none { s -> poczatkiSlow.any { s.startsWith(it) } }
    }

    @Synchronized
    private fun wczytaj(c: Context): List<String> {
        val f = File(c.filesDir, PLIK)
        if (!f.exists()) return emptyList()
        val a = JSONObject(f.readText()).getJSONArray("dowcipy")
        val w = ArrayList<String>()
        for (i in 0 until a.length()) w.add(a.getString(i))
        return w
    }

    @Synchronized
    private fun nastepny(c: Context): String? {
        if (talia.isEmpty()) {
            talia = ArrayList(wczytaj(c))
            talia.shuffle()
        }
        if (talia.isEmpty()) return null
        return talia.removeAt(talia.size - 1)
    }

    private fun pokaz(c: Context, tekst: String) {
        val app = c.applicationContext
        glowny.post { Toast.makeText(app, tekst, Toast.LENGTH_LONG).show() }
    }

    private fun pobierz(c: Context) {
        if (pobieranie) return
        pobieranie = true
        val app = c.applicationContext
        Thread {
            try {
                val wynik = ArrayList<String>()
                val widziane = HashSet<String>()
                var offset = 0
                var razem = 9000
                var przejrzane = 0
                while (offset < razem) {
                    val url = "https://datasets-server.huggingface.co/rows?dataset=$ZRODLO&config=default&split=train&offset=$offset&length=100"
                    val odp = pobierzTekst(url)
                    val o = JSONObject(odp)
                    razem = minOf(o.optInt("num_rows_total", razem), 9000)
                    val wiersze = o.getJSONArray("rows")
                    if (wiersze.length() == 0) break
                    for (i in 0 until wiersze.length()) {
                        val r = wiersze.getJSONObject(i).getJSONObject("row")
                        przejrzane++
                        val tekst = r.optString("joke", "").trim()
                        val plus = r.optInt("upvotes", 0)
                        val minus = r.optInt("downvotes", 0)
                        if (tekst.isEmpty() || tekst.length > 600) continue
                        if (plus < 20 || (plus + minus) > 0 && minus.toDouble() / (plus + minus) > 0.15) continue
                        if (!czysty(tekst)) continue
                        if (!widziane.add(Tekst.norm(tekst))) continue
                        wynik.add(tekst)
                    }
                    offset += wiersze.length()
                    Thread.sleep(200)
                }
                val a = JSONArray()
                for (t in wynik) a.put(t)
                val plik = JSONObject().put("zrodlo", "huggingface.co/datasets/$ZRODLO (MIT)")
                    .put("przejrzane", przejrzane).put("dowcipy", a)
                synchronized(this) {
                    File(app.filesDir, PLIK).writeText(plik.toString())
                    talia = ArrayList()
                }
                pokaz(app, "Dowcipy pobrane: " + wynik.size + " z " + przejrzane + ". Powiedz „dowcip”.")
            } catch (e: Exception) {
                pokaz(app, "Nie udało się pobrać dowcipów: " + (e.message ?: "błąd"))
            } finally {
                pobieranie = false
            }
        }.start()
    }

    private fun pobierzTekst(adres: String): String {
        var proba = 0
        while (true) {
            val p = URL(adres).openConnection() as HttpURLConnection
            try {
                p.connectTimeout = 15000
                p.readTimeout = 30000
                p.setRequestProperty("User-Agent", "Jimi/1.0")
                val kod = p.responseCode
                if (kod == 200) return p.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (kod == 429 && proba < 4) {
                    proba++
                    Thread.sleep(15000L * proba)
                    continue
                }
                if (proba < 3) {
                    proba++
                    Thread.sleep(3000L * proba)
                    continue
                }
                throw IllegalStateException("HTTP $kod")
            } finally {
                p.disconnect()
            }
        }
    }

    private fun dowcip(c: Context): String {
        val d = nastepny(c)
            ?: return "Nie mam jeszcze bazy dowcipów offline. Powiedz „pobierz dowcipy” (potrwa 1–2 minuty, potrzebny internet)."
        ostatniDowcip = System.currentTimeMillis()
        return d
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("\\b(?:pobierz|sciagnij|odswiez|aktualizuj)\\b.*\\b(?:dowcip|kawal|zart)")) { c, _ ->
            pobierz(c)
            "Pobieram dowcipy, to potrwa 1–2 minuty. Dam znać."
        },
        Polecenie(Regex("\\b(?:kawal|kawaly|dowcip\\w*|zart\\w*|zarcik\\w*|rozsmiesz\\w*|smiesznego)\\b")) { c, d ->
            // pytania o dowcipy (np. „co to jest dowcip”) zostaw AI
            if (d.n.startsWith("co to ") || d.n.startsWith("jak ") || d.n.startsWith("dlaczego ")) null else dowcip(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:jeszcze|kolejny|nastepny|dawaj|inny|dalej)(?: jeden| raz| dowcip| kawal)?$")) { c, _ ->
            if (System.currentTimeMillis() - ostatniDowcip < 180_000L) dowcip(c) else null
        }
    )
}
