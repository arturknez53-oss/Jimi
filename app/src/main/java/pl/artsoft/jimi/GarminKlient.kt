package pl.artsoft.jimi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Klient Garmin Connect (nieoficjalne API, to samo logowanie co biblioteka „garth”): login + hasło wpisane raz w telefonie,
 * tylko odczyt danych. Dane logowania i tokeny zostają wyłącznie w ustawieniach Jimiego na telefonie. © Artur Knez
 */
object GarminKlient {

    class Blad(m: String) : Exception(m)
    /** Konto wymaga kodu z drugiego składnika (MFA): trzeba podać kod i wywołać [dokonczMfa]. */
    class WymagaMfa : Exception("Garmin prosi o kod weryfikacyjny (MFA).")

    private const val SSO = "https://sso.garmin.com/sso"
    private const val SSO_EMBED = "$SSO/embed"
    private const val UA_SSO = "GCM-iOS-5.7.2.1"
    private const val UA_OAUTH = "com.garmin.android.apps.connectmobile"
    private const val API = "https://connectapi.garmin.com"
    private const val K_LOGIN = "garmin_login"
    private const val K_HASLO = "garmin_haslo"
    private const val K_O1 = "garmin_o1"          // token OAuth1 (ważny ok. roku)
    private const val K_O1S = "garmin_o1s"
    private const val K_O2 = "garmin_o2"          // token dostępu (ok. doby)
    private const val K_O2_DO = "garmin_o2_do"
    private const val K_NAZWA = "garmin_nazwa"

    private val ciastka = LinkedHashMap<String, String>()
    private var csrf = ""
    private var ostatniUrl = ""
    private var konsument: Pair<String, String>? = null

    fun zalogowany(c: Context): Boolean = Ustawienia.pobierz(c, K_O1).isNotBlank() || Ustawienia.pobierz(c, K_LOGIN).isNotBlank()
    fun login(c: Context): String = Ustawienia.pobierz(c, K_LOGIN)

    fun wyloguj(c: Context) {
        for (k in listOf(K_LOGIN, K_HASLO, K_O1, K_O1S, K_O2, K_O2_DO, K_NAZWA)) Ustawienia.zapisz(c, k, "")
        ciastka.clear()
    }

    // ------------------------------------------------------------------ HTTP z własnymi ciasteczkami i ręcznymi przekierowaniami

    private class Odp(val kod: Int, val tekst: String, val url: String)

    private fun zadanie(
        adres: String, metoda: String = "GET", naglowki: Map<String, String> = emptyMap(),
        cialo: String? = null, ciastkaWlacz: Boolean = false
    ): Odp {
        var url = adres
        var m = metoda
        var c = cialo
        for (i in 0..8) {
            val p = URL(url).openConnection() as HttpURLConnection
            p.instanceFollowRedirects = false
            p.connectTimeout = 15000
            p.readTimeout = 30000
            p.requestMethod = m
            for ((k, v) in naglowki) p.setRequestProperty(k, v)
            if (ciastkaWlacz && ciastka.isNotEmpty())
                p.setRequestProperty("Cookie", ciastka.entries.joinToString("; ") { it.key + "=" + it.value })
            if (c != null) {
                p.doOutput = true
                p.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                p.outputStream.use { it.write(c!!.toByteArray(Charsets.UTF_8)) }
            }
            val kod = p.responseCode
            if (ciastkaWlacz) {
                p.headerFields["Set-Cookie"]?.forEach { sc ->
                    val kv = sc.substringBefore(';')
                    val i2 = kv.indexOf('=')
                    if (i2 > 0) ciastka[kv.substring(0, i2).trim()] = kv.substring(i2 + 1).trim()
                }
            }
            if (kod in 300..399) {
                val loc = p.getHeaderField("Location") ?: break
                url = URL(URL(url), loc).toString()
                m = "GET"
                c = null
                p.disconnect()
                continue
            }
            val strumien = if (kod in 200..299) p.inputStream else p.errorStream
            val t = strumien?.use { s ->
                val b = ByteArrayOutputStream()
                s.copyTo(b)
                b.toString("UTF-8")
            } ?: ""
            return Odp(kod, t, url)
        }
        throw Blad("Za dużo przekierowań przy logowaniu do Garmina.")
    }

    private fun kod(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("*", "%2A").replace("%7E", "~")

    private fun parametrySso(): String =
        "id=gauth-widget&embedWidget=true&gauthHost=" + kod(SSO_EMBED) + "&service=" + kod(SSO_EMBED) +
            "&source=" + kod(SSO_EMBED) + "&redirectAfterAccountLoginUrl=" + kod(SSO_EMBED) +
            "&redirectAfterAccountCreationUrl=" + kod(SSO_EMBED)

    private fun konsument(): Pair<String, String> {
        konsument?.let { return it }
        val o = zadanie("https://thegarth.s3.amazonaws.com/oauth_consumer.json", naglowki = mapOf("User-Agent" to UA_SSO))
        if (o.kod != 200) throw Blad("Nie mogę pobrać danych aplikacji Garmin (kod ${o.kod}).")
        val j = JSONObject(o.tekst)
        val p = Pair(j.getString("consumer_key"), j.getString("consumer_secret"))
        konsument = p
        return p
    }

    // ------------------------------------------------------------------ OAuth1

    private fun podpisz(metoda: String, adres: String, token: String?, sekret: String?, dodatkowe: Map<String, String> = emptyMap()): String {
        val (ck, cs) = konsument()
        val u = URL(adres)
        val baza = u.protocol + "://" + u.host + u.path
        val par = ArrayList<Pair<String, String>>()
        u.query?.split("&")?.filter { it.isNotEmpty() }?.forEach {
            val i = it.indexOf('=')
            val k = java.net.URLDecoder.decode(if (i < 0) it else it.substring(0, i), "UTF-8")
            val v = java.net.URLDecoder.decode(if (i < 0) "" else it.substring(i + 1), "UTF-8")
            par.add(Pair(k, v))
        }
        for ((k, v) in dodatkowe) par.add(Pair(k, v))
        val oa = LinkedHashMap<String, String>()
        oa["oauth_consumer_key"] = ck
        oa["oauth_nonce"] = java.util.UUID.randomUUID().toString().replace("-", "")
        oa["oauth_signature_method"] = "HMAC-SHA1"
        oa["oauth_timestamp"] = (System.currentTimeMillis() / 1000).toString()
        oa["oauth_version"] = "1.0"
        if (token != null) oa["oauth_token"] = token
        for ((k, v) in oa) par.add(Pair(k, v))
        val posortowane = par.map { Pair(kod(it.first), kod(it.second)) }.sortedWith(compareBy({ it.first }, { it.second }))
        val napis = posortowane.joinToString("&") { it.first + "=" + it.second }
        val bazaPodpisu = metoda.uppercase() + "&" + kod(baza) + "&" + kod(napis)
        val klucz = kod(cs) + "&" + kod(sekret ?: "")
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(klucz.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        oa["oauth_signature"] = Base64.getEncoder().encodeToString(mac.doFinal(bazaPodpisu.toByteArray(Charsets.UTF_8)))
        return "OAuth " + oa.entries.joinToString(", ") { kod(it.key) + "=\"" + kod(it.value) + "\"" }
    }

    private fun wyodrebnijTokenOauth1(ticket: String): Triple<String, String, String> {
        val adres = "$API/oauth-service/oauth/preauthorized?ticket=" + kod(ticket) + "&login-url=" + kod(SSO_EMBED) + "&accepts-mfa-tokens=true"
        val o = zadanie(adres, naglowki = mapOf("User-Agent" to UA_OAUTH, "Authorization" to podpisz("GET", adres, null, null)))
        if (o.kod != 200) throw Blad("Garmin odrzucił logowanie (OAuth, kod ${o.kod}).")
        val m = HashMap<String, String>()
        o.tekst.split("&").forEach {
            val i = it.indexOf('=')
            if (i > 0) m[it.substring(0, i)] = java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }
        val t = m["oauth_token"] ?: throw Blad("Garmin nie podał tokenu.")
        val s = m["oauth_token_secret"] ?: throw Blad("Garmin nie podał sekretu tokenu.")
        return Triple(t, s, m["mfa_token"] ?: "")
    }

    private fun odswiezDostep(c: Context) {
        val t = Ustawienia.pobierz(c, K_O1)
        val s = Ustawienia.pobierz(c, K_O1S)
        if (t.isBlank()) throw Blad("Zaloguj się do Garmin Connect.")
        val adres = "$API/oauth-service/oauth/exchange/user/2.0"
        val o = zadanie(adres, "POST", mapOf("User-Agent" to UA_OAUTH, "Authorization" to podpisz("POST", adres, t, s)), "")
        if (o.kod != 200) throw Blad("Garmin nie wydał tokenu dostępu (kod ${o.kod}). Zaloguj się ponownie.")
        val j = JSONObject(o.tekst)
        Ustawienia.zapisz(c, K_O2, j.getString("access_token"))
        Ustawienia.zapisz(c, K_O2_DO, (System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 120) * 1000).toString())
    }

    // ------------------------------------------------------------------ logowanie

    private fun tytul(h: String): String = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(h)?.groupValues?.get(1)?.trim() ?: ""

    private fun csrfZ(h: String): String = Regex("name=\"_csrf\"\\s+value=\"(.+?)\"").find(h)?.groupValues?.get(1)
        ?: throw Blad("Strona logowania Garmina wygląda inaczej niż zwykle (brak _csrf).")

    private fun zakoncz(c: Context, html: String) {
        val ticket = Regex("embed\\?ticket=([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?: throw Blad("Garmin nie dał biletu logowania.")
        val (t, s, _) = wyodrebnijTokenOauth1(ticket)
        Ustawienia.zapisz(c, K_O1, t)
        Ustawienia.zapisz(c, K_O1S, s)
        odswiezDostep(c)
    }

    /** Loguje; rzuca [WymagaMfa], gdy konto ma drugi składnik. Wątek tła. */
    fun zaloguj(c: Context, uzytkownik: String, haslo: String) {
        ciastka.clear()
        val ua = mapOf("User-Agent" to UA_SSO)
        zadanie("$SSO_EMBED?id=gauth-widget&embedWidget=true&gauthHost=" + kod(SSO), naglowki = ua, ciastkaWlacz = true)
        val p = parametrySso()
        val s1 = zadanie("$SSO/signin?$p", naglowki = ua + mapOf("Referer" to SSO_EMBED), ciastkaWlacz = true)
        csrf = csrfZ(s1.tekst)
        ostatniUrl = s1.url
        val cialo = "username=" + kod(uzytkownik) + "&password=" + kod(haslo) + "&embed=true&_csrf=" + kod(csrf)
        val s2 = zadanie("$SSO/signin?$p", "POST", ua + mapOf("Referer" to ostatniUrl), cialo, true)
        ostatniUrl = s2.url
        val t = tytul(s2.tekst)
        Ustawienia.zapisz(c, K_LOGIN, uzytkownik)
        Ustawienia.zapisz(c, K_HASLO, haslo)
        when {
            t.contains("MFA", true) -> {
                csrf = csrfZ(s2.tekst)
                throw WymagaMfa()
            }
            t == "Success" -> zakoncz(c, s2.tekst)
            else -> {
                Ustawienia.zapisz(c, K_HASLO, "")
                throw Blad("Logowanie nie udało się („" + t.ifBlank { "kod " + s2.kod } + "”). Sprawdź login i hasło.")
            }
        }
    }

    fun dokonczMfa(c: Context, kodMfa: String) {
        val ua = mapOf("User-Agent" to UA_SSO)
        val cialo = "mfa-code=" + kod(kodMfa.trim()) + "&embed=true&_csrf=" + kod(csrf) + "&fromPage=setupEnterMfaCode"
        val o = zadanie("$SSO/verifyMFA/loginEnterMfaCode?" + parametrySso(), "POST", ua + mapOf("Referer" to ostatniUrl), cialo, true)
        if (tytul(o.tekst) != "Success") throw Blad("Zły kod weryfikacyjny.")
        zakoncz(c, o.tekst)
    }

    // ------------------------------------------------------------------ dane

    private fun zapytanie(c: Context, sciezka: String): String {
        for (proba in 0..1) {
            if (proba == 1 || Ustawienia.pobierz(c, K_O2).isBlank() ||
                (Ustawienia.pobierz(c, K_O2_DO).toLongOrNull() ?: 0L) < System.currentTimeMillis()) odswiezDostep(c)
            val o = zadanie(API + sciezka, naglowki = mapOf(
                "User-Agent" to UA_SSO, "Authorization" to "Bearer " + Ustawienia.pobierz(c, K_O2), "Accept" to "application/json"))
            if (o.kod == 401 && proba == 0) continue
            if (o.kod == 204 || o.tekst.isBlank()) return "null"
            if (o.kod !in 200..299) throw Blad("Garmin: błąd ${o.kod} dla $sciezka")
            return o.tekst
        }
        throw Blad("Garmin: brak autoryzacji. Zaloguj się ponownie.")
    }

    class Aktywnosc(
        val id: Long, val nazwa: String, val miejsce: String, val typ: String, val start: String,
        val dystansM: Double, val czasS: Double, val ruchS: Double, val tetnoSr: Double, val tetnoMaks: Double,
        val kalorie: Double, val przewyzszenieM: Double, val predkoscMs: Double, val predkoscMaksMs: Double, val kadencja: Double
    ) {
        val dzien: String get() = start.take(10)
        val km: Double get() = dystansM / 1000.0
        fun typPl(): String = Garmin.typNazwa(typ)
    }

    private fun aktywnosc(o: JSONObject): Aktywnosc = Aktywnosc(
        o.optLong("activityId"), o.optString("activityName"), o.optString("locationName"),
        o.optJSONObject("activityType")?.optString("typeKey") ?: "", o.optString("startTimeLocal"),
        o.optDouble("distance", 0.0), o.optDouble("duration", 0.0), o.optDouble("movingDuration", o.optDouble("duration", 0.0)),
        o.optDouble("averageHR", 0.0), o.optDouble("maxHR", 0.0), o.optDouble("calories", 0.0),
        o.optDouble("elevationGain", 0.0), o.optDouble("averageSpeed", 0.0), o.optDouble("maxSpeed", 0.0),
        maxOf(o.optDouble("averageRunningCadenceInStepsPerMinute", 0.0), o.optDouble("averageBikingCadenceInRevPerMinute", 0.0))
    )

    /** Aktywności z ostatnich [dni] dni (najnowsze pierwsze). */
    fun aktywnosci(c: Context, dni: Int): List<Aktywnosc> {
        val od = Garmin.dzienTemu(dni)
        val wynik = ArrayList<Aktywnosc>()
        var start = 0
        while (start < 1500) {
            val a = JSONArray(zapytanie(c, "/activitylist-service/activities/search/activities?start=$start&limit=100"))
            if (a.length() == 0) break
            var koniec = false
            for (i in 0 until a.length()) {
                val x = aktywnosc(a.getJSONObject(i))
                if (x.dzien < od) { koniec = true; break }
                wynik.add(x)
            }
            if (koniec || a.length() < 100) break
            start += 100
        }
        return wynik
    }

    /** Trasa GPS aktywności: lista (szerokość, długość). */
    fun trasa(c: Context, id: Long): List<Pair<Double, Double>> {
        val t = zapytanie(c, "/activity-service/activity/$id/details?maxChartSize=10&maxPolylineSize=4000")
        if (t == "null") return emptyList()
        val a = JSONObject(t).optJSONObject("geoPolylineDTO")?.optJSONArray("polyline") ?: return emptyList()
        val w = ArrayList<Pair<Double, Double>>()
        for (i in 0 until a.length()) {
            val p = a.getJSONObject(i)
            if (p.has("lat") && p.has("lon")) w.add(Pair(p.getDouble("lat"), p.getDouble("lon")))
        }
        return w
    }

    /** Kroki dzień po dniu: mapa „RRRR-MM-DD” → kroki. */
    fun kroki(c: Context, od: String, doDnia: String): Map<String, Int> {
        val w = LinkedHashMap<String, Int>()
        var s = od
        while (s <= doDnia) {
            val k = Garmin.dzienPo(s, 27)
            val e = if (k > doDnia) doDnia else k
            val t = zapytanie(c, "/usersummary-service/stats/steps/daily/$s/$e")
            if (t != "null") {
                val a = JSONArray(t)
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    w[o.optString("calendarDate")] = o.optInt("totalSteps", 0)
                }
            }
            s = Garmin.dzienPo(e, 1)
        }
        return w
    }

    class DzienZdrowia(val tetnoSpocz: Int, val stres: Int, val minIntens: Int, val kalorie: Int, val senS: Int)

    private fun nazwaProfilu(c: Context): String {
        val z = Ustawienia.pobierz(c, K_NAZWA)
        if (z.isNotBlank()) return z
        val j = JSONObject(zapytanie(c, "/userprofile-service/socialProfile"))
        val n = j.optString("displayName")
        Ustawienia.zapisz(c, K_NAZWA, n)
        return n
    }

    fun zdrowie(c: Context, dzien: String): DzienZdrowia? {
        val t = zapytanie(c, "/usersummary-service/usersummary/daily/" + kod(nazwaProfilu(c)) + "?calendarDate=" + dzien)
        if (t == "null") return null
        val o = JSONObject(t)
        return DzienZdrowia(
            o.optInt("restingHeartRate", 0), o.optInt("averageStressLevel", 0),
            o.optInt("moderateIntensityMinutes", 0) + 2 * o.optInt("vigorousIntensityMinutes", 0),
            o.optInt("totalKilocalories", 0), o.optInt("sleepingSeconds", 0)
        )
    }
}
