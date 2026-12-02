package pl.artsoft.jimi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * „Czy ktoś dzwonił?” i „czy mam nowe wiadomości?”: odpowiedź tak lub nie z nazwami. Tylko odczyt.
 * Nieodebrane połączenia z dziennika połączeń (uprawnienie), SMS, WhatsApp i e-mail z bieżących powiadomień telefonu
 * (Jimi widzi nadawcę i początek treści, tak jak pasek powiadomień; nie loguje się do poczty i nie zna haseł). © Artur Knez
 */
object NoweModul : Modul {
    override val id = "nowe"
    override val nazwa = "Nowe połączenia i wiadomości"
    override val ikona = "🔔"
    override val przyklady = listOf(
        "czy ktoś dzwonił",
        "czy dzwonił brat",
        "czy mam nieodebrane połączenia",
        "czy mam nowe wiadomości",
        "czy mam nowe maile",
        "czy ktoś napisał na WhatsAppie"
    )

    private const val OKNO_MS = 24L * 3600 * 1000

    private fun nazwaKontaktu(c: Context, numer: String): String {
        if (numer.isBlank()) return "numer prywatny"
        if (!TelefonModul.ma(c, Manifest.permission.READ_CONTACTS)) return numer
        return try {
            val u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numer))
            c.contentResolver.query(u, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: numer
        } catch (e: Exception) { numer }
    }

    private class Nieodebrane(val nazwa: String, var ile: Int, var ostatnio: Long)

    private fun odczytajNieodebrane(c: Context): List<Nieodebrane> {
        val mapa = LinkedHashMap<String, Nieodebrane>()
        c.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE),
            CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.DATE + ">?",
            arrayOf(CallLog.Calls.MISSED_TYPE.toString(), (System.currentTimeMillis() - OKNO_MS).toString()),
            CallLog.Calls.DATE + " DESC"
        )?.use { cur ->
            while (cur.moveToNext()) {
                val numer = cur.getString(0) ?: ""
                val n = cur.getString(1)?.takeIf { it.isNotBlank() } ?: nazwaKontaktu(c, numer)
                val t = cur.getLong(2)
                val w = mapa.getOrPut(n) { Nieodebrane(n, 0, t) }
                w.ile++
                if (t > w.ostatnio) w.ostatnio = t
            }
        }
        return mapa.values.toList()
    }

    private fun godz(t: Long) = SimpleDateFormat("HH:mm", Locale("pl")).format(Date(t))

    private fun opisz(n: Nieodebrane) = n.nazwa + (if (n.ile > 1) " (${n.ile} razy, ostatnio o ${godz(n.ostatnio)})" else " (o ${godz(n.ostatnio)})")

    private fun poprosODziennik(c: Context): String {
        c.startActivity(Intent(c, UprawnienieActivity::class.java)
            .putExtra("uprawnienia", arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Potrzebuję dostępu do dziennika połączeń. Zezwól na ekranie i zapytaj jeszcze raz."
    }

    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val SMS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging")
    private fun jestMail(p: String) = p == "com.google.android.gm" || p == "com.google.android.gm.lite" || p == "com.microsoft.office.outlook" ||
        p == "com.samsung.android.email.provider" || p.contains("protonmail") || p.contains("yahoo.mobile.client.android.mail") || p.endsWith(".mail") || p.contains(".email")

    private fun nowe(c: Context, rodzaj: String): String {
        if (!JimiPowiadomienia.dziala()) {
            if (!JimiPowiadomienia.wlaczony(c)) {
                try { c.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
                return "Żeby sprawdzać wiadomości, włącz Jimiemu „Dostęp do powiadomień” na ekranie i zapytaj jeszcze raz."
            }
            return "Usługa powiadomień jeszcze się uruchamia. Spróbuj za chwilę."
        }
        val lista = JimiPowiadomienia.inst!!.lista(c)
        fun zbierz(filtr: (String) -> Boolean): List<JimiPowiadomienia.Wpis> = lista.filter { filtr(it.pakiet) }
        val wa = if (rodzaj == "wszystko" || rodzaj == "whatsapp") zbierz { it in WHATSAPP } else emptyList()
        val sms = if (rodzaj == "wszystko" || rodzaj == "sms") zbierz { it in SMS } else emptyList()
        val mail = if (rodzaj == "wszystko" || rodzaj == "mail") zbierz { jestMail(it) } else emptyList()
        if (wa.isEmpty() && sms.isEmpty() && mail.isEmpty()) {
            return "Nie, " + when (rodzaj) { "whatsapp" -> "nie ma nowych wiadomości na WhatsAppie"; "sms" -> "nie ma nowych SMS-ów"; "mail" -> "nie ma nowych e-maili"; else -> "nie ma nowych wiadomości (SMS, WhatsApp ani e-mail)" } + "."
        }
        fun grupa(nazwa: String, w: List<JimiPowiadomienia.Wpis>, zTematem: Boolean): String? {
            if (w.isEmpty()) return null
            val po = LinkedHashMap<String, Int>()
            val tematy = LinkedHashMap<String, String>()
            for (x in w) { val k = x.tytul.ifBlank { "nieznany" }; po[k] = (po[k] ?: 0) + 1; if (zTematem && x.tekst.isNotBlank() && k !in tematy) tematy[k] = x.tekst.take(60) }
            val s = po.entries.take(5).joinToString(", ") { (k, n) -> k + (if (n > 1) " ($n)" else "") + (tematy[k]?.let { ": $it" } ?: "") }
            return "$nazwa: $s" + (if (po.size > 5) " i " + (po.size - 5) + " więcej" else "")
        }
        return "Tak. " + listOfNotNull(grupa("WhatsApp", wa, false), grupa("SMS", sms, false), grupa("E-mail", mail, true)).joinToString(". ") + "."
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:czy )?(?:ktos )?(?:dzwonil|dzwonila|dzwonili)(?: do mnie| dzisiaj| wczoraj| w nocy)*$|^(?:jimi )?(?:kto dzwonil|(?:czy )?mam nieodebrane(?: polaczenia)?|(?:jakie )?(?:mam )?nieodebrane(?: polaczenia)?|pokaz nieodebrane(?: polaczenia)?)$")) { c, _ ->
            if (!TelefonModul.ma(c, Manifest.permission.READ_CALL_LOG)) return@Polecenie poprosODziennik(c)
            val l = try { odczytajNieodebrane(c) } catch (e: Exception) { return@Polecenie "Nie mogę odczytać dziennika połączeń." }
            if (l.isEmpty()) "Nie, nikt nie dzwonił w ostatnich 24 godzinach (nieodebrane)."
            else "Tak, dzwonił: " + l.take(6).joinToString(", ") { opisz(it) } + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:czy )?(?:dzwonil|dzwonila|dzwonili) (?!do mnie|dzisiaj|wczoraj|w nocy|ktos)(.{2,})$")) { c, d ->
            if (!TelefonModul.ma(c, Manifest.permission.READ_CALL_LOG)) return@Polecenie poprosODziennik(c)
            val kto = d.reszta(1).trim()
            val szukany = Tekst.norm(kto)
            val l = try { odczytajNieodebrane(c) } catch (e: Exception) { return@Polecenie "Nie mogę odczytać dziennika połączeń." }
            val trafione = l.filter { val n = Tekst.norm(it.nazwa); n.contains(szukany) || szukany.contains(n) || (szukany.length > 3 && n.startsWith(szukany.dropLast(2))) }
            if (trafione.isEmpty()) "Nie, ${kto.replaceFirstChar { it.uppercase() }} nie dzwonił w ostatnich 24 godzinach (nieodebrane)."
            else "Tak, dzwonił: " + trafione.joinToString(", ") { opisz(it) } + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:czy )?(?:kto|ktos) (?:napisal\\w*|pisal\\w*)(?: do mnie)?(?: na (?:whatsapp\\w*|whatsap\\w*|sms\\w*))?$")) { c, d ->
            nowe(c, if (d.n.contains("whatsap")) "whatsapp" else if (d.n.contains("sms")) "sms" else "wszystko")
        },
        Polecenie(Regex("^(?:jimi )?(?:czy )?(?:mam |sa |przyszly |przyszlo |przyszedl |jakies |nowe )+(?:\\w+ )*(?:wiadomosc\\w*|sms\\w*|mail\\w*|e mail\\w*|emaile|poczt\\w*|whatsap\\w*)(?: .*)?$")) { c, d ->
            if (Regex("\\b(?:z kraju|ze swiata|dnia|dzisiaj w|informacyjne|tvn|polsat|sport)\\b").containsMatchIn(d.n)) return@Polecenie null
            val k = when {
                d.n.contains("whatsap") -> "whatsapp"
                d.n.contains("sms") -> "sms"
                Regex("\\b(?:mail\\w*|e mail\\w*|emaile|poczt\\w*)\\b").containsMatchIn(d.n) -> "mail"
                else -> "wszystko"
            }
            nowe(c, k)
        }
    )
}
