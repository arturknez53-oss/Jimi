package pl.artsoft.jimi

import android.content.Context

/** Profil pojazdu w ekranie OBD (jak menu „Pojazd” w OBDscan na CM5). Wybór jest zapamiętany. */
enum class ObdProfil(val klucz: String, val nazwa: String, val podtytul: String) {
    SUZUKI("suzuki_gv2", "Suzuki Grand Vitara II (2005–2015)", "Suzuki Grand Vitara II (2005–2015)"),
    OGOLNY("ogolny", "Ogólny OBD-II", "Ogólny OBD-II (dowolne auto)"),
    VW_NOWE("vag_uds", "Grupa VW – nowsze, ok. 2012+ (UDS)", "Grupa VW – nowsze (UDS)"),
    VW_STARE("vag_stare", "Grupa VW – starsze (tylko OBD-II)", "Grupa VW – starsze (tylko OBD-II)"),
    HYUNDAI("hyundai_ix35", "Hyundai ix35 (LM) 2010–2015", "Hyundai ix35 (LM) 2010–2015");

    /** Czy w tym profilu jest przycisk kasowania kodów (usługa 04). Dla VW i Hyundaia kasowania nie ma. */
    val kasowanie: Boolean get() = this == SUZUKI || this == OGOLNY

    /** Czy zakładka „Licznik” może czytać paliwo z silnika Suzuki (KWP). Inne auta: tylko standardowy PID 2F. */
    val paliwoSuzuki: Boolean get() = this == SUZUKI

    /** Karty ekranu: (id, napis). */
    fun karty(): List<Pair<String, String>> {
        val baza = listOf("status" to "Status", "testy" to "Testy", "czujniki" to "Czujniki", "bledy" to "Błędy (DTC)")
        val koniec = listOf("licznik" to "Licznik", "wykres" to "Wykres")
        return when (this) {
            SUZUKI -> baza + listOf("licznik" to "Licznik", "abs" to "ABS/ESP", "4wd" to "4WD", "bcm" to "BCM", "hvac" to "Nawiew", "srs" to "SRS", "wykres" to "Wykres")
            OGOLNY -> baza + koniec
            VW_NOWE -> baza + listOf("adresy" to "Adresy VAG") + ObdCan.moduly(this).map { it.id to it.zakladka } + koniec
            VW_STARE -> baza + listOf("adresy" to "Adresy VAG") + koniec
            HYUNDAI -> baza + listOf("hy_info" to "ix35 – info") + ObdCan.moduly(this).map { it.id to it.zakladka } + koniec
        }
    }

    companion object {
        fun wybrany(c: Context): ObdProfil {
            val k = Ustawienia.pobierz(c, "obd_profil")
            return values().firstOrNull { it.klucz == k } ?: SUZUKI
        }

        fun zapisz(c: Context, p: ObdProfil) = Ustawienia.zapisz(c, "obd_profil", p.klucz)
    }
}
