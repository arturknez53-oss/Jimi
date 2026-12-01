package pl.artsoft.jimi

/** Wybór głosu Jimiego: przełącza kolejne zainstalowane głosy syntezatora mowy, aż trafisz na męski. © Artur Knez */
object GlosModul : Modul {
    override val id = "glos"
    override val nazwa = "Głos Jimiego"
    override val ikona = "🗣"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf(
        "głos męski (obniża głos)",
        "niższy głos / wyższy głos (krok po kroku)",
        "zmień głos (następny zainstalowany głos, jeśli telefon ma kilka)",
        "domyślny głos"
    )

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:glos meski|mow meskim glosem|chce meski glos|zmien glos na meski)$")) { c, _ ->
            Mowa.ustawWysokosc(c, 0.7f)
            "Obniżyłem głos, teraz brzmię bardziej męsko. Jeśli za nisko lub za wysoko, powiedz: wyższy głos albo niższy głos."
        },
        Polecenie(Regex("^(?:jimi )?(?:nizszy|nizej|glebszy) glos$|^(?:jimi )?mow nizej$")) { c, _ ->
            val w = Mowa.ustawWysokosc(c, Mowa.wysokosc(c) - 0.1f)
            "Głos niższy, wysokość " + Math.round(w * 100) + " procent."
        },
        Polecenie(Regex("^(?:jimi )?(?:wyzszy|wyzej) glos$|^(?:jimi )?mow wyzej$")) { c, _ ->
            val w = Mowa.ustawWysokosc(c, Mowa.wysokosc(c) + 0.1f)
            "Głos wyższy, wysokość " + Math.round(w * 100) + " procent."
        },
        Polecenie(Regex("^(?:jimi )?(?:zmien |inny |nastepny |przelacz )(?:mi )?glos$")) { c, _ ->
            val lang = if (Ai.trybJezyka == "en") "en" else "pl"
            val n = Mowa.nastepnyGlos(c, lang)
            "Mówię teraz głosem numer $n. Jeśli nadal żeński, powiedz jeszcze raz: zmień głos."
        },
        Polecenie(Regex("^(?:jimi )?(?:domyslny glos|wroc do domyslnego glosu|zresetuj glos)$")) { c, _ ->
            Mowa.domyslnyGlos(c); "Wróciłem do domyślnego głosu."
        }
    )
}
