package pl.artsoft.jimi

/** Kampania Osady: 6 misji (tresci i cele z rts_kampania.py CM5-Jimi). © Artur Knez */
class OCel(val t: String, val typ: String = "", val ile: Int = 0, val zasob: String = "", val era: Int = 0, val min: Int = 0, val x: Int = 0, val y: Int = 0, val r: Int = 0)

class OMisja(val id: String, val tytul: String, val seed: Int, val parMin: Int, val wstep: String, val koniec: String,
             val zasoby: Map<String, Int>, val era: Int, val jednostki: List<Pair<String, Int>>, val wrogBud: List<String>,
             val aiOn: Boolean, val maxEra: Int, val czasMax: Int, val cele: List<OCel>, val stracony: List<String>,
             val pierwszaFala: Int = 0, val okres: Int = 0, val fala0: Int = 0, val falaPlus: Int = 0)

object Kampania {
    private fun z(j: Int, d: Int, k: Int, zl: Int) = mapOf("jedzenie" to j, "drewno" to d, "kamien" to k, "zloto" to zl)
    val MISJE = listOf(
        OMisja("zima", "Pierwsza zima", 11, 10,
            "Jesienią dotarliście nad rzekę. Zanim spadnie śnieg, trzeba postawić domy i zgromadzić zapasy jedzenia. Nikt cię tu nie niepokoi – liczy się tylko to, czy osada dotrwa do wiosny.",
            "Zima była ciężka, ale spichlerze nie opustoszały. Przy ogniskach ludzie zaczęli mówić o tym miejscu „dom”.",
            z(250, 300, 0, 0), 0, emptyList(), emptyList(), false, 0, 0,
            listOf(OCel("budynki", "dom", 3), OCel("zasoby", zasob = "jedzenie", ile = 400), OCel("przetrwaj", min = 8)), emptyList()),
        OMisja("ziemie", "Nowe ziemie", 23, 14,
            "Wiosną zwiadowcy znaleźli żyzną dolinę. Potrzebny jest spichlerz, pola oraz zapas drewna i kamienia na nowe narzędzia. Starsi chcą, żebyście poznali sztukę obróbki metalu – to początek epoki Narzędziowej.",
            "Pola zazieleniły się, w kuźni zapłonął pierwszy ogień. Dolina przestała być obca.",
            z(300, 300, 50, 0), 0, emptyList(), emptyList(), false, 1, 0,
            listOf(OCel("budynki", "spichlerz", 1), OCel("budynki", "farma", 2), OCel("zasoby", zasob = "drewno", ile = 300), OCel("zasoby", zasob = "kamien", ile = 150), OCel("epoka", era = 1)), emptyList()),
        OMisja("wawoz", "Wąwóz", 37, 8,
            "W wąwozie za lasem rozbił obóz oddział obcych. Macie garstkę wojska: ruszcie szybko, dotrzyjcie do wąwozu i zburzcie ich koszary, zanim ściągną posiłki.",
            "Obóz w wąwozie zniknął. Zwiadowcy wrócili do swoich, ale wiedzą już, że ta dolina ma obrońców.",
            z(300, 300, 100, 100), 1, listOf("wloczink" to 5, "lucznik" to 4), listOf("koszary"), false, 1, 15,
            listOf(OCel("dotrzyj", ile = 4, x = 33, y = 33, r = 6), OCel("zniszcz_typ", typ = "koszary")), emptyList()),
        OMisja("wyprawa", "Wielka wyprawa", 41, 16,
            "Aby ochronić dolinę, trzeba pokazać siłę. Stoi tu warownia najeźdźców. Zbierzcie jeźdźców i zburzcie jej koszary oraz wieżę – ale nie działajcie w pośpiechu.",
            "Wieża runęła w obłoku pyłu. Droga do doliny jest znów bezpieczna.",
            z(800, 800, 300, 400), 2, listOf("wloczink" to 4, "lucznik" to 3), listOf("koszary", "wieza"), false, 2, 0,
            listOf(OCel("wyszkol", typ = "jezdziec", ile = 6), OCel("zniszcz_typ", typ = "koszary"), OCel("zniszcz_typ", typ = "wieza")), emptyList()),
        OMisja("obrona", "Obrona grodu", 53, 13,
            "Najeźdźcy ruszyli. Wojska mało, ale ludzie są uparci. Utrzymajcie gród przez dwanaście minut – tyle potrzeba, by nadeszła pomoc sąsiadów. Jeśli upadnie Ratusz, wszystko stracone.",
            "Gdy wzeszło słońce, na wzgórzach pojawiły się chorągwie sąsiadów. Najeźdźcy się wycofali. Gród stał.",
            z(500, 500, 200, 150), 1, listOf("wloczink" to 6, "lucznik" to 3), emptyList(), true, 2, 0,
            listOf(OCel("przetrwaj", min = 12), OCel("epoka", era = 1)), listOf("ratusz"), 150, 80, 4, 2),
        OMisja("bitwa", "Ostatnia bitwa", 67, 22,
            "Cisza przed burzą. Wódz najeźdźców zebrał wszystko, co miał, i rozbił obóz po drugiej stronie doliny. Jeśli zdobędziecie jego obóz, dolina będzie wolna na zawsze.",
            "Chorągiew najeźdźców opadła. W dolinie zapadła cisza, tym razem prawdziwa.",
            z(700, 700, 300, 300), 2, listOf("wloczink" to 4), emptyList(), true, 3, 0,
            listOf(OCel("zniszcz_wszystko")), emptyList(), 200, 100, 6, 2)
    )
    fun misja(id: String?) = MISJE.firstOrNull { it.id == id }
    fun numer(id: String) = MISJE.indexOfFirst { it.id == id }

    fun opis(c: OCel): String = when (c.t) {
        "zasoby" -> "Zgromadź ${c.ile} ${Osada.NAZWY[c.zasob]}"
        "budynki" -> "Zbuduj: ${Osada.BUD[c.typ]!!.nazwa} ×${c.ile}"
        "epoka" -> "Osiągnij epokę: ${Epoki.NAZWY[c.era]}"
        "przetrwaj" -> "Przetrwaj ${c.min} minut"
        "wyszkol" -> "Miej ${c.ile} jeźdźców"
        "dotrzyj" -> "Doprowadź ${c.ile} jednostek bojowych do wskazanego miejsca"
        "zniszcz_typ" -> "Zniszcz wrogie budynki: ${Osada.BUD[c.typ]!!.nazwa}"
        "zniszcz_wszystko" -> "Zniszcz wszystkie budynki wroga"
        else -> c.t
    }

    fun gwiazdki(m: OMisja, czas: Float): Int { val par = m.parMin * 60f; return if (czas <= par) 3 else if (czas <= par * 1.5f) 2 else 1 }
}

/** (spelniony teraz?, tekst postepu) */
fun OSwiat.postepCelu(c: OCel): Pair<Boolean, String> = when (c.t) {
    "zasoby" -> { val v = kasa[0][Osada.ZAS.indexOf(c.zasob)].toInt(); Pair(v >= c.ile, "${Math.min(v, c.ile)}/${c.ile}") }
    "budynki" -> { val v = bud.values.count { it.dr == 0 && it.typ == c.typ && it.gotowy }; Pair(v >= c.ile, "${Math.min(v, c.ile)}/${c.ile}") }
    "epoka" -> Pair(era[0] >= c.era, Epoki.NAZWY[era[0]])
    "przetrwaj" -> { val m = (czas / 60).toInt(); Pair(czas >= c.min * 60, "${Math.min(m, c.min)}/${c.min} min") }
    "wyszkol" -> { val v = jedn.values.count { it.dr == 0 && it.typ == c.typ && it.zyje }; Pair(v >= c.ile, "${Math.min(v, c.ile)}/${c.ile}") }
    "dotrzyj" -> { val v = jedn.values.count { it.dr == 0 && it.zyje && it.typ != "wiesniak" && (it.x - c.x) * (it.x - c.x) + (it.y - c.y) * (it.y - c.y) <= c.r * c.r }; Pair(v >= c.ile, "${Math.min(v, c.ile)}/${c.ile}") }
    "zniszcz_typ" -> { val z = bud.values.count { it.dr == 1 && it.typ == c.typ }; Pair(z == 0 && n > 20, "zostało $z") }
    "zniszcz_wszystko" -> { val z = bud.values.count { it.dr == 1 }; Pair(z == 0 && n > 20, "zostało $z") }
    else -> Pair(false, "")
}

fun OSwiat.opisCelow(): List<Triple<String, Boolean, String>> {
    val m = Kampania.misja(misja) ?: return emptyList()
    return m.cele.mapIndexed { i, c -> Triple(Kampania.opis(c), celeOk.getOrElse(i) { false }, postepCelu(c).second) }
}

fun OSwiat.ocenMisje() {
    val m = Kampania.misja(misja) ?: return
    if (celeOk.size != m.cele.size) celeOk = BooleanArray(m.cele.size)
    if (bud.values.none { it.dr == 0 }) { koniec = "przegrana"; powod = "Wszystkie Twoje budynki zostały zniszczone."; return }
    for (t in m.stracony) if (bud.values.none { it.dr == 0 && it.typ == t }) { koniec = "przegrana"; powod = "Stracono budynek: " + Osada.BUD[t]!!.nazwa + "."; return }
    for ((i, c) in m.cele.withIndex()) if (!celeOk[i] && postepCelu(c).first) { celeOk[i] = true; komunikaty.add("Cel osiągnięty: " + Kampania.opis(c)) }
    if (celeOk.all { it }) { koniec = "wygrana"; powod = "Wszystkie cele misji osiągnięte."; return }
    if (m.czasMax > 0 && czas >= m.czasMax * 60) { koniec = "przegrana"; powod = "Czas minął przed ukończeniem celów." }
}

fun osadaMisja(mid: String, poziom: String): OSwiat {
    val m = Kampania.misja(mid)!!
    val s = OSwiat(m.seed.toLong(), poziom)
    s.misja = mid; s.celeOk = BooleanArray(m.cele.size); s.aiOn = m.aiOn; s.maxEra = m.maxEra; s.czasMax = m.czasMax
    if (m.aiOn && m.pierwszaFala > 0) {
        val b = Osada.POZIOMY[poziom]!!
        s.nadp = Osada.Poziom(b.nazwa, b.wies, b.koszaryWies, b.koszary, b.farmy, b.wieze, m.pierwszaFala, m.okres, m.fala0, m.falaPlus, b.premia, 0)
        s.nastFala = m.pierwszaFala.toFloat()
    }
    for ((zz, v) in m.zasoby) { val k = Osada.ZAS.indexOf(zz); s.kasa[0][k] = v.toFloat(); if (m.aiOn) s.kasa[1][k] = v.toFloat() }
    s.era[0] = m.era; if (m.aiOn) s.era[1] = m.era
    if (!m.aiOn) {
        s.jedn.values.filter { it.dr == 1 }.forEach { s.jedn.remove(it.id) }
        for (b in s.bud.values.filter { it.dr == 1 }) { s.bud.remove(b.id); for (a in b.x until b.x + b.w) for (c in b.y until b.y + b.h) if (s.budId[s.i(a, c)] == b.id) s.budId[s.i(a, c)] = 0 }
        for (t in m.wrogBud) { val p = s.znajdzMiejsce(t, 38, 36, 1); if (p != null) s.dodajBud(t, 1, p.first, p.second, true) }
    }
    var k = 0
    for ((typ, ile) in m.jednostki) repeat(ile) {
        var px = 4 + (k % 5); var py = 10 + (k / 5)
        loop@ for (r in 0..6) for (dy in -r..r) for (dx in -r..r) { if (s.wolne(px + dx, py + dy)) { px += dx; py += dy; break@loop } }
        s.dodajJedn(typ, 0, px + 0.5f, py + 0.5f); k++
    }
    return s
}
