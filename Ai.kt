package pl.artsoft.jimi

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Dostawca(
    val nazwa: String,
    val typ: Typ,
    val url: String,
    val klucz: String,
    val model: String
) {
    enum class Typ { OPENAI, ANTHROPIC }
}

class Wiad(val rola: String, val tresc: String)

class BladAi(val kod: Int, wiadomosc: String) : Exception(wiadomosc)

class Odpowiedz(val tekst: String, val dostawca: String, val pominieto: List<String>)

object Ai {

    private fun prompt(): String {
        val data = SimpleDateFormat("EEEE, d MMMM yyyy, HH:mm", Locale("pl", "PL")).format(Date())
        return "Jesteś Jimi, głosowy asystent na telefonie Artura (Samsung Galaxy S23 Ultra). " +
            "Odpowiadasz po polsku, krótko i rzeczowo (zwykle 1–3 zdania), bo odpowiedzi są czytane na głos. " +
            "Nie zmyślasz: jeśli czegoś nie wiesz albo nie jesteś pewien, powiedz to wprost. " +
            "Nie używaj markdown, gwiazdek, nagłówków ani list punktowanych, pisz zwykłymi zdaniami. " +
            "Rozumiesz swobodną, potoczną mowę. Teraz jest: $data."
    }

    /**
     * Pyta kolejnych dostawców po kolei. Gdy jeden zawiedzie (limit 429, błąd serwera, brak sieci,
     * zły klucz lub model), przechodzi do następnego. Wywoływać z wątku w tle.
     */
    fun zapytaj(dostawcy: List<Dostawca>, historia: List<Wiad>): Odpowiedz {
        if (dostawcy.isEmpty()) {
            throw IllegalStateException("Brak kluczy API. Otwórz ustawienia (⚙) i wklej co najmniej jeden klucz.")
        }
        val bledy = ArrayList<String>()
        for (d in dostawcy) {
            try {
                val tekst = when (d.typ) {
                    Dostawca.Typ.OPENAI -> zapytajOpenAi(d, historia)
                    Dostawca.Typ.ANTHROPIC -> zapytajClaude(d, historia)
                }
                if (tekst.isBlank()) throw BladAi(0, "pusta odpowiedź")
                return Odpowiedz(tekst.trim(), d.nazwa, bledy)
            } catch (e: BladAi) {
                bledy.add(d.nazwa + ": " + opisBledu(e))
            } catch (e: IOException) {
                bledy.add(d.nazwa + ": brak połączenia (" + (e.message ?: "sieć") + ")")
            } catch (e: org.json.JSONException) {
                bledy.add(d.nazwa + ": nieczytelna odpowiedź")
            }
        }
        throw IllegalStateException("Żaden dostawca nie odpowiedział:\n" + bledy.joinToString("\n"))
    }

    private fun opisBledu(e: BladAi): String = when (e.kod) {
        429 -> "limit wyczerpany"
        401, 403 -> "zły klucz lub brak dostępu"
        404 -> "nie ma takiego modelu (sprawdź nazwę w ustawieniach)"
        402 -> "brak środków"
        in 500..599 -> "błąd serwera"
        else -> e.message ?: "błąd"
    }

    private fun zapytajOpenAi(d: Dostawca, historia: List<Wiad>): String {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", prompt()))
        for (w in historia) msgs.put(JSONObject().put("role", w.rola).put("content", w.tresc))
        val body = JSONObject().put("model", d.model).put("messages", msgs)
        val odp = post(d.url, mapOf("Authorization" to "Bearer " + d.klucz), body.toString())
        val c = JSONObject(odp).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        return c.optString("content", "")
    }

    private fun zapytajClaude(d: Dostawca, historia: List<Wiad>): String {
        val msgs = JSONArray()
        for (w in historia) msgs.put(JSONObject().put("role", w.rola).put("content", w.tresc))
        val body = JSONObject()
            .put("model", d.model)
            .put("max_tokens", 1024)
            .put("system", prompt())
            .put("messages", msgs)
        val odp = post(
            d.url,
            mapOf("x-api-key" to d.klucz, "anthropic-version" to "2023-06-01"),
            body.toString()
        )
        val bloki = JSONObject(odp).getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until bloki.length()) {
            val b = bloki.getJSONObject(i)
            if (b.optString("type") == "text") sb.append(b.optString("text"))
        }
        return sb.toString()
    }

    private fun post(url: String, naglowki: Map<String, String>, tresc: String): String {
        val p = URL(url).openConnection() as HttpURLConnection
        try {
            p.requestMethod = "POST"
            p.connectTimeout = 15000
            p.readTimeout = 60000
            p.doOutput = true
            p.setRequestProperty("Content-Type", "application/json")
            for ((k, v) in naglowki) p.setRequestProperty(k, v)
            p.outputStream.use { it.write(tresc.toByteArray(Charsets.UTF_8)) }
            val kod = p.responseCode
            val strumien = if (kod in 200..299) p.inputStream else p.errorStream
            val tekst = strumien?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (kod !in 200..299) throw BladAi(kod, "HTTP $kod " + tekst.take(160))
            return tekst
        } finally {
            p.disconnect()
        }
    }
}
