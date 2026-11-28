package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Własna nawigacja Artura (aplikacja „Nawigacja” na telefonie): uruchamianie i (gdy aplikacja to obsługuje) cel podróży. */
object NawigacjaModul : Modul {
    override val id = "nawigacja"
    override val nazwa = "Nawigacja"
    override val ikona = "🧭"
    override val przyklady = listOf(
        "włącz nawigację",
        "nawiguj do Lublina / prowadź do domu",
        "jedź do Rotterdamu"
    )

    private fun nazwaAplikacji(c: Context): String =
        Ustawienia.pobierz(c, "nazwa_nawigacji", "Nawigacja").ifBlank { "Nawigacja" }

    private fun uruchom(c: Context): String =
        Akcje.wykonaj(c, Akcje.Akcja("uruchom", nazwaAplikacji(c)))

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz|uruchom|otworz|odpal|pokaz)\\s+(?:mi\\s+)?(?:moja\\s+|moje\\s+)?(?:nawigacj\\w*|mape|mapy)$")) { c, _ ->
            uruchom(c)
        },
        Polecenie(Regex("^(?:jimi )?(?:nawiguj|prowadz|jedz|dojedz|wyznacz trase)\\s+(?:mnie\\s+)?(?:do|na)\\s+(.+)$")) { c, d ->
            val cel = d.reszta(1)
            if (cel.isEmpty()) return@Polecenie "Dokąd jedziemy?"
            val pm = c.packageManager
            val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(cel)))
            val etykieta = Tekst.norm(nazwaAplikacji(c))
            val obsluga = pm.queryIntentActivities(geo, 0)
                .firstOrNull { Tekst.norm(it.loadLabel(pm).toString()).contains(etykieta) }
            if (obsluga != null) {
                geo.setPackage(obsluga.activityInfo.packageName)
                geo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(geo)
                "Prowadzę do: $cel."
            } else {
                uruchom(c) + " Cel „" + cel + "” wpisz w nawigacji, bo ta aplikacja jeszcze nie przyjmuje celu od Jimiego."
            }
        }
    )
}
