package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Uruchamianie Jimiego razem z systemem. Po starcie telefonu (BOOT_COMPLETED) otwiera okno Jimiego, a to wznawia nasłuch hasła.
 * Android pozwala otworzyć okno z tła tylko aplikacji z uprawnieniem „Wyświetlaj nad innymi aplikacjami”. © Artur Knez
 */
object AutostartModul : Modul {
    override val id = "autostart"
    override val nazwa = "Start z systemem"
    override val ikona = "🚀"
    override val naLiscieProgramow = false   // ustawienia lub funkcja czatu, bez przycisku w Programach
    override val przyklady = listOf(
        "włącz autostart / uruchamiaj się z systemem",
        "wyłącz autostart",
        "czy autostart działa"
    )

    private fun wlaczony(c: Context) = Ustawienia.pobierz(c, "autostart", "1") == "1"
    private fun mozeNadOknami(c: Context) = Settings.canDrawOverlays(c)

    /** Wołane po restarcie telefonu. */
    fun poStarcieSystemu(c: Context) {
        if (!wlaczony(c)) return
        if (!mozeNadOknami(c)) { CzuwanieStraznik.powiadom(c); return }
        try {
            val i = Intent(c, MainActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            c.startActivity(i)
            Ustawienia.zapisz(c, "autostart_ostatni", CzuwanieStraznik.czas())
        } catch (e: Exception) {
            CzuwanieStraznik.powiadom(c)
        }
    }

    private fun prosOUprawnienie(c: Context) {
        try {
            val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
        } catch (e: Exception) { }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz autostart|uruchamiaj sie z systemem|uruchamiaj sie ze startem systemu|startuj z systemem)$")) { c, _ ->
            Ustawienia.zapisz(c, "autostart", "1")
            if (mozeNadOknami(c)) "Włączone. Po każdym restarcie telefonu otworzę się sam."
            else { prosOUprawnienie(c); "Włączone, ale Android wymaga zgody. Otwieram ustawienie: zaznacz Jimiego i włącz „Wyświetlaj nad innymi aplikacjami”." }
        },
        Polecenie(Regex("^(?:jimi )?(?:wylacz autostart|nie uruchamiaj sie z systemem)$")) { c, _ ->
            Ustawienia.zapisz(c, "autostart", "0"); "Wyłączone, po restarcie telefonu nie otworzę się sam."
        },
        Polecenie(Regex("^(?:jimi )?(?:czy )?autostart(?: dziala| wlaczony)?$")) { c, _ ->
            if (!wlaczony(c)) "Autostart jest wyłączony."
            else if (!mozeNadOknami(c)) "Autostart jest włączony, ale brakuje zgody „Wyświetlaj nad innymi aplikacjami”. Powiedz: włącz autostart, to otworzę to ustawienie."
            else "Autostart działa. Ostatni start z systemem: " + Ustawienia.pobierz(c, "autostart_ostatni", "jeszcze nie było") + "."
        }
    )
}
