package pl.artsoft.jimi

/** Włączanie i wyłączanie nasłuchu na hasło „Jimi”. */
object NaslychModul : Modul {
    override val id = "naslich"
    override val nazwa = "Nasłuch na hasło „Jimi”"
    override val ikona = "👂"
    override val przyklady = listOf(
        "włącz nasłuch / słuchaj hasła",
        "wyłącz nasłuch / przestań słuchać",
        "potem wystarczy powiedzieć: „Jimi”, a po „Słucham.” polecenie (albo od razu: „Jimi, puść radio”)"
    )

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz|uruchom|wlaczaj)\\s+(?:nasluch|sluchanie)\\b.*$|^(?:jimi )?sluchaj (?:hasla|mnie caly czas)$")) { c, _ ->
            if (android.os.Build.VERSION.SDK_INT >= 23 &&
                c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                "Najpierw dotknij 🎤 w Jimim i zezwól na mikrofon."
            } else {
                NasluchService.wlacz(c)
                "Nasłuch włączony. Powiedz „Jimi”, kiedy mnie potrzebujesz."
            }
        },
        Polecenie(Regex("^(?:jimi )?(?:wylacz|zatrzymaj|zakoncz)\\s+(?:nasluch|sluchanie)\\b.*$|^(?:jimi )?przestan sluchac$")) { c, _ ->
            NasluchService.wylacz(c)
            "Nasłuch wyłączony."
        }
    )
}
