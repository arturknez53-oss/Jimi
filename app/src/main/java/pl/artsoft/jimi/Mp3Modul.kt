package pl.artsoft.jimi

/** „Odtwórz mp3”: wybierasz pliki, a odtwarzacz (play, pauza, następny, poprzedni) pojawia się w czacie. © Artur Knez */
object Mp3Modul : Modul {
    override val id = "mp3czat"
    override val nazwa = "Odtwarzacz mp3 w czacie"
    override val ikona = "🎵"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf("odtwórz mp3", "puść pliki mp3", "zagraj moje utwory")

    @Volatile var zadanie = false

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:odtworz|pusc|wlacz|zagraj) (?:mi )?(?:plik |pliki |moje |te )?(?:mp3|pliki muzyczne|pliki audio|utwory|piosenki z plikow)$")) { _, _ ->
            zadanie = true
            "Wybierz pliki mp3 (można kilka naraz), a pokażę odtwarzacz."
        }
    )
}
