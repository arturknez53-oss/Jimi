package pl.artsoft.jimi

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationManager
import android.app.SearchManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.accessibilityservice.AccessibilityService
import android.telecom.TelecomManager
import java.util.Locale

/**
 * Sterowanie telefonem: aplikacje, ustawienia systemu, dźwięk, ekran, komunikacja, aparat, internet,
 * przyciski systemu i klikanie (usługa dostępności), powiadomienia, informacje o telefonie, budzik i minutnik.
 * Każdą grupę można wyłączyć w ustawieniach Jimiego. © Artur Knez
 */
object SterowanieModul : Modul {
    override val id = "sterowanie"
    override val nazwa = "Sterowanie telefonem"
    override val ikona = "🎛"

    class Grupa(val id: String, val ikona: String, val nazwa: String, val opis: String)

    val GRUPY: List<Grupa> = listOf(
        Grupa("apki", "🚀", "Aplikacje", "otwórz [aplikacja], zamknij, odinstaluj, zainstaluj, zwolnij pamięć"),
        Grupa("ustawienia", "⚙", "Ustawienia systemu i przełączniki", "włącz/wyłącz wifi, bluetooth, tryb samolotowy, dane, lokalizację; otwórz ustawienia dźwięku, baterii…"),
        Grupa("dzwiek", "🔊", "Dźwięk", "tryb wibracji, tryb cichy, głośność dzwonka, nie przeszkadzać"),
        Grupa("ekran", "💡", "Ekran", "jasność na 40 procent, wygaszanie ekranu, autoobrót"),
        Grupa("komunikacja", "📞", "Wiadomości i połączenia", "napisz SMS do…, WhatsApp, e-mail, dodaj kontakt, odbierz, rozłącz"),
        Grupa("aparat", "📷", "Aparat i nagrywanie", "zrób zdjęcie, selfie, nagraj film, dyktafon, galeria"),
        Grupa("siec", "🌐", "Internet i mapy", "wyszukaj w Google, YouTube, pokaż na mapie, otwórz stronę"),
        Grupa("zegar", "⏰", "Budzik i minutnik", "ustaw budzik na 7:30, minutnik na 10 minut, pokaż budziki"),
        Grupa("dostep", "♿", "Klikanie i przyciski systemu", "wróć, ekran główny, kliknij [nazwa], przewiń, wpisz, zrzut ekranu (usługa dostępności)"),
        Grupa("powiadomienia", "🔔", "Powiadomienia", "przeczytaj powiadomienia, wyczyść powiadomienia"),
        Grupa("info", "ℹ", "Informacje o telefonie", "ile miejsca, ile pamięci RAM, jaki mam telefon, czy mam internet")
    )

    override val przyklady = listOf(
        "otwórz kalkulator / zamknij aplikację Facebook / zwolnij pamięć",
        "włącz wifi / wyłącz bluetooth / włącz tryb samolotowy / włącz dane mobilne",
        "otwórz ustawienia baterii / dźwięku / ekranu / aplikacji / ustawienia Jimiego",
        "tryb wibracji / tryb cichy / głośność dzwonka na 50 / włącz nie przeszkadzać",
        "jasność na 40 procent / jaśniej / ciemniej / wygaszanie ekranu na 2 minuty",
        "napisz SMS do Marka że będę za 10 minut / napisz na WhatsAppie do Ani że jadę",
        "odbierz / rozłącz / dodaj kontakt Jan numer 600100200 / pokaż historię połączeń",
        "zrób zdjęcie / zrób selfie / nagraj film / nagraj dźwięk / otwórz galerię",
        "wyszukaj pogoda w Lublinie w internecie / znajdź kotki na YouTube / pokaż piekarnię na mapie",
        "ustaw budzik na 7:30 / minutnik na 10 minut / wyłącz budzik",
        "wróć / ekran główny / ostatnie aplikacje / zrzut ekranu / zablokuj ekran / menu zasilania",
        "kliknij Zapisz / przewiń w dół / wpisz Lublin / co jest na ekranie / zamknij tę aplikację",
        "przeczytaj powiadomienia / wyczyść powiadomienia",
        "ile mam miejsca / ile mam RAM / jaki mam telefon / czy mam internet"
    )

    override fun otworz(a: android.app.Activity) {
        a.startActivity(Intent(a, SterowanieActivity::class.java))
    }

    private val nazwyGrup: Map<String, String> = GRUPY.associate { it.id to it.nazwa }

    private fun p(g: String, re: String, f: (Context, Dane) -> String?): Polecenie = Polecenie(Regex(re)) { c, d ->
        if (!Ustawienia.sterWl(c, g)) {
            "Sterowanie „" + (nazwyGrup[g] ?: g) + "” jest wyłączone w ustawieniach Jimiego (⚙ → Sterowanie telefonem)."
        } else f(c, d)
    }

    private val NOWE = Intent.FLAG_ACTIVITY_NEW_TASK

    private fun start(c: Context, i: Intent) {
        i.addFlags(NOWE)
        c.startActivity(i)
    }

    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun poprosOUprawnienia(c: Context, vararg u: String) {
        start(c, Intent(c, UprawnienieActivity::class.java).putExtra("uprawnienia", arrayOf(*u)))
    }

    // ---------- usługa dostępności ----------

    private const val BRAK_DOSTEPNOSCI = "Usługa dostępności Jimiego jest wyłączona. Włącz ją w ustawieniach Jimiego (⚙ → Sterowanie telefonem), a potem powtórz polecenie."

    /** Zwraca działającą usługę albo null (wtedy [brakDostepnosci] daje komunikat i pomaga ją włączyć). */
    private fun usluga(c: Context): JimiDostepnosc? {
        JimiDostepnosc.inst?.let { return it }
        if (JimiDostepnosc.wlaczAuto(c)) return JimiDostepnosc.poczekaj()
        return null
    }

    private fun brakDostepnosci(c: Context): String {
        start(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        return BRAK_DOSTEPNOSCI
    }

    private fun globalnie(c: Context, akcja: Int, ok: String, minSdk: Int = 0): String {
        if (Build.VERSION.SDK_INT < minSdk) return "Ta funkcja wymaga nowszego Androida."
        val u = usluga(c) ?: return brakDostepnosci(c)
        return if (u.global(akcja)) ok else "Nie udało się."
    }

    private const val JIMI_NA_WIERZCHU = "Jimi jest teraz na wierzchu. Przełącz się na aplikację, którą mam obsłużyć (przy włączonym czuwaniu Jimi słucha dalej), i powtórz polecenie."

    /** Dla poleceń działających na cudzym ekranie: usługa albo komunikat. */
    private fun naEkranie(c: Context, f: (JimiDostepnosc) -> String): String {
        val u = usluga(c) ?: return brakDostepnosci(c)
        if (u.naWierzchuJimi()) return JIMI_NA_WIERZCHU
        return f(u)
    }

    // ---------- aplikacje ----------

    private class Apka(val pakiet: String, val etykieta: String)

    private fun apki(c: Context): List<Apka> {
        val pm = c.packageManager
        val lista = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return lista.map { Apka(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
    }

    private fun znajdzApke(c: Context, nazwa: String): Apka? {
        val s = Tekst.norm(nazwa)
        if (s.length < 2) return null
        var wynik: Apka? = null
        var ocena = 0
        for (a in apki(c)) {
            val e = Tekst.norm(a.etykieta)
            if (e.isEmpty()) continue
            val o = when {
                e == s -> 4
                e.startsWith("$s ") || e.startsWith(s) && s.length >= 3 -> 3
                s.startsWith("$e ") && e.length >= 3 -> 2
                s.length >= 4 && e.contains(s) -> 1
                else -> 0
            }
            if (o > ocena) {
                ocena = o
                wynik = a
            }
        }
        return wynik
    }

    private val KATEGORIE: List<Pair<Regex, String>> = listOf(
        Regex("^(?:przegladark\\w*|internet|chrome)$") to Intent.CATEGORY_APP_BROWSER,
        Regex("^(?:poczt\\w*|mail\\w*|e ?mail\\w*)$") to Intent.CATEGORY_APP_EMAIL,
        Regex("^(?:kontakt\\w*)$") to Intent.CATEGORY_APP_CONTACTS,
        Regex("^(?:galeri\\w*|zdjecia)$") to Intent.CATEGORY_APP_GALLERY,
        Regex("^(?:kalkulator\\w*)$") to Intent.CATEGORY_APP_CALCULATOR,
        Regex("^(?:kalendarz\\w*)$") to Intent.CATEGORY_APP_CALENDAR,
        Regex("^(?:mapy|mapa|mape)$") to Intent.CATEGORY_APP_MAPS,
        Regex("^(?:wiadomosci|sms\\w*|esemes\\w*)$") to Intent.CATEGORY_APP_MESSAGING,
        Regex("^(?:sklep(?: play)?|google play)$") to Intent.CATEGORY_APP_MARKET
    )

    private fun otworzApke(c: Context, nazwa: String): String? {
        val a = znajdzApke(c, nazwa)
        if (a != null) {
            val i = c.packageManager.getLaunchIntentForPackage(a.pakiet)
            if (i != null) {
                start(c, i)
                return "Otwieram: " + a.etykieta + "."
            }
        }
        val n = Tekst.norm(nazwa)
        for ((re, kat) in KATEGORIE) {
            if (re.matches(n)) {
                return try {
                    start(c, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, kat))
                    "Otwieram: $nazwa."
                } catch (e: Exception) {
                    null
                }
            }
        }
        return null
    }

    private fun zamknijApke(c: Context, nazwa: String): String? {
        val a = znajdzApke(c, nazwa) ?: return null
        if (a.pakiet == c.packageName) return "Jimiego nie zamykam sam sobie."
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(a.pakiet)
        return "Zamknąłem w tle: " + a.etykieta + ". Aplikacja na ekranie nie da się zamknąć stąd — powiedz „zamknij tę aplikację”."
    }

    private fun zwolnijPamiec(c: Context): String {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val muzyka = Ustawienia.pobierz(c, "pakiet_muzyki", "com.sec.android.app.music")
        var n = 0
        for (a in apki(c)) {
            if (a.pakiet == c.packageName || a.pakiet == muzyka || a.pakiet.startsWith("com.android.systemui") || a.pakiet.contains("launcher")) continue
            am.killBackgroundProcesses(a.pakiet)
            n++
        }
        return "Zamknąłem w tle aplikacje ($n). Aplikacje z muzyką i launcher zostawiłem."
    }

    private fun odinstaluj(c: Context, nazwa: String): String? {
        val a = znajdzApke(c, nazwa) ?: return null
        start(c, Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pakiet)))
        return "Pytam Androida o odinstalowanie: " + a.etykieta + ". Potwierdź na ekranie."
    }

    private fun infoApki(c: Context, nazwa: String): String? {
        val a = znajdzApke(c, nazwa) ?: return null
        start(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pakiet)))
        return "Pokazuję informacje o: " + a.etykieta + "."
    }

    private fun sklep(c: Context, fraza: String): String {
        val q = Uri.encode(fraza)
        return try {
            start(c, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$q")))
            "Szukam w sklepie Play: $fraza. Instalację potwierdzasz sam."
        } catch (e: Exception) {
            start(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$q")))
            "Szukam w sklepie Play: $fraza."
        }
    }

    // ---------- ustawienia i przełączniki ----------

    private class Kafel(
        val nazwa: String,
        val etykiety: List<String>,
        val stan: ((Context) -> Boolean?)?,
        val panel: () -> Intent
    )

    private fun bezBledu(f: () -> Boolean?): Boolean? = try {
        f()
    } catch (e: Exception) {
        null
    }

    private val KAFELKI: Map<String, Kafel> = mapOf(
        "wifi" to Kafel("Wi-Fi", listOf("wi fi", "wifi"), { c ->
            bezBledu { (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }
        }) { Intent(Settings.ACTION_WIFI_SETTINGS) },
        "bluetooth" to Kafel("Bluetooth", listOf("bluetooth"), { c ->
            bezBledu { (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.isEnabled }
        }) { Intent(Settings.ACTION_BLUETOOTH_SETTINGS) },
        "samolot" to Kafel("Tryb samolotowy", listOf("tryb samolotowy", "samolot", "tryb lotniczy"), { c ->
            bezBledu { Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }
        }) { Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        "dane" to Kafel("Dane mobilne", listOf("dane mobilne", "transmisja danych", "dane komorkowe"), null) { Intent(Settings.ACTION_DATA_ROAMING_SETTINGS) },
        "lokalizacja" to Kafel("Lokalizacja", listOf("lokalizacja", "gps"), { c ->
            bezBledu {
                if (Build.VERSION.SDK_INT >= 28) (c.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isLocationEnabled else null
            }
        }) { Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        "dnd" to Kafel("Nie przeszkadzać", listOf("nie przeszkadzac", "nie przeszkadzaj"), { c ->
            bezBledu { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL }
        }) { Intent(Settings.ACTION_SOUND_SETTINGS) },
        "hotspot" to Kafel("Hotspot", listOf("hotspot mobilny", "mobilny hotspot", "hotspot", "punkt dostepu"), null) {
            Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings"))
        },
        "nfc" to Kafel("NFC", listOf("nfc"), null) { Intent(Settings.ACTION_NFC_SETTINGS) },
        "oszczedzanie" to Kafel("Oszczędzanie energii", listOf("oszczedzanie energii", "oszczedzanie baterii", "tryb oszczedzania", "oszczedzanie"), { c ->
            bezBledu { (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode }
        }) { Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS) },
        "ciemny" to Kafel("Tryb ciemny", listOf("tryb ciemny", "ciemny motyw", "ciemny"), { c ->
            (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }) { Intent(Settings.ACTION_DISPLAY_SETTINGS) }
    )

    private fun klucz(n: String): String? = when {
        n.startsWith("wi") -> "wifi"
        n.startsWith("bluetooth") || n.startsWith("blutacz") -> "bluetooth"
        n.startsWith("samolot") || n.startsWith("lotnicz") -> "samolot"
        n.startsWith("dane") || n.startsWith("transmisj") || n.startsWith("internet mobil") -> "dane"
        n.startsWith("lokalizac") || n.startsWith("gps") -> "lokalizacja"
        n.startsWith("nie przeszkadza") -> "dnd"
        n.startsWith("hotspot") || n.startsWith("mobilny hotspot") || n.startsWith("udostepnianie") -> "hotspot"
        n.startsWith("nfc") -> "nfc"
        n.startsWith("oszczedzani") -> "oszczedzanie"
        n.startsWith("ciemny") -> "ciemny"
        else -> null
    }

    private fun otworzPanel(c: Context, k: Kafel) {
        try {
            start(c, k.panel())
        } catch (e: Exception) {
            start(c, Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun przelacz(c: Context, kl: String, wlacz: Boolean?): String {
        val k = KAFELKI[kl] ?: return "Nie znam tego przełącznika."
        val stan = k.stan?.invoke(c)
        if (wlacz != null && stan != null && stan == wlacz) {
            return k.nazwa + " jest już " + (if (wlacz) "włączone." else "wyłączone.")
        }
        // Nie przeszkadzać: bezpośrednio, gdy Android dał dostęp
        if (kl == "dnd") {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                val chce = wlacz ?: (stan != true)
                nm.setInterruptionFilter(if (chce) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                return "Nie przeszkadzać: " + (if (chce) "włączone." else "wyłączone.")
            }
        }
        val u = usluga(c)
        if (u == null) {
            otworzPanel(c, k)
            return "Otwieram ustawienia: " + k.nazwa + ". Android nie pozwala aplikacji tego przełączać. Włącz usługę dostępności Jimiego (⚙ → Sterowanie telefonem), a przełączę to sam."
        }
        val ok = u.przelaczKafel(k.etykiety)
        if (!ok) {
            otworzPanel(c, k)
            return "Nie znalazłem kafelka „" + k.nazwa + "” w szybkich ustawieniach, więc otwieram ustawienia."
        }
        try {
            Thread.sleep(600)
        } catch (e: InterruptedException) {
        }
        val po = k.stan?.invoke(c)
        return k.nazwa + (if (po == null) ": przełączone." else if (po) ": włączone." else ": wyłączone.")
    }

    private class Ust(val re: String, val opis: String, val intent: () -> Intent)

    private val USTAWIENIA: List<Ust> = listOf(
        Ust("wi ?fi|siec wi ?fi|sieci wi ?fi", "ustawienia Wi-Fi") { Intent(Settings.ACTION_WIFI_SETTINGS) },
        Ust("bluetooth", "ustawienia Bluetooth") { Intent(Settings.ACTION_BLUETOOTH_SETTINGS) },
        Ust("tryb samolotowy|samolot|lotniczy", "tryb samolotowy") { Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        Ust("dane mobilne|transmisja danych|siec komorkowa|sieci komorkowe|komorkowe", "sieć komórkowa") { Intent(Settings.ACTION_DATA_ROAMING_SETTINGS) },
        Ust("zuzycie danych|uzycie danych|transfer", "zużycie danych") { Intent("android.settings.DATA_USAGE_SETTINGS") },
        Ust("hotspot|udostepnianie internetu|tethering", "hotspot") {
            Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings"))
        },
        Ust("lokalizacj\\w*|gps", "lokalizacja") { Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        Ust("nfc", "NFC") { Intent(Settings.ACTION_NFC_SETTINGS) },
        Ust("dzwiek|dzwieki|dzwieku|dzwiekow", "ustawienia dźwięku") { Intent(Settings.ACTION_SOUND_SETTINGS) },
        Ust("ekran|ekranu|wyswietlacz|wyswietlacza|czcionk\\w*|rozmiar czcionki|motyw\\w*", "ustawienia ekranu") { Intent(Settings.ACTION_DISPLAY_SETTINGS) },
        Ust("bateri\\w*|oszczedzani\\w*", "ustawienia baterii") { Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS) },
        Ust("pamiec|pamieci|magazyn|magazynu|dysk|miejsce na dysku", "pamięć") { Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
        Ust("aplikacji|aplikacje|zarzadzanie aplikacjami", "lista aplikacji") { Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS) },
        Ust("domyslnych aplikacji|domyslne aplikacje", "domyślne aplikacje") { Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) },
        Ust("dostepnosci|dostepnosc", "dostępność") { Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
        Ust("data i godzina|daty i godziny|daty|godziny|strefa czasowa", "data i godzina") { Intent(Settings.ACTION_DATE_SETTINGS) },
        Ust("jezyk|jezyka|jezyki|klawiatury|klawiatura", "język i klawiatura") { Intent(Settings.ACTION_LOCALE_SETTINGS) },
        Ust("vpn", "VPN") { Intent(Settings.ACTION_VPN_SETTINGS) },
        Ust("konta|kont|synchronizacji|synchronizacja", "konta i synchronizacja") { Intent(Settings.ACTION_SYNC_SETTINGS) },
        Ust("bezpieczenstwa|bezpieczenstwo|blokady ekranu|ekran blokady", "bezpieczeństwo") { Intent(Settings.ACTION_SECURITY_SETTINGS) },
        Ust("prywatnosci|prywatnosc|uprawnien", "prywatność") { Intent(Settings.ACTION_PRIVACY_SETTINGS) },
        Ust("informacje o telefonie|o telefonie|wersja systemu|wersji systemu", "informacje o telefonie") { Intent(Settings.ACTION_DEVICE_INFO_SETTINGS) },
        Ust("drukowania|drukowanie|drukarki", "drukowanie") { Intent(Settings.ACTION_PRINT_SETTINGS) },
        Ust("tapeta|tapety", "tapeta") { Intent(Intent.ACTION_SET_WALLPAPER) },
        Ust("przesylania ekranu|przesylanie ekranu|cast", "przesyłanie ekranu") { Intent(Settings.ACTION_CAST_SETTINGS) },
        Ust("dostep do powiadomien|dostepu do powiadomien", "dostęp do powiadomień") { Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
        Ust("opcji programisty|opcje programisty|tryb programisty", "opcje programisty") { Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) },
        Ust("wyszukiwania glosowego|asystenta|asystent", "asystent i głos") { Intent(Settings.ACTION_VOICE_INPUT_SETTINGS) }
    )

    // ---------- dźwięk ----------

    private fun trybDzwonka(c: Context, tryb: Int, opis: String): String {
        return try {
            audio(c).ringerMode = tryb
            opis
        } catch (e: SecurityException) {
            start(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            "Android wymaga zgody na „Nie przeszkadzać”. Zezwól Jimiemu na ekranie i powtórz polecenie."
        }
    }

    private fun glosnoscStrumienia(c: Context, strumien: Int, nazwa: String, procent: Int): String {
        val a = audio(c)
        val max = a.getStreamMaxVolume(strumien)
        val v = Math.round(max * procent.coerceIn(0, 100) / 100f)
        return try {
            a.setStreamVolume(strumien, v, 0)
            "Głośność $nazwa: " + (a.getStreamVolume(strumien) * 100 / Math.max(1, max)) + " procent."
        } catch (e: SecurityException) {
            start(c, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            "Android blokuje zmianę (tryb Nie przeszkadzać). Zezwól Jimiemu na ekranie i powtórz."
        }
    }

    // ---------- ekran ----------

    private fun maZapis(c: Context): Boolean = Settings.System.canWrite(c)

    private fun prosOZapis(c: Context): String {
        start(c, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName)))
        return "Potrzebuję zgody „Zmiana ustawień systemu”. Włącz ją dla Jimiego na ekranie i powtórz polecenie."
    }

    private fun jasnoscProcent(c: Context): Int =
        Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255

    private fun ustawJasnosc(c: Context, procent: Int): String {
        if (!maZapis(c)) return prosOZapis(c)
        val cr = c.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val w = Math.max(1, Math.round(255 * procent.coerceIn(0, 100) / 100f))
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, w)
        return "Jasność " + jasnoscProcent(c) + " procent."
    }

    // ---------- komunikacja ----------

    private fun numerLubKontakt(c: Context, kto: String): Pair<String, String>? {
        val cyfry = kto.replace(" ", "")
        if (Regex("^\\+?[0-9]{5,}$").matches(cyfry)) return Pair(cyfry, cyfry)
        val w = TelefonModul.znajdzNumer(c, kto) ?: return null
        return Pair(w.first, w.second)
    }

    private fun naWhatsApp(numer: String): String {
        var n = numer.replace(Regex("[^0-9+]"), "")
        n = if (n.startsWith("+")) n.substring(1) else if (n.startsWith("00")) n.substring(2) else if (n.length == 9) "48$n" else n
        return n
    }

    @SuppressLint("MissingPermission")
    private fun odbierz(c: Context): String {
        if (!TelefonModul.ma(c, Manifest.permission.ANSWER_PHONE_CALLS)) {
            poprosOUprawnienia(c, Manifest.permission.ANSWER_PHONE_CALLS)
            return "Potrzebuję zgody na odbieranie połączeń. Zezwól na ekranie i powtórz polecenie."
        }
        (c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).acceptRingingCall()
        return "Odbieram."
    }

    @SuppressLint("MissingPermission")
    private fun rozlacz(c: Context): String {
        if (!TelefonModul.ma(c, Manifest.permission.ANSWER_PHONE_CALLS)) {
            poprosOUprawnienia(c, Manifest.permission.ANSWER_PHONE_CALLS)
            return "Potrzebuję zgody na zarządzanie połączeniami. Zezwól na ekranie i powtórz polecenie."
        }
        if (Build.VERSION.SDK_INT < 28) return "Rozłączanie wymaga Androida 9 lub nowszego."
        val ok = (c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).endCall()
        return if (ok) "Rozłączone." else "Nie ma aktywnego połączenia."
    }

    // ---------- internet ----------

    private fun url(c: Context, adres: String, opis: String): String {
        start(c, Intent(Intent.ACTION_VIEW, Uri.parse(adres)))
        return opis
    }

    // ---------- informacje ----------

    private fun rozmiar(b: Long): String {
        val gb = b / 1073741824.0
        return if (gb >= 1) String.format(Locale("pl", "PL"), "%.1f GB", gb) else (b / 1048576).toString() + " MB"
    }

    private fun siec(c: Context): String {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return "Brak połączenia z internetem."
        val cap = cm.getNetworkCapabilities(n) ?: return "Brak połączenia z internetem."
        val rodzaj = when {
            cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "przez Wi-Fi"
            cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "przez sieć komórkową"
            cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "przez kabel"
            cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "przez VPN"
            else -> "przez inną sieć"
        }
        val dziala = cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return "Jest internet $rodzaj" + (if (dziala) "." else ", ale Android nie potwierdza dostępu do sieci.")
    }

    private fun miejsce(): String {
        val s = StatFs(Environment.getDataDirectory().path)
        return "Wolne miejsce: " + rozmiar(s.availableBytes) + " z " + rozmiar(s.totalBytes) + "."
    }

    private fun ram(c: Context): String {
        val mi = ActivityManager.MemoryInfo()
        (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return "Wolna pamięć RAM: " + rozmiar(mi.availMem) + " z " + rozmiar(mi.totalMem) + "."
    }

    private fun telefon(): String =
        Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + " (poziom API " + Build.VERSION.SDK_INT + ")."

    private fun tempBaterii(c: Context): String {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "Nie mogę odczytać baterii."
        val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10.0
        return String.format(Locale("pl", "PL"), "Temperatura baterii: %.1f °C.", t)
    }

    // ---------- budzik, minutnik ----------

    private fun minutnik(c: Context, sek: Int): String = Akcje.wykonaj(c, Akcje.Akcja("timer", sek.toString()))

    private fun sekundy(ile: Int, jednostka: String): Int = when {
        jednostka.startsWith("g") || jednostka == "h" -> ile * 3600
        jednostka.startsWith("m") -> ile * 60
        else -> ile
    }

    // ---------- polecenia ----------

    override val polecenia: List<Polecenie> = listOf(
        // --- zegar ---
        p("zegar", "^(?:jimi )?(?:ustaw |nastaw |wlacz )?(?:mi )?(?:minutnik|timer|odliczanie)(?: na)? (\\d{1,4}) ?(godzin\\w*|godz|h|minut\\w*|min|sekund\\w*|sek|s)$") { c, d ->
            val s = sekundy(d.grupa(1).toInt(), d.grupa(2))
            if (s <= 0) "Podaj czas większy od zera." else minutnik(c, s)
        },
        p("zegar", "^(?:jimi )?(?:ustaw |nastaw |wlacz )?(?:mi )?(?:minutnik|timer|odliczanie)(?: na)? (pol godziny|kwadrans|godzine)$") { c, d ->
            minutnik(c, when (d.grupa(1)) { "kwadrans" -> 900; "godzine" -> 3600; else -> 1800 })
        },
        p("zegar", "^(?:jimi )?(?:ustaw |nastaw |zrob )?(?:mi )?(?:budzik|alarm)(?: na)? (?:godzine )?(\\d{1,2})(?: (\\d{2}))?(?: (rano|wieczorem|po poludniu|w nocy))?$") { c, d ->
            var g = d.grupa(1).toInt()
            val m = if (d.grupa(2).isEmpty()) 0 else d.grupa(2).toInt()
            val pora = d.grupa(3)
            if ((pora == "wieczorem" || pora == "po poludniu") && g in 1..11) g += 12
            Akcje.wykonaj(c, Akcje.Akcja("budzik", "$g:$m"))
        },
        p("zegar", "^(?:jimi )?(?:wylacz|zatrzymaj|zgas|odwolaj) (?:ten |najblizszy )?(?:budzik|alarm)$") { c, _ ->
            start(c, Intent(AlarmClock.ACTION_DISMISS_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT))
            "Wyłączam najbliższy budzik."
        },
        p("zegar", "^(?:jimi )?(?:drzemka|odloz budzik|przeloz budzik)$") { c, _ ->
            start(c, Intent(AlarmClock.ACTION_SNOOZE_ALARM))
            "Drzemka."
        },
        p("zegar", "^(?:jimi )?(?:pokaz|otworz|jakie mam) (?:moje )?(?:budziki|alarmy)$") { c, _ ->
            start(c, Intent(AlarmClock.ACTION_SHOW_ALARMS)); "Pokazuję budziki."
        },
        p("zegar", "^(?:jimi )?(?:pokaz|otworz) (?:moje )?(?:minutniki|timery)$") { c, _ ->
            start(c, Intent(AlarmClock.ACTION_SHOW_TIMERS)); "Pokazuję minutniki."
        },

        // --- ustawienia: przełączniki ---
        p("ustawienia", "^(?:jimi )?(wlacz|zalacz|wylacz|przelacz|zmien|uruchom|wylaczyc|wlaczyc) (?:mi )?(?:tryb |funkcje |funkcje )?(wi ?fi|bluetooth|samolot\\w*|lotniczy|dane mobilne|transmisje danych|transmisja danych|internet mobilny|lokalizacj\\w*|gps|nie przeszkadza\\w*|hotspot|mobilny hotspot|udostepnianie internetu|nfc|oszczedzani\\w*(?: baterii| energii)?|ciemny(?: tryb| motyw)?)$") { c, d ->
            val k = klucz(d.grupa(2))
            if (k == null) null else {
                val a = d.grupa(1)
                przelacz(c, k, if (a.startsWith("wlacz") || a.startsWith("zalacz") || a == "uruchom") true else if (a.startsWith("wylacz")) false else null)
            }
        },
        // --- ustawienia: otwieranie ekranów ---
        p("ustawienia", "^(?:jimi )?(?:otworz |pokaz )?ustawienia jimiego$") { c, _ ->
            start(c, Intent(c, UstawieniaActivity::class.java)); "Otwieram ustawienia Jimiego."
        },
        p("ustawienia", "^(?:jimi )?(?:otworz |pokaz |wejdz w |przejdz do )?(?:glowne )?ustawienia(?: telefonu| systemu| androida)?$") { c, _ ->
            start(c, Intent(Settings.ACTION_SETTINGS)); "Otwieram ustawienia telefonu."
        }
    ) + USTAWIENIA.map { u ->
        p("ustawienia", "^(?:jimi )?(?:(?:otworz |pokaz |przejdz do |wejdz w |wejdz do )(?:ustawienia |ustawien |ustawienie )?|(?:ustawienia |ustawien |ustawienie ))(?:" + u.re + ")(?: ustawienia)?$") { c, _ ->
            try {
                start(c, u.intent())
                "Otwieram: " + u.opis + "."
            } catch (e: Exception) {
                start(c, Intent(Settings.ACTION_SETTINGS))
                "Nie znalazłem tego ekranu, otwieram ustawienia telefonu."
            }
        }
    } + listOf(
        // --- dźwięk ---
        p("dzwiek", "^(?:jimi )?(?:wlacz |ustaw )?(?:tryb )?(?:wibracji|wibracje|wibracja|wibrowanie)$") { c, _ ->
            trybDzwonka(c, AudioManager.RINGER_MODE_VIBRATE, "Tryb wibracji.")
        },
        p("dzwiek", "^(?:jimi )?(?:(?:wlacz |ustaw )?tryb (?:cichy|bezdzwiekowy)|wycisz telefon|wycisz dzwonek)$") { c, _ ->
            trybDzwonka(c, AudioManager.RINGER_MODE_SILENT, "Tryb cichy.")
        },
        p("dzwiek", "^(?:jimi )?(?:(?:wlacz|ustaw|przywroc) (?:tryb )?(?:normalny|dzwiekowy|z dzwiekiem)|wlacz dzwiek telefonu|wlacz dzwonek)$") { c, _ ->
            trybDzwonka(c, AudioManager.RINGER_MODE_NORMAL, "Tryb z dźwiękiem.")
        },
        p("dzwiek", "^(?:jimi )?(?:ustaw )?glosnosc (dzwonka|alarmu|powiadomien|rozmow|rozmowy|multimediow|muzyki|filmow) (?:na )?(\\d{1,3})(?: procent| proc)?$") { c, d ->
            val (s, n) = when (d.grupa(1)) {
                "dzwonka" -> Pair(AudioManager.STREAM_RING, "dzwonka")
                "alarmu" -> Pair(AudioManager.STREAM_ALARM, "alarmu")
                "powiadomien" -> Pair(AudioManager.STREAM_NOTIFICATION, "powiadomień")
                "rozmow", "rozmowy" -> Pair(AudioManager.STREAM_VOICE_CALL, "rozmów")
                else -> Pair(AudioManager.STREAM_MUSIC, "multimediów")
            }
            glosnoscStrumienia(c, s, n, d.grupa(2).toInt())
        },
        p("dzwiek", "^(?:jimi )?(?:glosnosc )?(?:na )?(?:maksa|maxa|maksimum|maksymalnie|maksymalna glosnosc)$") { c, _ ->
            glosnoscStrumienia(c, AudioManager.STREAM_MUSIC, "multimediów", 100)
        },

        // --- ekran ---
        p("ekran", "^(?:jimi )?(?:ustaw )?jasnosc (?:ekranu )?(?:na )?(\\d{1,3})(?: procent| proc)?$") { c, d ->
            ustawJasnosc(c, d.grupa(1).toInt())
        },
        p("ekran", "^(?:jimi )?(?:zrob )?(?:troche |duzo |nieco )?(jasniej|ciemniej)$|^(?:jimi )?(zwieksz|zmniejsz|podkrec|sciemnij|rozjasnij) jasnosc$|^(?:jimi )?(rozjasnij|sciemnij) ekran$") { c, d ->
            val wiecej = d.n.contains("jasniej") || d.n.contains("zwieksz") || d.n.contains("podkrec") || d.n.contains("rozjasnij")
            if (!maZapis(c)) prosOZapis(c) else ustawJasnosc(c, jasnoscProcent(c) + (if (wiecej) 15 else -15))
        },
        p("ekran", "^(?:jimi )?(?:wlacz )?(?:automatyczna jasnosc|jasnosc automatyczna|auto jasnosc|jasnosc auto|automatyczn\\w+ jasnosc)$") { c, _ ->
            if (!maZapis(c)) prosOZapis(c) else {
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                "Jasność automatyczna włączona."
            }
        },
        p("ekran", "^(?:jimi )?(?:ustaw )?(?:wygaszanie ekranu|czas wygaszania|czas swiecenia ekranu|wygaszacz|wygaszanie) (?:na )?(\\d{1,3}) (sekund\\w*|minut\\w*|min)$") { c, d ->
            if (!maZapis(c)) prosOZapis(c) else {
                val s = sekundy(d.grupa(1).toInt(), d.grupa(2))
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, s * 1000)
                "Ekran będzie gasł po " + (if (s >= 60) (s / 60).toString() + " min" else "$s s") + "."
            }
        },
        p("ekran", "^(?:jimi )?(wlacz|wylacz) (?:automatyczne )?(?:auto ?obr\\w+|obracanie(?: ekranu)?|obrot(?: ekranu)?|rotacj\\w+)$") { c, d ->
            if (!maZapis(c)) prosOZapis(c) else {
                val on = d.grupa(1) == "wlacz"
                Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
                "Autoobrót ekranu " + (if (on) "włączony." else "wyłączony.")
            }
        },

        // --- komunikacja ---
        p("komunikacja", "^(?:jimi )?(?:napisz|wyslij|zredaguj) (?:mi )?(?:wiadomosc )?(?:na |przez |w )?(?:whatsapp\\w*|watsap\\w*|whats app\\w*) do (.+?)(?: (?:tresc|o tresci|ze|mowiac ze) (.+))?$") { c, d ->
            if (!TelefonModul.ma(c, Manifest.permission.READ_CONTACTS)) TelefonModul.brakUprawnien(c) else {
                val kto = numerLubKontakt(c, d.grupa(1))
                if (kto == null) "Nie znalazłem w kontaktach: " + d.grupa(1) + "." else {
                    val tresc = if (d.m.groups[2] != null) d.reszta(2) else ""
                    val adres = "https://wa.me/" + naWhatsApp(kto.second) + (if (tresc.isNotEmpty()) "?text=" + Uri.encode(tresc) else "")
                    url(c, adres, "Otwieram WhatsApp do: " + kto.first + ". Wysyłasz sam przyciskiem.")
                }
            }
        },
        p("komunikacja", "^(?:jimi )?(?:napisz|wyslij|zredaguj) (?:mi )?(?:sms|smsa|esemesa|esemes|wiadomosc|wiadomosc sms|sms ?a?) do (.+?)(?: (?:tresc|o tresci|ze|mowiac ze) (.+))?$") { c, d ->
            if (!TelefonModul.ma(c, Manifest.permission.READ_CONTACTS)) TelefonModul.brakUprawnien(c) else {
                val kto = numerLubKontakt(c, d.grupa(1))
                if (kto == null) "Nie znalazłem w kontaktach: " + d.grupa(1) + "." else {
                    val tresc = if (d.m.groups[2] != null) d.reszta(2) else ""
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(kto.second))).putExtra("sms_body", tresc)
                    start(c, i)
                    "Przygotowałem SMS do: " + kto.first + ". Naciśnij wyślij."
                }
            }
        },
        p("komunikacja", "^(?:jimi )?(?:napisz|wyslij|zredaguj) (?:mi )?(?:nowego )?(?:e ?mail\\w*|mail\\w*|mejl\\w*)(?: (?:tresc|o tresci|ze) (.+))?$") { c, d ->
            val tresc = if (d.m.groups[1] != null) d.reszta(1) else ""
            start(c, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_TEXT, tresc))
            "Otwieram nowy e-mail. Adresata i wysłanie ustawiasz sam."
        },
        p("komunikacja", "^(?:jimi )?dodaj kontakt (.+?) (?:numer|telefon|numer telefonu) ([0-9 +]{5,})$") { c, d ->
            val imie = d.reszta(1).replace(Regex("\\s+(?:numer|telefon)\\b.*$", RegexOption.IGNORE_CASE), "")
            start(c, Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                .putExtra(ContactsContract.Intents.Insert.NAME, imie)
                .putExtra(ContactsContract.Intents.Insert.PHONE, d.grupa(2).replace(" ", "")))
            "Dodaję kontakt: $imie. Zapisz go na ekranie."
        },
        p("komunikacja", "^(?:jimi )?(?:pokaz|otworz) (?:moje )?kontakty$") { c, _ ->
            start(c, Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)); "Pokazuję kontakty."
        },
        p("komunikacja", "^(?:jimi )?(?:pokaz|otworz) (?:moja )?(?:historie polaczen|ostatnie polaczenia|rejestr polaczen|nieodebrane|nieodebrane polaczenia)$") { c, _ ->
            start(c, Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI)); "Pokazuję historię połączeń."
        },
        p("komunikacja", "^(?:jimi )?(?:odbierz|odbierz telefon|odbierz polaczenie|odbierz rozmowe)$") { c, _ -> odbierz(c) },
        p("komunikacja", "^(?:jimi )?(?:rozlacz|rozlacz sie|odloz sluchawke|zakoncz rozmowe|zakoncz polaczenie|odrzuc|odrzuc polaczenie|odrzuc telefon)$") { c, _ -> rozlacz(c) },

        // --- aparat ---
        p("aparat", "^(?:jimi )?(?:zrob|zrobmy|strzel) (?:mi )?(?:zdjecie|fotke|foto|fote)$") { c, _ ->
            start(c, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); "Otwieram aparat. Zdjęcie zrobisz spustem."
        },
        p("aparat", "^(?:jimi )?(?:zrob |strzel )?(?:mi )?(?:selfie|selfika|zdjecie z przodu|zdjecie sobie)$") { c, _ ->
            start(c, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true))
            "Otwieram aparat przedni."
        },
        p("aparat", "^(?:jimi )?(?:nagraj|nagrywaj|zacznij nagrywac) (?:mi )?(?:film|wideo|filmik|video)$") { c, _ ->
            start(c, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)); "Otwieram kamerę."
        },
        p("aparat", "^(?:jimi )?(?:nagraj|nagrywaj|wlacz) (?:mi )?(?:dzwiek|glos|dyktafon|notatke glosowa)$|^(?:jimi )?dyktafon$") { c, _ ->
            start(c, Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)); "Otwieram dyktafon."
        },
        p("aparat", "^(?:jimi )?(?:otworz|pokaz) (?:moja )?(?:galerie|zdjecia|moje zdjecia)$") { c, _ ->
            start(c, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)); "Otwieram galerię."
        },

        // --- internet i mapy ---
        p("siec", "^(?:jimi )?(?:otworz|wejdz na|pokaz) (?:strone |witryne |adres )?(?:www )?((?:[a-z0-9]+ )+(?:pl|com|eu|org|net|nl|je|io|lv))$") { c, d ->
            val host = d.grupa(1).replace(' ', '.')
            url(c, "https://$host", "Otwieram stronę $host.")
        },
        p("siec", "^(?:jimi )?(?:wyszukaj|znajdz|szukaj|pokaz|wlacz|pusc) (.+?) (?:na|w) youtube\\w*$") { c, d ->
            val f = d.reszta(1).replace(Regex("\\s+(?:na|w)\\s+youtube\\w*\\s*$", RegexOption.IGNORE_CASE), "")
            url(c, "https://www.youtube.com/results?search_query=" + Uri.encode(f), "Szukam na YouTube: $f.")
        },
        p("siec", "^(?:jimi )?(?:pokaz|znajdz|szukaj|wyszukaj) (.+?) (?:na mapie|na mapach|w mapach|w google maps)$") { c, d ->
            val f = d.reszta(1).replace(Regex("\\s+(?:na mapie|na mapach|w mapach|w google maps)\\s*$", RegexOption.IGNORE_CASE), "")
            url(c, "geo:0,0?q=" + Uri.encode(f), "Pokazuję na mapie: $f.")
        },
        p("siec", "^(?:jimi )?(?:wyszukaj|poszukaj|wygoogluj|zagoogluj|sprawdz w google|poszukaj w google|wyszukaj w google) (.+)$") { c, d ->
            val f = d.reszta(1).replace(Regex("\\s+(?:w internecie|w google|w googlu|w sieci)\\s*$", RegexOption.IGNORE_CASE), "")
            start(c, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, f))
            "Szukam: $f."
        },

        // --- klikanie i przyciski systemu ---
        p("dostep", "^(?:jimi )?(?:wroc|wstecz|cofnij|cofnij sie|przycisk wstecz|krok wstecz)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_BACK, "Wstecz.")
        },
        p("dostep", "^(?:jimi )?(?:ekran glowny|pulpit|przycisk home|wroc do pulpitu|idz do pulpitu|na pulpit|idz do domu)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_HOME, "Ekran główny.")
        },
        p("dostep", "^(?:jimi )?(?:ostatnie aplikacje|ostatnio uzywane|przelacz aplikacje|pokaz ostatnie|otwarte aplikacje|pokaz otwarte aplikacje)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_RECENTS, "Ostatnie aplikacje.")
        },
        p("dostep", "^(?:jimi )?(?:pokaz |rozwin |otworz |opusc )(?:panel |pasek )?powiadomien\\w*$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Panel powiadomień.")
        },
        p("dostep", "^(?:jimi )?(?:pokaz |rozwin |otworz )?(?:panel )?(?:szybkie ustawienia|szybkich ustawien|szybki panel)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Szybkie ustawienia.")
        },
        p("dostep", "^(?:jimi )?(?:zablokuj|zablokuj ekran|zablokuj telefon|uspij ekran|uspij telefon|wylacz ekran|zgas ekran|zablokuj sie)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Ekran zablokowany.", 28)
        },
        p("dostep", "^(?:jimi )?(?:zrob )?(?:zrzut ekranu|screenshot|zrzut|zrob zrzut)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Zrzut ekranu zrobiony.", 28)
        },
        p("dostep", "^(?:jimi )?(?:menu zasilania|pokaz menu zasilania|wylacz telefon|zrestartuj telefon|restart telefonu)$") { c, _ ->
            globalnie(c, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, "Menu zasilania.")
        },
        p("dostep", "^(?:jimi )?(?:przewin|przesun|scrolluj)(?: ekran| strone| liste)?(?: (?:w |do )?(dol|dolu|gore|gory|prawo|lewo))?$") { c, d ->
            naEkranie(c) { u ->
                val k = d.grupa(1)
                val poziomo = k == "prawo" || k == "lewo"
                val dol = k.isEmpty() || k.startsWith("dol") || k == "prawo"
                if (u.przewin(dol, poziomo)) "Przewijam." else "Nie udało się przewinąć."
            }
        },
        p("dostep", "^(?:jimi )?(?:w dol|na dol|nizej|jeszcze nizej|w gore|na gore|wyzej|jeszcze wyzej)$") { c, d ->
            naEkranie(c) { u -> if (u.przewin(d.n.contains("dol") || d.n.contains("nizej"))) "Przewijam." else "Nie udało się przewinąć." }
        },
        p("dostep", "^(?:jimi )?(?:kliknij|nacisnij|stuknij|dotknij|wybierz|kliknij w|nacisnij na)(?: w| na)? (.+)$") { c, d ->
            naEkranie(c) { u ->
                val cel = d.grupa(1)
                if (u.kliknijTekst(cel)) "Kliknąłem: $cel." else "Nie widzę na ekranie: $cel."
            }
        },
        p("dostep", "^(?:jimi )?(?:wpisz|podyktuj|wstaw tekst)\\s+(.+)$") { c, d ->
            naEkranie(c) { u -> if (u.wpisz(d.reszta(1))) "Wpisane." else "Nie ma aktywnego pola tekstowego. Dotknij pola i powtórz." }
        },
        p("dostep", "^(?:jimi )?(?:enter|zatwierdz|potwierdz wpis|zatwierdz wpis)$") { c, _ ->
            naEkranie(c) { u -> if (u.enter()) "Zatwierdzone." else "Nie udało się zatwierdzić (wymaga Androida 11 i aktywnego pola)." }
        },
        p("dostep", "^(?:jimi )?(?:co jest na ekranie|przeczytaj ekran|co widzisz na ekranie|co widac|odczytaj ekran|przeczytaj mi ekran|co mam na ekranie)$") { c, _ ->
            naEkranie(c) { u ->
                val t = u.tekstyEkranu(40)
                if (t.isEmpty()) "Nie widzę tekstu na ekranie." else {
                    val s = t.joinToString(". ")
                    if (s.length > 700) s.substring(0, 700) + "…" else s
                }
            }
        },
        p("dostep", "^(?:jimi )?(?:zamknij (?:te |ta |tą )?(?:aplikacje|apke|program)|zamknij to|zamknij aktualna aplikacje)$") { c, _ ->
            naEkranie(c) { u ->
                val pkt = u.pakietNaWierzchu()
                u.global(AccessibilityService.GLOBAL_ACTION_HOME)
                if (pkt != null) {
                    Thread.sleep(700)
                    (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkt)
                }
                "Zamknąłem aplikację."
            }
        },

        // --- powiadomienia ---
        p("powiadomienia", "^(?:jimi )?(?:przeczytaj|odczytaj|czytaj|pokaz|jakie mam|co mam w|co jest w) (?:moje |mi )?(?:nowe )?powiadomi\\w*$|^(?:jimi )?(?:co nowego|co mam nowego)$") { c, _ ->
            val l = JimiPowiadomienia.inst
            if (l == null) {
                start(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                "Żeby czytać powiadomienia, włącz Jimiemu „Dostęp do powiadomień” na ekranie i powtórz polecenie."
            } else {
                val w = l.lista(c)
                if (w.isEmpty()) "Nie masz nowych powiadomień." else
                    "Powiadomienia (" + w.size + "): " + w.take(8).joinToString(". ") { x ->
                        x.aplikacja + ": " + listOf(x.tytul, x.tekst).filter { it.isNotBlank() }.joinToString(", ")
                    }
            }
        },
        p("powiadomienia", "^(?:jimi )?ile (?:mam )?powiadomien$") { c, _ ->
            val l = JimiPowiadomienia.inst
            if (l == null) {
                start(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                "Najpierw włącz Jimiemu „Dostęp do powiadomień”."
            } else "Masz powiadomień: " + l.lista(c).size + "."
        },
        p("powiadomienia", "^(?:jimi )?(?:wyczysc|usun|skasuj|zamknij|wymaz) (?:wszystkie |moje )?powiadomi\\w*$") { c, _ ->
            val l = JimiPowiadomienia.inst
            if (l == null) {
                start(c, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                "Najpierw włącz Jimiemu „Dostęp do powiadomień”."
            } else {
                l.cancelAllNotifications(); "Powiadomienia wyczyszczone."
            }
        },

        // --- informacje ---
        p("info", "^(?:jimi )?(?:(?:ile|jaki|jaka|jak|sprawdz|podaj|powiedz|pokaz)\\b.*\\b(?:miejsca|pamieci\\w*|pamiec|wolnego)(?: .*)?|wolne miejsce|stan (?:mojej )?pamieci|stan pamieci telefonu)$") { _, _ -> miejsce() },
        p("info", "^(?:jimi )?(?:ile (?:mam )?(?:wolnej )?ram|stan ram|ile ramu|wolna ram|ile mam ramu)$") { c, _ -> ram(c) },
        p("info", "^(?:jimi )?(?:jaki mam telefon|jaki to telefon|jaki model telefonu|jaka wersja androida|jaki mam android|informacje o telefonie)$") { _, _ -> telefon() },
        p("info", "^(?:jimi )?(?:czy mam internet|czy jest internet|jaka siec|jaka mam siec|stan sieci|czy dziala internet|jakie mam polaczenie|na czym jestem)$") { c, _ -> siec(c) },
        p("info", "^(?:jimi )?(?:czy (?:jestes|jimi jest) (?:uspiony|usypiany)|czy system (?:cie )?usypia jimiego|sprawdz usypianie|czy jimi spi|diagnostyka uspienia|stan uspienia)$") { c, _ -> Uspienie.raport(c) },
        p("info", "^(?:jimi )?(?:jaka (?:jest )?temperatura baterii|czy telefon jest goracy)$") { c, _ -> tempBaterii(c) },

        // --- aplikacje (ogólne „otwórz X” na końcu, bo pasuje do wszystkiego) ---
        Polecenie(Regex("^(?:jimi )?(?:zainstaluj|pobierz|znajdz w sklepie|szukaj w sklepie) (?:aplikacje |apke )?(.+)$")) { c, d ->
            if (!Ustawienia.sterWl(c, "apki")) null else sklep(c, d.reszta(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:odinstaluj|usun aplikacje|usun apke) (?:aplikacje |apke )?(.+)$")) { c, d ->
            if (!Ustawienia.sterWl(c, "apki")) null else odinstaluj(c, d.grupa(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:informacje o aplikacji|info o aplikacji|ustawienia aplikacji|uprawnienia aplikacji) (.+)$")) { c, d ->
            if (!Ustawienia.sterWl(c, "apki")) null else infoApki(c, d.grupa(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:zwolnij pamiec|zamknij aplikacje w tle|zamknij wszystkie aplikacje|wyczysc ram|przyspiesz telefon|wyczysc pamiec ram)$")) { c, _ ->
            if (!Ustawienia.sterWl(c, "apki")) null else zwolnijPamiec(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:zamknij|zakoncz|zabij|wylacz) (?:aplikacje |apke |program )(.+)$")) { c, d ->
            if (!Ustawienia.sterWl(c, "apki")) null else zamknijApke(c, d.grupa(1))
        },
        Polecenie(Regex("^(?:jimi )?(?:otworz|uruchom|odpal|wlacz|przejdz do|wejdz do|wejdz w) (?:mi )?(?:aplikacje |apke |program )?(.+)$")) { c, d ->
            if (!Ustawienia.sterWl(c, "apki")) null else otworzApke(c, d.grupa(1))
        }
    )
}
