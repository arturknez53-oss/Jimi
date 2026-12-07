package pl.artsoft.jimi

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Dekoder numeru VIN offline (cyfra kontrolna, rok, producent, region) i opcjonalnie online (NHTSA vPIC, tylko za zgodą). */
object VinDekoder {
    class Wynik(val vin: String, val poprawny: Boolean, val tekst: String)

    private val ZNAKI = "0123456789ABCDEFGHJKLMNPRSTUVWXYZ"
    private val WARTOSCI = intArrayOf(0,1,2,3,4,5,6,7,8,9, 1,2,3,4,5,6,7,8, 1,2,3,4,5, 7,9, 2,3,4,5,6,7,8,9)
    private val WAGI = intArrayOf(8,7,6,5,4,3,2,10,0,9,8,7,6,5,4,3,2)
    private const val ROK = "ABCDEFGHJKLMNPRSTVWXY123456789"

    private val PRODUCENCI = mapOf(
        "JSA" to "Suzuki (Japonia)", "TSM" to "Suzuki (Magyar Suzuki, Węgry)", "JS3" to "Suzuki (Japonia)", "JS2" to "Suzuki (Japonia)",
        "WVW" to "Volkswagen", "WV1" to "Volkswagen (dostawcze)", "WV2" to "Volkswagen (Bus)", "WAU" to "Audi", "TRU" to "Audi (Győr)",
        "VWV" to "Volkswagen (Hiszpania)", "TMB" to "Škoda", "VSS" to "SEAT", "WP0" to "Porsche", "WBA" to "BMW", "WBS" to "BMW M",
        "WDB" to "Mercedes-Benz", "WDD" to "Mercedes-Benz", "WDC" to "Mercedes-Benz (SUV)", "W0L" to "Opel", "WF0" to "Ford (Niemcy)",
        "VF1" to "Renault", "VF3" to "Peugeot", "VF7" to "Citroën", "ZFA" to "Fiat", "ZAR" to "Alfa Romeo", "ZFF" to "Ferrari",
        "SAL" to "Land Rover", "SAJ" to "Jaguar", "SB1" to "Toyota (Wielka Brytania)", "SJN" to "Nissan (Wielka Brytania)",
        "JTD" to "Toyota", "JT2" to "Toyota", "JTM" to "Toyota (SUV)", "JN1" to "Nissan", "JHM" to "Honda", "JMZ" to "Mazda",
        "JMB" to "Mitsubishi", "JF1" to "Subaru", "KMH" to "Hyundai", "KNA" to "Kia", "KND" to "Kia (SUV)", "TMA" to "Hyundai (Czechy)",
        "U5Y" to "Kia (Słowacja)", "NLH" to "Hyundai (Turcja)", "UU1" to "Dacia", "VF6" to "Renault Trucks", "YV1" to "Volvo",
        "1G1" to "Chevrolet", "1FA" to "Ford (USA)", "2HM" to "Hyundai (Kanada)", "3VW" to "Volkswagen (Meksyk)", "SUP" to "FSO / Daewoo (Polska)",
        "LFV" to "Volkswagen (FAW, Chiny)", "LSV" to "Volkswagen (SAIC, Chiny)", "TMP" to "Škoda (Czechy)", "WA1" to "Audi (SUV, Q)",
        "WAC" to "Audi (quattro GmbH)", "WU1" to "Audi (SUV, Q)", "WUA" to "Audi (quattro GmbH)", "WVG" to "Volkswagen (SUV: Tiguan, Touareg)",
        "XW8" to "Volkswagen (Rosja)", "Y6U" to "Škoda (Ukraina)", "YBW" to "Volkswagen (Ukraina)", "9BW" to "Volkswagen (Brazylia)",
        "KM8" to "Hyundai (SUV)", "LBE" to "Hyundai (Chiny)", "MAL" to "Hyundai (Indie)", "TMC" to "Hyundai (Czechy)",
        "SUL" to "FSC Lublin", "SXM" to "Fiat Auto Poland", "TW1" to "Toyota (Czechy)", "TK9" to "Kia (Czechy)"
    )

    private fun region(c: Char): String = when (c) {
        in 'A'..'H' -> "Afryka"
        in 'J'..'R' -> "Azja"
        in 'S'..'Z' -> "Europa"
        '1', '2', '3', '4', '5' -> "Ameryka Północna"
        '6', '7' -> "Oceania"
        '8', '9' -> "Ameryka Południowa"
        else -> "?"
    }

    fun cyfraKontrolna(v: String): Boolean {
        var suma = 0
        for (i in 0 until 17) {
            val w = ZNAKI.indexOf(v[i])
            if (w < 0) return false
            suma += WARTOSCI[w] * WAGI[i]
        }
        val r = suma % 11
        val oczekiwana = if (r == 10) 'X' else ('0' + r)
        return v[8] == oczekiwana
    }

    fun dekoduj(wejscie: String): Wynik {
        val v = wejscie.uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (v.length != 17) return Wynik(v, false, "VIN ma mieć 17 znaków (jest ${v.length}).")
        if (v.any { it == 'I' || it == 'O' || it == 'Q' }) return Wynik(v, false, "W VIN nie występują litery I, O, Q. Sprawdź przepisanie.")
        val sb = StringBuilder()
        val wmi = v.substring(0, 3)
        sb.append("VIN: ").append(v).append("\n")
        sb.append("Producent: ").append(PRODUCENCI[wmi] ?: "nieznany w tabeli (WMI $wmi)").append("\n")
        sb.append("Region: ").append(region(v[0])).append("\n")
        val poz = ROK.indexOf(v[9])
        if (poz >= 0) {
            val a = 1980 + poz
            val b = a + 30
            sb.append("Rok modelowy: ").append(if (b <= 2027) "$b (lub $a)" else "$a").append("\n")
        } else sb.append("Rok modelowy: nieznany\n")
        sb.append("Zakład (11. znak): ").append(v[10]).append("\n")
        sb.append("Numer seryjny: ").append(v.substring(11)).append("\n")
        val kontrola = cyfraKontrolna(v)
        sb.append("Cyfra kontrolna: ").append(if (kontrola) "poprawna" else "niezgodna (w Europie często nie jest stosowana)")
        return Wynik(v, true, sb.toString())
    }

    /** Odpytuje NHTSA vPIC. Wołać z wątku roboczego, tylko po zgodzie użytkownika. */
    fun online(vin: String): String {
        return try {
            val p = URL("https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValues/" + vin + "?format=json").openConnection() as HttpURLConnection
            p.connectTimeout = 8000
            p.readTimeout = 8000
            val o = JSONObject(p.inputStream.bufferedReader().readText()).getJSONArray("Results").getJSONObject(0)
            fun g(k: String): String = o.optString(k, "").trim()
            val linie = listOf(
                "Marka" to g("Make"), "Model" to g("Model"), "Rok" to g("ModelYear"), "Nadwozie" to g("BodyClass"),
                "Silnik" to g("EngineModel"), "Pojemność (l)" to g("DisplacementL"), "Cylindry" to g("EngineNumberofCylinders"),
                "Paliwo" to g("FuelTypePrimary"), "Napęd" to g("DriveType"), "Kraj produkcji" to g("PlantCountry")
            ).filter { it.second.isNotEmpty() }
            if (linie.isEmpty()) "NHTSA nie zna tego VIN (dane głównie dla rynku USA)."
            else linie.joinToString("\n") { it.first + ": " + it.second }
        } catch (e: Exception) {
            "Nie udało się połączyć z NHTSA (brak internetu?)."
        }
    }
}
