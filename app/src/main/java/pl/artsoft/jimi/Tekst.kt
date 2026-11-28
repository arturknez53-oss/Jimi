package pl.artsoft.jimi

import java.text.Normalizer
import java.util.Locale

/** Normalizacja tekstu do dopasowywania poleceń: małe litery, bez ogonków, tylko a-z, 0-9 i pojedyncze spacje. */
object Tekst {

    /** Tekst znormalizowany oraz mapa: indeks znaku w [n] -> indeks w oryginale (do wyciągania treści z polskimi znakami). */
    class Norm(val n: String, val mapa: IntArray)

    fun norm(s: String): String = normMap(s).n

    fun normMap(s: String): Norm {
        val sb = StringBuilder()
        val idx = ArrayList<Int>()
        for (i in s.indices) {
            val ch = s[i].lowercaseChar()
            val z: Char = if (ch == 'ł') 'l' else Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)[0]
            if (z in 'a'..'z' || z in '0'..'9') {
                sb.append(z)
                idx.add(i)
            } else if (sb.isNotEmpty() && sb[sb.length - 1] != ' ') {
                sb.append(' ')
                idx.add(i)
            }
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
            sb.setLength(sb.length - 1)
            idx.removeAt(idx.size - 1)
        }
        return Norm(sb.toString(), idx.toIntArray())
    }

    fun slowa(s: String): List<String> = norm(s).split(" ").filter { it.isNotEmpty() }

    @Suppress("unused")
    private val pl = Locale("pl", "PL")
}
