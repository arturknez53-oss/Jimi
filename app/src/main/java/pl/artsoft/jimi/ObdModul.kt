package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent

/** Diagnostyka OBD-II przez adapter ELM327 (Bluetooth): dane na żywo, kody usterek. */
object ObdModul : Modul {
    override val id = "obd"
    override val nazwa = "OBD (diagnostyka auta)"
    override val ikona = "🚗"
    override val przyklady = listOf(
        "połącz z OBD / połącz z samochodem",
        "jakie są obroty",
        "jaka temperatura silnika",
        "jaka jest prędkość samochodu",
        "jakie napięcie akumulatora",
        "sprawdź samochód / sprawdź błędy w aucie (kody ze wszystkich modułów, drzwi, pas)",
        "jaki mam przebieg (auto nie podaje licznika, Jimi tak odpowie)",
        "w ekranie OBD: czujniki, błędy, status, wykres (jak w OBDscan)",
        "otwórz OBD (ekran z danymi na żywo)",
        "rozłącz OBD",
        "kasowanie błędów tylko przyciskiem na ekranie OBD, z potwierdzeniem"
    )

    override fun otworz(a: Activity) {
        a.startActivity(Intent(a, ObdActivity::class.java))
    }

    private fun zDanymi(c: Context, odczyt: () -> String): String {
        val blad = Obd.zapewnij(c)
        if (blad != null) return blad
        return odczyt()
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:polacz|podlacz)\\s+(?:sie\\s+)?(?:z\\s+)?(?:obd|samochodem|autem|adapter\\w*|elm\\w*)$")) { c, _ ->
            Obd.polacz(c, Obd.zapamietanyAdres(c).ifBlank { return@Polecenie "Najpierw wybierz adapter: menu ☰ → OBD." })
                ?: "Połączono z adapterem " + Obd.nazwa + "."
        },
        Polecenie(Regex("^(?:jimi )?(?:rozlacz|odlacz)\\s+(?:sie\\s+)?(?:od\\s+)?(?:obd|samochodu|auta|adaptera)$")) { _, _ ->
            Obd.rozlacz()
            "Rozłączono."
        },
        Polecenie(Regex("^(?:jimi )?(?:otworz|pokaz|wlacz)\\s+(?:ekran\\s+)?obd$")) { c, _ ->
            val i = Intent(c, ObdActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
            "Otwieram OBD."
        },
        Polecenie(Regex("\\b(?:obroty|obrotow|obrotomierz|obrotach)\\b")) { c, _ ->
            zDanymi(c) { Obd.obroty()?.let { "Obroty: $it na minutę." } ?: "Brak odczytu obrotów." }
        },
        Polecenie(Regex("\\btemperatur\\w*\\s+(?:silnika|wody|plynu|chlodzenia)\\b")) { c, _ ->
            zDanymi(c) { Obd.temperaturaSilnika()?.let { "Temperatura silnika: $it stopni." } ?: "Brak odczytu temperatury." }
        },
        Polecenie(Regex("\\bpredkosc\\w*\\b.*\\b(?:samochodu|auta|obd)\\b|\\bjaka (?:jest )?moja predkosc\\b")) { c, _ ->
            zDanymi(c) { Obd.predkosc()?.let { "Prędkość: $it kilometrów na godzinę." } ?: "Brak odczytu prędkości." }
        },
        Polecenie(Regex("\\bnapiec\\w*\\s+(?:akumulatora|instalacji|baterii|auta|samochodu)\\b")) { c, _ ->
            zDanymi(c) { Obd.napiecie()?.let { "Napięcie: $it wolta." } ?: "Brak odczytu napięcia." }
        },
        Polecenie(Regex("^(?:jimi )?(?:(?:sprawdz|odczytaj|pokaz|jakie sa|jakie mam|zrob|wykonaj|przeprowadz)\\s+(?:mi\\s+)?(?:bledy|kody|usterki|samochod|auto|diagnostyke|diagnoze|stan auta|stan samochodu|test auta|test samochodu)(?:\\s+(?:bledow|usterek|silnika|auta|samochodu|w aucie|w samochodzie|obd))?|(?:sprawdz|zobacz|zbadaj)\\s+(?:czy\\s+)?(?:moje\\s+)?(?:auto|samochod|w aucie|w samochodzie)\\s+(?:nie\\s+)?(?:ma|sa|jest)?\\s*(?:jakies\\s+)?(?:bledy|bledow|usterki|usterek|kody|kodow|uszkodzony|zepsuty)?|diagnostyka\\s+(?:auta|samochodu))$")) { c, _ ->
            val blad = Obd.zapewnij(c)
            if (blad != null) return@Polecenie blad
            ObdKwp.zdania(c, ObdKwp.sprawdzSamochod(c))
        },
        Polecenie(Regex("^(?:jimi )?(?:jaki mam przebieg|jaki jest przebieg (?:auta|samochodu)|przebieg (?:auta|samochodu))$")) { _, _ ->
            "Nie mogę odczytać przebiegu. Z auta czytam tylko kody usterek, a to auto nie podaje licznika w standardowym OBD. Kilometry zobaczysz na liczniku w aucie."
        },
        Polecenie(Regex("\\b(?:skasuj|wykasuj|usun|wyczysc|zresetuj)\\b.*\\b(?:bledy|kody|usterki)\\b")) { _, _ ->
            "Błędy kasuję tylko przyciskiem na ekranie OBD (☰ → OBD), z potwierdzeniem, żeby nie skasować ich przez pomyłkę."
        }
    )
}
