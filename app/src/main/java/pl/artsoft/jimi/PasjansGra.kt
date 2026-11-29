package pl.artsoft.jimi

import org.json.JSONArray
import org.json.JSONObject
import java.util.Random

/** Ruch pasjansa: t = dobierz | odrz_kol(a=do) | odrz_baza | kol_kol(a=z,b=ile,c=do) | kol_baza(a=z) | baza_kol(a=kolor,b=do). */
data class PRuch(val t: String, val a: Int = 0, val b: Int = 0, val c: Int = 0)

/** Pasjans Klondike - logika (port z CM5-Jimi: gra_pasjans.py). Karta 0..51: ranga = k%13, kolor = k/13 (0 pik, 1 trefl, 2 kier, 3 karo). © Artur Knez */
class Pasjans(seed0: Long = 0L, var dobor: Int = 1) {
    companion object {
        val RANGI = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
        val ZNAKI = arrayOf("♠", "♣", "♥", "♦")
        val KOLORY = arrayOf("pik", "trefl", "kier", "karo")
        fun ranga(k: Int) = k % 13
        fun kolor(k: Int) = k / 13
        fun czerwona(k: Int) = k / 13 >= 2
        fun nazwa(k: Int) = RANGI[ranga(k)] + " " + KOLORY[kolor(k)]
    }

    var seed = 0L
    var kolumny = ArrayList<ArrayList<Int>>()
    var ukryte = IntArray(7)
    var talia = ArrayList<Int>()
    var odrzucone = ArrayList<Int>()
    var bazy = ArrayList<ArrayList<Int>>()
    var ruchy = 0
    private class Mig(val k: ArrayList<ArrayList<Int>>, val u: IntArray, val t: ArrayList<Int>, val o: ArrayList<Int>, val b: ArrayList<ArrayList<Int>>, val r: Int)
    private val historia = ArrayList<Mig>()

    init { nowe(if (seed0 == 0L) (1 + Random().nextInt(999_999_998)).toLong() else seed0) }

    fun nowe(s: Long) {
        seed = s
        val t = ArrayList<Int>((0 until 52).toList())
        t.shuffle(Random(seed))
        kolumny = ArrayList()
        var od = 0
        for (i in 0 until 7) { kolumny.add(ArrayList(t.subList(od, od + i + 1))); od += i + 1 }
        ukryte = IntArray(7) { it }
        talia = ArrayList(t.subList(od, 52))
        odrzucone = ArrayList()
        bazy = ArrayList((0 until 4).map { ArrayList<Int>() })
        ruchy = 0
        historia.clear()
    }

    private fun kopia(l: ArrayList<ArrayList<Int>>) = ArrayList(l.map { ArrayList(it) })
    fun wygrana() = bazy.all { it.size == 13 }
    fun odkryte(i: Int) = kolumny[i].size - ukryte[i]
    private fun odslon(i: Int) { val k = kolumny[i]; if (k.isNotEmpty() && ukryte[i] >= k.size) ukryte[i] = k.size - 1 }

    fun mozNaKolumne(karta: Int, d: Int): Boolean {
        val k = kolumny[d]
        if (k.isEmpty()) return ranga(karta) == 12
        val g = k.last()
        return ukryte[d] < k.size && ranga(g) == ranga(karta) + 1 && czerwona(g) != czerwona(karta)
    }
    fun mozNaBaze(karta: Int) = ranga(karta) == bazy[kolor(karta)].size

    fun legalny(r: PRuch): Boolean = try {
        when (r.t) {
            "dobierz" -> talia.isNotEmpty() || odrzucone.isNotEmpty()
            "odrz_kol" -> odrzucone.isNotEmpty() && mozNaKolumne(odrzucone.last(), r.a)
            "odrz_baza" -> odrzucone.isNotEmpty() && mozNaBaze(odrzucone.last())
            "kol_kol" -> !(r.a == r.c || r.b < 1 || r.b > odkryte(r.a)) && mozNaKolumne(kolumny[r.a][kolumny[r.a].size - r.b], r.c)
            "kol_baza" -> kolumny[r.a].isNotEmpty() && mozNaBaze(kolumny[r.a].last())
            "baza_kol" -> bazy[r.a].isNotEmpty() && mozNaKolumne(bazy[r.a].last(), r.b)
            else -> false
        }
    } catch (e: IndexOutOfBoundsException) { false }

    fun ruchyLegalne(): List<PRuch> {
        val w = ArrayList<PRuch>()
        if (talia.isNotEmpty() || odrzucone.isNotEmpty()) w.add(PRuch("dobierz"))
        for (d in 0 until 7) if (odrzucone.isNotEmpty() && mozNaKolumne(odrzucone.last(), d)) w.add(PRuch("odrz_kol", d))
        if (odrzucone.isNotEmpty() && mozNaBaze(odrzucone.last())) w.add(PRuch("odrz_baza"))
        for (z in 0 until 7) {
            if (kolumny[z].isNotEmpty() && mozNaBaze(kolumny[z].last())) w.add(PRuch("kol_baza", z))
            for (ile in 1..odkryte(z)) for (d in 0 until 7)
                if (d != z && mozNaKolumne(kolumny[z][kolumny[z].size - ile], d)) w.add(PRuch("kol_kol", z, ile, d))
        }
        for (k in 0 until 4) for (d in 0 until 7) if (bazy[k].isNotEmpty() && mozNaKolumne(bazy[k].last(), d)) w.add(PRuch("baza_kol", k, d))
        return w
    }

    fun wykonaj(r: PRuch) {
        if (!legalny(r)) throw IllegalArgumentException("Ruch niezgodny z zasadami.")
        val m = Mig(kopia(kolumny), ukryte.copyOf(), ArrayList(talia), ArrayList(odrzucone), kopia(bazy), ruchy)
        when (r.t) {
            "dobierz" -> if (talia.isNotEmpty()) { repeat(Math.min(dobor, talia.size)) { odrzucone.add(talia.removeAt(talia.size - 1)) } }
                         else { talia = ArrayList(odrzucone.reversed()); odrzucone = ArrayList() }
            "odrz_kol" -> kolumny[r.a].add(odrzucone.removeAt(odrzucone.size - 1))
            "odrz_baza" -> { val k = odrzucone.removeAt(odrzucone.size - 1); bazy[kolor(k)].add(k) }
            "kol_kol" -> {
                val z = kolumny[r.a]
                val reszta = ArrayList(z.subList(z.size - r.b, z.size))
                repeat(r.b) { z.removeAt(z.size - 1) }
                kolumny[r.c].addAll(reszta); odslon(r.a)
            }
            "kol_baza" -> { val z = kolumny[r.a]; val k = z.removeAt(z.size - 1); bazy[kolor(k)].add(k); odslon(r.a) }
            "baza_kol" -> kolumny[r.b].add(bazy[r.a].removeAt(bazy[r.a].size - 1))
        }
        historia.add(m); ruchy++
    }

    fun cofnij(): Boolean {
        if (historia.isEmpty()) return false
        val m = historia.removeAt(historia.size - 1)
        kolumny = m.k; ukryte = m.u; talia = m.t; odrzucone = m.o; bazy = m.b; ruchy = m.r
        return true
    }

    fun autoNaBazy(): Int {
        var n = 0; var zm = true
        while (zm) {
            zm = false
            if (odrzucone.isNotEmpty() && mozNaBaze(odrzucone.last())) { wykonaj(PRuch("odrz_baza")); n++; zm = true }
            for (z in 0 until 7) if (kolumny[z].isNotEmpty() && mozNaBaze(kolumny[z].last())) { wykonaj(PRuch("kol_baza", z)); n++; zm = true }
        }
        return n
    }

    fun podpowiedz(): PRuch? {
        val l = ruchyLegalne()
        l.firstOrNull { it.t == "odrz_baza" || it.t == "kol_baza" }?.let { return it }
        l.firstOrNull { it.t == "kol_kol" && ukryte[it.a] > 0 && it.b == odkryte(it.a) }?.let { return it }
        l.firstOrNull { it.t == "odrz_kol" }?.let { return it }
        l.firstOrNull { r ->
            r.t == "kol_kol" && !(ukryte[r.a] == 0 && r.b == kolumny[r.a].size && ranga(kolumny[r.a][0]) == 12) &&
                (r.b < odkryte(r.a) || ukryte[r.a] > 0 || kolumny[r.c].isNotEmpty())
        }?.let { return it }
        return l.firstOrNull { it.t == "dobierz" }
    }

    // zapis (bez historii cofania)
    private fun json(l: List<List<Int>>) = JSONArray(l.map { JSONArray(it) })
    fun doJson(): String = JSONObject().put("seed", seed).put("dobor", dobor).put("kolumny", json(kolumny)).put("ukryte", JSONArray(ukryte.toList()))
        .put("talia", JSONArray(talia)).put("odrzucone", JSONArray(odrzucone)).put("bazy", json(bazy)).put("ruchy", ruchy).toString()

    fun zJson(s: String): Boolean = try {
        val o = JSONObject(s)
        fun lista(a: JSONArray) = ArrayList((0 until a.length()).map { a.getInt(it) })
        fun listy(a: JSONArray) = ArrayList((0 until a.length()).map { lista(a.getJSONArray(it)) })
        val k = listy(o.getJSONArray("kolumny")); val u = lista(o.getJSONArray("ukryte")); val t = lista(o.getJSONArray("talia"))
        val od = lista(o.getJSONArray("odrzucone")); val b = listy(o.getJSONArray("bazy"))
        val wsz = k.flatten() + t + od + b.flatten()
        if (k.size != 7 || u.size != 7 || b.size != 4 || wsz.sorted() != (0 until 52).toList()) false
        else {
            seed = o.getLong("seed"); dobor = if (o.getInt("dobor") == 3) 3 else 1
            kolumny = k; ukryte = u.toIntArray(); talia = t; odrzucone = od; bazy = b; ruchy = o.getInt("ruchy"); historia.clear(); true
        }
    } catch (e: Exception) { false }
}
