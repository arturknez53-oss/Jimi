package pl.artsoft.jimi

/**
 * Szachy - logika i wlasny silnik (port z CM5-Jimi: gra_szachy.py). © Artur Knez
 * Plansza: 64 pola, 0 = a8, 63 = h1. Bierki: 1 pion, 2 skoczek, 3 goniec, 4 wieza, 5 hetman, 6 krol; biale dodatnie, czarne ujemne.
 * Ruch (Int) = z | na<<6 | promocja<<12.
 */
object Sz {
    const val BIALE = 1
    const val CZARNE = -1
    const val P = 1; const val N = 2; const val B = 3; const val R = 4; const val Q = 5; const val K = 6
    const val WK = 1; const val WQ = 2; const val BK = 4; const val BQ = 8
    const val MAT = 100000
    val POZIOMY = mapOf("łatwy" to Pair(1, 800L), "średni" to Pair(5, 1500L), "trudny" to Pair(12, 4000L))
    val WARTOSC = intArrayOf(0, 100, 320, 330, 500, 900, 0)
    val LITERY = arrayOf("", "", "N", "B", "R", "Q", "K")

    fun mk(z: Int, na: Int, pr: Int = 0) = z or (na shl 6) or (pr shl 12)
    fun mz(m: Int) = m and 63
    fun mn(m: Int) = (m shr 6) and 63
    fun mp(m: Int) = m shr 12
    fun nazwa(i: Int) = "abcdefgh"[i % 8].toString() + (8 - i / 8)

    val KN: Array<IntArray>
    val KG: Array<IntArray>
    val RB: Array<Array<IntArray>>
    val RR: Array<Array<IntArray>>
    val PATW: Array<IntArray>
    val PATB: Array<IntArray>
    fun pat(kol: Int) = if (kol == 1) PATW else PATB
    val MASKA = IntArray(64).also { it[60] = WK or WQ; it[63] = WK; it[56] = WQ; it[4] = BK or BQ; it[7] = BK; it[0] = BQ }

    init {
        val kn = ArrayList<IntArray>(); val kg = ArrayList<IntArray>()
        val rb = ArrayList<Array<IntArray>>(); val rr = ArrayList<Array<IntArray>>()
        val pw = ArrayList<IntArray>(); val pb = ArrayList<IntArray>()
        for (i in 0 until 64) {
            val r = i / 8; val c = i % 8
            val l = ArrayList<Int>()
            for ((dr, dc) in listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1))
                if (r + dr in 0..7 && c + dc in 0..7) l.add((r + dr) * 8 + c + dc)
            kn.add(l.toIntArray())
            val g = ArrayList<Int>()
            for (dr in -1..1) for (dc in -1..1) if ((dr != 0 || dc != 0) && r + dr in 0..7 && c + dc in 0..7) g.add((r + dr) * 8 + c + dc)
            kg.add(g.toIntArray())
            fun prom(kier: List<Pair<Int, Int>>): Array<IntArray> {
                val w = ArrayList<IntArray>()
                for ((dr, dc) in kier) {
                    val luk = ArrayList<Int>()
                    var rr_ = r + dr; var cc = c + dc
                    while (rr_ in 0..7 && cc in 0..7) { luk.add(rr_ * 8 + cc); rr_ += dr; cc += dc }
                    if (luk.isNotEmpty()) w.add(luk.toIntArray())
                }
                return w.toTypedArray()
            }
            rb.add(prom(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)))
            rr.add(prom(listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)))
            pw.add(listOf(-1, 1).filter { r - 1 in 0..7 && c + it in 0..7 }.map { (r - 1) * 8 + c + it }.toIntArray())
            pb.add(listOf(-1, 1).filter { r + 1 in 0..7 && c + it in 0..7 }.map { (r + 1) * 8 + c + it }.toIntArray())
        }
        KN = kn.toTypedArray(); KG = kg.toTypedArray(); RB = rb.toTypedArray(); RR = rr.toTypedArray()
        PATW = pw.toTypedArray(); PATB = pb.toTypedArray()
    }

    class Poz(val pl: IntArray, val tura: Int, val rosz: Int, val ep: Int, val pol: Int, val nr: Int, val kb: Int, val kc: Int) {
        fun kr(k: Int) = if (k == 1) kb else kc
        fun klucz(): Long {
            var e = -1
            if (ep >= 0) for (s in pat(-tura)[ep]) if (pl[s] == tura * P) { e = ep; break }
            var h = -3750763034362895579L
            for (p in pl) h = (h xor (p + 7).toLong()) * 1099511628211L
            h = (h xor (tura + 3).toLong()) * 1099511628211L
            h = (h xor (rosz + 11).toLong()) * 1099511628211L
            h = (h xor (e + 5).toLong()) * 1099511628211L
            return h
        }
    }

    fun start(): Poz {
        val rzad = "rnbqkbnr"
        val pl = IntArray(64)
        val ro = intArrayOf(R, N, B, Q, K, B, N, R)
        for (c in 0 until 8) { pl[c] = -ro[c]; pl[8 + c] = -P; pl[48 + c] = P; pl[56 + c] = ro[c] }
        return Poz(pl, BIALE, WK or WQ or BK or BQ, -1, 0, 1, 60, 4)
    }

    fun atakowane(pl: IntArray, pole: Int, kolor: Int): Boolean {
        for (s in pat(-kolor)[pole]) if (pl[s] == kolor * P) return true
        val n = kolor * N
        for (s in KN[pole]) if (pl[s] == n) return true
        val k = kolor * K
        for (s in KG[pole]) if (pl[s] == k) return true
        val g = kolor * B; val h = kolor * Q; val w = kolor * R
        for (luk in RB[pole]) for (s in luk) { val p = pl[s]; if (p != 0) { if (p == g || p == h) return true; break } }
        for (luk in RR[pole]) for (s in luk) { val p = pl[s]; if (p != 0) { if (p == w || p == h) return true; break } }
        return false
    }

    fun wSzachu(poz: Poz, kolor: Int = poz.tura) = atakowane(poz.pl, poz.kr(kolor), -kolor)

    class IL { var a = IntArray(64); var n = 0
        fun add(x: Int) { if (n == a.size) a = a.copyOf(n * 2); a[n++] = x }
        fun toList(): List<Int> = a.take(n) }

    fun pseudo(poz: Poz, tylkoBicia: Boolean = false): IL {
        val pl = poz.pl; val t = poz.tura; val w = IL()
        for (z in 0 until 64) {
            val p = pl[z]
            if (p * t <= 0) continue
            val a = Math.abs(p)
            if (a == P) {
                val wiersz = z / 8
                val przed = if (t == BIALE) 1 else 6
                val krok = if (t == BIALE) -8 else 8
                val na = z + krok
                if (!tylkoBicia || wiersz == przed) {
                    if (na in 0..63 && pl[na] == 0) {
                        if (wiersz == przed) { for (pr in intArrayOf(Q, R, B, N)) w.add(mk(z, na, pr)) }
                        else if (!tylkoBicia) {
                            w.add(mk(z, na))
                            if (wiersz == (if (t == BIALE) 6 else 1) && pl[na + krok] == 0) w.add(mk(z, na + krok))
                        }
                    }
                }
                for (s in pat(t)[z]) {
                    if (pl[s] * t < 0) {
                        if (wiersz == przed) { for (pr in intArrayOf(Q, R, B, N)) w.add(mk(z, s, pr)) } else w.add(mk(z, s))
                    } else if (s == poz.ep && pl[s] == 0) w.add(mk(z, s))
                }
            } else if (a == N) {
                for (s in KN[z]) if (pl[s] * t <= 0 && (!tylkoBicia || pl[s] != 0)) w.add(mk(z, s))
            } else if (a == K) {
                for (s in KG[z]) if (pl[s] * t <= 0 && (!tylkoBicia || pl[s] != 0)) w.add(mk(z, s))
                if (!tylkoBicia) {
                    if (t == BIALE && z == 60) {
                        if (poz.rosz and WK != 0 && pl[61] == 0 && pl[62] == 0 && pl[63] == R && !(atakowane(pl, 60, -t) || atakowane(pl, 61, -t) || atakowane(pl, 62, -t))) w.add(mk(60, 62))
                        if (poz.rosz and WQ != 0 && pl[59] == 0 && pl[58] == 0 && pl[57] == 0 && pl[56] == R && !(atakowane(pl, 60, -t) || atakowane(pl, 59, -t) || atakowane(pl, 58, -t))) w.add(mk(60, 58))
                    } else if (t == CZARNE && z == 4) {
                        if (poz.rosz and BK != 0 && pl[5] == 0 && pl[6] == 0 && pl[7] == -R && !(atakowane(pl, 4, -t) || atakowane(pl, 5, -t) || atakowane(pl, 6, -t))) w.add(mk(4, 6))
                        if (poz.rosz and BQ != 0 && pl[3] == 0 && pl[2] == 0 && pl[1] == 0 && pl[0] == -R && !(atakowane(pl, 4, -t) || atakowane(pl, 3, -t) || atakowane(pl, 2, -t))) w.add(mk(4, 2))
                    }
                }
            } else {
                if (a == B || a == Q) for (luk in RB[z]) promien(pl, luk, z, t, tylkoBicia, w)
                if (a == R || a == Q) for (luk in RR[z]) promien(pl, luk, z, t, tylkoBicia, w)
            }
        }
        return w
    }

    private fun promien(pl: IntArray, luk: IntArray, z: Int, t: Int, tylkoBicia: Boolean, w: IL) {
        for (s in luk) {
            val q = pl[s]
            if (q == 0) { if (!tylkoBicia) w.add(mk(z, s)); continue }
            if (q * t < 0) w.add(mk(z, s))
            break
        }
    }

    fun wykonaj(poz: Poz, m: Int): Poz {
        val z = mz(m); val na = mn(m); val pr = mp(m)
        val pl = poz.pl.copyOf()
        var p = pl[z]
        val t = if (p > 0) BIALE else CZARNE
        val a = Math.abs(p)
        val zbita = pl[na]
        pl[z] = 0
        var ep = -1
        if (a == P) {
            if (na == poz.ep && zbita == 0 && z % 8 != na % 8) pl[na + (if (t == BIALE) 8 else -8)] = 0
            else if (Math.abs(na - z) == 16) ep = (z + na) / 2
            if (pr != 0) p = t * pr
        } else if (a == K && Math.abs(na - z) == 2) {
            if (na > z) { pl[na - 1] = pl[na + 1]; pl[na + 1] = 0 } else { pl[na + 1] = pl[na - 2]; pl[na - 2] = 0 }
        }
        pl[na] = p
        val rosz = poz.rosz and (MASKA[z] or MASKA[na]).inv()
        val pol = if (a == P || zbita != 0) 0 else poz.pol + 1
        var kb = poz.kb; var kc = poz.kc
        if (a == K) { if (t == BIALE) kb = na else kc = na }
        return Poz(pl, -t, rosz, ep, pol, poz.nr + (if (t == CZARNE) 1 else 0), kb, kc)
    }

    fun legalne(poz: Poz, tylkoBicia: Boolean = false): List<Int> {
        val t = poz.tura
        val w = ArrayList<Int>()
        val ps = pseudo(poz, tylkoBicia)
        for (i in 0 until ps.n) { val m = ps.a[i]; val n = wykonaj(poz, m); if (!atakowane(n.pl, n.kr(t), -t)) w.add(m) }
        return w
    }

    fun zaMaloMaterialu(poz: Poz): Boolean {
        val reszta = ArrayList<Pair<Int, Int>>()
        for (i in 0 until 64) { val p = poz.pl[i]; if (p != 0 && Math.abs(p) != K) reszta.add(i to Math.abs(p)) }
        if (reszta.isEmpty()) return true
        if (reszta.any { it.second == P || it.second == R || it.second == Q }) return false
        if (reszta.size == 1) return true
        if (reszta.all { it.second == B }) return reszta.map { (it.first / 8 + it.first % 8) % 2 }.toSet().size == 1
        return false
    }

    fun zapisRuchu(poz: Poz, m: Int, leg: List<Int>): String {
        val z = mz(m); val na = mn(m); val pr = mp(m)
        val p = poz.pl[z]; val a = Math.abs(p)
        if (a == K && Math.abs(na - z) == 2) return if (na > z) "O-O" else "O-O-O"
        val bicie = poz.pl[na] != 0 || (a == P && z % 8 != na % 8)
        if (a == P) {
            var s = if (bicie) "abcdefgh"[z % 8] + "x" else ""
            s += nazwa(na)
            if (pr != 0) s += "=" + LITERY[pr]
            return s
        }
        var s = LITERY[a]
        val inne = leg.filter { mn(it) == na && mz(it) != z && Math.abs(poz.pl[mz(it)]) == a }
        if (inne.isNotEmpty()) {
            if (inne.none { mz(it) % 8 == z % 8 }) s += "abcdefgh"[z % 8]
            else if (inne.none { mz(it) / 8 == z / 8 }) s += (8 - z / 8).toString()
            else s += nazwa(z)
        }
        return s + (if (bicie) "x" else "") + nazwa(na)
    }

    // ---------------------------------------------------------------- ocena
    private val PION = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 50, 50, 50, 50, 50, 50, 50, 50, 10, 10, 20, 30, 30, 20, 10, 10, 5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 20, 20, 0, 0, 0, 5, -5, -10, 0, 0, -10, -5, 5, 5, 10, 10, -20, -20, 10, 10, 5, 0, 0, 0, 0, 0, 0, 0, 0)
    private val SKOK = intArrayOf(-50, -40, -30, -30, -30, -30, -40, -50, -40, -20, 0, 0, 0, 0, -20, -40, -30, 0, 10, 15, 15, 10, 0, -30, -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30, -30, 5, 10, 15, 15, 10, 5, -30, -40, -20, 0, 5, 5, 0, -20, -40, -50, -40, -30, -30, -30, -30, -40, -50)
    private val GON = intArrayOf(-20, -10, -10, -10, -10, -10, -10, -20, -10, 0, 0, 0, 0, 0, 0, -10, -10, 0, 5, 10, 10, 5, 0, -10, -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10, -10, 10, 10, 10, 10, 10, 10, -10, -10, 5, 0, 0, 0, 0, 5, -10, -20, -10, -10, -10, -10, -10, -10, -20)
    private val WIEZA = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 5, 10, 10, 10, 10, 10, 10, 5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, -5, 0, 0, 0, 0, 0, 0, -5, 0, 0, 0, 5, 5, 0, 0, 0)
    private val HETMAN = intArrayOf(-20, -10, -10, -5, -5, -10, -10, -20, -10, 0, 0, 0, 0, 0, 0, -10, -10, 0, 5, 5, 5, 5, 0, -10, -5, 0, 5, 5, 5, 5, 0, -5,
        0, 0, 5, 5, 5, 5, 0, -5, -10, 5, 5, 5, 5, 5, 0, -10, -10, 0, 5, 0, 0, 0, 0, -10, -20, -10, -10, -5, -5, -10, -10, -20)
    private val KROL = intArrayOf(-30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30, -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30, -20, -30, -30, -40, -40, -30, -30, -20, -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20, 20, 30, 10, 0, 0, 10, 30, 20)
    private val KROL_K = intArrayOf(-50, -40, -30, -20, -20, -30, -40, -50, -30, -20, -10, 0, 0, -10, -20, -30, -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30, -30, -10, 30, 40, 40, 30, -10, -30, -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -30, 0, 0, 0, 0, -30, -30, -50, -30, -30, -30, -30, -30, -30, -50)
    private val PST = arrayOf(IntArray(64), PION, SKOK, GON, WIEZA, HETMAN)

    fun ocena(poz: Poz): Int {
        var s = 0; var ciezkie = 0
        for (i in 0 until 64) {
            val p = poz.pl[i]
            if (p == 0) continue
            val a = Math.abs(p)
            if (a in N..Q) ciezkie += WARTOSC[a]
            if (a == K) continue
            if (p > 0) s += WARTOSC[a] + PST[a][i] else s -= WARTOSC[a] + PST[a][i xor 56]
        }
        val tab = if (ciezkie < 2400) KROL_K else KROL
        s += tab[poz.kb] - tab[poz.kc xor 56]
        return if (poz.tura == BIALE) s else -s
    }

    private class Przerwano : Exception()
    private class Wpis(val gl: Int, val flaga: Int, val w: Int, val ruch: Int)

    class Silnik(limitMs: Long, val przerwij: () -> Boolean, widziane: Collection<Long>) {
        val koniec = System.currentTimeMillis() + limitMs
        var wezly = 0
        private val tablica = HashMap<Long, Wpis>()
        private val killery = Array(64) { intArrayOf(-1, -1) }
        val sciezka = HashSet<Long>(widziane)
        var sprawdzaj = false

        fun kontrola() {
            wezly++
            if (sprawdzaj && wezly and 255 == 0 && (System.currentTimeMillis() > koniec || przerwij())) throw Przerwano()
        }

        fun kolejnosc(poz: Poz, r: IL, ply: Int, zTab: Int) {
            val pl = poz.pl
            val kil = if (ply < 64) killery[ply] else intArrayOf(-1, -1)
            val n = r.n
            val kl = IntArray(n)
            for (i in 0 until n) {
                val m = r.a[i]
                val ofiara = Math.abs(pl[mn(m)])
                kl[i] = when {
                    m == zTab -> 100000
                    ofiara != 0 || (Math.abs(pl[mz(m)]) == P && mz(m) % 8 != mn(m) % 8) -> 10000 + 10 * WARTOSC[ofiara] - WARTOSC[Math.abs(pl[mz(m)])] / 10 + mp(m) * 80
                    mp(m) != 0 -> 9000 + mp(m)
                    m == kil[0] -> 5000
                    m == kil[1] -> 4000
                    else -> 0
                }
            }
            for (i in 1 until n) {   // sortowanie przez wstawianie, malejaco
                val m = r.a[i]; val k = kl[i]; var j = i - 1
                while (j >= 0 && kl[j] < k) { r.a[j + 1] = r.a[j]; kl[j + 1] = kl[j]; j-- }
                r.a[j + 1] = m; kl[j + 1] = k
            }
        }

        fun spokojne(poz: Poz, alfa0: Int, beta: Int, ply: Int): Int {
            kontrola()
            var alfa = alfa0
            val stoi = ocena(poz)
            if (stoi >= beta) return stoi
            if (stoi > alfa) alfa = stoi
            if (ply > 40) return stoi
            val t = poz.tura
            val r = pseudo(poz, true)
            kolejnosc(poz, r, 63, -2)
            for (i in 0 until r.n) {
                val n = wykonaj(poz, r.a[i])
                if (atakowane(n.pl, n.kr(t), -t)) continue
                val w = -spokojne(n, -beta, -alfa, ply + 1)
                if (w >= beta) return w
                if (w > alfa) alfa = w
            }
            return alfa
        }

        fun negamax(poz: Poz, gl0: Int, alfa0: Int, beta: Int, ply: Int): Int {
            kontrola()
            var gl = gl0; var alfa = alfa0
            if (poz.pol >= 100) return 0
            val klucz = poz.klucz()
            if (ply > 0 && klucz in sciezka) return 0
            if (zaMaloMaterialu(poz)) return 0
            val szach = wSzachu(poz)
            if (szach) gl++
            if (gl <= 0) return spokojne(poz, alfa, beta, ply)
            val wpis = tablica[klucz]
            var zTab = -2
            if (wpis != null) {
                zTab = wpis.ruch
                if (wpis.gl >= gl && ply > 0) {
                    if (wpis.flaga == 0) return wpis.w
                    if (wpis.flaga == 1 && wpis.w >= beta) return wpis.w
                    if (wpis.flaga == 2 && wpis.w <= alfa) return wpis.w
                }
            }
            val r = pseudo(poz)
            kolejnosc(poz, r, ply, zTab)
            var najl = -MAT; var najRuch = -1; var ile = 0
            sciezka.add(klucz)
            try {
                val t = poz.tura
                for (i in 0 until r.n) {
                    val m = r.a[i]
                    val n = wykonaj(poz, m)
                    if (atakowane(n.pl, n.kr(t), -t)) continue
                    ile++
                    val w = -negamax(n, gl - 1, -beta, -alfa, ply + 1)
                    if (w > najl) {
                        najl = w; najRuch = m
                        if (w > alfa) {
                            alfa = w
                            if (alfa >= beta) {
                                if (poz.pl[mn(m)] == 0 && ply < 64 && killery[ply][0] != m) { killery[ply][1] = killery[ply][0]; killery[ply][0] = m }
                                break
                            }
                        }
                    }
                }
            } finally { sciezka.remove(klucz) }
            if (ile == 0) return if (szach) -MAT + ply else 0
            val flaga = if (najl <= alfa0) 2 else if (najl >= beta) 1 else 0
            if (tablica.size < 200000) tablica[klucz] = Wpis(gl, flaga, najl, najRuch)
            return najl
        }
    }

    /** Najlepszy ruch (-1 = brak ruchow). Wolac z watku tla. historia = klucze pozycji partii. */
    fun najlepszy(poz: Poz, poziom: String, przerwij: () -> Boolean, historia: Collection<Long>): Int {
        val (maxG, limit) = POZIOMY[poziom] ?: POZIOMY["średni"]!!
        val leg = legalne(poz)
        if (leg.isEmpty()) return -1
        if (leg.size == 1) return leg[0]
        val s = Silnik(limit, przerwij, historia)
        if (poziom == "łatwy") {
            val oceny = leg.map { m -> Pair(-s.negamax(wykonaj(poz, m), 0, -MAT, MAT, 1), m) }
            val maks = oceny.maxOf { it.first }
            if (Math.random() < 0.2) return leg.random()
            return oceny.filter { it.first >= maks - 150 }.random().second
        }
        var najlepszy = leg[0]
        val r = IL(); for (m in leg) r.add(m)
        s.kolejnosc(poz, r, 0, -2)
        var ruchy = r.toList()
        for (g in 1..maxG) {
            s.sprawdzaj = g > 1
            val kl = poz.klucz()
            try {
                var alfa = -MAT; var najG = -1; var wartG = -MAT
                val kolej = ArrayList(ruchy)
                if (kolej.remove(najlepszy)) kolej.add(0, najlepszy)
                s.sciezka.add(kl)
                for (m in kolej) {
                    val w = -s.negamax(wykonaj(poz, m), g - 1, -MAT, -alfa, 1)
                    if (w > wartG) { najG = m; wartG = w; alfa = Math.max(alfa, w) }
                }
                s.sciezka.remove(kl)
                najlepszy = najG
                ruchy = listOf(najlepszy) + ruchy.filter { it != najlepszy }
                if (Math.abs(wartG) > MAT - 100 || System.currentTimeMillis() > s.koniec) break
            } catch (e: Przerwano) { s.sciezka.remove(kl); break }
        }
        return najlepszy
    }
}

/** Partia: pozycje (cofanie, powtorzenia), ruchy, zapis SAN. wynik: null | "biale" | "czarne" | "remis". */
class SzGra {
    val pozycje = ArrayList<Sz.Poz>()
    val ruchy = ArrayList<Int>()
    val zapis = ArrayList<String>()
    private val powt = HashMap<Long, Int>()
    var wynik: String? = null
    var powod = ""

    init { nowa() }

    fun nowa() {
        pozycje.clear(); ruchy.clear(); zapis.clear(); powt.clear(); wynik = null; powod = ""
        pozycje.add(Sz.start()); powt[pozycje[0].klucz()] = 1
    }

    val poz get() = pozycje.last()
    val tura get() = poz.tura
    fun kluczePozycji(): Set<Long> = pozycje.map { it.klucz() }.toSet()
    fun legalne(): List<Int> = if (wynik != null) emptyList() else Sz.legalne(poz)

    private fun koniecGry() {
        val p = poz
        if (Sz.legalne(p).isEmpty()) {
            if (Sz.wSzachu(p)) { wynik = if (p.tura == Sz.BIALE) "czarne" else "biale"; powod = "Szach-mat. Wygrywają " + (if (p.tura == Sz.BIALE) "czarne" else "białe") + "." }
            else { wynik = "remis"; powod = "Pat – remis." }
        } else if (Sz.zaMaloMaterialu(p)) { wynik = "remis"; powod = "Remis: za mało materiału do mata." }
        else if (p.pol >= 100) { wynik = "remis"; powod = "Remis: 50 posunięć bez bicia i ruchu piona." }
        else if ((powt[p.klucz()] ?: 0) >= 3) { wynik = "remis"; powod = "Remis: trzykrotne powtórzenie pozycji." }
    }

    fun zagraj(m: Int) {
        val leg = legalne()
        require(m in leg) { "Ruch niezgodny z zasadami." }
        var san = Sz.zapisRuchu(poz, m, leg)
        val n = Sz.wykonaj(poz, m)
        pozycje.add(n); ruchy.add(m)
        powt[n.klucz()] = (powt[n.klucz()] ?: 0) + 1
        koniecGry()
        if (wynik == "biale" || wynik == "czarne") san += "#" else if (Sz.wSzachu(n)) san += "+"
        zapis.add(san)
    }

    fun cofnij(ile: Int): Int {
        var n = 0
        while (n < ile && ruchy.isNotEmpty()) {
            val k = poz.klucz()
            val c = (powt[k] ?: 1) - 1
            if (c <= 0) powt.remove(k) else powt[k] = c
            pozycje.removeAt(pozycje.size - 1); ruchy.removeAt(ruchy.size - 1); zapis.removeAt(zapis.size - 1)
            wynik = null; powod = ""; n++
        }
        if (n > 0) koniecGry()
        return n
    }

    fun zapisNumerowany(): String {
        val sb = StringBuilder()
        for (i in zapis.indices) {
            if (i % 2 == 0) sb.append(i / 2 + 1).append(". ")
            sb.append(zapis[i]).append(' ')
        }
        return sb.toString().trim()
    }

    fun doTekstu() = ruchy.joinToString(",")
    fun zTekstu(s: String): Boolean {
        nowa()
        return try { if (s.isNotBlank()) for (x in s.split(",")) zagraj(x.trim().toInt()); true } catch (e: Exception) { nowa(); false }
    }
}
