package pl.artsoft.jimi

/** Epoki i ulepszenia Osady (tabele z rts_epoki.py CM5-Jimi). © Artur Knez */
class OEf(val rodzaj: String, val cel: List<String>, val pole: String, val w: Float)

class OUlep(val nazwa: String, val budynek: String, val epoka: Int, val koszt: Map<String, Int>, val czas: Float,
            val wymaga: String?, val efekty: List<OEf>, val opis: String)

class OBad(val uid: String, var ile: Float, val caly: Float)

class OMod(zbadane: Set<String>) {
    val jedn = HashMap<String, Float>()
    val zbior = HashMap<String, Float>()
    var budowa = 1f
    var budHp = 1f
    val nazwy = HashMap<String, String>()
    init {
        for (uid in Epoki.ULEP.keys) {
            if (uid !in zbadane) continue
            for (e in Epoki.ULEP[uid]!!.efekty) when (e.rodzaj) {
                "jedn" -> for (t in e.cel) { val k = t + "|" + e.pole; jedn[k] = (jedn[k] ?: 0f) + e.w }
                "zbior" -> for (z in e.cel) zbior[z] = (zbior[z] ?: 1f) * e.w
                "budowa" -> budowa *= e.w
                "bud_hp" -> budHp *= e.w
                "nazwa" -> nazwy[e.cel[0]] = e.pole
            }
        }
    }
    fun dod(typ: String, pole: String) = jedn[typ + "|" + pole] ?: 0f
}

object Epoki {
    val NAZWY = listOf("Kamienna", "Narzędziowa", "Brązowa", "Żelazna")
    val AWANS_KOSZT = listOf(mapOf("jedzenie" to 300, "zloto" to 75), mapOf("jedzenie" to 600, "zloto" to 200), mapOf("jedzenie" to 1000, "zloto" to 450))
    val AWANS_CZAS = listOf(50f, 75f, 100f)
    val BUD_EPOKA = mapOf("kuznia" to 1, "strzelnica" to 1, "stocznia" to 2)
    val JEDN_EPOKA = mapOf("lucznik" to 1, "jezdziec" to 2, "lodz" to 2)
    val BUDYNKI_BADAN = listOf("ratusz", "spichlerz", "kuznia", "strzelnica")
    val KOLEJNOSC_AI = listOf("siekiery", "groty", "skorzane", "luki", "murarze", "kilofy", "sierpy", "ostrza", "kolczugi", "strzaly", "mury", "narzedzia2", "halabardnik", "ciezki", "dlugi", "fundamenty")
    val AI_AWANS = mapOf("latwy" to listOf(420, 900, 1500), "sredni" to listOf(300, 540, 840), "trudny" to listOf(240, 480, 780))
    val AI_PRZERWA = mapOf("latwy" to 240, "sredni" to 150, "trudny" to 100)

    private fun u(n: String, b: String, e: Int, k: Map<String, Int>, c: Float, w: String?, o: String, vararg f: OEf) = OUlep(n, b, e, k, c, w, f.toList(), o)
    private fun j(t: String, p: String, w: Float) = OEf("jedn", listOf(t), p, w)
    private fun jj(t: List<String>, p: String, w: Float) = OEf("jedn", t, p, w)
    private fun nz(t: String, n: String) = OEf("nazwa", listOf(t), n, 0f)
    val ULEP: Map<String, OUlep> = linkedMapOf(
        "siekiery" to u("Siekiery", "spichlerz", 0, mapOf("jedzenie" to 100, "drewno" to 50), 30f, null, "drewno o 25% szybciej", OEf("zbior", listOf("drewno"), "", 1.25f)),
        "kilofy" to u("Kilofy", "spichlerz", 1, mapOf("jedzenie" to 150, "drewno" to 100), 40f, null, "kamień i złoto o 25% szybciej", OEf("zbior", listOf("kamien", "zloto"), "", 1.25f)),
        "sierpy" to u("Sierpy i kosze", "spichlerz", 1, mapOf("drewno" to 150, "kamien" to 40), 40f, null, "jedzenie (jagody, farmy) o 25% szybciej", OEf("zbior", listOf("jedzenie", "farma"), "", 1.25f)),
        "narzedzia2" to u("Lepsze narzędzia", "spichlerz", 2, mapOf("jedzenie" to 300, "drewno" to 200, "zloto" to 100), 60f, "kilofy", "wszystkie surowce o 20% szybciej", OEf("zbior", listOf("drewno", "jedzenie", "kamien", "zloto", "farma"), "", 1.2f)),
        "murarze" to u("Murarze", "ratusz", 1, mapOf("drewno" to 150, "kamien" to 50), 40f, null, "budowa o 20% szybsza", OEf("budowa", emptyList(), "", 0.8f)),
        "mury" to u("Mocne mury", "ratusz", 2, mapOf("drewno" to 200, "kamien" to 150), 60f, "murarze", "budynki +20% HP", OEf("bud_hp", emptyList(), "", 1.2f)),
        "fundamenty" to u("Kamienne fundamenty", "ratusz", 3, mapOf("kamien" to 300, "zloto" to 150), 80f, "mury", "budynki kolejne +20% HP", OEf("bud_hp", emptyList(), "", 1.2f)),
        "groty" to u("Lepsze groty", "kuznia", 1, mapOf("jedzenie" to 100, "zloto" to 50), 40f, null, "włócznicy i jeźdźcy: atak +1", jj(listOf("wloczink", "jezdziec"), "atak", 1f)),
        "skorzane" to u("Skórzane pancerze", "kuznia", 1, mapOf("jedzenie" to 100, "drewno" to 80), 40f, null, "wojsko: pancerz +1", jj(listOf("wloczink", "jezdziec", "lucznik"), "obrona", 1f)),
        "ostrza" to u("Brązowe ostrza", "kuznia", 2, mapOf("jedzenie" to 200, "zloto" to 120), 60f, "groty", "włócznicy i jeźdźcy: atak +1 (razem +2)", jj(listOf("wloczink", "jezdziec"), "atak", 1f)),
        "kolczugi" to u("Kolczugi", "kuznia", 2, mapOf("jedzenie" to 200, "zloto" to 120), 60f, "skorzane", "wojsko: pancerz +1 (razem +2)", jj(listOf("wloczink", "jezdziec", "lucznik"), "obrona", 1f)),
        "halabardnik" to u("Halabardnik", "kuznia", 3, mapOf("jedzenie" to 300, "zloto" to 250), 80f, "ostrza", "włócznik: HP +20, atak +2, pancerz +1", j("wloczink", "hp", 20f), j("wloczink", "atak", 2f), j("wloczink", "obrona", 1f), nz("wloczink", "Halabardnik")),
        "ciezki" to u("Ciężki jeździec", "kuznia", 3, mapOf("jedzenie" to 400, "zloto" to 300), 90f, "ostrza", "jeździec: HP +25, atak +2, pancerz +1", j("jezdziec", "hp", 25f), j("jezdziec", "atak", 2f), j("jezdziec", "obrona", 1f), nz("jezdziec", "Ciężki jeździec")),
        "luki" to u("Lepsze łuki", "strzelnica", 1, mapOf("drewno" to 150, "zloto" to 50), 40f, null, "łucznicy: atak +1", j("lucznik", "atak", 1f)),
        "strzaly" to u("Dalekie strzały", "strzelnica", 2, mapOf("drewno" to 250, "zloto" to 120), 60f, "luki", "łucznicy: zasięg +1", j("lucznik", "zasieg", 1f)),
        "dlugi" to u("Łucznik długi", "strzelnica", 3, mapOf("drewno" to 300, "zloto" to 250), 80f, "strzaly", "łucznik: atak +2, zasięg +1, HP +10", j("lucznik", "atak", 2f), j("lucznik", "zasieg", 1f), j("lucznik", "hp", 10f), nz("lucznik", "Łucznik długi"))
    )

    fun dostepne(budynek: String, zbadane: Set<String>): List<String> {
        val w = ArrayList<String>()
        for ((id, u) in ULEP) { if (u.budynek != budynek || id in zbadane) continue; if (u.wymaga != null && u.wymaga !in zbadane) continue; w.add(id) }
        return w.take(4)
    }
}
