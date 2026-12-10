package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Switch
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Ustawienia jako duże, czytelne menu (jak w CM5): lista działów, każdy dział na osobnym ekranie. © Artur Knez */
class UstawieniaActivity : Activity() {

    private class Pole(val nazwa: String, val pole: EditText)
    private class Dzial(val widok: View, val tytul: String)

    private val pola = ArrayList<Pole>()
    private val dzialy = LinkedHashMap<String, Dzial>()
    private lateinit var kontener: FrameLayout
    private lateinit var menuKol: LinearLayout
    private var otwarty: String? = null

    private lateinit var notatkiAi: Switch
    private lateinit var mikBt: Switch
    private val sluchawkiStatus by lazy { TextView(this) }
    private val sterStatus by lazy { LinearLayout(this).also { it.orientation = LinearLayout.VERTICAL } }

    private val TLO = Color.parseColor("#121418")
    private val KAFEL = Color.parseColor("#1E2330")
    private val AKCENT = Color.parseColor("#4FC3F7")
    private val TEKST2 = Color.parseColor("#B0B5BD")

    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kontener = FrameLayout(this)
        kontener.setBackgroundColor(TLO)
        kontener.fitsSystemWindows = true

        notatkiAi = Switch(this)
        mikBt = Switch(this)

        budujDzialy()
        menuKol = LinearLayout(this)
        menuKol.orientation = LinearLayout.VERTICAL
        menuKol.setPadding(dp(16), dp(12), dp(16), dp(24))
        val menuScroll = ScrollView(this)
        menuScroll.addView(menuKol)
        kontener.addView(menuScroll)
        dzialy["__menu"] = Dzial(menuScroll, "Ustawienia")
        odswiezMenu()
        setContentView(kontener)
        pokaz(null)
    }

    // ---------- menu główne ----------

    private fun odswiezMenu() {
        menuKol.removeAllViews()
        val wr = TextView(this)
        wr.text = "←  Wróć"
        wr.textSize = 17f
        wr.setTypeface(null, Typeface.BOLD)
        wr.setTextColor(Color.WHITE)
        wr.setPadding(dp(14), dp(9), dp(14), dp(9))
        wr.background = tlo(Color.parseColor("#2A6FA8"))
        wr.setOnClickListener { zapisz(); finish() }
        menuKol.addView(wr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val t = TextView(this)
        t.text = "⚙  Ustawienia Jimiego"
        t.textSize = 28f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(dp(4), dp(8), 0, dp(14))
        menuKol.addView(t)

        wiersz("🤖", "Dostawcy AI", dostawcyStatus()) { pokaz("ai") }
        wiersz("📊", "Zużycie AI", Zuzycie.sumy(this, 1).values.sumOf { it.zapytan }.let { "dziś: $it zapytań" }) { pokaz("zuzycie") }
        wiersz("📧", "Poczta i wiadomości", if (ImapPoczta.skonfigurowana(this)) "poczta: " + ImapPoczta.adres(this) else "e-mail, WhatsApp, SMS") { pokaz("poczta") }
        wiersz("🎙", "Mikrofon i głos", Mikrofon.urzadzenie(this)?.let { "słuchawki: " + (it.productName ?: "Bluetooth") } ?: "Nie ma sparowanych słuchawek") { pokaz("mik") }
        wiersz("👂", "Czuwanie przy wyłączonym ekranie", "uprawnienia i bateria") { pokaz("czuwanie") }
        wiersz("⌚", "Zegarek Garmin", if (ZegarekModul.wlaczone(this)) "powiadomienia włączone" else "powiadomienia wyłączone") { pokaz("zegarek") }
        wiersz("💾", "Kopia zapasowa", "pełna i przyrostowa") { pokaz("kopia") }
        wiersz("📁", "Katalog Pobrane", if (PobraneModul.dostep(this)) "dostęp nadany" else "brak dostępu") { pokaz("pobrane") }
        wiersz("🔒", "Prywatność notatek", if (notatkiAi.isChecked) "notatki wysyłane do AI" else "notatki tylko w telefonie") { pokaz("prywatnosc") }
        wiersz("📱", "Aplikacje na telefonie", "nawigacja, muzyka") { pokaz("apki") }
        val gw = SterowanieModul.GRUPY.count { Ustawienia.sterWl(this, it.id) }
        wiersz("🎛", "Sterowanie telefonem", "grupy poleceń: $gw z " + SterowanieModul.GRUPY.size + ", uprawnienia") { pokaz("ster") }
        wiersz("ℹ", "O programie", "Wersja " + Wersja.numer(this)) { pokaz("info") }

        val zam = TextView(this)
        zam.text = "Zmiany zapisują się same."
        zam.textSize = 14f
        zam.setTextColor(TEKST2)
        zam.setPadding(dp(4), dp(14), 0, 0)
        menuKol.addView(zam)
    }

    private fun odswiezSluchawki() {
        val d = Mikrofon.urzadzenie(this)
        sluchawkiStatus.text = if (d != null) "🎧  Słuchawki: " + (d.productName?.toString()?.ifBlank { null } ?: "Bluetooth (bez nazwy)") +
            "\nPodłączone — Jimi użyje ich mikrofonu, ale dopiero gdy go obudzisz (hasło „Jimi”). " +
            "Samo hasło Jimi słyszy przez mikrofon telefonu, żeby słuchawki cały czas grały dobrą jakością, a nie jakością rozmowy telefonicznej."
        else "🎧  Nie ma sparowanych słuchawek.\nJimi używa mikrofonu i głośnika telefonu."
    }

    private fun odswiezSter() {
        fun ok(b: Boolean) = if (b) "✅" else "⬜"
        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        val tel = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        sterStatus.removeAllViews()
        val wiersze = listOf<Triple<String, Boolean, () -> Unit>>(
            Triple("Usługa dostępności", JimiDostepnosc.dziala() || JimiDostepnosc.wlaczona(this)) {
                if (JimiDostepnosc.wlaczAuto(this)) { Toast.makeText(this, "Usługa włączona.", Toast.LENGTH_SHORT).show(); odswiezSter() }
                else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            Triple("Dostęp do powiadomień", JimiPowiadomienia.wlaczony(this)) { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            Triple("Nieodebrane połączenia (dziennik)", checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                startActivity(Intent(this, UprawnienieActivity::class.java).putExtra("uprawnienia", arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)))
            },
            Triple("Zmiana ustawień systemu", Settings.System.canWrite(this)) { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) },
            Triple("Nie przeszkadzać", nm.isNotificationPolicyAccessGranted) { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
            Triple("Kontakty, telefon, odbieranie", tel) {
                startActivity(Intent(this, UprawnienieActivity::class.java).putExtra("uprawnienia",
                    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS)))
            },
            Triple("Uprawnienie ADB (automatyczne włączanie)", JimiDostepnosc.maUprawnienieSecure(this)) {
                val cmd = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("adb", cmd))
                Toast.makeText(this, "Skopiowano: $cmd", Toast.LENGTH_LONG).show()
            }
        )
        for ((nazwa, wl, akcja) in wiersze) {
            val t = TextView(this)
            t.text = ok(wl) + "  " + nazwa + "  ›"
            t.textSize = 17f
            t.setTextColor(Color.WHITE)
            t.setPadding(dp(16), dp(16), dp(16), dp(16))
            t.background = tlo(KAFEL)
            t.isClickable = true
            t.setOnClickListener { akcja() }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(6)
            sterStatus.addView(t, lp)
        }
    }

    private var zuzycieOkres = 1
    private lateinit var zuzycieLista: LinearLayout

    private fun odswiezZuzycie() {
        val l = zuzycieLista
        l.removeAllViews()
        val s = Zuzycie.sumy(this, zuzycieOkres)
        val naglowekT = TextView(this); naglowekT.setTextColor(Color.parseColor("#B8C2CC")); naglowekT.textSize = 15f
        naglowekT.text = when (zuzycieOkres) { 1 -> "Dziś"; 7 -> "Ostatnie 7 dni"; 30 -> "Ostatnie 30 dni"; else -> "Od początku (lub od wyzerowania)" }
        naglowekT.setPadding(dp(4), dp(8), dp(4), dp(8)); l.addView(naglowekT)
        if (s.isEmpty()) { val t = TextView(this); t.text = "Brak zapytań w tym okresie."; t.setTextColor(Color.WHITE); t.textSize = 18f; t.setPadding(dp(4), dp(8), dp(4), dp(8)); l.addView(t); return }
        val maks = s.values.maxOf { it.wyslano + it.odebrano }.coerceAtLeast(1L)
        for ((n, z) in s) {
            val w = LinearLayout(this); w.orientation = LinearLayout.VERTICAL; w.setPadding(dp(14), dp(12), dp(14), dp(12)); w.background = tlo(KAFEL)
            val t = TextView(this); t.setTextColor(Color.WHITE); t.textSize = 19f; t.setTypeface(null, Typeface.BOLD)
            t.text = n + (if (!Ustawienia.dostawcaWlaczony(this, "klucz_" + n.lowercase())) "  (wyłączony)" else "")
            w.addView(t)
            val p = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            p.max = 1000; p.progress = ((z.wyslano + z.odebrano) * 1000 / maks).toInt()
            w.addView(p, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)).apply { topMargin = dp(6); bottomMargin = dp(6) })
            val d = TextView(this); d.setTextColor(Color.parseColor("#D0D5DB")); d.textSize = 16f
            d.text = "Zapytań: ${z.zapytan}" + (if (z.bledow > 0) " (błędów: ${z.bledow})" else "") +
                "\nDane: wysłano " + Zuzycie.rozmiar(z.wyslano) + ", odebrano " + Zuzycie.rozmiar(z.odebrano) +
                (if (z.tokWe + z.tokWy > 0) "\nTokeny: wejście ${z.tokWe}, wyjście ${z.tokWy}, razem ${z.tokWe + z.tokWy}" else "") +
                (if (n == "Groq" && zuzycieOkres == 1) "\nLimit dzienny darmowego Groq: około 200 000 tokenów (zależy od modelu)" else "")
            w.addView(d)
            l.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val razem = s.values
        val tt = TextView(this); tt.setTextColor(Color.WHITE); tt.textSize = 17f; tt.setPadding(dp(4), dp(12), dp(4), dp(4))
        tt.text = "Razem: " + razem.sumOf { it.zapytan } + " zapytań, " + Zuzycie.rozmiar(razem.sumOf { it.wyslano + it.odebrano }) + " danych"
        l.addView(tt)
    }

    private fun dostawcyStatus(): String {
        val n = listOf("klucz_claude", "klucz_groq", "klucz_gemini", "klucz_openrouter").count {
            (pola.firstOrNull { p -> p.nazwa == it }?.pole?.text?.toString() ?: Ustawienia.pobierz(this, it, "")).isNotBlank()
        }
        val w = listOf("klucz_claude", "klucz_groq", "klucz_gemini", "klucz_openrouter").count {
            (pola.firstOrNull { p -> p.nazwa == it }?.pole?.text?.toString() ?: Ustawienia.pobierz(this, it, "")).isNotBlank() && Ustawienia.dostawcaWlaczony(this, it)
        }
        return if (n == 0) "brak kluczy" else "klucze: $n z 5, włączone: $w"
    }

    private fun wiersz(ikona: String, tytul: String, podtytul: String, klik: () -> Unit) {
        val w = LinearLayout(this)
        w.orientation = LinearLayout.HORIZONTAL
        w.gravity = Gravity.CENTER_VERTICAL
        w.setPadding(dp(16), dp(14), dp(16), dp(14))
        w.background = tlo(KAFEL)
        val i = TextView(this)
        i.text = ikona
        i.textSize = 30f
        i.setPadding(0, 0, dp(16), 0)
        w.addView(i)
        val kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        val a = TextView(this)
        a.text = tytul
        a.textSize = 20f
        a.setTypeface(null, Typeface.BOLD)
        a.setTextColor(Color.WHITE)
        kol.addView(a)
        val b = TextView(this)
        b.text = podtytul
        b.textSize = 14f
        b.setTextColor(TEKST2)
        kol.addView(b)
        w.addView(kol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val s = TextView(this)
        s.text = "›"
        s.textSize = 30f
        s.setTextColor(AKCENT)
        w.addView(s)
        w.setOnClickListener { klik() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(10)
        menuKol.addView(w, lp)
    }

    private fun tlo(kolor: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(kolor)
        g.cornerRadius = dp(14).toFloat()
        return g
    }

    // ---------- działy ----------

    private fun budujDzialy() {
        // Dostawcy AI
        dzial("ai", "🤖  Dostawcy AI") { k ->
            opis(k, "Klucze API zapisują się tylko w tym telefonie. Jimi pyta dostawców po kolei: Claude, Groq, Gemini, OpenRouter, a na końcu Ollama z serwera domowego. Dostawca bez klucza jest pomijany, a gdy jednemu skończy się limit, Jimi przechodzi do następnego.")
            sekcja(k, "Claude (płatny, opcjonalny)", "klucz_claude", "model_claude", Ustawienia.MODEL_CLAUDE)
            sekcja(k, "Groq", "klucz_groq", "model_groq", Ustawienia.MODEL_GROQ)
            sekcja(k, "Gemini (Google AI Studio)", "klucz_gemini", "model_gemini", Ustawienia.MODEL_GEMINI)
            sekcja(k, "OpenRouter", "klucz_openrouter", "model_openrouter", Ustawienia.MODEL_OPENROUTER)
            sekcjaOllama(k)
            opis(k, "Nazwy modeli możesz zmienić, gdy dostawca je zmieni. Puste pole oznacza model domyślny. Nie wysyłaj do darmowych dostawców haseł ani danych wrażliwych.")
        }
        dzial("poczta", "📧  Poczta i wiadomości") { k ->
            opis(k, "Jimi może czytać Twoją pocztę i wiadomości na głos i w czacie: „przeczytaj maile”, „przeczytaj maila od Anny”, „przeczytaj wiadomości z WhatsAppa”, „co napisał Marek na WhatsAppie”, „czy mam nowe maile”. Tylko odczyt: nic nie wysyła, nie usuwa i nie oznacza maili jako przeczytanych.")
            naglowek(k, "E-mail (Gmail lub inna poczta IMAP)")
            opis(k, "Gmail: włącz weryfikację dwuetapową na koncie Google, potem w Koncie Google wyszukaj „Hasła do aplikacji”, utwórz hasło dla „Poczta” i wklej je tu (16 liter). Zwykłego hasła do konta nie wpisuj. Hasło zostaje tylko w tym telefonie i nie trafia do kopii zapasowej.")
            k.addView(nowePole("poczta_adres", "Adres e-mail", false, ""))
            k.addView(nowePole("klucz_poczta_haslo", "Hasło aplikacji", true, ""))
            k.addView(nowePole("poczta_serwer", "Serwer IMAP (domyślnie imap.gmail.com)", false, "imap.gmail.com"))
            przycisk(k, "🔎  Sprawdź połączenie z pocztą") {
                zapisz()
                Thread {
                    val w = try { val (n, _) = ImapPoczta.nieprzeczytane(applicationContext, 1); "Połączono. Nieprzeczytanych: $n" } catch (e: Exception) { "Błąd: " + (e.message ?: "połączenia") }
                    runOnUiThread { android.widget.Toast.makeText(this, w, android.widget.Toast.LENGTH_LONG).show() }
                }.start()
            }
            naglowek(k, "WhatsApp i SMS")
            opis(k, "WhatsApp nie udostępnia kont prywatnych innym programom, więc Jimi czyta treść z powiadomień (wymaga „Dostępu do powiadomień”, Ustawienia → Sterowanie telefonem). Zapisuje je w telefonie na 14 dni, żeby przeczytać je także po zamknięciu powiadomienia. Plik nie trafia do kopii zapasowej.")
            val zw = Switch(this)
            zw.text = "Zapisuj treść powiadomień z WhatsAppa, SMS i poczty (14 dni)"
            styl(zw)
            zw.textSize = 16f
            zw.isChecked = WiadomosciLog.wlaczone(this)
            zw.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "zapisuj_wiadomosci", if (v) "1" else "0") }
            k.addView(zw, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            przycisk(k, "🗑  Usuń zapisane wiadomości") { WiadomosciLog.wyczysc(this); android.widget.Toast.makeText(this, "Usunięto.", android.widget.Toast.LENGTH_SHORT).show() }
            naglowek(k, "Ważne SMS-y na głos (np. od operatora)")
            opis(k, "Gdy przyjdzie SMS, w którym nadawca zawiera poniższe słowo (np. „Lebara”), Jimi od razu przeczyta go na głos - przydatne np. do SMS-ów o braku internetu lub końcu ważności karty. Czyta KAŻDY SMS od tego nadawcy, nie tylko te o danych czy ważności - jeśli operator wysyła też reklamy, też je usłyszysz. Zależy to od tego, czy telefon pokazuje nadawcę jako nazwę (np. „Lebara”), a nie jako numer - jeśli alert nie zadziała, daj znać, jak dokładnie wygląda taki SMS.")
            val alertWl = Switch(this)
            alertWl.text = "Czytaj na głos SMS-y od wskazanego nadawcy"
            styl(alertWl)
            alertWl.textSize = 16f
            alertWl.isChecked = Ustawienia.pobierz(this, "alert_sms_wl", "0") == "1"
            alertWl.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "alert_sms_wl", if (v) "1" else "0") }
            k.addView(alertWl, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            k.addView(nowePole("alert_sms_nadawca", "Fragment nazwy nadawcy (np. Lebara)", false, "Lebara"))
        }
        dzial("zuzycie", "📊  Zużycie AI") { k ->
            opis(k, "Ile zapytań, tokenów i danych zużył każdy dostawca AI. Liczone tylko w tym telefonie. Tokeny podaje sam dostawca (wejście = Twoje pytanie z kontekstem, wyjście = odpowiedź). Dane zajmują kilkadziesiąt kB.")
            val rzad = LinearLayout(this); rzad.orientation = LinearLayout.HORIZONTAL
            zuzycieLista = LinearLayout(this); zuzycieLista.orientation = LinearLayout.VERTICAL
            for ((t, d) in listOf("Dziś" to 1, "7 dni" to 7, "30 dni" to 30, "Razem" to 0)) {
                val b = Button(this); b.text = t; b.textSize = 16f; b.setTextColor(Color.WHITE); b.isAllCaps = false; b.background = tlo(Color.parseColor("#2B3440"))
                b.setOnClickListener { zuzycieOkres = d; odswiezZuzycie() }
                rzad.addView(b, LinearLayout.LayoutParams(0, dp(52), 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(6)) })
            }
            k.addView(rzad)
            k.addView(zuzycieLista)
            przycisk(k, "🗑  Wyzeruj statystyki") { Zuzycie.wyzeruj(this); odswiezZuzycie() }
        }
        // Mikrofon
        dzial("mik", "🎙  Mikrofon i głos") { k ->
            sluchawkiStatus.textSize = 20f
            sluchawkiStatus.setTextColor(Color.WHITE)
            sluchawkiStatus.setPadding(dp(16), dp(16), dp(16), dp(16))
            sluchawkiStatus.background = tlo(KAFEL)
            odswiezSluchawki()
            k.addView(sluchawkiStatus)
            mikBt.text = "Gdy słuchawki Bluetooth są podłączone, słuchaj przez ich mikrofon i mów do nich"
            styl(mikBt)
            mikBt.isChecked = Ustawienia.mikrofonSluchawek(this)
            k.addView(mikBt)
            opis(k, "Słuchawki podłączone: Jimi słucha przez ich mikrofon i odpowiada w słuchawkach, więc telefon może leżeć na stole. Słuchawek brak: używa mikrofonu i głośnika telefonu. Wymaga Androida 13 lub nowszego. W czasie słuchania słuchawki grają jakością rozmowy. Test: napisz w czacie „test mikrofonu”.")
        }
        // Czuwanie
        dzial("czuwanie", "👂  Czuwanie") { k ->
            opis(k, "Żeby Jimi słyszał hasło „Jimi”, gdy ekran jest wyłączony lub używasz innej aplikacji, włącz czuwanie (👂 na górze ekranu) i nadaj dwa uprawnienia poniżej. Bez nich system Samsunga może wyłączyć nasłuch w tle.")
            val wl = Switch(this)
            wl.text = "Trzymaj procesor aktywny podczas czuwania (domyślnie wyłączone: znacznie mniejsze zużycie baterii; włącz tylko gdy hasło nie działa przy zgaszonym ekranie)"
            styl(wl)
            wl.textSize = 16f
            wl.isChecked = Ustawienia.pobierz(this, "czuw_wakelock", "0") == "1"
            wl.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "czuw_wakelock", if (v) "1" else "0") }
            val lpw = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpw.topMargin = dp(10)
            k.addView(wl, lpw)
            val vs = Switch(this)
            vs.text = "Wykrywaj hasło „Jimi” lokalnie (Vosk) zamiast przez Google: mniejsze zużycie baterii (eksperyment; pierwsze włączenie pobiera model ok. 40 MB, potrzebny internet)"
            styl(vs)
            vs.textSize = 16f
            vs.isChecked = Ustawienia.pobierz(this, "wykrywanie_hasla", "google") == "vosk"
            var bezReakcji = false
            vs.setOnCheckedChangeListener { _, v ->
                if (bezReakcji) return@setOnCheckedChangeListener
                if (!v) {
                    Ustawienia.zapisz(this, "wykrywanie_hasla", "google")
                    try { Nasluch.biezacy?.let { it.pauzuj(); it.wznow() } } catch (e: Exception) { }
                } else if (HasloVosk.gotowy(this)) {
                    Ustawienia.zapisz(this, "wykrywanie_hasla", "vosk")
                    try { Nasluch.biezacy?.let { it.pauzuj(); it.wznow() } } catch (e: Exception) { }
                } else {
                    val okno = android.app.AlertDialog.Builder(this).setTitle("Pobieranie modelu Vosk").setMessage("0%").setCancelable(false).show()
                    Thread {
                        val blad = HasloVosk.pobierzModel(applicationContext) { p -> runOnUiThread { okno.setMessage("$p%") } }
                        runOnUiThread {
                            okno.dismiss()
                            if (blad == null) {
                                Ustawienia.zapisz(this, "wykrywanie_hasla", "vosk")
                                try { Nasluch.biezacy?.let { it.pauzuj(); it.wznow() } } catch (e: Exception) { }
                                Toast.makeText(this, "Model pobrany. Hasło „Jimi” jest wykrywane lokalnie.", Toast.LENGTH_LONG).show()
                            } else {
                                bezReakcji = true
                                vs.isChecked = false
                                bezReakcji = false
                                Toast.makeText(this, blad, Toast.LENGTH_LONG).show()
                            }
                        }
                    }.start()
                }
            }
            val lpv = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpv.topMargin = dp(10)
            k.addView(vs, lpv)
            opis(k, "Z Vosk po haśle słychać „Słucham.”, a dopiero potem mów polecenie (nie w jednym zdaniu z hasłem). Gdy Vosk zawiedzie, Jimi sam wraca do rozpoznawania Google. Porównaj zużycie baterii: Ustawienia Androida, Bateria, Jimi i „Rozpoznawanie i synteza mowy”.")
            val auto = Switch(this)
            auto.text = "Uruchamiaj Jimiego ze startem telefonu (po restarcie otworzy się sam i wznowi nasłuch)"
            styl(auto)
            auto.textSize = 16f
            auto.isChecked = Ustawienia.pobierz(this, "autostart", "1") == "1"
            auto.setOnCheckedChangeListener { _, v ->
                Ustawienia.zapisz(this, "autostart", if (v) "1" else "0")
                if (v && !android.provider.Settings.canDrawOverlays(this)) {
                    android.widget.Toast.makeText(this, "Włącz Jimiemu „Wyświetlaj nad innymi aplikacjami”, bez tego Android nie pozwoli otworzyć się po restarcie.", android.widget.Toast.LENGTH_LONG).show()
                    try { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName"))) } catch (e: Exception) { }
                }
            }
            val lpa = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpa.topMargin = dp(10)
            k.addView(auto, lpa)
            przycisk(k, "🔍  Sprawdź, czy system usypia Jimiego") {
                val t = Uspienie.raport(this)
                android.app.AlertDialog.Builder(this).setTitle("Uśpienie i bateria").setMessage(t)
                    .setPositiveButton("OK", null)
                    .setNeutralButton("Informacje o aplikacji") { _, _ ->
                        startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                    }.show()
            }
            przycisk(k, "Zezwól na wyświetlanie nad innymi aplikacjami") {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
            }
            przycisk(k, "Nie ograniczaj baterii dla Jimiego") {
                try {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }
        // Prywatność
        dzial("zegarek", "⌚  Zegarek Garmin") { k ->
            opis(k, "Jimi wysyła krótkie powiadomienia „Jimi” na zegarek (Fenix) przez aplikację Garmin Connect. W Garmin Connect: Urządzenie, Powiadomienia, Powiadomienia aplikacji, zaznacz Jimi. Z zegarka możesz odpowiedzieć na powiadomienie (przycisk Odpowiedz), a tekst trafi do Jimiego jako polecenie.")
            val zsw = Switch(this)
            zsw.text = "Jimi wysyła powiadomienia na zegarek"
            styl(zsw)
            zsw.textSize = 16f
            zsw.isChecked = ZegarekModul.wlaczone(this)
            zsw.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "zegarek_on", if (v) "1" else "0") }
            val lpz = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpz.topMargin = dp(10)
            k.addView(zsw, lpz)
            przycisk(k, "🕖  Wysyłaj od godziny: " + ZegarekModul.od(this) + ":00") {
                android.app.TimePickerDialog(this, { _, h, _ -> Ustawienia.zapisz(this, "zegarek_od", h.toString()); recreate() }, ZegarekModul.od(this), 0, true).show()
            }
            przycisk(k, "🕙  Wysyłaj do godziny: " + ZegarekModul.do_(this) + ":00") {
                android.app.TimePickerDialog(this, { _, h, _ -> Ustawienia.zapisz(this, "zegarek_do", h.toString()); recreate() }, ZegarekModul.do_(this), 0, true).show()
            }
            val csw = Switch(this)
            csw.text = "Aplikacja Jimi na zegarku (Connect IQ): polecenia z menu zegarka"
            styl(csw)
            csw.textSize = 16f
            csw.isChecked = ZegarekMost.wlaczony(this)
            csw.setOnCheckedChangeListener { _, v ->
                Ustawienia.zapisz(this, "zegarek_ciq", if (v) "1" else "0")
                if (v) ZegarekMost.start(this) else ZegarekMost.stop(this)
            }
            val lpc = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpc.topMargin = dp(10)
            k.addView(csw, lpc)
            opis(k, "Wymaga aplikacji Jimi zainstalowanej na zegarku (folder zegarek w repozytorium Jimiego, instrukcja w README) i działającego Garmin Connect. Stan: " + ZegarekMost.stan + "\nOstatnio od zegarka: " + ZegarekMost.dziennik + "\nGłos na zegarku: " + ZegarekGlos.opis)
            przycisk(k, "📝  Polecenia w menu zegarka") {
                val pole = android.widget.EditText(this)
                pole.setText(Ustawienia.pobierz(this, "zegarek_menu", ZegarekMost.MENU_DOMYSLNE))
                pole.minLines = 6
                pole.gravity = Gravity.TOP
                pole.setPadding(dp(16), dp(12), dp(16), dp(12))
                android.app.AlertDialog.Builder(this)
                    .setTitle("Polecenia w menu zegarka")
                    .setMessage("Jeden wiersz to jedna pozycja: Etykieta|polecenie dla Jimiego (np. Minutnik 3 min|ustaw minutnik na 3 minuty). Bez kreski etykieta jest poleceniem. Do 12 pozycji; „Mów” zegarek dodaje sam.")
                    .setView(pole)
                    .setPositiveButton("Zapisz") { _, _ ->
                        Ustawienia.zapisz(this, "zegarek_menu", pole.text.toString())
                        ZegarekMost.wyslijMenu(this)
                        Toast.makeText(this, "Zapisane. Zegarek dostanie nową listę, gdy aplikacja jest połączona.", Toast.LENGTH_LONG).show()
                    }
                    .setNeutralButton("Przywróć domyślne") { _, _ ->
                        Ustawienia.zapisz(this, "zegarek_menu", ZegarekMost.MENU_DOMYSLNE)
                        ZegarekMost.wyslijMenu(this)
                    }
                    .setNegativeButton("Anuluj", null)
                    .show()
            }
            val msw = Switch(this)
            msw.text = "Czytaj odpowiedź na głos, na zegarku lub telefonie (gdy polecenie przyszło z zegarka)"
            styl(msw)
            msw.textSize = 16f
            msw.isChecked = ZegarekMost.czytajNaGlos(this)
            msw.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "zegarek_mow", if (v) "1" else "0") }
            val lpm = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lpm.topMargin = dp(10)
            k.addView(msw, lpm)
            przycisk(k, "⌚  Wyślij test na ekran aplikacji w zegarku") {
                ZegarekMost.wyslij(this, "Test: Jimi widzi zegarek.")
            }
            przycisk(k, "📲  Wyślij test na zegarek") {
                ZegarekModul.wyslij(this, "Test: Jimi jest połączony z zegarkiem.", true)
            }
        }
        dzial("kopia", "💾  Kopia zapasowa") { k ->
            opis(k, "Pełna kopia zawiera całą wiedzę, bazę olejów, notatki, zapisy gier i ustawienia. Przyrostowa tylko to, co zmieniło się od ostatniej kopii (szybka i mała). Pliki lądują w Pobrane/JimiKopie, skąd kopiujesz je w bezpieczne miejsce. Klucze API nie trafiają do kopii. Przywracanie: najpierw pełna, potem kolejne przyrostowe od najstarszej.")
            val st = TextView(this); st.setTextColor(Color.WHITE); st.textSize = 16f; st.text = KopiaModul.status(this)
            st.setPadding(dp(4), dp(8), dp(4), dp(8)); k.addView(st)
            fun rob(pelna: Boolean) {
                st.text = "Robię kopię…"
                Thread {
                    val w = KopiaModul.wykonaj(applicationContext, pelna)
                    runOnUiThread { st.text = w + "\n" + KopiaModul.status(this) }
                }.start()
            }
            przycisk(k, "💾  Pełna kopia zapasowa") { rob(true) }
            przycisk(k, "➕  Kopia przyrostowa") { rob(false) }
            przycisk(k, "📤  Udostępnij ostatnią kopię (Dysk, e-mail…)") {
                val u = KopiaModul.ostatniUri(this)
                if (u == null || u.scheme != "content") android.widget.Toast.makeText(this, "Najpierw zrób kopię (udostępnianie działa na Androidzie 10+)", android.widget.Toast.LENGTH_LONG).show()
                else {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEND)
                    i.type = "application/zip"; i.putExtra(android.content.Intent.EXTRA_STREAM, u); i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(android.content.Intent.createChooser(i, "Wyślij kopię Jimiego"))
                }
            }
            przycisk(k, "♻  Przywróć z pliku kopii") {
                val i = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                i.addCategory(android.content.Intent.CATEGORY_OPENABLE); i.type = "application/zip"
                try { startActivityForResult(i, 91) } catch (e: Exception) { }
            }
        }
        dzial("pobrane", "📁  Katalog Pobrane") { k ->
            opis(k, "Jimi może przeglądać katalog Pobrane w telefonie (tylko odczyt): pokazać jego strukturę w czacie, znaleźć plik, otworzyć PDF, zdjęcie, mp3 lub film, albo przeczytać plik tekstowy. Do tego Android wymaga uprawnienia „Dostęp do wszystkich plików”. Powiedz: „pokaż pobrane”.")
            val stp = TextView(this); stp.setTextColor(Color.WHITE); stp.textSize = 16f
            stp.text = if (PobraneModul.dostep(this)) "✅ Dostęp nadany" else "❌ Brak dostępu"
            stp.setPadding(dp(4), dp(8), dp(4), dp(8)); k.addView(stp)
            przycisk(k, "🔓  Nadaj dostęp do plików") { PobraneModul.poprosOUprawnienie(this) }
        }
        dzial("prywatnosc", "🔒  Prywatność notatek") { k ->
            notatkiAi.text = "Wysyłaj notatki i przypomnienia do AI (pozwala pytać: co zapamiętałeś?)"
            styl(notatkiAi)
            notatkiAi.isChecked = Ustawienia.notatkiDlaAi(this)
            k.addView(notatkiAi)
            opis(k, "Po wyłączeniu notatki zostają tylko w telefonie i nie są dołączane do pytań. Zobaczysz je po poleceniu „pokaż notatki”, które Jimi wykona lokalnie. Treść notatki trafia do AI tylko raz, gdy każesz ją zapamiętać.")
        }
        // Aplikacje
        dzial("apki", "📱  Aplikacje na telefonie") { k ->
            k.addView(nowePole("nazwa_nawigacji", "Nazwa aplikacji nawigacji (domyślnie: Nawigacja)", false, ""))
            k.addView(nowePole("pakiet_muzyki", "Pakiet odtwarzacza muzyki (domyślnie: com.sec.android.app.music)", false, ""))
            naglowek(k, "Ulubione miejsca")
            opis(k, "Jedno miejsce w linii: nazwa = adres, np. „dom = Jana Pawła II 5, Lublin”. Potem powiedz „wyznacz trasę do domu”. Możesz też powiedzieć: „zapamiętaj miejsce dom adres …”.")
            val m = nowePole("ulubione_miejsca", "dom = ulica numer, miasto", false, "")
            m.setSingleLine(false)
            m.minLines = 3
            m.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            k.addView(m)
        }
        // Sterowanie telefonem
        dzial("ster", "🎛  Sterowanie telefonem") { k ->
            opis(k, "Jimi steruje telefonem poleceniami głosowymi i pisanymi. Tu włączasz grupy poleceń i nadajesz zgody, których wymaga Android. Wyłączona grupa nie reaguje na polecenia.")
            k.addView(sterStatus)
            odswiezSter()
            przycisk(k, "🎛  Otwórz dotykowy panel sterowania") { startActivity(Intent(this, SterowanieActivity::class.java)) }
            naglowek(k, "Zgody systemowe")
            przycisk(k, "♿  Usługa dostępności (klikanie, przyciski, przełączniki)") {
                if (JimiDostepnosc.wlaczAuto(this)) {
                    Toast.makeText(this, "Usługa włączona.", Toast.LENGTH_SHORT).show(); odswiezSter()
                } else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            przycisk(k, "🔔  Dostęp do powiadomień (czytanie powiadomień)") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            przycisk(k, "💡  Zmiana ustawień systemu (jasność, wygaszanie, autoobrót)") {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            }
            przycisk(k, "🔕  Nie przeszkadzać (tryb cichy)") { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            przycisk(k, "📞  Kontakty, telefon i odbieranie połączeń") {
                startActivity(Intent(this, UprawnienieActivity::class.java).putExtra("uprawnienia",
                    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS)))
            }
            przycisk(k, "🔧  Skopiuj polecenie ADB (automatyczne włączanie usługi)") {
                val cmd = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("adb", cmd))
                Toast.makeText(this, "Skopiowano: $cmd", Toast.LENGTH_LONG).show()
            }
            opis(k, "Polecenie ADB jest opcjonalne: po jednorazowym wykonaniu z komputera Jimi sam włącza swoją usługę dostępności (np. po aktualizacji aplikacji), bez klikania w ustawieniach.")
            naglowek(k, "Grupy poleceń")
            for (g in SterowanieModul.GRUPY) {
                val sw = Switch(this)
                sw.text = g.ikona + "  " + g.nazwa + "\n" + g.opis
                styl(sw)
                sw.textSize = 16f
                sw.isChecked = Ustawienia.sterWl(this, g.id)
                sw.setOnCheckedChangeListener { _, v -> Ustawienia.ustawSter(this, g.id, v) }
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.topMargin = dp(8)
                k.addView(sw, lp)
            }
            naglowek(k, "Test polecenia")
            val test = EditText(this)
            test.hint = "np. jasność na 40 procent"
            test.setHintTextColor(Color.parseColor("#8A8F98"))
            test.setTextColor(Color.WHITE)
            test.textSize = 17f
            test.setSingleLine(true)
            k.addView(test)
            przycisk(k, "▶  Wykonaj polecenie") {
                val t = test.text.toString().trim()
                if (t.isNotEmpty()) {
                    val app = applicationContext
                    Thread {
                        val w = try {
                            Moduly.sprobuj(app, t)
                        } catch (e: Exception) {
                            "Błąd: " + e.message
                        }
                        runOnUiThread {
                            android.app.AlertDialog.Builder(this)
                                .setTitle("Wynik")
                                .setMessage(w ?: "Żaden moduł lokalny nie rozpoznał polecenia (w czacie poszłoby do AI).")
                                .setPositiveButton("OK", null).show()
                        }
                    }.start()
                }
            }
            przycisk(k, "📋  Lista poleceń sterowania") { Moduly.pokazPrzyklady(this, SterowanieModul) }
        }
        // Info
        dzial("info", "ℹ  O programie") { k ->
            val t = TextView(this)
            t.text = "Jimi — asystent głosowy\n\nWersja: " + Wersja.numer(this) + "\n\n" + Wersja.PRAWA
            t.textSize = 18f
            t.setTextColor(Color.WHITE)
            t.setPadding(0, dp(8), 0, dp(8))
            k.addView(t)
        }
    }

    override fun onActivityResult(rq: Int, rc: Int, d: android.content.Intent?) {
        super.onActivityResult(rq, rc, d)
        if (rq == 91 && rc == RESULT_OK) {
            val u = d?.data ?: return
            Thread {
                val w = KopiaModul.przywroc(applicationContext, u)
                runOnUiThread { android.widget.Toast.makeText(this, w, android.widget.Toast.LENGTH_LONG).show() }
            }.start()
        }
    }

    private fun dzial(id: String, tytul: String, zawartosc: (LinearLayout) -> Unit) {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.VERTICAL
        k.setPadding(dp(16), dp(12), dp(16), dp(24))
        val wroc = TextView(this)
        wroc.text = "←  Wróć"
        wroc.textSize = 20f
        wroc.setTypeface(null, Typeface.BOLD)
        wroc.setTextColor(Color.WHITE)
        wroc.gravity = Gravity.CENTER_VERTICAL
        wroc.setPadding(dp(16), dp(14), dp(16), dp(14))
        wroc.background = tlo(Color.parseColor("#2A6FA8"))
        wroc.setOnClickListener { pokaz(null) }
        val lpw = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpw.bottomMargin = dp(12)
        k.addView(wroc, lpw)
        val t = TextView(this)
        t.text = tytul
        t.textSize = 26f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(4), 0, dp(10))
        k.addView(t)
        zawartosc(k)
        val s = ScrollView(this)
        s.addView(k)
        dzialy[id] = Dzial(s, tytul)
    }

    private fun pokaz(id: String?) {
        zapisz()
        kontener.removeAllViews()
        otwarty = id
        if (id == null) {
            odswiezMenu()
            kontener.addView(dzialy["__menu"]!!.widok)
        } else {
            if (id == "mik") odswiezSluchawki()
            if (id == "ster") odswiezSter()
            if (id == "zuzycie") odswiezZuzycie()
            val w = dzialy[id]!!.widok
            (w.parent as? ViewGroup)?.removeView(w)
            kontener.addView(w)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (otwarty != null) pokaz(null) else { zapisz(); super.onBackPressed() }
    }

    override fun onResume() {
        super.onResume()
        if (otwarty == "mik") odswiezSluchawki()
        if (otwarty == "ster") odswiezSter()
    }

    override fun onPause() {
        zapisz()
        super.onPause()
    }

    private fun zapisz() {
        if (pola.isEmpty()) return
        for (p in pola) Ustawienia.zapisz(this, p.nazwa, p.pole.text.toString())
        Ustawienia.ustawNotatkiDlaAi(this, notatkiAi.isChecked)
        Ustawienia.ustawMikrofonSluchawek(this, mikBt.isChecked)
    }

    // ---------- elementy ----------

    private fun styl(c: Switch) {
        c.setTextColor(Color.WHITE)
        c.textSize = 18f
        c.setPadding(dp(16), dp(16), dp(16), dp(16))
        c.background = tlo(KAFEL)
        c.thumbTintList = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#4FC3F7"), Color.parseColor("#9AA0A6"))
        )
        c.trackTintList = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#2A6FA8"), Color.parseColor("#3A3F4A"))
        )
    }

    private fun przycisk(kol: LinearLayout, tekst: String, klik: () -> Unit) {
        val b = TextView(this)
        b.text = tekst
        b.textSize = 18f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.setPadding(dp(16), dp(16), dp(16), dp(16))
        b.background = tlo(Color.parseColor("#2A6FA8"))
        b.setOnClickListener { klik() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(10)
        kol.addView(b, lp)
    }

    private fun naglowek(kol: LinearLayout, tekst: String) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 20f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(AKCENT)
        t.setPadding(0, dp(18), 0, dp(6))
        kol.addView(t)
    }

    private fun opis(kol: LinearLayout, tekst: String) {
        val t = TextView(this)
        t.text = tekst
        t.textSize = 15f
        t.setTextColor(TEKST2)
        t.setPadding(0, dp(6), 0, dp(10))
        kol.addView(t)
    }

    private fun sekcja(kol: LinearLayout, tytul: String, nazwaKlucza: String, nazwaModelu: String, domyslnyModel: String) {
        naglowek(kol, tytul)
        val wl = Switch(this)
        wl.text = "Włączony (wyłącz na czas serwisu, klucz zostaje)"
        styl(wl)
        wl.textSize = 16f
        wl.isChecked = Ustawienia.dostawcaWlaczony(this, nazwaKlucza)
        wl.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "wl_$nazwaKlucza", if (v) "1" else "0") }
        val lpw = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpw.topMargin = dp(6); lpw.bottomMargin = dp(4)
        kol.addView(wl, lpw)
        kol.addView(nowePole(nazwaKlucza, "Klucz API", true, ""))
        kol.addView(nowePole(nazwaModelu, "Model (domyślnie $domyslnyModel)", false, domyslnyModel))
    }

    /** Ollama na serwerze domowym: bez klucza, domyślnie ostatnia w kolejce; przełącznik stawia ją na początku. */
    private fun sekcjaOllama(kol: LinearLayout) {
        naglowek(kol, "Ollama (serwer domowy, przez Tailscale)")
        val lpw = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6); bottomMargin = dp(4) } }
        val wl = Switch(this)
        wl.text = "Włączona (wymaga Tailscale w telefonie)"
        styl(wl)
        wl.textSize = 16f
        wl.isChecked = Ustawienia.dostawcaWlaczony(this, "klucz_ollama")
        wl.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "wl_klucz_ollama", if (v) "1" else "0") }
        kol.addView(wl, lpw())
        val pierwsza = Switch(this)
        pierwsza.text = "Najpierw Ollama (domyślnie jest ostatnia, jako zapas gdy inni dostawcy zawiodą)"
        styl(pierwsza)
        pierwsza.textSize = 16f
        pierwsza.isChecked = Ustawienia.pobierz(this, "ollama_pierwsza", "0") == "1"
        pierwsza.setOnCheckedChangeListener { _, v -> Ustawienia.zapisz(this, "ollama_pierwsza", if (v) "1" else "0") }
        kol.addView(pierwsza, lpw())
        val adres = nowePole("ollama_url", "Adres serwera (domyślnie ${Ustawienia.OLLAMA_URL}; puste = wyłączona)", false, "")
        if (!Ustawienia.maZapisane(this, "ollama_url")) adres.setText(Ustawienia.OLLAMA_URL)
        kol.addView(adres)
        kol.addView(nowePole("model_ollama", "Model (puste = pierwszy zainstalowany na serwerze)", false, ""))
    }

    private fun nowePole(nazwa: String, podpowiedz: String, tajne: Boolean, domyslna: String): EditText {
        val e = EditText(this)
        e.hint = podpowiedz
        e.setHintTextColor(Color.parseColor("#8A8F98"))
        e.setTextColor(Color.WHITE)
        e.textSize = 17f
        e.setSingleLine(true)
        e.isEnabled = true
        e.isFocusable = true
        e.isFocusableInTouchMode = true
        e.isClickable = true
        e.setOnClickListener {
            e.requestFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(e, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        e.inputType = if (tajne) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        e.setText(Ustawienia.pobierz(this, nazwa, ""))
        pola.add(Pole(nazwa, e))
        return e
    }
}
