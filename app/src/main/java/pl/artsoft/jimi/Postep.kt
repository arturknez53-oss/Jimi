package pl.artsoft.jimi

import java.util.concurrent.ConcurrentHashMap

/** Wspólny rejestr długich zadań (pobieranie, nauka, budowa bazy). Ekran czatu pokazuje je jako paski postępu. © Artur Knez */
object Postep {
    class Zadanie(val id: String, var tytul: String, var gotowe: Int, var razem: Int, var opis: String, val start: Long)

    private val mapa = ConcurrentHashMap<String, Zadanie>()

    /** razem = 0: postęp nieokreślony (pasek „kręci się”). */
    fun start(id: String, tytul: String, razem: Int = 0) { mapa[id] = Zadanie(id, tytul, 0, razem, "", System.currentTimeMillis()) }
    fun ustaw(id: String, gotowe: Int, razem: Int = -1, opis: String = "") {
        val z = mapa[id] ?: return
        z.gotowe = gotowe; if (razem >= 0) z.razem = razem; if (opis.isNotEmpty()) z.opis = opis
    }
    fun koniec(id: String) { mapa.remove(id) }
    fun lista(): List<Zadanie> = mapa.values.sortedBy { it.start }
}
