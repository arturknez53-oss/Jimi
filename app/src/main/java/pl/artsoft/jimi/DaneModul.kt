package pl.artsoft.jimi

/** Zużycie danych komórkowych per karta SIM (Lebara / Plus) z ostrzeżeniem przy 5% i przełączaniem karty. */
object DaneModul : Modul {
    override val id = "dane"
    override val nazwa = "Dane komórkowe"
    override val ikona = "📶"
    override val przyklady = listOf(
        "ile mam danych / ile zużyłem internetu",
        "to jest Lebara / to jest Plus (powiedz, gdy internet idzie przez tę kartę)",
        "limit lebary 20 gb / limit lebary 5000 mb",
        "przełącz na plusa / przełącz na lebarę"
    )

    private fun karta(s: String): String? = when {
        s.startsWith("leb") -> "lebara"
        s.startsWith("plus") -> "plus"
        else -> null
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?to jest (leb\\w*|plus\\w*)$")) { c, d ->
            val k = karta(d.grupa(1)) ?: return@Polecenie null
            LicznikDanych.planuj(c)
            LicznikDanych.nazwijAktywna(c, k)
        },
        Polecenie(Regex("^(?:jimi )?limit (leb\\w*) (\\d+(?:[.,]\\d+)?)\\s*(gb|mb|giga\\w*|mega\\w*)?$")) { c, d ->
            val liczba = d.grupa(2).replace(',', '.').toDoubleOrNull() ?: return@Polecenie null
            val jednostka = d.grupa(3)
            val mb = if (jednostka.startsWith("g")) (liczba * 1024).toLong() else liczba.toLong()
            LicznikDanych.planuj(c)
            LicznikDanych.ustawLimit(c, mb)
        },
        Polecenie(Regex("^(?:jimi )?(?:przelacz|zmien|przestaw)\\s+(?:internet\\s+|dane\\s+)?na\\s+(leb\\w*|plus\\w*)$")) { c, d ->
            val k = karta(d.grupa(1)) ?: return@Polecenie null
            LicznikDanych.przelacz(c, k)
        },
        Polecenie(Regex("^(?:jimi )?(?:ile (?:mam |zuzylem |zostalo )?(?:danych|internetu|gb|transferu)|stan (?:danych|internetu)|zuzycie (?:danych|internetu)|licznik danych)\\b.*$")) { c, _ ->
            LicznikDanych.planuj(c)
            LicznikDanych.stan(c)
        }
    )
}
