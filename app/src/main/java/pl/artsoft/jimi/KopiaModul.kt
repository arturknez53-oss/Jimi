package pl.artsoft.jimi

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Kopia zapasowa Jimiego (tylko kafelki w Ustawieniach, bez poleceń głosowych): pełna (wszystkie dane) i przyrostowa (tylko pliki zmienione od ostatniej kopii).
 * Zapis: Pobrane/JimiKopie (widoczne w Moje pliki i po USB), skąd kopiujesz w bezpieczne miejsce. Klucze API NIE trafiają do kopii. © Artur Knez
 */
object KopiaModul : Modul {
    override val id = "kopia"
    override val nazwa = "Kopia zapasowa"
    override val ikona = "💾"
    override val przyklady = listOf("zrób kopię zapasową", "zrób kopię przyrostową", "kiedy była kopia zapasowa")

    private const val ZIP_MIME = "application/zip"

    private fun czasTeraz() = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())

    private fun prefsNazwy(c: Context): List<String> {
        val d = File(c.applicationInfo.dataDir, "shared_prefs")
        return (d.list() ?: emptyArray()).filter { it.endsWith(".xml") }.map { it.removeSuffix(".xml") }
    }

    private fun prefsJson(c: Context, nazwa: String): JSONObject {
        val o = JSONObject()
        for ((k, v) in c.getSharedPreferences(nazwa, Context.MODE_PRIVATE).all) {
            if (k.startsWith("klucz_") || k.contains("haslo", true) || k.contains("token", true)) continue   // sekrety zostają tylko w telefonie
            val e = JSONObject()
            when (v) {
                is Boolean -> { e.put("t", "b"); e.put("v", v) }
                is Int -> { e.put("t", "i"); e.put("v", v) }
                is Long -> { e.put("t", "l"); e.put("v", v) }
                is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                is String -> { e.put("t", "s"); e.put("v", v) }
                is Set<*> -> { e.put("t", "set"); e.put("v", JSONArray(v.map { it.toString() })) }
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    /** Wykonuje kopię (wątek tła). Zwraca opis wyniku. */
    fun wykonaj(c: Context, pelna: Boolean): String {
        val ust = c.getSharedPreferences("jimi_kopia", Context.MODE_PRIVATE)
        val ostatnia = ust.getLong("ostatnia", 0L)
        if (!pelna && ostatnia == 0L) return "Nie ma jeszcze pełnej kopii. Zrób najpierw pełną."
        val nazwaPliku = "Jimi_" + (if (pelna) "pelna" else "przyrost") + "_" + czasTeraz() + ".zip"
        val start = System.currentTimeMillis()
        var plikow = 0
        val sink = otworzWyjscie(c, nazwaPliku) ?: return "Nie udało się utworzyć pliku kopii."
        ZipOutputStream(sink.first).use { z ->
            val man = JSONObject(); man.put("typ", if (pelna) "pelna" else "przyrost"); man.put("czas", start); man.put("poprzednia", ostatnia)
            val wszystkie = JSONArray()
            c.filesDir.walkTopDown().filter { it.isFile && it.name != WiadomosciLog.PLIK }.forEach { f ->
                val rel = f.relativeTo(c.filesDir).path
                wszystkie.put(rel)
                if (pelna || f.lastModified() > ostatnia) {
                    z.putNextEntry(ZipEntry("files/$rel")); f.inputStream().use { it.copyTo(z) }; z.closeEntry(); plikow++
                }
            }
            for (n in prefsNazwy(c)) {
                val j = prefsJson(c, n)
                if (j.length() == 0) continue
                z.putNextEntry(ZipEntry("prefs/$n.json")); z.write(j.toString().toByteArray()); z.closeEntry()
            }
            man.put("pliki_obecne", wszystkie)
            z.putNextEntry(ZipEntry("manifest.json")); z.write(man.toString(1).toByteArray()); z.closeEntry()
        }
        ust.edit().putLong("ostatnia", start).putString("uri", sink.second).putString("nazwa", nazwaPliku)
            .apply { if (pelna) putLong("pelna", start) }.apply()
        val rozm = sink.third()
        return (if (pelna) "Pełna kopia gotowa" else "Kopia przyrostowa gotowa") + ": $plikow plików" + (if (rozm > 0) ", " + (rozm / 1024) + " kB" else "") +
            ".\nPlik: $nazwaPliku\nMiejsce: " + (if (Build.VERSION.SDK_INT >= 29) "Pobrane/JimiKopie" else "Android/data/pl.artsoft.jimi/files/kopie") +
            "\nSkopiuj go w bezpieczne miejsce. Klucze API nie są w kopii."
    }

    private class Wyjscie(val first: java.io.OutputStream, val second: String, val rozmiar: () -> Long) {
        operator fun component1() = first
        operator fun component2() = second
        fun third() = rozmiar()
    }

    private fun otworzWyjscie(c: Context, nazwa: String): Wyjscie? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues()
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, nazwa)
                cv.put(MediaStore.MediaColumns.MIME_TYPE, ZIP_MIME)
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/JimiKopie")
                val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return null
                val os = c.contentResolver.openOutputStream(uri) ?: return null
                Wyjscie(os, uri.toString()) { try { c.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L } catch (e: Exception) { 0L } }
            } else {
                val d = File(c.getExternalFilesDir(null), "kopie"); d.mkdirs()
                val f = File(d, nazwa)
                Wyjscie(f.outputStream(), Uri.fromFile(f).toString()) { f.length() }
            }
        } catch (e: Exception) { null }
    }

    /** Przywraca dane z wybranego pliku zip (najpierw pełna, potem kolejne przyrostowe). Wątek tła. */
    fun przywroc(c: Context, u: Uri): String {
        var plikow = 0; var ustawien = 0
        try {
            ZipInputStream(c.contentResolver.openInputStream(u)!!).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val n = e.name
                    if (n.startsWith("files/")) {
                        val rel = n.removePrefix("files/")
                        val cel = File(c.filesDir, rel)
                        if (!cel.canonicalPath.startsWith(c.filesDir.canonicalPath)) { e = z.nextEntry; continue }   // ochrona przed ../
                        cel.parentFile?.mkdirs(); cel.outputStream().use { z.copyTo(it) }; plikow++
                    } else if (n.startsWith("prefs/") && n.endsWith(".json")) {
                        val nazwa = n.removePrefix("prefs/").removeSuffix(".json")
                        val j = JSONObject(String(z.readBytes()))
                        val ed = c.getSharedPreferences(nazwa, Context.MODE_PRIVATE).edit()
                        for (k in j.keys()) {
                            if (k.startsWith("klucz_")) continue
                            val o = j.getJSONObject(k); val v = o.get("v")
                            when (o.getString("t")) {
                                "b" -> ed.putBoolean(k, o.getBoolean("v"))
                                "i" -> ed.putInt(k, o.getInt("v"))
                                "l" -> ed.putLong(k, o.getLong("v"))
                                "f" -> ed.putFloat(k, o.getDouble("v").toFloat())
                                "s" -> ed.putString(k, o.getString("v"))
                                "set" -> { val a = o.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                            }
                            ustawien++
                        }
                        ed.apply()
                    }
                    e = z.nextEntry
                }
            }
        } catch (e: Exception) { return "Nie udało się przywrócić: " + (e.message ?: "błąd pliku") }
        return "Przywrócono $plikow plików i $ustawien ustawień. Uruchom Jimiego ponownie, żeby wszystko się wczytało."
    }

    fun status(c: Context): String {
        val u = c.getSharedPreferences("jimi_kopia", Context.MODE_PRIVATE)
        val o = u.getLong("ostatnia", 0L)
        if (o == 0L) return "Nie robiono jeszcze kopii zapasowej."
        val f = SimpleDateFormat("d.MM.yyyy HH:mm", Locale("pl", "PL"))
        val p = u.getLong("pelna", 0L)
        return "Ostatnia kopia: " + f.format(Date(o)) + " (" + (u.getString("nazwa", "") ?: "") + ")" + (if (p > 0) ". Ostatnia pełna: " + f.format(Date(p)) else "")
    }

    fun ostatniUri(c: Context): Uri? = c.getSharedPreferences("jimi_kopia", Context.MODE_PRIVATE).getString("uri", null)?.let { Uri.parse(it) }

    override val polecenia: List<Polecenie> = emptyList()   // kopię robisz sam, w Ustawieniach (bez poleceń głosowych)
}
