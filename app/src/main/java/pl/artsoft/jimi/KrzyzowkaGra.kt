package pl.artsoft.jimi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Collections
import java.util.Random

/** Krzyzowka z opisami - dane, generator i stan gry (port z CM5-Jimi: gra_krzyzowka.py). © Artur Knez */
class KH(val slowo: String, val opis: String, val r: Int, val c: Int, val kier: Int) { var nr = 0 }   // kier: 0 poziomo, 1 pionowo

class KUklad(val ziarno: Long, val rozmiar: String, val wys: Int, val szer: Int, val hasla: List<KH>, val skrz: Int, var numer: Int = 0)

class KDane(val haslo: String, val opis: String, val kategoria: String, val poziom: Int)

object Krz {
    const val MIN_DL = 3
    const val MAKS_DL = 12
    const val W_PROGU = 10
    const val PROBY = 40
    const val LIMIT_MS = 1200L
    val ROZMIARY = mapOf("mala" to Triple(8, 11, "mała"), "srednia" to Triple(12, 13, "średnia"), "duza" to Triple(16, 15, "duża"))
    val KOLEJNOSC = listOf("mala", "srednia", "duza")
    val NAZWY_PROGOW = mapOf("mala" to "Łatwa", "srednia" to "Średnia", "duza" to "Trudna")

    fun bezOgonkow(t: String): String {
        val s = t.replace('Ł', 'L').replace('ł', 'l')
        return Normalizer.normalize(s, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
    }

    fun wczytaj(c: Context): List<KDane> {
        val wynik = ArrayList<KDane>(); val wid = HashSet<String>()
        c.assets.open("krzyzowka_hasla.tsv").bufferedReader(Charsets.UTF_8).useLines { ls ->
            for (l in ls) {
                val p = l.split("\t")
                if (p.size < 4) continue
                val h = p[0].trim().uppercase()
                if (h.length !in MIN_DL..MAKS_DL || !h.all { it.isLetter() } || p[1].isBlank() || h in wid) continue
                val poz = p[3].trim().toIntOrNull() ?: continue
                wid.add(h); wynik.add(KDane(h, p[1].trim(), p[2].trim(), poz))
            }
        }
        return wynik
    }

    private fun k(r: Int, c: Int) = (r + 500L) * 1000 + (c + 500)

    private class Kom(val lit: Char, var maska: Int)
    private class Kand(val s: Int, val r: Int, val c: Int, val d: Int)

    private class Plansza(val limit: Int) {
        val kom = HashMap<Long, Kom>()
        val slowa = ArrayList<Array<Any>>()      // slowo, opis, r, c, d
        var r0 = 0; var r1 = 0; var c0 = 0; var c1 = 0
        var skrz = 0
        fun wym(a: Int = r0, b: Int = r1, c: Int = c0, d: Int = c1) = Pair(b - a + 1, d - c + 1)

        fun mozna(slowo: String, r: Int, c: Int, d: Int): Int {
            val dr = if (d == 0) 0 else 1; val dc = if (d == 0) 1 else 0
            val pr = dc; val pc = dr
            val n = slowo.length
            if (kom.containsKey(k(r - dr, c - dc)) || kom.containsKey(k(r + n * dr, c + n * dc))) return -1
            var s = 0
            for (i in 0 until n) {
                val rr = r + i * dr; val cc = c + i * dc
                val ist = kom[k(rr, cc)]
                if (ist != null) { if (ist.lit != slowo[i] || (ist.maska and (1 shl d)) != 0) return -1; s++ }
                else if (kom.containsKey(k(rr - pr, cc - pc)) || kom.containsKey(k(rr + pr, cc + pc))) return -1
            }
            if (kom.isNotEmpty()) {
                val (h, w) = wym(Math.min(r0, r), Math.max(r1, r + (n - 1) * dr), Math.min(c0, c), Math.max(c1, c + (n - 1) * dc))
                if (h > limit || w > limit) return -1
            } else if (n > limit) return -1
            return s
        }

        fun poloz(slowo: String, opis: String, r: Int, c: Int, d: Int) {
            val dr = if (d == 0) 0 else 1; val dc = if (d == 0) 1 else 0
            for (i in slowo.indices) {
                val key = k(r + i * dr, c + i * dc)
                val ist = kom[key]
                if (ist == null) kom[key] = Kom(slowo[i], 1 shl d) else { ist.maska = ist.maska or (1 shl d); skrz++ }
            }
            val rk = r + (slowo.length - 1) * dr; val ck = c + (slowo.length - 1) * dc
            if (slowa.isEmpty()) { r0 = r; r1 = rk; c0 = c; c1 = ck }
            else { r0 = Math.min(r0, r); r1 = Math.max(r1, rk); c0 = Math.min(c0, c); c1 = Math.max(c1, ck) }
            slowa.add(arrayOf(slowo, opis, r, c, d))
        }

        fun kandydaci(slowo: String): List<Kand> {
            val w = ArrayList<Kand>(); val wid = HashSet<Triple<Int, Int, Int>>()
            for ((key, kk) in kom) {
                if (kk.maska != 1 && kk.maska != 2) continue
                val r = (key / 1000).toInt() - 500; val c = (key % 1000).toInt() - 500
                val d = if (kk.maska == 1) 1 else 0
                val dr = if (d == 0) 0 else 1; val dc = if (d == 0) 1 else 0
                for (i in slowo.indices) {
                    if (slowo[i] != kk.lit) continue
                    val a = r - i * dr; val b = c - i * dc
                    if (!wid.add(Triple(a, b, d))) continue
                    val s = mozna(slowo, a, b, d)
                    if (s >= 1) w.add(Kand(s, a, b, d))
                }
            }
            return w
        }
    }

    private fun proba(pary: List<Pair<String, String>>, cel: Int, limit: Int, rng: Random): Plansza {
        val kand = ArrayList(pary)
        Collections.shuffle(kand, rng)
        val kd = kand.take(Math.max(cel * 4, cel + 6))
        val dlugie = kd.filter { it.first.length in 5..Math.min(limit - 1, 10) }.ifEmpty { kd }
        val pierwsze = dlugie[rng.nextInt(dlugie.size)]
        val pl = Plansza(limit)
        pl.poloz(pierwsze.first, pierwsze.second, 0, 0, 0)
        for (p in kd) {
            if (p === pierwsze) continue
            if (pl.slowa.size >= cel) break
            val wybor = pl.kandydaci(p.first)
            if (wybor.isEmpty()) continue
            var naj: Kand? = null; var nOc = 0.0
            for (x in wybor) {
                val dr = if (x.d == 0) 0 else 1; val dc = if (x.d == 0) 1 else 0
                val n = p.first.length
                val (h, w) = pl.wym(Math.min(pl.r0, x.r), Math.max(pl.r1, x.r + (n - 1) * dr), Math.min(pl.c0, x.c), Math.max(pl.c1, x.c + (n - 1) * dc))
                val oc = x.s * 40.0 - h * w - Math.abs(h - w) * 2 + rng.nextDouble() * 6
                if (naj == null || oc > nOc) { naj = x; nOc = oc }
            }
            pl.poloz(p.first, p.second, naj!!.r, naj.c, naj.d)
        }
        return pl
    }

    fun komorki(h: KH): List<Pair<Int, Int>> {
        val dr = if (h.kier == 0) 0 else 1; val dc = if (h.kier == 0) 1 else 0
        return h.slowo.indices.map { Pair(h.r + it * dr, h.c + it * dc) }
    }

    fun generuj(pary0: List<Pair<String, String>>, rozmiar: String, ziarno: Long): KUklad? {
        val (cel0, limit, _) = ROZMIARY[rozmiar]!!
        val pary = pary0.filter { it.first.length in MIN_DL..Math.min(MAKS_DL, limit) }
        if (pary.size < 3) return null
        val cel = Math.min(cel0, pary.size)
        val start = System.currentTimeMillis()
        var naj: Plansza? = null; var najKlucz: List<Int>? = null
        for (nr in 0 until PROBY) {
            if (nr > 0 && System.currentTimeMillis() - start > LIMIT_MS) break
            val rng = Random("$ziarno:$rozmiar:$nr".hashCode().toLong())
            val pl = proba(pary, cel, limit, rng)
            if (pl.slowa.size < 2) continue
            val (h, w) = pl.wym()
            val klucz = listOf(Math.min(pl.slowa.size, cel), pl.skrz, -(h * w), -Math.abs(h - w))
            if (najKlucz == null || porownaj(klucz, najKlucz) > 0) { naj = pl; najKlucz = klucz }
            if (pl.slowa.size >= cel && pl.skrz >= cel - 1 + Math.max(2, cel / 3)) break
        }
        if (naj == null || naj.slowa.size < 3) return null
        val (h, w) = naj.wym()
        val hasla = naj.slowa.map { KH(it[0] as String, it[1] as String, (it[2] as Int) - naj.r0, (it[3] as Int) - naj.c0, it[4] as Int) }
        val kom = naj.kom.keys.map { Pair((it / 1000).toInt() - 500 - naj.r0, (it % 1000).toInt() - 500 - naj.c0) }
            .sortedWith(compareBy({ it.first }, { it.second }))
        var n = 0
        val numery = HashMap<Pair<Int, Int>, Int>()
        val pocz = hasla.map { Pair(it.r, it.c) }.toSet()
        for (p in kom) if (p in pocz) { n++; numery[p] = n }
        for (x in hasla) x.nr = numery[Pair(x.r, x.c)]!!
        val sorted = hasla.sortedWith(compareBy({ it.nr }, { it.kier }))
        val u = KUklad(ziarno, rozmiar, h, w, sorted, naj.skrz)
        return if (zweryfikuj(u).isEmpty()) u else null
    }

    private fun porownaj(a: List<Int>, b: List<Int>): Int { for (i in a.indices) if (a[i] != b[i]) return a[i].compareTo(b[i]); return 0 }

    fun zweryfikuj(u: KUklad): List<String> {
        val pr = ArrayList<String>()
        val lit = HashMap<Pair<Int, Int>, Char>()
        for (h in u.hasla) for ((i, p) in komorki(h).withIndex()) {
            if (p.first !in 0 until u.wys || p.second !in 0 until u.szer) pr.add("poza siatką")
            if ((lit[p] ?: h.slowo[i]) != h.slowo[i]) pr.add("niezgodna litera")
            lit[p] = h.slowo[i]
        }
        val oczek = u.hasla.map { Triple(it.r, it.c, it.kier) to it.slowo }.toSet()
        val znal = HashSet<Pair<Triple<Int, Int, Int>, String>>()
        for (kier in 0..1) {
            val dr = if (kier == 0) 0 else 1; val dc = if (kier == 0) 1 else 0
            for (p in lit.keys) {
                if (lit.containsKey(Pair(p.first - dr, p.second - dc))) continue
                var rr = p.first; var cc = p.second; val sb = StringBuilder()
                while (lit.containsKey(Pair(rr, cc))) { sb.append(lit[Pair(rr, cc)]); rr += dr; cc += dc }
                if (sb.length >= 2) znal.add(Triple(p.first, p.second, kier) to sb.toString())
            }
        }
        if (znal != oczek) pr.add("niezamierzone słowa")
        if (lit.isNotEmpty()) {
            val start = lit.keys.first(); val odw = HashSet<Pair<Int, Int>>(); odw.add(start)
            val st = ArrayDeque<Pair<Int, Int>>(); st.add(start)
            while (st.isNotEmpty()) {
                val (r, c) = st.removeLast()
                for (n in listOf(Pair(r + 1, c), Pair(r - 1, c), Pair(r, c + 1), Pair(r, c - 1))) if (lit.containsKey(n) && odw.add(n)) st.add(n)
            }
            if (odw.size != lit.size) pr.add("niespójna")
        }
        return pr
    }

    // ------------------------------------------------ progi / numery
    fun nastepna(ukonczone: Map<String, Set<Int>>, rozmiar: String, numer: Int): Pair<String, Int>? {
        val zr = ukonczone[rozmiar] ?: emptySet()
        val kol = (numer + 1..W_PROGU).toList() + (1 until Math.min(numer, W_PROGU + 1)).toList()
        for (n in kol) if (n !in zr && n != numer) return Pair(rozmiar, n)
        val i = KOLEJNOSC.indexOf(rozmiar)
        for (r in KOLEJNOSC.drop(i + 1)) { val z = ukonczone[r] ?: emptySet(); for (n in 1..W_PROGU) if (n !in z) return Pair(r, n) }
        return null
    }
    fun pierwszaNieukonczona(ukonczone: Map<String, Set<Int>>, rozmiar: String): Int {
        val zr = ukonczone[rozmiar] ?: emptySet()
        return (1..W_PROGU).firstOrNull { it !in zr } ?: 1
    }
    fun etykieta(u: KUklad) = (NAZWY_PROGOW[u.rozmiar] ?: "") + (if (u.numer in 1..W_PROGU) " " + u.numer + "/" + W_PROGU else "")
    fun czas(s: Int) = (s / 60).toString() + ":" + (if (s % 60 < 10) "0" else "") + (s % 60)
}

/** Stan rozgrywki na gotowym ukladzie. Komorka = r*32+c. */
class KGra(val uklad: KUklad) {
    val hasla = uklad.hasla
    val rozw = HashMap<Int, Char>()
    val wpis = HashMap<Int, Char>()
    val blok = HashSet<Int>()
    val bledne = HashSet<Int>()
    var sekundy = 0
    var podpowiedzi = 0
    var pokazane = false
    var start = false
    private class Op(val kom: Int, val stara: Char?, val staraBl: Boolean)
    private val historia = ArrayList<List<Op>>()

    companion object { fun kk(r: Int, c: Int) = r * 32 + c; fun rr(k: Int) = k / 32; fun cc(k: Int) = k % 32 }

    init { for (h in hasla) for ((i, p) in Krz.komorki(h).withIndex()) rozw[kk(p.first, p.second)] = h.slowo[i] }

    fun komorkiHasla(h: KH) = Krz.komorki(h).map { kk(it.first, it.second) }
    fun haslaW(kom: Int): Map<Int, Int> { val m = HashMap<Int, Int>(); for ((i, h) in hasla.withIndex()) if (kom in komorkiHasla(h)) m[h.kier] = i; return m }

    fun zgodna(kom: Int, w: Char?): Boolean {
        val pop = rozw[kom] ?: return false
        if (w == null) return false
        return w.uppercaseChar() == pop || Krz.bezOgonkow(w.toString()).uppercase() == Krz.bezOgonkow(pop.toString()).uppercase()
    }
    fun poprawna(kom: Int) = zgodna(kom, wpis[kom])
    fun ukonczona() = !pokazane && rozw.isNotEmpty() && rozw.keys.all { poprawna(it) }
    fun zakonczona() = ukonczona() || pokazane

    private fun ustaw(kom: Int, lit: Char?, blok: Boolean? = null): Op? {
        val stara = wpis[kom]; val staraBl = kom in this.blok
        val nowaBl = blok ?: staraBl
        if (stara == lit && staraBl == nowaBl) return null
        if (lit != null) wpis[kom] = lit else wpis.remove(kom)
        if (nowaBl) this.blok.add(kom) else this.blok.remove(kom)
        bledne.remove(kom)
        return Op(kom, stara, staraBl)
    }
    private fun zapisz(op: List<Op>) { if (op.isNotEmpty()) { historia.add(op); if (historia.size > 500) historia.removeAt(0) } }

    fun wpisz(kom: Int, znak: Char): Boolean {
        if (!znak.isLetter() || kom !in rozw || kom in blok || zakonczona()) return false
        val z = znak.uppercaseChar()
        if (z !in 'A'..'Z' && Krz.bezOgonkow(z.toString()).length != 1) return false
        ustaw(kom, z)?.let { zapisz(listOf(it)) }
        start = true
        return true
    }
    fun usun(kom: Int): Boolean {
        if (kom !in rozw || kom in blok || zakonczona()) return false
        val op = ustaw(kom, null) ?: return false
        zapisz(listOf(op)); return true
    }
    fun cofnij(): Boolean {
        if (historia.isEmpty()) return false
        for (o in historia.removeAt(historia.size - 1).reversed()) {
            if (o.stara != null) wpis[o.kom] = o.stara else wpis.remove(o.kom)
            if (o.staraBl) blok.add(o.kom) else blok.remove(o.kom)
            bledne.remove(o.kom)
        }
        if (pokazane && !rozw.all { wpis[it.key] == it.value }) pokazane = false
        return true
    }
    fun sprawdz(): Int { bledne.clear(); for ((k, l) in wpis) if (!zgodna(k, l)) bledne.add(k); return bledne.size }
    fun podpowiedzLitere(kom: Int): Boolean {
        if (kom !in rozw || zakonczona()) return false
        if (kom in blok && poprawna(kom)) return false
        val op = ustaw(kom, rozw[kom], true) ?: return false
        zapisz(listOf(op)); podpowiedzi++; start = true; return true
    }
    fun podpowiedzHaslo(idx: Int): Int {
        if (idx !in hasla.indices || zakonczona()) return 0
        val op = ArrayList<Op>()
        for (kom in komorkiHasla(hasla[idx])) { if (kom in blok && poprawna(kom)) continue; ustaw(kom, rozw[kom], true)?.let { op.add(it) } }
        if (op.isNotEmpty()) { zapisz(op); podpowiedzi++; start = true }
        return op.size
    }
    fun pokazRozwiazanie() {
        val op = ArrayList<Op>()
        for ((k, l) in rozw) ustaw(k, l, true)?.let { op.add(it) }
        zapisz(op); pokazane = true; bledne.clear()
    }
    fun wyczysc() {
        val op = ArrayList<Op>()
        for (k in wpis.keys.toList()) ustaw(k, null, false)?.let { op.add(it) }
        for (k in blok.toList()) ustaw(k, null, false)?.let { op.add(it) }
        zapisz(op); pokazane = false; bledne.clear()
    }

    fun doJson(): String {
        val u = JSONObject().put("ziarno", uklad.ziarno).put("rozmiar", uklad.rozmiar).put("wys", uklad.wys).put("szer", uklad.szer)
            .put("skrz", uklad.skrz).put("numer", uklad.numer)
            .put("hasla", JSONArray(uklad.hasla.map { JSONObject().put("s", it.slowo).put("o", it.opis).put("r", it.r).put("c", it.c).put("k", it.kier).put("n", it.nr) }))
        return JSONObject().put("uklad", u)
            .put("wpis", JSONArray(wpis.map { "${it.key},${it.value}" })).put("blok", JSONArray(blok.toList()))
            .put("sekundy", sekundy).put("podp", podpowiedzi).put("pokazane", pokazane).put("start", start).toString()
    }
}

fun kgraZJson(s: String): KGra? = try {
    val o = JSONObject(s); val u = o.getJSONObject("uklad")
    val ha = u.getJSONArray("hasla")
    val hasla = (0 until ha.length()).map { val h = ha.getJSONObject(it); KH(h.getString("s"), h.getString("o"), h.getInt("r"), h.getInt("c"), h.getInt("k")).also { x -> x.nr = h.getInt("n") } }
    val uk = KUklad(u.getLong("ziarno"), u.getString("rozmiar"), u.getInt("wys"), u.getInt("szer"), hasla, u.getInt("skrz"), u.getInt("numer"))
    if (Krz.zweryfikuj(uk).isNotEmpty()) null
    else {
        val g = KGra(uk)
        val w = o.getJSONArray("wpis")
        for (i in 0 until w.length()) { val p = w.getString(i).split(","); val k = p[0].toInt(); if (k in g.rozw && p[1].length == 1) g.wpis[k] = p[1][0] }
        val b = o.getJSONArray("blok"); for (i in 0 until b.length()) if (b.getInt(i) in g.wpis) g.blok.add(b.getInt(i))
        g.sekundy = o.optInt("sekundy"); g.podpowiedzi = o.optInt("podp"); g.pokazane = o.optBoolean("pokazane"); g.start = o.optBoolean("start")
        g
    }
} catch (e: Exception) { null }
