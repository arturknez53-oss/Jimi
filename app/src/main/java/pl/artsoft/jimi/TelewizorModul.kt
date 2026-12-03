package pl.artsoft.jimi

/**
 * "Wyślij obraz na telewizor": wysyła ostatnio pokazane w czacie zdjęcie na telewizor z Chromecast
 * (np. Android TV) w tej samej sieci Wi-Fi - w pełni automatycznie, bez dotykania telefonu. Trwa to
 * chwilę (szukanie telewizora w sieci), więc wynik Jimi mówi na głos, gdy skończy. © Artur Knez
 */
object TelewizorModul : Modul {
    override val id = "telewizor"
    override val nazwa = "Obraz na telewizorze"
    override val ikona = "📺"
    override val naLiscieProgramow = false
    override val przyklady = listOf("wyślij obraz na telewizor", "pokaż to na telewizorze", "rzuć zdjęcie na tv")

    private val WZORZEC = Regex(
        "^(?:jimi )?(?:wyslij|wyswietl|pokaz|rzuc|przeslij) (?:to |obraz |zdjecie )?na (?:tv|telewizor\\w*)$"
    )

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(WZORZEC) { c, _ ->
            val w = ObrazModul.ostatni
                ?: return@Polecenie "Nie mam jeszcze żadnego zdjęcia do wysłania - najpierw powiedz np. „pokaż zdjęcie żółwia”."
            CastPomocnik.wyslijObraz(c, w.url, w.opis.substringBefore("\n"))
            "Szukam telewizora w sieci Wi-Fi, zaraz wyślę."
        }
    )
}
