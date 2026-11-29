package pl.artsoft.jimi

/**
 * Warcaby polskie 10x10 - sama logika (port z CM5-Jimi: gra_warcaby.py). © Artur Knez
 * Plansza: 100 liczb, pole (wiersz r, kolumna k) = r*10+k, wiersz 0 u gory (czarne), 9 na dole (biale).
 * 0 puste, 1 bialy pion, 2 biala damka, -1 czarny pion, -2 czarna damka. Gra na polach (r+k) nieparzystych.
 */
class WRuch(val sciezka: IntArray, val zbite: IntArray) {
    override fun equals(other: Any?) = other is WRuch && sciezka.contentEquals(other.sciezka) && zbite.contentEquals(other.zbite)
    override fun hashCode() = sciezka.contentHashCode() * 31 + zbite.contentHashCode()
}

object Warcaby {
    const val BIALY = 1
    const val CZARNY = -1
    const val LIMIT_BEZ_BICIA = 50
    const val POWTORZEN = 3
    val POZIOMY = mapOf("łatwy" to Pair(2, 400L), "średni" to Pair(6, 1200L), "trudny" to Pair(12, 4000L))
    private val DIRS = arrayOf(intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1))

    private val PROM: Array<Array<IntArray>> = Array(100) { i ->
        val r = i / 10; val k = i % 10
        Array(4) { d ->
            val l = ArrayList<Int>()
            var rr = r + DIRS[d][0]; var kk = k + DIRS[d][1]
            while (rr in 0..9 && kk in 0..9) { l.add(rr * 10 + kk); rr += DIRS[d][0]; kk += DIRS[d][1] }
            l.toIntArray()
        }
    }
    val CIEMNE: IntArray = (0 until 100).filter { (it / 10 + it % 10) % 2 == 1 }.toIntArray()
    private fun dirPiona(g: Int) = if (g == BIALY) intArrayOf(0, 1) else intArrayOf(2, 3)
    private fun ostatnia(g: Int) = if (g == BIALY) 0 else 9

    fun start(): IntArray {
        val pl = IntArray(100)
        for (i in CIEMNE) { if (i / 10 <= 3) pl[i] = -1 else if (i / 10 >= 6) pl[i] = 1 }
        return pl
    }

    fun nazwaPola(i: Int): String = "abcdefghij"[i % 10].toString() + (10 - i / 10)

    private fun ruchyCiche(pl: IntArray, g: Int): MutableList<WRuch> {
        val w = ArrayList<WRuch>()
        for (i in CIEMNE) {
            val p = pl[i]
            if (p * g <= 0) continue
            if (Math.abs(p) == 2) {
                for (luk in PROM[i]) for (t in luk) { if (pl[t] != 0) break; w.add(WRuch(intArrayOf(i, t), IntArray(0))) }
            } else {
                for (d in dirPiona(g)) { val luk = PROM[i][d]; if (luk.isNotEmpty() && pl[luk[0]] == 0) w.add(WRuch(intArrayOf(i, luk[0]), IntArray(0))) }
            }
        }
        return w
    }

    private fun biciaZ(pl: IntArray, start: Int, g: Int, wyniki: MutableList<WRuch>) {
        val krol = Math.abs(pl[start]) == 2
        val orig = pl[start]
        pl[start] = 0
        fun szukaj(poz: Int, zbite: List<Int>, sciezka: List<Int>): Boolean {
            var znaleziono = false
            for (luk in PROM[poz]) {
                val n = luk.size
                var j = 0
                if (krol) while (j < n && pl[luk[j]] == 0) j++
                if (j >= n - 1) continue
                val cel = luk[j]
                if (pl[cel] * g >= 0 || zbite.contains(cel)) continue
                val lad = ArrayList<Int>()
                var m = j + 1
                while (m < n && pl[luk[m]] == 0) { lad.add(luk[m]); m++; if (!krol) break }
                for (l in lad) {
                    znaleziono = true
                    if (!szukaj(l, zbite + cel, sciezka + l)) wyniki.add(WRuch((sciezka + l).toIntArray(), (zbite + cel).toIntArray()))
                }
            }
            return znaleziono
        }
        szukaj(start, emptyList(), listOf(start))
        pl[start] = orig
    }

    fun legalne(pl: IntArray, g: Int): List<WRuch> {
        val bicia = ArrayList<WRuch>()
        for (i in CIEMNE) if (pl[i] * g > 0) biciaZ(pl, i, g, bicia)
        if (bicia.isNotEmpty()) {
            val maks = bicia.maxOf { it.zbite.size }
            return bicia.filter { it.zbite.size == maks }
        }
        return ruchyCiche(pl, g)
    }

    fun wykonaj(pl: IntArray, r: WRuch): IntArray {
        val n = pl.copyOf()
        var p = n[r.sciezka[0]]
        n[r.sciezka[0]] = 0
        for (z in r.zbite) n[z] = 0
        val meta = r.sciezka.last()
        if (Math.abs(p) == 1 && meta / 10 == ostatnia(if (p > 0) 1 else -1)) p = if (p > 0) 2 else -2
        n[meta] = p
        return n
    }

    private const val INF = 1_000_000

    fun ocena(pl: IntArray, g: Int): Int {
        var s = 0
        for (i in CIEMNE) {
            val p = pl[i]
            if (p == 0) continue
            val r = i / 10; val k = i % 10
            val w: Int
            if (Math.abs(p) == 2) w = 320 + (if (k in 2..7 && r in 2..7) 6 else 0)
            else {
                val postep = if (p > 0) 9 - r else r
                var x = 100 + postep * 4 + (if (k in 2..7) 3 else 0)
                if (postep == 0) x += 5
                w = x
            }
            s += if (p > 0) w else -w
        }
        return s * g
    }

    private class Przerwano : Exception()

    private class Szukacz(limitMs: Long, val przerwij: () -> Boolean) {
        val koniec = System.currentTimeMillis() + limitMs
        var wezly = 0
        fun sprawdz() {
            wezly++
            if (wezly and 255 == 0 && (System.currentTimeMillis() > koniec || przerwij())) throw Przerwano()
        }
        fun negamax(pl: IntArray, g: Int, gl: Int, alfa0: Int, beta: Int, ply: Int): Int {
            sprawdz()
            val ruchy = legalne(pl, g)
            if (ruchy.isEmpty()) return -INF + ply
            if (gl <= 0 && (ruchy[0].zbite.isEmpty() || ply > 24)) return ocena(pl, g)
            var alfa = alfa0
            for (m in ruchy.sortedByDescending { it.zbite.size }) {
                val w = -negamax(wykonaj(pl, m), -g, gl - 1, -beta, -alfa, ply + 1)
                if (w > alfa) { alfa = w; if (alfa >= beta) break }
            }
            return alfa
        }
    }

    /** Najlepszy ruch komputera (null = brak ruchow). Wolac z watku tla. */
    fun najlepszy(pl: IntArray, g: Int, poziom: String, przerwij: () -> Boolean = { false }): WRuch? {
        val (maxG, limit) = POZIOMY[poziom] ?: POZIOMY["średni"]!!
        val ruchy = legalne(pl, g)
        if (ruchy.isEmpty()) return null
        if (ruchy.size == 1) return ruchy[0]
        if (poziom == "łatwy" && Math.random() < 0.3) return ruchy.random()
        val sz = Szukacz(limit, przerwij)
        var najl = ruchy[0]
        val posort = ruchy.sortedByDescending { it.zbite.size }
        for (gl in 1..maxG) {
            try {
                var n2: WRuch? = null; var wart = -INF; var alfa = -INF
                val kolej = ArrayList<WRuch>(posort)
                kolej.remove(najl); kolej.add(0, najl)
                for (m in kolej) {
                    val w = -sz.negamax(wykonaj(pl, m), -g, gl - 1, -INF, -alfa, 1)
                    if (w > wart) { n2 = m; wart = w; alfa = Math.max(alfa, w) }
                }
                if (n2 != null) najl = n2
                if (Math.abs(wart) > INF - 100) break
            } catch (e: Przerwano) { break }
        }
        return najl
    }
}

/** Stan partii: plansza, tura, remisy, cofanie. */
class WGra {
    var plansza = Warcaby.start()
    var tura = Warcaby.BIALY
    var bezBicia = 0
    var pozycje = HashMap<String, Int>()
    private class Mig(val pl: IntArray, val tura: Int, val bez: Int, val poz: HashMap<String, Int>, val dl: Int)
    private val hist = ArrayList<Mig>()
    val ruchy = ArrayList<String>()
    var wynik: String? = null      // null | "biale" | "czarne" | "remis"
    var powod = ""
    var ostatni: WRuch? = null

    init { zapiszPoz() }

    private fun klucz() = plansza.joinToString(",") + (if (tura == 1) "B" else "C")
    private fun zapiszPoz(): Int { val k = klucz(); val n = (pozycje[k] ?: 0) + 1; pozycje[k] = n; return n }

    fun legalne(): List<WRuch> = if (wynik != null) emptyList() else Warcaby.legalne(plansza, tura)

    fun zagraj(r: WRuch) {
        hist.add(Mig(plansza.copyOf(), tura, bezBicia, HashMap(pozycje), ruchy.size))
        val pion = Math.abs(plansza[r.sciezka[0]]) == 1
        ruchy.add(r.sciezka.joinToString(if (r.zbite.isNotEmpty()) "x" else "-") { Warcaby.nazwaPola(it) })
        plansza = Warcaby.wykonaj(plansza, r)
        bezBicia = if (r.zbite.isNotEmpty() || pion) 0 else bezBicia + 1
        tura = -tura
        ostatni = r
        val powt = zapiszPoz()
        if (Warcaby.legalne(plansza, tura).isEmpty()) {
            wynik = if (tura == 1) "czarne" else "biale"
            powod = (if (tura == 1) "Białe" else "Czarne") + " nie mają ruchu."
        } else if (powt >= Warcaby.POWTORZEN) { wynik = "remis"; powod = "Remis: trzykrotne powtórzenie pozycji." }
        else if (bezBicia >= Warcaby.LIMIT_BEZ_BICIA) { wynik = "remis"; powod = "Remis: 25 posunięć samymi damkami bez bicia." }
    }

    fun cofnij(ile: Int): Int {
        var n = 0
        while (n < ile && hist.isNotEmpty()) {
            val m = hist.removeAt(hist.size - 1)
            plansza = m.pl; tura = m.tura; bezBicia = m.bez; pozycje = m.poz
            while (ruchy.size > m.dl) ruchy.removeAt(ruchy.size - 1)
            wynik = null; powod = ""; ostatni = null
            n++
        }
        return n
    }
}
