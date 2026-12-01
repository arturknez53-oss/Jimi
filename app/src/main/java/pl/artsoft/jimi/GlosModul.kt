package pl.artsoft.jimi

/** Wybór głosu Jimiego: przełącza kolejne zainstalowane głosy syntezatora mowy, aż trafisz na męski. © Artur Knez */
object GlosModul : Modul {
    override val id = "glos"
    override val nazwa = "Głos Jimiego"
    override val ikona = "🗣"
    override val przyklady = listOf(
        "zmień głos (każde powtórzenie to następny głos, aż trafisz na męski)",
        "głos męski",
        "domyślny głos"
    )

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:zmien |inny |nastepny |przelacz )(?:mi )?glos(?: na meski)?$|^(?:jimi )?(?:glos meski|mow meskim glosem|chce meski glos)$")) { c, _ ->
            val lang = if (Ai.trybJezyka == "en") "en" else "pl"
            val n = Mowa.nastepnyGlos(c, lang)
            "Mówię teraz głosem numer $n. Jeśli nadal żeński, powiedz jeszcze raz: zmień głos."
        },
        Polecenie(Regex("^(?:jimi )?(?:domyslny glos|wroc do domyslnego glosu|zresetuj glos)$")) { c, _ ->
            Mowa.domyslnyGlos(c); "Wróciłem do domyślnego głosu."
        }
    )
}
