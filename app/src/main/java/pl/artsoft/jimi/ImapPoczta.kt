package pl.artsoft.jimi

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.nio.charset.Charset
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Odczyt poczty przez IMAP (np. Gmail z hasłem aplikacji). TYLKO ODCZYT: skrzynka otwierana poleceniem EXAMINE, treść pobierana jako BODY.PEEK,
 * więc wiadomości nie są oznaczane jako przeczytane. Jimi niczego nie wysyła, nie usuwa ani nie zmienia. Hasło jest tylko w ustawieniach telefonu. © Artur Knez
 */
object ImapPoczta {
    class Mail(val od: String, val temat: String, val data: String, val tresc: String)

    fun adres(c: Context) = Ustawienia.pobierz(c, "poczta_adres", "").trim()
    private fun haslo(c: Context) = Ustawienia.pobierz(c, "klucz_poczta_haslo", "").replace(" ", "")
    private fun serwer(c: Context) = Ustawienia.pobierz(c, "poczta_serwer", "imap.gmail.com").trim().ifEmpty { "imap.gmail.com" }
    fun skonfigurowana(c: Context) = adres(c).isNotEmpty() && haslo(c).isNotEmpty()

    private class Sesja(host: String) : AutoCloseable {
        val gniazdo = (SSLSocketFactory.getDefault().createSocket(host, 993) as SSLSocket).also { it.soTimeout = 25000 }
        val we: InputStream = gniazdo.getInputStream().buffered()
        val wy = gniazdo.getOutputStream()
        var nr = 0

        fun linia(): String? {
            val b = ByteArrayOutputStream()
            while (true) {
                val x = we.read()
                if (x < 0) return if (b.size() == 0) null else String(b.toByteArray(), Charsets.ISO_8859_1)
                if (x == '\n'.code) break
                if (x != '\r'.code) b.write(x)
            }
            return String(b.toByteArray(), Charsets.ISO_8859_1)
        }

        /** Wysyła polecenie, zwraca (ok, cała odpowiedź nieoznaczona jako tekst ISO-8859-1 z literałami). */
        fun komenda(cmd: String, ukryj: Boolean = false): Pair<Boolean, String> {
            val tag = "a" + (++nr)
            wy.write((tag + " " + cmd + "\r\n").toByteArray(Charsets.ISO_8859_1)); wy.flush()
            val sb = StringBuilder()
            while (true) {
                val l = linia() ?: return Pair(false, sb.toString())
                if (l.startsWith("$tag ")) return Pair(l.startsWith("$tag OK"), sb.toString() + if (ukryj) "" else "")
                sb.append(l).append("\r\n")
                val m = Regex("\\{(\\d+)\\}$").find(l)
                if (m != null) {
                    val n = m.groupValues[1].toInt()
                    val buf = ByteArray(n); var got = 0
                    while (got < n) { val r = we.read(buf, got, n - got); if (r < 0) break; got += r }
                    sb.append(String(buf, 0, got, Charsets.ISO_8859_1))
                }
            }
        }

        fun powitanie() { linia() }
        override fun close() { try { komenda("LOGOUT") } catch (e: Exception) { }; try { gniazdo.close() } catch (e: Exception) { } }
    }

    private fun cytat(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** Nieprzeczytane: (liczba, ostatnie [ile] wiadomości). Opcjonalnie tylko od nadawcy zawierającego [od]. */
    fun nieprzeczytane(c: Context, ile: Int, od: String? = null): Pair<Int, List<Mail>> = pobierz(c, ile, od, true)

    /** Ostatnie wiadomości ze skrzynki odbiorczej (także przeczytane). */
    fun ostatnie(c: Context, ile: Int, od: String? = null): List<Mail> = pobierz(c, ile, od, false).second

    private fun pobierz(c: Context, ile: Int, od: String?, tylkoNowe: Boolean): Pair<Int, List<Mail>> {
        Sesja(serwer(c)).use { s ->
            s.powitanie()
            val (okL, _) = s.komenda("LOGIN " + cytat(adres(c)) + " " + cytat(haslo(c)))
            if (!okL) throw IllegalStateException("Logowanie do poczty nie powiodło się. Sprawdź adres i hasło aplikacji.")
            val (okE, _) = s.komenda("EXAMINE INBOX")
            if (!okE) throw IllegalStateException("Nie mogę otworzyć skrzynki odbiorczej.")
            val kryteria = (if (tylkoNowe) "UNSEEN" else "ALL") + (if (!od.isNullOrBlank()) " FROM " + cytat(od.replace("\"", "")) else "")
            val (_, szukaj) = s.komenda("SEARCH $kryteria")
            val ids = Regex("\\* SEARCH([\\d ]*)").find(szukaj)?.groupValues?.get(1)?.trim()?.split(" ")?.filter { it.isNotEmpty() }?.map { it.toInt() } ?: emptyList()
            val wynik = ArrayList<Mail>()
            for (id in ids.takeLast(ile).reversed()) {
                val (_, f) = s.komenda("FETCH $id (BODY.PEEK[]<0.30000>)")
                val i = f.indexOf("}\r\n")
                if (i < 0) continue
                wynik.add(parsuj(f.substring(i + 3)))
            }
            return Pair(ids.size, wynik)
        }
    }

    // ---------- parsowanie MIME ----------

    private fun naglowki(surowe: String): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        var klucz: String? = null
        for (l in surowe.split("\r\n", "\n")) {
            if (l.isEmpty()) continue
            if ((l.startsWith(" ") || l.startsWith("\t")) && klucz != null) m[klucz] = m[klucz] + " " + l.trim()
            else { val k = l.indexOf(':'); if (k > 0) { klucz = l.substring(0, k).lowercase(); m[klucz] = l.substring(k + 1).trim() } }
        }
        return m
    }

    private fun dzielNaglowek(t: String): Pair<String, String> {
        var i = t.indexOf("\r\n\r\n"); var d = 4
        if (i < 0) { i = t.indexOf("\n\n"); d = 2 }
        return if (i < 0) Pair(t, "") else Pair(t.substring(0, i), t.substring(i + d))
    }

    private fun slowa(s: String): String = Regex("=\\?([^?]+)\\?([bBqQ])\\?([^?]*)\\?=").replace(s.replace(Regex("\\?=\\s+=\\?"), "?==?")) { m ->
        try {
            val cs = Charset.forName(m.groupValues[1])
            val bajty = if (m.groupValues[2].equals("b", true)) android.util.Base64.decode(m.groupValues[3], android.util.Base64.DEFAULT)
            else qp(m.groupValues[3].replace('_', ' ')).toByteArray(Charsets.ISO_8859_1)
            String(bajty, cs)
        } catch (e: Exception) { m.value }
    }

    private fun qp(s: String): String {
        val b = ByteArrayOutputStream()
        var i = 0
        val t = s.replace("=\r\n", "").replace("=\n", "")
        while (i < t.length) {
            val ch = t[i]
            if (ch == '=' && i + 2 < t.length + 0 && i + 2 <= t.length - 1 + 0 + 0 && t.substring(i + 1, i + 3).matches(Regex("[0-9A-Fa-f]{2}"))) { b.write(t.substring(i + 1, i + 3).toInt(16)); i += 3 }
            else { b.write(ch.code and 0xFF); i++ }
        }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun dekoduj(tresc: String, cte: String, cs: String): String {
        val bajty = when (cte.lowercase().trim()) {
            "base64" -> try { android.util.Base64.decode(tresc.replace(Regex("[^A-Za-z0-9+/=]"), "").let { it.substring(0, it.length - it.length % 4) }, android.util.Base64.DEFAULT) } catch (e: Exception) { ByteArray(0) }
            "quoted-printable" -> qp(tresc).toByteArray(Charsets.ISO_8859_1)
            else -> tresc.toByteArray(Charsets.ISO_8859_1)
        }
        return try { String(bajty, Charset.forName(cs.ifBlank { "UTF-8" })) } catch (e: Exception) { String(bajty, Charsets.UTF_8) }
    }

    private fun htmlNaTekst(h: String): String = h
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</tr>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        .replace(Regex("[ \\t]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n").trim()

    private fun param(h: String, nazwa: String): String =
        Regex(nazwa + "\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(h)?.groupValues?.get(1)?.trim() ?: ""

    private fun tekstCzesci(surowe: String): String {
        val (nag, cialo) = dzielNaglowek(surowe)
        val h = naglowki(nag)
        val ct = h["content-type"] ?: "text/plain"
        if (ct.startsWith("multipart", true)) {
            val gr = param(ct, "boundary")
            if (gr.isEmpty()) return ""
            val czesci = cialo.split("--$gr").drop(1).filter { !it.trimStart().startsWith("--") && it.isNotBlank() }
            val teksty = czesci.map { Pair(it, tekstCzesci(it.removePrefix("\r\n").removePrefix("\n"))) }
            // preferuj text/plain
            for ((c, t) in teksty) if (t.isNotBlank() && Regex("content-type:\\s*text/plain", RegexOption.IGNORE_CASE).containsMatchIn(c.take(400))) return t
            return teksty.firstOrNull { it.second.isNotBlank() }?.second ?: ""
        }
        val cs = param(ct, "charset")
        val t = dekoduj(cialo, h["content-transfer-encoding"] ?: "", cs)
        return when {
            ct.startsWith("text/html", true) -> htmlNaTekst(t)
            ct.startsWith("text/", true) -> t.trim()
            else -> ""
        }
    }

    private fun parsuj(surowa: String): Mail {
        val (nag, _) = dzielNaglowek(surowa)
        val h = naglowki(nag)
        val od = slowa(h["from"] ?: "").replace(Regex("\\s*<[^>]*>"), "").replace("\"", "").trim().ifEmpty { slowa(h["from"] ?: "?") }
        val temat = slowa(h["subject"] ?: "(bez tematu)")
        val data = h["date"] ?: ""
        val tresc = tekstCzesci(surowa).replace(Regex("\\n{3,}"), "\n\n").trim()
        return Mail(od, temat, data, tresc)
    }
}
