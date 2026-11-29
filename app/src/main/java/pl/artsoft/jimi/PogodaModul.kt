package pl.artsoft.jimi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Pogoda, temperatura i ciśnienie (Open-Meteo, bez klucza). Miejsce domyślne: ustawienie „pogoda_miasto” (domyślnie Lublin). */
object PogodaModul : Modul {
    override val id = "pogoda"
    override val nazwa = "Pogoda"
    override val ikona = "⛅"
    override val przyklady = listOf(
        "pogoda / pogoda w Lublinie / jaka pogoda jutro",
        "jakie jest ciśnienie / ciśnienie w Lublinie",
        "jaka jest temperatura na dworze / ile stopni na dworze / temperatura w Maasdijk"
    )

    private fun pobierz(adres: String): JSONObject {
        val c = URL(adres).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "Jimi-Android")
        return JSONObject(c.inputStream.bufferedReader().readText())
    }

    private class Miejsce(val nazwa: String, val lat: Double, val lon: Double)

    private fun warianty(n: String): List<String> {
        val s = n.trim()
        val l = ArrayList<String>()
        l.add(s)
        if (s.endsWith("ie")) { l.add(s.removeSuffix("ie")); l.add(s.removeSuffix("ie") + "a") }
        if (s.endsWith("u")) l.add(s.removeSuffix("u"))
        if (s.endsWith("iu")) l.add(s.removeSuffix("iu") + "ń")
        if (s.endsWith("ach")) l.add(s.removeSuffix("ach"))
        if (s.endsWith("ach")) l.add(s.removeSuffix("ach") + "y")
        if (s.endsWith("ie")) l.add(s.removeSuffix("ie") + "o")
        if (s.endsWith("ej")) l.add(s.removeSuffix("ej") + "a")
        return l.distinct()
    }

    private fun gdzie(m: Miejsce): String = if (m.nazwa.isEmpty()) "u ciebie" else "w miejscowości " + m.nazwa

    private val TU = Regex("(?i)^(?:w )?(?:mojej lokalizacji|mojej okolicy|tutaj|tu|u mnie|tu gdzie jestem|tam gdzie jestem|moim miejscu)$")

    /** Ostatnia znana lokalizacja telefonu (przybliżona). Bez uprawnienia prosi o nie i zwraca null. */
    private fun lokalizacja(c: Context): Miejsce? {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            c.startActivity(Intent(c, UprawnienieActivity::class.java)
                .putExtra("uprawnienia", arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return null
        }
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { try { lm.getLastKnownLocation(it) } catch (e: Exception) { null } }
            .maxByOrNull { it.time } ?: return null
        return Miejsce("", l.latitude, l.longitude)
    }

    /** Przybliżona lokalizacja telefonu (szerokość, długość) bez pytania o uprawnienie; null gdy brak. */
    fun pozycja(c: Context): Pair<Double, Double>? {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { try { lm.getLastKnownLocation(it) } catch (e: Exception) { null } }
            .maxByOrNull { it.time } ?: return null
        return Pair(l.latitude, l.longitude)
    }

    private fun miejsce(c: Context, nazwa: String?): Miejsce? {
        if (nazwa.isNullOrBlank() || TU.matches(nazwa.trim())) lokalizacja(c)?.let { return it }
        val nazwa = if (nazwa != null && TU.matches(nazwa.trim())) null else nazwa
        val szukane = if (nazwa.isNullOrBlank()) Ustawienia.pobierz(c, "pogoda_miasto").ifBlank { "Lublin" } else nazwa
        for (w in warianty(szukane)) {
            try {
                val j = pobierz("https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(w, "UTF-8") + "&count=1&language=pl")
                val r = j.optJSONArray("results") ?: continue
                if (r.length() == 0) continue
                val o = r.getJSONObject(0)
                return Miejsce(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude"))
            } catch (e: Exception) { }
        }
        return null
    }

    private fun opis(kod: Int): String = when (kod) {
        0 -> "bezchmurnie"
        1 -> "prawie bezchmurnie"
        2 -> "częściowe zachmurzenie"
        3 -> "pochmurno"
        45, 48 -> "mgła"
        51, 53, 55 -> "mżawka"
        56, 57 -> "marznąca mżawka"
        61 -> "słaby deszcz"
        63 -> "deszcz"
        65 -> "silny deszcz"
        66, 67 -> "marznący deszcz"
        71 -> "słaby śnieg"
        73 -> "śnieg"
        75 -> "silny śnieg"
        77 -> "ziarnisty śnieg"
        80, 81, 82 -> "przelotny deszcz"
        85, 86 -> "przelotny śnieg"
        95 -> "burza"
        96, 99 -> "burza z gradem"
        else -> "zmienna pogoda"
    }

    private fun liczba(x: Double): String = String.format(Locale("pl", "PL"), "%.0f", x)

    private fun dane(m: Miejsce): JSONObject = pobierz(
        "https://api.open-meteo.com/v1/forecast?latitude=${m.lat}&longitude=${m.lon}" +
            "&current=temperature_2m,apparent_temperature,surface_pressure,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max&timezone=auto&forecast_days=2"
    )

    private fun wBrak(): String = "Nie mogę teraz pobrać pogody. Sprawdź internet."

    private fun odpowiedz(c: Context, miasto0: String?, rodzaj: String): String {
        val miasto = miasto0?.replace(Regex("(?i)\\s+(?:w internecie|w sieci|teraz|w tej chwili|dzisiaj|dzis|dziś)$"), "")?.trim()
        val m = miejsce(c, miasto) ?: return "Nie znalazłem miejscowości " + (miasto ?: "") + "."
        val j = try { dane(m) } catch (e: Exception) { return wBrak() }
        val cur = j.getJSONObject("current")
        val d = j.getJSONObject("daily")
        val t = cur.getDouble("temperature_2m")
        val odcz = cur.getDouble("apparent_temperature")
        return when (rodzaj) {
            "cisnienie" -> "Ciśnienie ${gdzie(m)}: " + liczba(cur.getDouble("surface_pressure")) + " hektopaskali."
            "temperatura" -> {
                var s = "Na zewnątrz ${gdzie(m)} jest " + liczba(t) + " stopni"
                if (Math.abs(odcz - t) >= 2) s += ", odczuwalnie " + liczba(odcz)
                "$s."
            }
            "jutro" -> {
                val max = d.getJSONArray("temperature_2m_max").getDouble(1)
                val min = d.getJSONArray("temperature_2m_min").getDouble(1)
                val deszcz = d.optJSONArray("precipitation_probability_max")?.optInt(1, 0) ?: 0
                "Jutro ${gdzie(m)}: " + opis(d.getJSONArray("weather_code").getInt(1)) + ", od " + liczba(min) + " do " + liczba(max) +
                    " stopni" + (if (deszcz >= 30) ", szansa opadów $deszcz procent" else "") + "."
            }
            else -> {
                val max = d.getJSONArray("temperature_2m_max").getDouble(0)
                val min = d.getJSONArray("temperature_2m_min").getDouble(0)
                gdzie(m).replaceFirstChar { it.uppercase() } + ": " + opis(cur.getInt("weather_code")) + ", " + liczba(t) + " stopni" +
                    (if (Math.abs(odcz - t) >= 2) ", odczuwalnie " + liczba(odcz) else "") +
                    ". Dziś od " + liczba(min) + " do " + liczba(max) + ", wiatr " + liczba(cur.getDouble("wind_speed_10m")) + " kilometrów na godzinę."
            }
        }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?)?pogoda (?:na )?jutro(?: (?:w|we|dla) (.+))?$")) { c, d -> odpowiedz(c, d.reszta(1).ifBlank { null }, "jutro") },
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?|jak (?:jest )?)?pogoda(?: (?:w|we|dla) (.+))?$")) { c, d -> odpowiedz(c, d.reszta(1).ifBlank { null }, "dzis") },
        Polecenie(Regex("^(?:jimi )?(?:(?:jakie|jaka|podaj|sprawdz|ile wynosi)(?: jest)?(?: mi)? )?(?:aktualne |obecne )?cisnienie(?: atmosferyczne)?(?: (?:(?:w|we|dla|na) )?(.+))?$")) { c, d -> odpowiedz(c, d.reszta(1).ifBlank { null }, "cisnienie") },
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?temperatura (?:na dworze|na zewnatrz|na polu|za oknem)|ile (?:jest )?stopni (?:na dworze|na zewnatrz|na polu|za oknem)|jak (?:tam |jest )?na dworze)$")) { c, _ -> odpowiedz(c, null, "temperatura") },
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?)?temperatura (?:w|we) (.+)$")) { c, d -> odpowiedz(c, d.reszta(1).ifBlank { null }, "temperatura") }
    )
}
