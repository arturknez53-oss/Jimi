package pl.artsoft.jimi

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Połączenie z adapterem ELM327 przez Bluetooth (profil SPP) i odczyt danych OBD-II. Wołać z wątku tła. */
object Obd {
    private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private var gniazdo: BluetoothSocket? = null
    private var wej: InputStream? = null
    private var wyj: OutputStream? = null

    @Volatile var polaczony = false
        private set
    @Volatile var nazwa = ""
        private set

    /** True, gdy adapter jest chwilowo w trybie KWP (moduły Suzuki): zwykłe zapytania OBD-II są wtedy wstrzymane. */
    @Volatile var kwp = false

    class Urzadzenie(val nazwa: String, val adres: String)

    /** Sparowane urządzenia Bluetooth. Pusta lista także wtedy, gdy brak zgody na Bluetooth. */
    @SuppressLint("MissingPermission")
    fun sparowane(c: Context): List<Urzadzenie> {
        return try {
            val a = (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return emptyList()
            a.bondedDevices.map { Urzadzenie(it.name ?: it.address, it.address) }.sortedBy { it.nazwa.lowercase() }
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    fun zapamietanyAdres(c: Context): String = Ustawienia.pobierz(c, "obd_adres")

    /** Łączy z adapterem i ustawia go (echo wyłączone, spacje wyłączone, protokół automatyczny). */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun polacz(c: Context, adres: String): String? {
        rozlacz()
        try {
            val a: BluetoothAdapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                ?: return "Ten telefon nie ma Bluetooth."
            if (!a.isEnabled) return "Włącz Bluetooth."
            val d: BluetoothDevice = a.getRemoteDevice(adres)
            val s = d.createRfcommSocketToServiceRecord(SPP)
            s.connect()
            gniazdo = s
            wej = s.inputStream
            wyj = s.outputStream
            nazwa = d.name ?: adres
            for (k in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
                cmd(k, if (k == "ATZ") 3000 else 1500)
            }
            var test = cmd("0100", 8000)
            if (!test.contains("41")) {
                // kolejność prób jak w OBDscan na CM5: 6, 8, 1, 7, 9, 2, 3, 4, 5, A
                for (p in listOf("6", "8", "1", "7", "9", "2", "3", "4", "5", "A")) {
                    cmd("ATTP$p", 1500)
                    test = cmd("0100", 6000)
                    if (test.contains("41") && !test.contains("UNABLE") && !test.contains("ERROR")) break
                }
            }
            if (!test.contains("41")) {
                rozlacz()
                return "Adapter odpowiada, ale samochód nie (włącz zapłon i spróbuj ponownie)."
            }
            polaczony = true
            Ustawienia.zapisz(c, "obd_adres", adres)
            return null
        } catch (e: SecurityException) {
            rozlacz()
            return "Brak zgody na Bluetooth."
        } catch (e: Exception) {
            rozlacz()
            return "Nie udało się połączyć z adapterem (" + (e.message ?: "błąd") + ")."
        }
    }

    @Synchronized
    fun rozlacz() {
        polaczony = false
        try { gniazdo?.close() } catch (e: Exception) { }
        gniazdo = null
        wej = null
        wyj = null
    }

    /** Wysyła polecenie i czeka na znak „>” kończący odpowiedź. Zwraca odpowiedź wielkimi literami, bez „>”. */
    @Synchronized
    fun cmd(polecenie: String, limitMs: Long = 4000): String {
        val i = wej ?: return ""
        val o = wyj ?: return ""
        try {
            while (i.available() > 0) i.read()
            o.write((polecenie + "\r").toByteArray())
            o.flush()
            val sb = StringBuilder()
            val koniec = System.currentTimeMillis() + limitMs
            while (System.currentTimeMillis() < koniec) {
                if (i.available() > 0) {
                    val b = i.read()
                    if (b < 0) break
                    val ch = b.toChar()
                    if (ch == '>') break
                    sb.append(ch)
                } else {
                    Thread.sleep(20)
                }
            }
            return sb.toString().uppercase().replace("\r", "\n").trim()
        } catch (e: Exception) {
            polaczony = false
            return ""
        }
    }

    /** Wartości bajtów odpowiedzi na PID trybu 01 (bez nagłówka „41 xx”), albo null. */
    fun bajty(pid: String): IntArray? {
        if (kwp) return null
        val r = cmd("01$pid")
        for (linia in r.split("\n")) {
            val z = linia.replace(" ", "")
            val p = z.indexOf("41$pid")
            if (p >= 0) {
                val dane = z.substring(p + 4)
                val w = ArrayList<Int>()
                var k = 0
                while (k + 1 < dane.length) {
                    val v = dane.substring(k, k + 2).toIntOrNull(16) ?: break
                    w.add(v)
                    k += 2
                }
                if (w.isNotEmpty()) return w.toIntArray()
            }
        }
        return null
    }

    fun obroty(): Int? = bajty("0C")?.let { if (it.size >= 2) (it[0] * 256 + it[1]) / 4 else null }
    fun predkosc(): Int? = bajty("0D")?.firstOrNull()
    fun temperaturaSilnika(): Int? = bajty("05")?.firstOrNull()?.let { it - 40 }
    fun temperaturaPowietrza(): Int? = bajty("0F")?.firstOrNull()?.let { it - 40 }
    fun obciazenie(): Int? = bajty("04")?.firstOrNull()?.let { it * 100 / 255 }
    fun przepustnica(): Int? = bajty("11")?.firstOrNull()?.let { it * 100 / 255 }

    /** Które PID-y trybu 01 obsługuje auto (z map 0100, 0120, 0140), jako 2-znakowe kody hex. */
    fun obslugiwane(): Set<String> {
        val w = LinkedHashSet<String>()
        for (baza in listOf(0x00, 0x20, 0x40)) {
            val b = bajty(String.format("%02X", baza)) ?: break
            if (b.size < 4) break
            for (i in 0 until 32) {
                val bit = (b[i / 8] shr (7 - i % 8)) and 1
                if (bit == 1) w.add(String.format("%02X", baza + i + 1))
            }
            if (!w.contains(String.format("%02X", baza + 0x20))) break
        }
        return w
    }

    /** Status od skasowania kodów (PID 0101): kontrolka MIL i liczba kodów. */
    fun status(): Pair<Boolean, Int>? {
        val b = bajty("01") ?: return null
        return Pair((b[0] and 0x80) != 0, b[0] and 0x7F)
    }

    /** Wersja adaptera (odpowiedź na ATI), np. „ELM327 v1.5”. */
    fun wersjaAdaptera(): String = cmd("ATI", 2000).lines().firstOrNull { it.isNotBlank() }?.trim() ?: "----"

    /** Numer protokołu z ATDPN i jego nazwa. */
    fun protokol(): String {
        val r = cmd("ATDPN", 2000).replace("A", "").trim()
        val n = r.lines().lastOrNull { it.isNotBlank() }?.trim()?.take(1) ?: return "----"
        val nazwy = mapOf(
            "1" to "SAE J1850 PWM", "2" to "SAE J1850 VPW", "3" to "ISO 9141-2", "4" to "ISO 14230-4 (KWP, 5 baud)",
            "5" to "ISO 14230-4 (KWP, szybki)", "6" to "ISO 15765-4 CAN 11/500", "7" to "ISO 15765-4 CAN 29/500",
            "8" to "ISO 15765-4 CAN 11/250", "9" to "ISO 15765-4 CAN 29/250", "A" to "SAE J1939"
        )
        return nazwy[n]?.let { "$n: $it" } ?: n
    }

    /** Numer VIN (tryb 09, PID 02) albo null. */
    fun vin(): String? {
        val r = cmd("0902", 6000)
        val z = r.split("\n").joinToString("") { it.replace(" ", "").replace(Regex("^[0-9A-F]:"), "") }
        val p = z.indexOf("490201")
        if (p < 0) return null
        val hex = z.substring(p + 6)
        val sb = StringBuilder()
        var k = 0
        while (k + 1 < hex.length && sb.length < 17) {
            val v = hex.substring(k, k + 2).toIntOrNull(16) ?: break
            val ch = v.toChar()
            if (ch.isLetterOrDigit() && ch.code < 128) sb.append(ch)
            k += 2
        }
        return if (sb.length >= 11) sb.toString() else null
    }

    /** Napięcie instalacji z adaptera, np. „12.4V”. */
    fun napiecie(): String? {
        val r = cmd("ATRV", 2000)
        val m = Regex("([0-9]+\\.?[0-9]*)\\s*V").find(r) ?: return null
        return m.groupValues[1]
    }

    /** Zapisane kody usterek (tryb 03), np. „P0301”. */
    fun bledy(): List<String> {
        val r = cmd("03", 6000)
        val kody = ArrayList<String>()
        for (linia in r.split("\n")) {
            var z = linia.replace(" ", "").replace(Regex("^[0-9]:"), "")
            if (!z.startsWith("43")) continue
            z = z.substring(2)
            if (z.length % 4 == 2) z = z.substring(2) // CAN: pierwszy bajt to liczba kodów
            var k = 0
            while (k + 4 <= z.length) {
                val blok = z.substring(k, k + 4)
                k += 4
                if (blok == "0000") continue
                val pierwsza = blok.substring(0, 1).toIntOrNull(16) ?: continue
                val litera = "PCBU"[pierwsza / 4]
                kody.add("" + litera + (pierwsza % 4) + blok.substring(1))
            }
        }
        return kody.distinct()
    }

    /** Kasuje kody usterek (tryb 04). Wołać wyłącznie po potwierdzeniu użytkownika. */
    fun skasujBledy(): Boolean = cmd("04", 4000).contains("44")

    /** Pobiera polaczony adapter albo próbuje połączyć z zapamiętanym. Zwraca komunikat błędu albo null. */
    fun zapewnij(c: Context): String? {
        if (polaczony) return null
        val adres = zapamietanyAdres(c)
        if (adres.isBlank()) return "Najpierw połącz się z adapterem OBD: menu ☰ → OBD."
        return polacz(c, adres)
    }
}
