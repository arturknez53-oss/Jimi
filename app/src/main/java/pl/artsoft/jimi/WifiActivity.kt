package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.view.ViewGroup

/**
 * Lista widocznych sieci Wi-Fi w zasięgu + logowanie do nich (polecenia "pokaż sieci wifi",
 * "wifi", "połącz z wifi"). Android nie pozwala aplikacjom łączyć się z siecią po cichu bez
 * zgody użytkownika - przy pierwszym dodaniu sugestii sieci przez Jimiego system raz pokaże
 * powiadomienie z prośbą o zgodę ("Połącz z sieciami sugerowanymi przez Jimi"); po jej
 * udzieleniu kolejne sieci dodawane przez Jimiego łączą się już automatycznie, gdy są w
 * zasięgu. © Artur Knez
 */
class WifiActivity : Activity() {
    private fun dp(x: Int): Int = (x * resources.displayMetrics.density).toInt()
    private lateinit var kol: LinearLayout
    private lateinit var info: TextView
    private var odbiornikZarejestrowany = false
    private val odbiornik = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { pokazWyniki() }
    }

    private fun wifiMgr(): WifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Color.parseColor("#121418"))
        sv.fitsSystemWindows = true
        kol = LinearLayout(this)
        kol.orientation = LinearLayout.VERTICAL
        kol.setPadding(dp(16), dp(12), dp(16), dp(24))
        sv.addView(kol)

        val gorny = LinearLayout(this); gorny.orientation = LinearLayout.HORIZONTAL
        gorny.addView(przyciskWroc(this))
        val odswiez = Button(this)
        odswiez.text = "🔄 Odśwież"; odswiez.textSize = 17f; odswiez.isAllCaps = false
        odswiez.setTextColor(Color.WHITE)
        val tloOdswiez = GradientDrawable(); tloOdswiez.setColor(Color.parseColor("#2A6FA8")); tloOdswiez.cornerRadius = 12 * resources.displayMetrics.density
        odswiez.background = tloOdswiez
        odswiez.setOnClickListener { skanuj() }
        val lpOdswiez = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpOdswiez.marginStart = dp(10)
        gorny.addView(odswiez, lpOdswiez)
        kol.addView(gorny)

        val t = TextView(this)
        t.text = "Sieci Wi-Fi w zasięgu"
        t.textSize = 26f; t.setTypeface(null, Typeface.BOLD); t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(12), 0, dp(6))
        kol.addView(t)

        info = TextView(this)
        info.textSize = 16f; info.setTextColor(Color.parseColor("#B8C2CC"))
        info.text = "Szukam sieci…"
        kol.addView(info)

        setContentView(sv)
        skanuj()
    }

    private fun brakujaceUprawnienia(): Array<String> {
        val trzeba = mutableListOf<String>()
        // Lista sieci wymaga na każdej wersji Androida zgody na lokalizację (a od 13 także „urządzenia w pobliżu”)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
            trzeba.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            trzeba.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return trzeba.toTypedArray()
    }

    private fun skanuj() {
        val brakuje = brakujaceUprawnienia()
        if (brakuje.isNotEmpty()) {
            info.text = "Potrzebne uprawnienie do skanowania Wi-Fi…"
            startActivity(Intent(this, UprawnienieActivity::class.java)
                .putExtra("uprawnienia", brakuje).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // po powrocie z ekranu uprawnień spróbujemy ponownie w onResume
            return
        }
        if (!wifiMgr().isWifiEnabled) {
            info.text = "Wi-Fi jest wyłączone w telefonie - włącz je w ustawieniach."
            return
        }
        val lok = getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        if (!(if (Build.VERSION.SDK_INT >= 28) lok.isLocationEnabled else true)) {
            info.text = "Włącz lokalizację w telefonie (Android bez niej nie pokazuje listy sieci Wi-Fi), potem dotknij Odśwież."
            try { startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Exception) { }
            return
        }
        info.text = "Szukam sieci…"
        try {
            if (!odbiornikZarejestrowany) {
                registerReceiver(odbiornik, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
                odbiornikZarejestrowany = true
            }
            val rozpoczeto = wifiMgr().startScan()
            if (!rozpoczeto) {
                // startScan bywa throttlowany przez system - pokazujemy przynajmniej ostatnie wyniki
                pokazWyniki()
            }
        } catch (e: Exception) {
            info.text = "Nie udało się rozpocząć skanowania: " + (e.message ?: "błąd")
        }
    }

    private fun pokazWyniki() {
        val wyniki: List<ScanResult> = try { wifiMgr().scanResults } catch (e: Exception) { emptyList() }
        // usuń poprzednie wiersze sieci (zostaw górny pasek i nagłówek - pierwsze 3 widoki)
        while (kol.childCount > 3) kol.removeViewAt(3)
        val unikalne = wyniki.filter { it.SSID.isNotBlank() }
            .groupBy { it.SSID }
            .map { it.value.maxByOrNull { w -> w.level }!! }
            .sortedByDescending { it.level }
        val lokOn = try { (getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager).isLocationEnabled } catch (e: Exception) { false }
        val diag = "\n\nDiagnostyka: wyniki systemu " + wyniki.size + ", z nazwą " + unikalne.size + ", lokalizacja " + (if (lokOn) "włączona" else "WYŁĄCZONA") +
            ", zgoda na lokalizację " + (if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) "tak" else "NIE") +
            (if (Build.VERSION.SDK_INT >= 33) ", urządzenia w pobliżu " + (if (checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED) "tak" else "NIE") else "")
        info.text = if (unikalne.isEmpty()) "Nic nie znaleziono - spróbuj odświeżyć." + diag else "Znaleziono sieci: ${unikalne.size} (dotknij, żeby się połączyć)"
        for (w in unikalne) {
            kol.addView(wierszSieci(w))
        }
    }

    private fun zabezpieczona(w: ScanResult): Boolean =
        w.capabilities.contains("WEP") || w.capabilities.contains("PSK") || w.capabilities.contains("EAP") || w.capabilities.contains("SAE")

    private fun wierszSieci(w: ScanResult): LinearLayout {
        val wiersz = LinearLayout(this); wiersz.orientation = LinearLayout.HORIZONTAL
        wiersz.setPadding(0, dp(6), 0, dp(6))
        val przyc = Button(this)
        val kreski = when { w.level >= -55 -> "▂▄▆█"; w.level >= -67 -> "▂▄▆"; w.level >= -78 -> "▂▄"; else -> "▂" }
        val klodka = if (zabezpieczona(w)) "🔒 " else "🔓 "
        przyc.text = klodka + w.SSID + "   " + kreski
        przyc.textSize = 20f; przyc.isAllCaps = false; przyc.setTextColor(Color.WHITE)
        przyc.minHeight = dp(64)
        val tlo = GradientDrawable(); tlo.setColor(Color.parseColor("#1E2630")); tlo.cornerRadius = 12 * resources.displayMetrics.density
        przyc.background = tlo
        przyc.setOnClickListener { polacz(w) }
        wiersz.addView(przyc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return wiersz
    }

    private fun polacz(w: ScanResult) {
        if (zabezpieczona(w)) {
            val pole = EditText(this)
            pole.hint = "Hasło do sieci"
            pole.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            AlertDialog.Builder(this).setTitle("Hasło: " + w.SSID).setView(pole)
                .setPositiveButton("Połącz") { _, _ ->
                    val haslo = pole.text.toString()
                    if (haslo.length < 8) {
                        Toast.makeText(this, "Hasło musi mieć co najmniej 8 znaków", Toast.LENGTH_LONG).show()
                    } else {
                        wyslijSugestie(w, haslo)
                    }
                }
                .setNegativeButton("Anuluj", null).show()
        } else {
            wyslijSugestie(w, null)
        }
    }

    private fun wyslijSugestie(w: ScanResult, haslo: String?) {
        if (Build.VERSION.SDK_INT < 29) {
            // WifiNetworkSuggestion istnieje dopiero od Androida 10 - na starszych telefonach
            // kierujemy po prostu do systemowych ustawien Wi-Fi.
            Toast.makeText(this, "Ta funkcja wymaga Androida 10 lub nowszego - otwieram Ustawienia Wi-Fi.", Toast.LENGTH_LONG).show()
            try { startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) } catch (e: Exception) { }
            return
        }
        val budowniczy = WifiNetworkSuggestion.Builder().setSsid(w.SSID)
        if (haslo != null) {
            if (w.capabilities.contains("SAE")) budowniczy.setWpa3Passphrase(haslo)
            else budowniczy.setWpa2Passphrase(haslo)
        }
        val sugestia = budowniczy.build()
        val wynik = wifiMgr().addNetworkSuggestions(listOf(sugestia))
        when (wynik) {
            WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS ->
                Toast.makeText(this, "Dodano „${w.SSID}” - jeśli to pierwsza sieć od Jimiego, telefon zapyta raz o zgodę na połączenie (powiadomienie systemowe).", Toast.LENGTH_LONG).show()
            WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE ->
                Toast.makeText(this, "„${w.SSID}” już jest dodana - sprawdź powiadomienia systemowe albo Ustawienia → Wi-Fi.", Toast.LENGTH_LONG).show()
            else ->
                Toast.makeText(this, "Nie udało się dodać „${w.SSID}” (kod $wynik)", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::info.isInitialized && brakujaceUprawnienia().isEmpty()) skanuj()
    }

    override fun onDestroy() {
        if (odbiornikZarejestrowany) { try { unregisterReceiver(odbiornik) } catch (e: Exception) { } }
        super.onDestroy()
    }
}
