package pl.artsoft.jimi

import java.util.PriorityQueue
import java.util.Random

/**
 * Strategia „Osada” (RTS) - silnik. Zwarta wersja na telefon, zasady i tabele z CM5-Jimi (gra_rts.py). © Artur Knez
 * Mapa 48x48, punktowo symetryczna. Gracz = druzyna 0 (niebieski, lewy gorny rog), komputer = druzyna 1. Krok = DT 0,1 s.
 */
class OTJ(val nazwa: String, val koszt: Map<String, Int>, val hp: Int, val atak: Float, val obrona: Float, val zasieg: Float,
          val tempo: Float, val pred: Float, val wzrok: Int, val czas: Int)

class OTB(val nazwa: String, val w: Int, val h: Int, val hp: Int, val obrona: Float, val wzrok: Int, val czas: Int,
          val koszt: Map<String, Int>, val szkoli: List<String>, val zrzut: Boolean, val opis: String)

class OJedn(val id: Int, val typ: String, val dr: Int, var x: Float, var y: Float) {
    var hp = 0f
    var rozkaz = 0          // 0 brak, 1 idz, 2 zbieraj, 3 buduj, 4 atakuj, 5 atak-idz, 6 farma
    var cel = 0
    var celBud = false      // cel ataku jest budynkiem
    var tx = 0f; var ty = 0f
    var faza = 0
    var nosi = ""; var ile = 0f
    var typZ = ""           // typ zbieranego surowca (pamiec)
    var cd = 0f
    var zyje = true
    var sciezka = ArrayList<Int>()
    var odnow = 0
    var slot = -1           // pole, na którym stoi przy zbieraniu (przy zasobie, od strony widza)
    var slotCel = 0; var dosun = false         // zasób, dla którego wybrano pole
}

class OBud(val id: Int, val typ: String, val dr: Int, val x: Int, val y: Int, gotowy: Boolean) {
    val t get() = Osada.BUD[typ]!!
    val w get() = t.w
    val h get() = t.h
    var hpmax = Osada.BUD[typ]!!.hp.toFloat()
    var gotowy = gotowy
    var postep = if (gotowy) 1f else 0f
    var hp = if (gotowy) hpmax else 1f
    val kolejka = ArrayList<String>()
    var cd = 0f
    var cdAtak = 0f
    var zyje = true
}

class OSmierc(val typ: String, val dr: Int, val x: Float, val y: Float, val n: Int)

class OZas(val id: Int, val typ: String, val x: Int, val y: Int, var ile: Float)

object Osada {
    const val SZER = 48
    const val WYS = 48
    const val N = SZER * WYS
    const val DT = 0.1f
    const val POJ = 10f
    val ZAS = listOf("jedzenie", "drewno", "kamien", "zloto")
    val NAZWY = mapOf("jedzenie" to "jedzenie", "drewno" to "drewno", "kamien" to "kamień", "zloto" to "złoto")
    val JEDN = mapOf(
        "wiesniak" to OTJ("Wieśniak", mapOf("jedzenie" to 50), 25, 3f, 0f, 1.2f, 1.5f, 2.0f, 5, 12),
        "wloczink" to OTJ("Włócznik", mapOf("jedzenie" to 40, "drewno" to 20), 45, 4f, 1f, 1.2f, 1.2f, 1.8f, 6, 12),
        "lucznik" to OTJ("Łucznik", mapOf("jedzenie" to 30, "drewno" to 40, "zloto" to 10), 30, 4f, 0f, 5f, 1.3f, 1.9f, 7, 14),
        "jezdziec" to OTJ("Jeździec", mapOf("jedzenie" to 80, "drewno" to 30, "zloto" to 25), 60, 6f, 1f, 1.2f, 1.2f, 3.2f, 7, 18),
        "lodz" to OTJ("Łódź", mapOf("drewno" to 60), 50, 0f, 1f, 1.0f, 1.5f, 2.6f, 6, 20)
    )
    val WOJSKO = listOf("wloczink", "lucznik", "jezdziec")
    val PRZEWAGA = mapOf(("wloczink" to "jezdziec") to 1.5f, ("jezdziec" to "lucznik") to 1.5f, ("lucznik" to "wloczink") to 1.5f,
        ("jezdziec" to "wloczink") to 0.75f, ("lucznik" to "jezdziec") to 0.75f, ("wloczink" to "lucznik") to 0.75f)
    val BUD = mapOf(
        "ratusz" to OTB("Ratusz", 3, 3, 800, 2f, 9, 0, emptyMap(), listOf("wiesniak"), true, "szkoli wieśniaków, przyjmuje surowce"),
        "dom" to OTB("Dom", 2, 2, 150, 1f, 4, 15, mapOf("drewno" to 30), emptyList(), false, "+5 do limitu ludności"),
        "spichlerz" to OTB("Spichlerz", 2, 2, 200, 1f, 5, 20, mapOf("drewno" to 60), emptyList(), true, "punkt zrzutu surowców"),
        "farma" to OTB("Farma", 3, 3, 100, 1f, 4, 15, mapOf("drewno" to 60), emptyList(), false, "jedzenie bez końca (max 2 wieśniaków)"),
        "koszary" to OTB("Koszary", 2, 2, 400, 1f, 6, 30, mapOf("drewno" to 150, "kamien" to 30), WOJSKO, false, "szkoli wojsko"),
        "wieza" to OTB("Wieża", 2, 2, 300, 2f, 8, 30, mapOf("drewno" to 50, "kamien" to 60), emptyList(), false, "strzela do wrogów (zasięg 7)"),
        "kuznia" to OTB("Kuźnia", 3, 3, 350, 1f, 5, 35, mapOf("drewno" to 150, "kamien" to 50), emptyList(), false, "badania: atak i pancerz wojska"),
        "strzelnica" to OTB("Strzelnica", 3, 3, 300, 1f, 6, 30, mapOf("drewno" to 150, "kamien" to 30), emptyList(), false, "badania: łucznicy"),
        "stocznia" to OTB("Stocznia", 2, 2, 250, 1f, 5, 25, mapOf("drewno" to 120, "kamien" to 30), listOf("lodz"), false, "buduje łodzie (wymaga wody w pobliżu)")
    )
    val MENU_BUDOWY = listOf("dom", "spichlerz", "farma", "koszary", "wieza", "kuznia", "strzelnica", "stocznia")
    val SZYB = mapOf("jedzenie" to 1.0f, "drewno" to 0.9f, "kamien" to 0.7f, "zloto" to 0.6f, "farma" to 0.5f, "zwierzyna" to 1.2f, "ryby" to 1.0f)
    val ILE = mapOf("drewno" to 100f, "jedzenie" to 100f, "kamien" to 200f, "zloto" to 300f)

    class Poziom(val nazwa: String, val wies: Int, val koszaryWies: Int, val koszary: Int, val farmy: Int, val wieze: Int,
                 val pierwszaFala: Int, val okres: Int, val fala0: Int, val falaPlus: Int, val premia: Float, val ochrona: Int)
    val POZIOMY = mapOf(
        "latwy" to Poziom("Łatwy", 10, 10, 1, 2, 0, 480, 150, 5, 1, 0.8f, 300),
        "sredni" to Poziom("Średni", 14, 8, 1, 3, 1, 330, 120, 6, 2, 1.0f, 180),
        "trudny" to Poziom("Trudny", 20, 7, 2, 4, 2, 240, 90, 8, 3, 1.25f, 90)
    )

    fun nosiTyp(t: String) = if (t == "zwierzyna" || t == "ryby") "jedzenie" else t

    fun odlProst(x: Float, y: Float, bx: Int, by: Int, w: Int, h: Int): Float {
        val dx = Math.max(Math.max(bx - x, 0f), x - (bx + w))
        val dy = Math.max(Math.max(by - y, 0f), y - (by + h))
        return Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }
    fun obr(atak: String, cel: String, obrona: Float): Float = Math.max(1f, JEDN[atak]!!.atak * (PRZEWAGA[atak to cel] ?: 1f) - obrona)
}

class OSwiat(val seed: Long = 1L, val poziom: String = "sredni") {
    val ter = ByteArray(Osada.N)                // 0 trawa, 1 woda, 2 skala
    val zasId = IntArray(Osada.N)
    val budId = IntArray(Osada.N)
    val zasoby = HashMap<Int, OZas>()
    val pnie = HashSet<Int>()   // pola, na ktorych lezy sciete drzewo
    val jedn = HashMap<Int, OJedn>()
    val bud = HashMap<Int, OBud>()
    val kasa = Array(2) { floatArrayOf(200f, 200f, 0f, 0f) }
    val odk = Array(2) { BooleanArray(Osada.N) }
    val wid = Array(2) { BooleanArray(Osada.N) }
    val smierci = ArrayList<OSmierc>()
    val strzaly = ArrayList<FloatArray>()      // x1,y1,x2,y2,tik
    val komunikaty = ArrayList<String>()
    var n = 0
    var nastId = 1
    var koniec: String? = null                 // null | "wygrana" | "przegrana"
    var rng = Random(seed * 7919 + 13)
    private var ostatniAlarm = -999
    // AI
    var fale = 0
    var nastFala = Osada.POZIOMY[poziom]!!.pierwszaFala.toFloat()
    var obronaDo = 0
    var cyklWojska = 0
    var pauzaBudowy = 0
    val era = IntArray(2)
    val zbadane = Array(2) { HashSet<String>() }
    val badania = Array(2) { HashMap<String, OBad>() }
    var mod = arrayOf(OMod(emptySet()), OMod(emptySet()))
    var badAi = 0f
    var stat: Int = 0
    var misja: String? = null
    var celeOk = BooleanArray(0)
    var aiOn = true
    var spokojny = false
    private var ostEra = 0
    var maxEra = 3
    var czasMax = 0
    var nadp: Osada.Poziom? = null
    var powod = ""
    val pp get() = nadp ?: Osada.POZIOMY[poziom]!!

    fun st(d: Int, typ: String, pole: String): Float {
        val t = Osada.JEDN[typ]!!
        val b = when (pole) { "atak" -> t.atak; "obrona" -> t.obrona; "zasieg" -> t.zasieg; else -> t.hp.toFloat() }
        return b + mod[d].dod(typ, pole)
    }
    fun nazwaJ(d: Int, typ: String) = mod[d].nazwy[typ] ?: Osada.JEDN[typ]!!.nazwa
    fun przelicz(d: Int) { mod[d] = OMod(zbadane[d]) }

    val czas get() = n * Osada.DT
    fun inBounds(x: Int, y: Int) = x in 0 until Osada.SZER && y in 0 until Osada.WYS
    fun i(x: Int, y: Int) = y * Osada.SZER + x
    fun zablokowane(c: Int, woda: Boolean = false) = (if (woda) ter[c].toInt() != 1 else ter[c].toInt() != 0) || zasId[c] != 0 || budId[c] != 0
    fun wolne(x: Int, y: Int, woda: Boolean = false) = inBounds(x, y) && !zablokowane(i(x, y), woda)
    fun przyWodzie(bx: Int, by: Int, w: Int, h: Int): Boolean {
        for (a in bx - 1..bx + w) for (b in by - 1..by + h) {
            if (a in bx until bx + w && b in by until by + h) continue
            if (inBounds(a, b) && ter[i(a, b)].toInt() == 1) return true
        }
        return false
    }

    init {
        generuj()
        // cala mapa odkryta od poczatku - zasoby/drzewa maja byc widoczne od razu,
        // bez "wyskakiwania" spod czarnej mgly w miare podchodzenia jednostka
        java.util.Arrays.fill(odk[0], true)
        start()
    }

    // ------------------------------------------------------------ mapa
    private fun odb(x: Int, y: Int) = Pair(Osada.SZER - 1 - x, Osada.WYS - 1 - y)

    private fun generuj() {
        for (proba in 0 until 40) {
            val r = Random(seed * 1009 + proba)
            java.util.Arrays.fill(ter, 0); java.util.Arrays.fill(zasId, 0); zasoby.clear()
            budujMape(r)
            if (spojna()) break
        }
    }

    private fun przyBazie(x: Int, y: Int, margines: Int = 0): Boolean {
        val (ox, oy) = odb(x, y)
        fun blisko(a: Int, b: Int) = a in (3 - margines)..(9 + margines) && b in (3 - margines)..(9 + margines)
        return blisko(x, y) || blisko(ox, oy)
    }

    private fun poloz(x: Int, y: Int, typ: String, ile: Float = 0f) {
        for ((a, b) in listOf(Pair(x, y), odb(x, y))) {
            if (!inBounds(a, b)) continue
            val c = i(a, b)
            if (ter[c].toInt() != 0 || zasId[c] != 0) continue
            if (typ == "woda" || typ == "skala") { ter[c] = if (typ == "woda") 1 else 2 }
            else { val id = nastId++; zasoby[id] = OZas(id, typ, a, b, ile); zasId[c] = id }
        }
    }

    private fun plama(r: Random, cx: Int, cy: Int, ile: Int, typ: String, zasob: Float = 0f) {
        var x = cx; var y = cy
        var k = 0; var guard = 0
        while (k < ile && guard < ile * 12) {
            guard++
            if (inBounds(x, y) && !przyBazie(x, y, 1) && ter[i(x, y)].toInt() == 0 && zasId[i(x, y)] == 0) { poloz(x, y, typ, zasob); k++ }
            x += r.nextInt(3) - 1; y += r.nextInt(3) - 1
            if (!inBounds(x, y) || r.nextInt(6) == 0) { x = cx + r.nextInt(5) - 2; y = cy + r.nextInt(5) - 2 }
        }
    }

    private fun budujMape(r: Random) {
        // jeziora i skaly (polowa mapy, odbite)
        for (k in 0 until 3) plama(r, 12 + r.nextInt(30), 4 + r.nextInt(40), 22 + r.nextInt(30), "woda")
        for (k in 0 until 3) plama(r, 10 + r.nextInt(30), 6 + r.nextInt(36), 6 + r.nextInt(6), "skala")
        // zlozone surowce przy bazie
        for ((x, y) in listOf(11 to 17, 12 to 17, 11 to 18, 12 to 18, 13 to 18)) { val c = i(x, y); ter[c] = 0; ter[i(47 - x, 47 - y)] = 0; poloz(x, y, "zloto", 300f) }
        plama(r, 17, 7, 7, "kamien", 200f)
        for (k in 0 until 6) { val a = 3 + r.nextInt(8); val b = 11 + r.nextInt(3); if (wolne(a, b)) poloz(a, b, "jedzenie", 100f) }
        // lasy
        for (k in 0 until 9) plama(r, 4 + r.nextInt(40), 3 + r.nextInt(30), 14 + r.nextInt(14), "drewno", 100f)
        plama(r, 13, 4, 12, "drewno", 100f)
        plama(r, 4, 14, 10, "drewno", 100f)
        // zwierzyna na lace i ryby w wodzie
        var k = 0; var g = 0
        while (k < 14 && g < 400) { g++; val a = 2 + r.nextInt(44); val b = 2 + r.nextInt(44); if (!przyBazie(a, b, 2) && wolne(a, b)) { poloz(a, b, "zwierzyna", 150f); k++ } }
        k = 0; g = 0
        while (k < 10 && g < 800) {
            g++; val a = r.nextInt(48); val b = r.nextInt(48)
            if (ter[i(a, b)].toInt() == 1 && zasId[i(a, b)] == 0 && !przyBazie(a, b, 1)) {
                for ((p, q) in listOf(Pair(a, b), odb(a, b))) if (ter[i(p, q)].toInt() == 1 && zasId[i(p, q)] == 0) { val id = nastId++; zasoby[id] = OZas(id, "ryby", p, q, 200f); zasId[i(p, q)] = id }
                k++
            }
        }
        // czysta przestrzen wokol baz
        for (c in 0 until Osada.N) { val x = c % Osada.SZER; val y = c / Osada.SZER; if (przyBazie(x, y, 0)) { ter[c] = 0 } }
    }

    private fun spojna(): Boolean {
        val od = BooleanArray(Osada.N)
        val st = ArrayList<Int>(); val s0 = i(6, 9); st.add(s0); od[s0] = true
        while (st.isNotEmpty()) {
            val c = st.removeAt(st.size - 1); val x = c % Osada.SZER; val y = c / Osada.SZER
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val a = x + dx; val b = y + dy
                if (inBounds(a, b) && !od[i(a, b)] && ter[i(a, b)].toInt() == 0) { od[i(a, b)] = true; st.add(i(a, b)) }
            }
        }
        return od[i(41, 38)]
    }

    private fun start() {
        for (d in 0..1) {
            val (bx, by) = if (d == 0) Pair(5, 5) else Pair(40, 40)
            dodajBud("ratusz", d, bx, by, true)
            for (k in 0 until 5) dodajJedn("wiesniak", d, (if (d == 0) 4 + k else 43 - k) + 0.5f, (if (d == 0) 9 else 38) + 0.5f)
        }
        widocznosc()
    }

    // ------------------------------------------------------------ obiekty
    fun dodajJedn(typ: String, d: Int, x: Float, y: Float): OJedn {
        val u = OJedn(nastId++, typ, d, x, y); u.hp = st(d, typ, "hp"); jedn[u.id] = u; return u
    }

    fun dodajBud(typ: String, d: Int, x: Int, y: Int, gotowy: Boolean): OBud {
        val b = OBud(nastId++, typ, d, x, y, gotowy); bud[b.id] = b
        b.hpmax *= mod[d].budHp; if (gotowy) b.hp = b.hpmax
        for (a in x until x + b.w) for (c in y until y + b.h) budId[i(a, c)] = b.id
        return b
    }

    fun ludnosc(d: Int) = jedn.values.count { it.dr == d } + bud.values.filter { it.dr == d }.sumOf { it.kolejka.size }
    fun limit(d: Int): Int {
        val domy = bud.values.count { it.dr == d && it.typ == "dom" && it.gotowy }
        return Math.min(80, 10 + 5 * domy)
    }

    fun stac(d: Int, koszt: Map<String, Int>) = koszt.all { (k, v) -> kasa[d][Osada.ZAS.indexOf(k)] >= v }
    fun zaplac(d: Int, koszt: Map<String, Int>) { for ((k, v) in koszt) kasa[d][Osada.ZAS.indexOf(k)] -= v }

    // ------------------------------------------------------------ polecenia
    fun moze(typ: String, tx: Int, ty: Int, margines: Int = 0): Boolean {
        val t = Osada.BUD[typ]!!
        for (a in tx - margines until tx + t.w + margines) for (b in ty - margines until ty + t.h + margines) if (!wolne(a, b)) return false
        return true
    }

    fun postaw(d: Int, typ: String, tx: Int, ty: Int, ids: List<Int>, margines: Int = 0): String? {
        val t = Osada.BUD[typ]!!
        if ((Epoki.BUD_EPOKA[typ] ?: 0) > era[d]) return "Wymaga epoki: " + Epoki.NAZWY[Epoki.BUD_EPOKA[typ]!!]
        if (typ == "stocznia" && !przyWodzie(tx, ty, t.w, t.h)) return "Stocznia musi stać przy wodzie."
        if (!moze(typ, tx, ty, margines)) return "Tu nie można budować."
        if (!stac(d, t.koszt)) return "Brakuje surowców."
        val budowniczowie = ids.mapNotNull { jedn[it] }.filter { it.dr == d && it.typ == "wiesniak" }
        if (budowniczowie.isEmpty()) return "Zaznacz wieśniaka."
        zaplac(d, t.koszt)
        val b = dodajBud(typ, d, tx, ty, false)
        for (u in budowniczowie) { u.rozkaz = 3; u.cel = b.id; u.faza = 0; u.sciezka.clear() }
        return null
    }

    fun szkol(d: Int, idBud: Int, typ: String): String? {
        val b = bud[idBud] ?: return "Brak budynku."
        if (b.dr != d || !b.gotowy || typ !in b.t.szkoli) return "Ten budynek tego nie szkoli."
        val t = Osada.JEDN[typ]!!
        if ((Epoki.JEDN_EPOKA[typ] ?: 0) > era[d]) return "Wymaga epoki: " + Epoki.NAZWY[Epoki.JEDN_EPOKA[typ]!!]
        if (ludnosc(d) >= limit(d)) return "Limit ludności – zbuduj Dom."
        if (!stac(d, t.koszt)) return "Brakuje surowców."
        if (b.kolejka.size >= 5) return "Kolejka pełna."
        zaplac(d, t.koszt); b.kolejka.add(typ); return null
    }

    fun rozkazIdz(ids: List<Int>, x: Float, y: Float, atak: Boolean = false) {
        val l = ids.mapNotNull { jedn[it] }
        for ((k, u) in l.withIndex()) {
            val a = (k % 4 - 1.5f) * 0.55f; val b = (k / 4 - 1f) * 0.55f
            u.tx = (x + a).coerceIn(0.5f, 47.5f); u.ty = (y + b).coerceIn(0.5f, 47.5f)
            u.rozkaz = if (atak) 5 else 1; u.sciezka.clear(); u.faza = 0
            idzDo(u, u.tx.toInt(), u.ty.toInt())
        }
    }

    fun rozkazAtak(ids: List<Int>, cel: Int, budynek: Boolean) {
        for (id in ids) { val u = jedn[id] ?: continue; u.rozkaz = 4; u.cel = cel; u.celBud = budynek; u.sciezka.clear() }
    }

    fun rozkazZbieraj(ids: List<Int>, idZas: Int) {
        val z = zasoby[idZas] ?: return
        for (id in ids) { val u = jedn[id] ?: continue; if (u.typ != "wiesniak") continue; u.rozkaz = 2; u.cel = idZas; u.typZ = z.typ; val nt = Osada.nosiTyp(z.typ); u.faza = if (u.ile > 0 && u.nosi == nt && u.ile >= Osada.POJ) 1 else 0; u.sciezka.clear(); if (u.nosi != nt) { u.nosi = ""; u.ile = 0f } }
    }

    fun robotnicyFarmy(idB: Int) = jedn.values.count { it.rozkaz == 6 && it.cel == idB }

    fun rozkazFarma(ids: List<Int>, idB: Int) {
        for (id in ids) {
            val u = jedn[id] ?: continue
            if (u.typ != "wiesniak" || robotnicyFarmy(idB) >= 2) continue
            u.rozkaz = 6; u.cel = idB; u.typZ = "jedzenie"; u.faza = 0; u.sciezka.clear()
            if (u.nosi != "jedzenie") { u.nosi = ""; u.ile = 0f }
        }
    }

    fun rozkazBuduj(ids: List<Int>, idB: Int) { for (id in ids) { val u = jedn[id] ?: continue; if (u.typ == "wiesniak") { u.rozkaz = 3; u.cel = idB; u.sciezka.clear() } } }
    fun stop(ids: List<Int>) { for (id in ids) jedn[id]?.let { it.rozkaz = 0; it.sciezka.clear() } }

    /** Rozkaz kontekstowy po dotknieciu punktu (x, y). */
    fun rozkazKontekst(d: Int, ids: List<Int>, x: Float, y: Float, tryb: Boolean) {
        val cx = x.toInt(); val cy = y.toInt()
        if (!inBounds(cx, cy)) return
        val c = i(cx, cy)
        val w = jednostkaW(x, y, -1)
        if (w != null && w.dr != d && wid[d][i(w.x.toInt(), w.y.toInt())]) { rozkazAtak(ids, w.id, false); return }
        val b = bud[budId[c]]
        if (b != null) {
            if (b.dr != d && odk[d][c]) { rozkazAtak(ids, b.id, true); return }
            if (b.dr == d && !b.gotowy) { rozkazBuduj(ids, b.id); return }
            if (b.dr == d && b.typ == "farma") { rozkazFarma(ids, b.id); return }
        }
        val z = zasoby[zasId[c]]
        if (z != null && odk[d][c]) { rozkazZbieraj(ids, z.id); return }
        rozkazIdz(ids, x, y, tryb)
    }

    fun jednostkaW(x: Float, y: Float, druzyna: Int, r: Float = 0.7f): OJedn? {
        var naj: OJedn? = null; var nd = r * r
        for (u in jedn.values) { if (druzyna >= 0 && u.dr != druzyna) continue; val d = (u.x - x) * (u.x - x) + (u.y - y) * (u.y - y); if (d <= nd) { nd = d; naj = u } }
        return naj
    }

    // ------------------------------------------------------------ sciezki (A*)
    private fun sasiedzi() = arrayOf(intArrayOf(1, 0, 10), intArrayOf(-1, 0, 10), intArrayOf(0, 1, 10), intArrayOf(0, -1, 10),
        intArrayOf(1, 1, 14), intArrayOf(1, -1, 14), intArrayOf(-1, 1, 14), intArrayOf(-1, -1, 14))
    private val SAS = sasiedzi()

    fun sciezka(sx: Int, sy: Int, gx: Int, gy: Int, woda: Boolean = false): ArrayList<Int>? {
        val s = i(sx, sy); val g = i(gx, gy)
        if (s == g) return ArrayList()
        val gc = IntArray(Osada.N) { Int.MAX_VALUE }; val rodzic = IntArray(Osada.N) { -1 }
        val zam = BooleanArray(Osada.N)
        val q = PriorityQueue<Long>()
        fun h(c: Int): Int { val dx = Math.abs(c % Osada.SZER - gx); val dy = Math.abs(c / Osada.SZER - gy); return 10 * (dx + dy) - 6 * Math.min(dx, dy) }
        gc[s] = 0; q.add((h(s).toLong() shl 20) or s.toLong())
        var kroki = 0
        while (q.isNotEmpty() && kroki < 6000) {
            kroki++
            val e = q.poll(); val c = (e and 0xFFFFF).toInt()
            if (zam[c]) continue
            zam[c] = true
            if (c == g) break
            val x = c % Osada.SZER; val y = c / Osada.SZER
            for (sa in SAS) {
                val a = x + sa[0]; val b = y + sa[1]
                if (!inBounds(a, b)) continue
                val nc = i(a, b)
                if (zam[nc] || zablokowane(nc, woda)) continue
                if (sa[2] == 14 && (zablokowane(i(x + sa[0], y), woda) || zablokowane(i(x, y + sa[1]), woda))) continue
                val ng = gc[c] + sa[2]
                if (ng < gc[nc]) { gc[nc] = ng; rodzic[nc] = c; q.add(((ng + h(nc)).toLong() shl 20) or nc.toLong()) }
            }
        }
        if (rodzic[g] < 0) return null
        val wynik = ArrayList<Int>(); var c = g
        while (c != s) { wynik.add(c); c = rodzic[c] }
        wynik.reverse(); return wynik
    }

    /** Idz do kafelka (lub najblizszego wolnego, gdy zajety). */
    fun idzDo(u: OJedn, gx: Int, gy: Int): Boolean {
        val woda = u.typ == "lodz"
        var tx = gx; var ty = gy
        if (!wolne(tx, ty, woda)) {
            var znaleziono = false
            loop@ for (r in 1..4) for (dy in -r..r) for (dx in -r..r) { if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue; if (wolne(gx + dx, gy + dy, woda)) { tx = gx + dx; ty = gy + dy; znaleziono = true; break@loop } }
            if (!znaleziono) return false
        }
        val p = sciezka(u.x.toInt(), u.y.toInt(), tx, ty, woda) ?: return false
        u.sciezka = p; return true
    }

    /** Idz obok prostokata (zasobu / budynku). */
    fun idzObok(u: OJedn, bx: Int, by: Int, w: Int, h: Int): Boolean {
        val woda = u.typ == "lodz"
        val kand = ArrayList<Pair<Float, Int>>()
        for (a in bx - 1..bx + w) for (b in by - 1..by + h) {
            if (a in bx until bx + w && b in by until by + h) continue
            if (!wolne(a, b, woda)) continue
            kand.add(Pair(((a + 0.5f - u.x) * (a + 0.5f - u.x) + (b + 0.5f - u.y) * (b + 0.5f - u.y)), i(a, b)))
        }
        kand.sortBy { it.first }
        var proby = 0
        for ((_, c) in kand) {
            if (proby++ >= 5) break
            val p = sciezka(u.x.toInt(), u.y.toInt(), c % Osada.SZER, c / Osada.SZER, woda)
            if (p != null) { u.sciezka = p; return true }
        }
        return false
    }

    // ------------------------------------------------------------ krok symulacji
    fun tik() {
        if (koniec != null) return
        n++
        for (u in jedn.values.toList()) krokJedn(u)
        for (b in bud.values.toList()) krokBud(b)
        krokBadan()
        // usun martwych
        for (u in jedn.values.filter { !it.zyje }) { jedn.remove(u.id); smierci.add(OSmierc(u.typ, u.dr, u.x, u.y, n)) }
        smierci.removeAll { n - it.n > 45 }
        for (b in bud.values.filter { !it.zyje }) { bud.remove(b.id); for (a in b.x until b.x + b.w) for (c in b.y until b.y + b.h) if (budId[i(a, c)] == b.id) budId[i(a, c)] = 0 }
        strzaly.removeAll { n - it[4] > 3 }
        if (n % 3 == 0) widocznosc()
        if (n % 10 == 0) { ai(); sprawdzKoniec() }
        if (komunikaty.size > 4) komunikaty.removeAt(0)
    }

    fun typyGotowe(d: Int): Set<String> = bud.values.filter { it.dr == d && it.gotowy }.map { it.typ }.toSet()

    fun zbadaj(d: Int, uid: String, bez: Boolean = false): String? {
        val u = Epoki.ULEP[uid] ?: return "Nieznane ulepszenie."
        if (uid in zbadane[d]) return "Już zbadane."
        if (era[d] < u.epoka) return "Wymaga epoki: " + Epoki.NAZWY[u.epoka]
        if (u.wymaga != null && u.wymaga !in zbadane[d]) return "Najpierw: " + Epoki.ULEP[u.wymaga]!!.nazwa
        if (!bez && u.budynek !in typyGotowe(d)) return "Potrzebny budynek."
        if (badania[d].containsKey(u.budynek)) return "Badanie w toku."
        if (!stac(d, u.koszt)) return "Brakuje surowców."
        zaplac(d, u.koszt); badania[d][u.budynek] = OBad(uid, u.czas, u.czas); return null
    }

    fun awansuj(d: Int, bez: Boolean = false): String? {
        if (era[d] >= Math.min(3, if (d == 0) maxEra else 3)) return "Najwyższa epoka" + (if (d == 0 && maxEra < 3) " w tej misji." else ".")
        if (!bez && "ratusz" !in typyGotowe(d)) return "Potrzebny Ratusz."
        if (badania[d].containsKey("ratusz")) return "Ratusz jest zajęty."
        val k = Epoki.AWANS_KOSZT[era[d]]
        if (!stac(d, k)) return "Brakuje surowców."
        zaplac(d, k); badania[d]["ratusz"] = OBad("era", Epoki.AWANS_CZAS[era[d]], Epoki.AWANS_CZAS[era[d]]); return null
    }

    private fun krokBadan() {
        for (d in 0..1) for (slot in badania[d].keys.toList()) {
            val r = badania[d][slot]!!
            if (d == 0 && slot !in typyGotowe(0)) {
                val k = if (r.uid == "era") Epoki.AWANS_KOSZT[Math.min(era[0], 2)] else Epoki.ULEP[r.uid]!!.koszt
                for ((z, v) in k) kasa[0][Osada.ZAS.indexOf(z)] += v
                badania[0].remove(slot); komunikaty.add("Badanie przerwane: zniszczono budynek."); continue
            }
            r.ile -= Osada.DT
            if (r.ile <= 0f) { badania[d].remove(slot); ukoncz(d, r.uid) }
        }
    }

    private fun ukoncz(d: Int, uid: String) {
        if (uid == "era") { era[d] = Math.min(3, era[d] + 1); if (d == 0) komunikaty.add("Nowa epoka: " + Epoki.NAZWY[era[d]]); return }
        val stare = Osada.JEDN.keys.associateWith { st(d, it, "hp") }
        val fs = mod[d].budHp
        zbadane[d].add(uid); przelicz(d)
        for (u in jedn.values) if (u.dr == d) u.hp += st(d, u.typ, "hp") - stare[u.typ]!!
        val f = mod[d].budHp / fs
        if (Math.abs(f - 1f) > 1e-6f) for (b in bud.values) if (b.dr == d) { val r = b.hpmax * (f - 1f); b.hpmax += r; b.hp += r }
        if (d == 0) komunikaty.add("Zbadano: " + Epoki.ULEP[uid]!!.nazwa)
    }

    fun ostEraUstaw() { ostEra = era[0] }

    private fun sprawdzKoniec() {
        if (spokojny) {
            if (era[0] > ostEra) { ostEra = era[0]; if (era[0] > 0) komunikaty.add("Etap rozwoju " + era[0] + "/3: epoka " + Epoki.NAZWY[era[0]] + "!") }
            if (era[0] >= 3) { koniec = "wygrana"; return }
            if (bud.values.none { it.dr == 0 }) koniec = "przegrana"
            return
        }
        if (misja != null) { ocenMisje(); return }
        for (d in 0..1) if (bud.values.none { it.dr == d }) { koniec = if (d == 1) "wygrana" else "przegrana"; return }
    }

    private fun widocznosc() {
        for (d in 0..1) java.util.Arrays.fill(wid[d], false)
        fun kolo(d: Int, cx: Float, cy: Float, r: Int) {
            val ix = cx.toInt(); val iy = cy.toInt()
            for (dy in -r..r) for (dx in -r..r) { if (dx * dx + dy * dy > r * r) continue; val a = ix + dx; val b = iy + dy; if (inBounds(a, b)) { wid[d][i(a, b)] = true; odk[d][i(a, b)] = true } }
        }
        for (u in jedn.values) kolo(u.dr, u.x, u.y, Osada.JEDN[u.typ]!!.wzrok)
        for (b in bud.values) kolo(b.dr, b.x + b.w / 2f, b.y + b.h / 2f, b.t.wzrok)
    }

    private fun idleNaCel(u: OJedn) { u.dosun = false; u.rozkaz = 0; u.sciezka.clear(); u.faza = 0 }

    private fun ruch(u: OJedn) {
        if (u.sciezka.isEmpty()) return
        val c = u.sciezka[0]
        if (zablokowane(c) && u.sciezka.size > 0 && c != i(u.x.toInt(), u.y.toInt())) { u.sciezka.clear(); return }
        val cx = c % Osada.SZER + 0.5f; val cy = c / Osada.SZER + 0.5f
        val dx = cx - u.x; val dy = cy - u.y
        val d = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val krok = Osada.JEDN[u.typ]!!.pred * Osada.DT
        if (d <= krok) { u.x = cx; u.y = cy; u.sciezka.removeAt(0) } else { u.x += dx / d * krok; u.y += dy / d * krok }
    }

    private fun najblizszyZrzut(u: OJedn): OBud? {
        var naj: OBud? = null; var nd = 1e9f
        for (b in bud.values) { if (b.dr != u.dr || !b.gotowy || !b.t.zrzut) continue; val d = Osada.odlProst(u.x, u.y, b.x, b.y, b.w, b.h); if (d < nd) { nd = d; naj = b } }
        return naj
    }

    fun najblizszyZasob(typ: String, x: Float, y: Float, maxr: Float = 999f, d: Int = -1): OZas? {
        var naj: OZas? = null; var nd = maxr * maxr
        for (z in zasoby.values) {
            if (z.typ != typ) continue
            if (d >= 0 && !odk[d][i(z.x, z.y)] && d == 0) continue
            val q = (z.x + 0.5f - x) * (z.x + 0.5f - x) + (z.y + 0.5f - y) * (z.y + 0.5f - y)
            if (q < nd) { nd = q; naj = z }
        }
        return naj
    }

    private fun usunZasob(z: OZas) { if (z.typ == "drewno") pnie.add(i(z.x, z.y)); zasoby.remove(z.id); if (zasId[i(z.x, z.y)] == z.id) zasId[i(z.x, z.y)] = 0 }

    /** Własne pole zbieracza przy zasobie: sąsiednie, wolne, niezajęte przez innego zbieracza. Pola z przodu (od strony widza) są lepsze, bo krzak i drzewo ich nie zasłaniają. */
    private fun poleZbierania(u: OJedn, z: OZas): Int {
        if (u.slotCel == z.id) return u.slot
        val zajete = HashSet<Int>()
        for (o in jedn.values) if (o.id != u.id && o.slotCel == z.id && o.slot >= 0) zajete.add(o.slot)
        var naj = -1; var nd = Float.MAX_VALUE
        for (a in z.x - 1..z.x + 1) for (b in z.y - 1..z.y + 1) {
            if (a == z.x && b == z.y) continue
            if (!wolne(a, b)) continue
            val c = i(a, b)
            if (c in zajete) continue
            val dx = a - z.x; val dy = b - z.y
            // widok izometryczny: ekran = (dx - dy, dx + dy). Najlepiej z boku (profil), potem ukośnie od tyłu (widać twarz), na końcu od strony widza (plecy) i dokładnie za zasobem (zasłonięty)
            val pref = when {
                dx + dy == 0 -> 0f                      // lewo / prawo na ekranie
                dx + dy < 0 && dx != dy -> 30f          // za zasobem na skos
                dx + dy > 0 && dx != dy -> 50f          // od strony widza na skos
                dx + dy > 0 -> 80f                      // dokładnie przed zasobem (plecy)
                else -> 90f                             // dokładnie za zasobem
            }
            val q = pref + ((a + 0.5f - u.x) * (a + 0.5f - u.x) + (b + 0.5f - u.y) * (b + 0.5f - u.y)) * 0.05f
            if (q < nd) { nd = q; naj = c }
        }
        u.slotCel = z.id; u.slot = naj
        return naj
    }

    private fun zbierz(u: OJedn, idx: Int) {
        // faza 0: do zasobu i zbieranie; faza 1: niesie do zrzutu
        val farma = u.rozkaz == 6
        val zr: OZas? = if (farma) null else zasoby[u.cel]
        val fb: OBud? = if (farma) bud[u.cel] else null
        if (u.faza == 0) {
            if (farma) { if (fb == null || !fb.gotowy) { idleNaCel(u); return } }
            else if (zr == null) {
                if (u.ile > 0f) { u.faza = 1; return }
                val nz = najblizszyZasob(u.typZ, u.x, u.y, 12f, u.dr)
                if (nz == null) { idleNaCel(u); return }
                u.cel = nz.id; u.sciezka.clear(); return
            }
            val bx = if (farma) fb!!.x else zr!!.x; val by = if (farma) fb!!.y else zr!!.y
            val w = if (farma) fb!!.w else 1; val h = if (farma) fb!!.h else 1
            val pole = if (!farma) poleZbierania(u, zr!!) else -1
            // pole zbierania to sąsiednia komórka; na miejscu podchodzimy jeszcze do ~połowy odległości do zasobu (stoi blisko drzewa, krzaka, wody)
            val scx = if (pole >= 0) pole % Osada.SZER + 0.5f else 0f; val scy = if (pole >= 0) pole / Osada.SZER + 0.5f else 0f
            val stx = if (pole >= 0) bx + 0.5f + (scx - bx - 0.5f) * 0.55f else 0f; val sty = if (pole >= 0) by + 0.5f + (scy - by - 0.5f) * 0.55f else 0f
            val wKomorce = pole >= 0 && u.x.toInt() == pole % Osada.SZER && u.y.toInt() == pole / Osada.SZER
            val dSt = if (pole >= 0) Math.hypot((u.x - stx).toDouble(), (u.y - sty).toDouble()).toFloat() else 0f
            val naPolu = if (pole >= 0) wKomorce && dSt < 0.08f else Osada.odlProst(u.x, u.y, bx, by, w, h) <= 1.0f
            if (pole >= 0 && wKomorce && dSt >= 0.08f) {
                u.sciezka.clear(); u.dosun = true; val kr = Math.min(dSt, Osada.JEDN[u.typ]!!.pred * Osada.DT); u.x += (stx - u.x) / dSt * kr; u.y += (sty - u.y) / dSt * kr
            } else if (naPolu) {
                u.sciezka.clear(); u.dosun = false
                val rate = (if (farma) Osada.SZYB["farma"]!! else Osada.SZYB[zr!!.typ]!!) * Osada.DT * (mod[u.dr].zbior[if (farma) "farma" else Osada.nosiTyp(zr!!.typ)] ?: 1f) * (if (u.dr == 1) pp.premia else 1f)
                val ile = if (farma) rate else Math.min(rate, zr!!.ile)
                u.ile += ile; u.nosi = Osada.nosiTyp(u.typZ)
                if (!farma) { zr!!.ile -= ile; if (zr.ile <= 0f) usunZasob(zr) }
                if (u.ile >= Osada.POJ) u.faza = 1
            } else if (u.sciezka.isEmpty()) {
                if (pole >= 0) {
                    val sc = sciezka(u.x.toInt(), u.y.toInt(), pole % Osada.SZER, pole / Osada.SZER)
                    if (sc == null) u.slot = -1 else if (sc.isEmpty()) { u.x = pole % Osada.SZER + 0.5f; u.y = pole / Osada.SZER + 0.5f } else u.sciezka = sc // pola nie da się osiągnąć: zwykłe stanie obok zasobu
                } else if (!idzObok(u, bx, by, w, h)) idleNaCel(u)
            }
        } else {
            u.dosun = false
            val z = najblizszyZrzut(u)
            if (z == null) { idleNaCel(u); return }
            if (Osada.odlProst(u.x, u.y, z.x, z.y, z.w, z.h) <= 1.0f) {
                val k = Osada.ZAS.indexOf(u.nosi)
                if (k >= 0) kasa[u.dr][k] += u.ile
                u.ile = 0f; u.nosi = ""; u.faza = 0; u.sciezka.clear()
            } else if (u.sciezka.isEmpty()) { if (!idzObok(u, z.x, z.y, z.w, z.h)) idleNaCel(u) }
        }
    }

    private fun buduj(u: OJedn) {
        val b = bud[u.cel]
        if (b == null || b.dr != u.dr) { idleNaCel(u); return }
        if (b.gotowy) {
            // po skonczeniu farmy robotnik od razu pracuje na niej
            if (b.typ == "farma" && robotnicyFarmy(b.id) < 2) { u.rozkaz = 6; u.typZ = "jedzenie"; u.faza = 0; u.sciezka.clear() } else idleNaCel(u)
            return
        }
        if (Osada.odlProst(u.x, u.y, b.x, b.y, b.w, b.h) <= 1.0f) {
            u.sciezka.clear()
            b.postep += Osada.DT / (b.t.czas * mod[b.dr].budowa)
            b.hp = Math.max(b.hp, b.postep * b.hpmax)
            if (b.postep >= 1f) { b.postep = 1f; b.gotowy = true; b.hp = Math.max(b.hp, b.hpmax * 0.99f); if (b.dr == 0) komunikaty.add(b.t.nazwa + " gotowy.") }
        } else if (u.sciezka.isEmpty()) { if (!idzObok(u, b.x, b.y, b.w, b.h)) idleNaCel(u) }
    }

    private fun wrogaJednostka(u: OJedn, promien: Float): OJedn? {
        var naj: OJedn? = null; var nd = promien * promien
        for (w in jedn.values) { if (w.dr == u.dr || !w.zyje) continue; val d = (w.x - u.x) * (w.x - u.x) + (w.y - u.y) * (w.y - u.y); if (d < nd) { nd = d; naj = w } }
        return naj
    }
    private fun wrogiBudynek(u: OJedn, promien: Float): OBud? {
        var naj: OBud? = null; var nd = promien
        for (b in bud.values) { if (b.dr == u.dr || !b.zyje) continue; val d = Osada.odlProst(u.x, u.y, b.x, b.y, b.w, b.h); if (d < nd) { nd = d; naj = b } }
        return naj
    }

    private fun uderz(u: OJedn, cx: Float, cy: Float, celTyp: String, obrona: Float, odbierz: (Float) -> Unit) {
        val t = Osada.JEDN[u.typ]!!
        u.cd = t.tempo
        odbierz(Math.max(1f, st(u.dr, u.typ, "atak") * (Osada.PRZEWAGA[u.typ to celTyp] ?: 1f) - obrona))
        if (t.zasieg > 2f) strzaly.add(floatArrayOf(u.x, u.y, cx, cy, n.toFloat()))
    }

    private fun atakuj(u: OJedn) {
        val t = Osada.JEDN[u.typ]!!
        var wj: OJedn? = null; var wb: OBud? = null
        if (u.celBud) wb = bud[u.cel] else wj = jedn[u.cel]
        if ((wj == null || !wj.zyje) && (wb == null || !wb.zyje)) { u.rozkaz = if (u.tx > 0f) 5 else 0; u.sciezka.clear(); return }
        val d = if (wj != null) Math.hypot((wj.x - u.x).toDouble(), (wj.y - u.y).toDouble()).toFloat() else Osada.odlProst(u.x, u.y, wb!!.x, wb.y, wb.w, wb.h)
        if (d <= st(u.dr, u.typ, "zasieg")) {
            u.sciezka.clear()
            if (u.cd <= 0f) {
                if (wj != null) uderz(u, wj.x, wj.y, wj.typ, st(wj.dr, wj.typ, "obrona")) { dmg -> wj.hp -= dmg; if (wj.hp <= 0f) { wj.zyje = false; if (wj.dr == 0) alarm("Straciłeś jednostkę.") } }
                else uderz(u, wb!!.x + wb.w / 2f, wb.y + wb.h / 2f, wb.typ, wb.t.obrona) { dmg -> wb.hp -= dmg; if (wb.hp <= 0f) { wb.zyje = false; if (wb.dr == 0) alarm(wb.t.nazwa + " zniszczony!") } }
                if (wj != null && wj.dr == 0 && wj.zyje) alarm("Jesteś atakowany!")
                if (wb != null && wb.dr == 0 && wb.zyje) alarm("Atakują budynek!")
            }
        } else if (u.sciezka.isEmpty() || n % 8 == (u.id % 8)) {
            if (wj != null) idzDo(u, wj.x.toInt(), wj.y.toInt()) else idzObok(u, wb!!.x, wb.y, wb.w, wb.h)
        }
    }

    private fun alarm(t: String) { if (n - ostatniAlarm > 80) { ostatniAlarm = n; komunikaty.add(t) } }

    private fun krokJedn(u: OJedn) {
        if (!u.zyje) return
        if (u.cd > 0f) u.cd -= Osada.DT
        val wojsko = u.typ != "wiesniak"
        when (u.rozkaz) {
            0 -> {
                if (wojsko) {
                    val t = Osada.JEDN[u.typ]!!
                    val w = wrogaJednostka(u, t.wzrok.toFloat())
                    if (w != null) { u.rozkaz = 4; u.cel = w.id; u.celBud = false; u.tx = 0f }
                    else if (n % 5 == 0) { val b = wrogiBudynek(u, t.wzrok.toFloat()); if (b != null) { u.rozkaz = 4; u.cel = b.id; u.celBud = true; u.tx = 0f } }
                }
            }
            1 -> { if (u.sciezka.isEmpty()) { if (Math.hypot((u.x - u.tx).toDouble(), (u.y - u.ty).toDouble()) > 0.8) { if (!idzDo(u, u.tx.toInt(), u.ty.toInt())) u.rozkaz = 0 } else u.rozkaz = 0 } else ruch(u) }
            5 -> {
                val t = Osada.JEDN[u.typ]!!
                val w = if (wojsko) wrogaJednostka(u, t.wzrok.toFloat()) else null
                if (w != null) { val stx = u.tx; val sty = u.ty; u.rozkaz = 4; u.cel = w.id; u.celBud = false; u.tx = stx; u.ty = sty; return }
                val b = if (wojsko && n % 4 == 0) wrogiBudynek(u, t.wzrok.toFloat()) else null
                if (b != null) { val stx = u.tx; val sty = u.ty; u.rozkaz = 4; u.cel = b.id; u.celBud = true; u.tx = stx; u.ty = sty; return }
                if (u.sciezka.isEmpty()) { if (Math.hypot((u.x - u.tx).toDouble(), (u.y - u.ty).toDouble()) > 1.0) { if (!idzDo(u, u.tx.toInt(), u.ty.toInt())) u.rozkaz = 0 } else u.rozkaz = 0 } else ruch(u)
            }
            2, 6 -> zbierz(u, 0)
            3 -> buduj(u)
            4 -> atakuj(u)
        }
        if (u.rozkaz in intArrayOf(2, 3, 4, 6)) ruch(u)
        else if (u.rozkaz == 0 && u.sciezka.isNotEmpty()) ruch(u)
    }

    private fun krokBud(b: OBud) {
        if (!b.zyje) return
        if (!b.gotowy) return
        if (b.cdAtak > 0f) b.cdAtak -= Osada.DT
        if (b.kolejka.isNotEmpty()) {
            val typ = b.kolejka[0]; val t = Osada.JEDN[typ]!!
            b.cd += Osada.DT
            if (b.cd >= t.czas) {
                b.cd = 0f; b.kolejka.removeAt(0)
                // pojawia sie obok budynku
                var ok = false
                val woda = typ == "lodz"
                // najpierw z przodu budynku (dolna krawedz na ekranie: wieksze x+y), zeby jednostka nie chowala sie za nim
                loop@ for (r in 1..4) for (front in booleanArrayOf(true, false)) for (a in b.x - r until b.x + b.w + r) for (c in b.y - r until b.y + b.h + r) {
                    if (a in b.x until b.x + b.w && c in b.y until b.y + b.h) continue
                    val przod = a >= b.x + b.w || c >= b.y + b.h
                    if (przod != front) continue
                    if (wolne(a, c, woda)) { dodajJedn(typ, b.dr, a + 0.5f, c + 0.5f); ok = true; break@loop }
                }
                if (!ok) dodajJedn(typ, b.dr, b.x - 0.5f, b.y - 0.5f)
                if (b.dr == 0) komunikaty.add(t.nazwa + " gotowy.")
            }
        }
        if (b.typ == "wieza" && b.cdAtak <= 0f) {
            var naj: OJedn? = null; var nd = 7f * 7f
            val cx = b.x + b.w / 2f; val cy = b.y + b.h / 2f
            for (w in jedn.values) { if (w.dr == b.dr || !w.zyje) continue; val d = (w.x - cx) * (w.x - cx) + (w.y - cy) * (w.y - cy); if (d < nd) { nd = d; naj = w } }
            if (naj != null) {
                b.cdAtak = 1.5f
                naj.hp -= Math.max(1f, 6f - st(naj.dr, naj.typ, "obrona"))
                strzaly.add(floatArrayOf(cx, cy, naj.x, naj.y, n.toFloat()))
                if (naj.hp <= 0f) naj.zyje = false
            }
        }
    }

    // ------------------------------------------------------------ komputer (AI)
    fun znajdzMiejsce(typ: String, cx: Int, cy: Int, margines: Int = 1): Pair<Int, Int>? {
        for (r in 3..16) for (dy in -r..r) for (dx in -r..r) {
            if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue
            val a = cx + dx; val b = cy + dy
            if (moze(typ, a, b, margines)) return Pair(a, b)
        }
        return null
    }

    private fun ai() {
        if (!aiOn) return
        val p = pp
        val d = 1
        val ratusz = bud.values.firstOrNull { it.dr == d && it.typ == "ratusz" } ?: bud.values.firstOrNull { it.dr == d } ?: return
        val rx = ratusz.x + 1; val ry = ratusz.y + 1
        val wies = jedn.values.filter { it.dr == d && it.typ == "wiesniak" }
        val wojsko = jedn.values.filter { it.dr == d && it.typ != "wiesniak" }
        val mojeBud = bud.values.filter { it.dr == d }
        val gotowe = mojeBud.filter { it.gotowy }
        val ludn = ludnosc(d); val lim = limit(d)
        // szkolenie wiesniakow
        val rat = gotowe.firstOrNull { it.typ == "ratusz" }
        if (rat != null && wies.size + rat.kolejka.size < p.wies && ludn < lim && rat.kolejka.size < 2) szkol(d, rat.id, "wiesniak")
        // budowa
        pauzaBudowy = Math.max(0, pauzaBudowy - 1)
        val wBudowie = mojeBud.filter { !it.gotowy }
        if (pauzaBudowy == 0 && wBudowie.size < 2) {
            val domy = mojeBud.count { it.typ == "dom" }
            val farmy = mojeBud.count { it.typ == "farma" }
            val koszary = mojeBud.count { it.typ == "koszary" }
            val wiezy = mojeBud.count { it.typ == "wieza" }
            var cel: String? = null
            if (ludn >= lim - 2 && lim < 80 && wBudowie.none { it.typ == "dom" }) cel = "dom"
            else if (wies.size >= 6 && farmy < p.farmy) cel = "farma"
            else if (wies.size >= p.koszaryWies && koszary < p.koszary) cel = "koszary"
            else if (koszary >= 1 && wiezy < p.wieze) cel = "wieza"
            if (cel != null && stac(d, Osada.BUD[cel]!!.koszt)) {
                val m = znajdzMiejsce(cel, rx, ry)
                if (m != null) {
                    val wolni = wies.filter { it.rozkaz == 0 || it.rozkaz == 2 }.sortedBy { Math.hypot((it.x - m.first).toDouble(), (it.y - m.second).toDouble()) }.take(2)
                    if (wolni.isNotEmpty()) { postaw(d, cel, m.first, m.second, wolni.map { it.id }); pauzaBudowy = 5 }
                }
            }
        }
        // praca wiesniakow wg udzialow
        val maKoszary = mojeBud.any { it.typ == "koszary" }
        val udzial = mapOf("jedzenie" to 0.35f, "drewno" to 0.35f, "kamien" to (if (maKoszary) 0.15f else 0f), "zloto" to (if (maKoszary) 0.15f else 0f))
        val suma = udzial.values.sum()
        val licz = HashMap<String, Int>(); for (z in Osada.ZAS) licz[z] = 0
        for (w in wies) { if (w.rozkaz == 2) licz[w.typZ] = (licz[w.typZ] ?: 0) + 1 else if (w.rozkaz == 6) licz["jedzenie"] = (licz["jedzenie"] ?: 0) + 1 }
        for (w in wies.filter { it.rozkaz == 0 }) {
            var typ = "drewno"; var naj = -1e9f
            for (z in Osada.ZAS) { val ud = (udzial[z] ?: 0f) / suma; if (ud <= 0f) continue; val deficyt = ud * wies.size - (licz[z] ?: 0); if (deficyt > naj) { naj = deficyt; typ = z } }
            if (typ == "jedzenie") {
                val farma = gotowe.firstOrNull { it.typ == "farma" && robotnicyFarmy(it.id) < 2 }
                if (farma != null) { rozkazFarma(listOf(w.id), farma.id); licz["jedzenie"] = (licz["jedzenie"] ?: 0) + 1; continue }
            }
            val z = najblizszyZasob(typ, rx.toFloat(), ry.toFloat(), 40f) ?: najblizszyZasob("drewno", rx.toFloat(), ry.toFloat(), 60f)
            if (z != null) { rozkazZbieraj(listOf(w.id), z.id); licz[z.typ] = (licz[z.typ] ?: 0) + 1 }
        }
        // epoki i badania komputera
        if (czas >= p.pierwszaFala) {
            val e = era[1]
            if (e < 3 && !badania[1].containsKey("ratusz") && czas >= (Epoki.AI_AWANS[poziom]!![e]).toFloat()) awansuj(1, true)
            if (czas >= badAi) for (uid in Epoki.KOLEJNOSC_AI) { if (badania[1].containsKey(Epoki.ULEP[uid]!!.budynek)) continue; if (zbadaj(1, uid, true) == null) { badAi = czas + Epoki.AI_PRZERWA[poziom]!!; break } }
        }
        // wojsko
        val dozw = Osada.WOJSKO.filter { (Epoki.JEDN_EPOKA[it] ?: 0) <= era[1] }
        val kosz = gotowe.filter { it.typ == "koszary" }
        for (k in kosz) {
            if (k.kolejka.size >= 2 || ludnosc(d) >= limit(d)) continue
            val typ = dozw[cyklWojska % dozw.size]
            if (stac(d, Osada.JEDN[typ]!!.koszt)) { if (szkol(d, k.id, typ) == null) cyklWojska++ }
            else if (!stac(d, Osada.JEDN["wloczink"]!!.koszt)) {}
        }
        // obrona
        val zagrozenie = jedn.values.firstOrNull { it.dr == 0 && mojeBud.any { b -> Osada.odlProst(it.x, it.y, b.x, b.y, b.w, b.h) < 12f } }
        if (zagrozenie != null) {
            obronaDo = n + 150
            for (u in wojsko) if (u.rozkaz == 0 || u.rozkaz == 1) { u.rozkaz = 4; u.cel = zagrozenie.id; u.celBud = false; u.tx = 0f; u.sciezka.clear() }
        }
        // fale ataku
        if (n > obronaDo && czas >= Math.max(nastFala, p.ochrona.toFloat()) && fale >= 0) {
            val rozmiar = p.fala0 + p.falaPlus * fale
            val gotowi = wojsko.filter { it.rozkaz == 0 }
            if (gotowi.size >= rozmiar) {
                val cel = bud.values.filter { it.dr == 0 && odk[1][i(it.x, it.y)] }.minByOrNull { Math.hypot((it.x - rx).toDouble(), (it.y - ry).toDouble()) }
                val gx = (cel?.x ?: 6) + 1f; val gy = (cel?.y ?: 6) + 1f
                for (u in wojsko) { u.tx = gx; u.ty = gy; u.rozkaz = 5; u.sciezka.clear(); idzDo(u, gx.toInt(), gy.toInt()) }
                fale++; nastFala = czas + p.okres
                komunikaty.add("Komputer wysyła atak!")
            }
        }
    }
}

// ---------------------------------------------------------------- zapis / wczytanie
fun OSwiat.doJson(): String {
    val o = org.json.JSONObject()
    o.put("v", 1); o.put("seed", seed); o.put("poziom", poziom); o.put("n", n); o.put("nastId", nastId)
    o.put("fale", fale); o.put("nastFala", nastFala.toDouble()); o.put("obronaDo", obronaDo); o.put("cykl", cyklWojska); o.put("badAi", badAi.toDouble())
    o.put("koniec", koniec ?: "")
    o.put("misja", misja ?: ""); o.put("celeOk", celeOk.joinToString("") { if (it) "1" else "0" }); o.put("aiOn", aiOn); o.put("spokojny", spokojny); o.put("maxEra", maxEra); o.put("czasMax", czasMax)
    val np = nadp
    if (np != null) o.put("nadp", org.json.JSONArray(listOf(np.wies, np.koszaryWies, np.koszary, np.farmy, np.wieze, np.pierwszaFala, np.okres, np.fala0, np.falaPlus, np.premia.toDouble())))
    val ka = org.json.JSONArray(); for (d in 0..1) { val r = org.json.JSONArray(); for (v in kasa[d]) r.put(v.toDouble()); ka.put(r) }; o.put("kasa", ka)
    o.put("era", org.json.JSONArray(era.toList()))
    val zb = org.json.JSONArray(); for (d in 0..1) zb.put(org.json.JSONArray(zbadane[d].toList())); o.put("zbadane", zb)
    val ba = org.json.JSONArray()
    for (d in 0..1) for ((slot, b) in badania[d]) ba.put(org.json.JSONArray().put(d).put(slot).put(b.uid).put(b.ile.toDouble()).put(b.caly.toDouble()))
    o.put("badania", ba)
    val od = org.json.JSONArray()
    for (d in 0..1) { val sb = StringBuilder(); for (v in odk[d]) sb.append(if (v) '1' else '0'); od.put(sb.toString()) }
    o.put("odk", od)
    val z = org.json.JSONArray()
    for (a in zasoby.values) z.put(org.json.JSONArray().put(a.id).put(a.typ).put(a.x).put(a.y).put(a.ile.toDouble()))
    o.put("zasoby", z)
    o.put("pnie", org.json.JSONArray(pnie.toList()))
    val j = org.json.JSONArray()
    for (u in jedn.values) j.put(org.json.JSONArray().put(u.id).put(u.typ).put(u.dr).put(u.x.toDouble()).put(u.y.toDouble()).put(u.hp.toDouble()).put(u.rozkaz).put(u.cel)
        .put(u.celBud).put(u.tx.toDouble()).put(u.ty.toDouble()).put(u.faza).put(u.nosi).put(u.ile.toDouble()).put(u.typZ))
    o.put("jedn", j)
    val b = org.json.JSONArray()
    for (x in bud.values) b.put(org.json.JSONArray().put(x.id).put(x.typ).put(x.dr).put(x.x).put(x.y).put(x.gotowy).put(x.postep.toDouble()).put(x.hp.toDouble()).put(x.hpmax.toDouble())
        .put(org.json.JSONArray(x.kolejka.toList())).put(x.cd.toDouble()))
    o.put("bud", b)
    return o.toString()
}

fun osadaZJson(txt: String): OSwiat? = try {
    val o = org.json.JSONObject(txt)
    val s = OSwiat(o.getLong("seed"), o.getString("poziom"))
    s.jedn.clear(); s.bud.clear(); s.zasoby.clear()
    java.util.Arrays.fill(s.budId, 0); java.util.Arrays.fill(s.zasId, 0)
    s.n = o.getInt("n"); s.nastId = o.getInt("nastId"); s.fale = o.getInt("fale"); s.nastFala = o.getDouble("nastFala").toFloat()
    s.obronaDo = o.getInt("obronaDo"); s.cyklWojska = o.getInt("cykl"); s.badAi = o.getDouble("badAi").toFloat()
    val k = o.optString("koniec", ""); s.koniec = if (k.isEmpty()) null else k
    val mm = o.optString("misja", ""); s.misja = if (mm.isEmpty()) null else mm
    val ce = o.optString("celeOk", ""); s.celeOk = BooleanArray(ce.length) { ce[it] == '1' }
    s.aiOn = o.optBoolean("aiOn", true); s.spokojny = o.optBoolean("spokojny", false); s.ostEraUstaw(); s.maxEra = o.optInt("maxEra", 3); s.czasMax = o.optInt("czasMax", 0)
    val na = o.optJSONArray("nadp")
    if (na != null) { val b = Osada.POZIOMY[s.poziom]!!; s.nadp = Osada.Poziom(b.nazwa, na.getInt(0), na.getInt(1), na.getInt(2), na.getInt(3), na.getInt(4), na.getInt(5), na.getInt(6), na.getInt(7), na.getInt(8), na.getDouble(9).toFloat(), 0) }
    val ka = o.getJSONArray("kasa"); for (d in 0..1) for (i in 0..3) s.kasa[d][i] = ka.getJSONArray(d).getDouble(i).toFloat()
    val er = o.getJSONArray("era"); for (d in 0..1) s.era[d] = er.getInt(d)
    val zb = o.getJSONArray("zbadane"); for (d in 0..1) { s.zbadane[d].clear(); val a = zb.getJSONArray(d); for (i in 0 until a.length()) s.zbadane[d].add(a.getString(i)); s.przelicz(d) }
    val ba = o.getJSONArray("badania"); for (i in 0 until ba.length()) { val r = ba.getJSONArray(i); s.badania[r.getInt(0)][r.getString(1)] = OBad(r.getString(2), r.getDouble(3).toFloat(), r.getDouble(4).toFloat()) }
    val od = o.getJSONArray("odk"); for (d in 0..1) { val t = od.getString(d); for (i in t.indices) s.odk[d][i] = t[i] == '1' }
    val z = o.getJSONArray("zasoby")
    for (i in 0 until z.length()) { val r = z.getJSONArray(i); val a = OZas(r.getInt(0), r.getString(1), r.getInt(2), r.getInt(3), r.getDouble(4).toFloat()); s.zasoby[a.id] = a; s.zasId[s.i(a.x, a.y)] = a.id }
    o.optJSONArray("pnie")?.let { pa -> for (i in 0 until pa.length()) s.pnie.add(pa.getInt(i)) }
    val j = o.getJSONArray("jedn")
    for (i in 0 until j.length()) {
        val r = j.getJSONArray(i); val u = OJedn(r.getInt(0), r.getString(1), r.getInt(2), r.getDouble(3).toFloat(), r.getDouble(4).toFloat())
        u.hp = r.getDouble(5).toFloat(); u.rozkaz = r.getInt(6); u.cel = r.getInt(7); u.celBud = r.getBoolean(8); u.tx = r.getDouble(9).toFloat(); u.ty = r.getDouble(10).toFloat()
        u.faza = r.getInt(11); u.nosi = r.getString(12); u.ile = r.getDouble(13).toFloat(); u.typZ = r.getString(14); s.jedn[u.id] = u
    }
    val b = o.getJSONArray("bud")
    for (i in 0 until b.length()) {
        val r = b.getJSONArray(i); val x = OBud(r.getInt(0), r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getBoolean(5))
        x.postep = r.getDouble(6).toFloat(); x.hp = r.getDouble(7).toFloat(); x.hpmax = r.getDouble(8).toFloat()
        val q = r.getJSONArray(9); for (m in 0 until q.length()) x.kolejka.add(q.getString(m)); x.cd = r.getDouble(10).toFloat()
        s.bud[x.id] = x
        for (a in x.x until x.x + x.w) for (c in x.y until x.y + x.h) s.budId[s.i(a, c)] = x.id
    }
    s
} catch (e: Exception) { null }


/** Tryb spokojny: bez komputera, wygrana po osiagnieciu kolejnych etapow rozwoju (epoki do zelaznej). */
fun osadaSpokojna(seed: Long): OSwiat {
    val s = OSwiat(seed, "latwy")
    s.spokojny = true; s.aiOn = false
    s.jedn.values.filter { it.dr == 1 }.forEach { s.jedn.remove(it.id) }
    for (b in s.bud.values.filter { it.dr == 1 }) { s.bud.remove(b.id); for (a in b.x until b.x + b.w) for (c in b.y until b.y + b.h) if (s.budId[s.i(a, c)] == b.id) s.budId[s.i(a, c)] = 0 }
    s.ostEraUstaw()
    return s
}
