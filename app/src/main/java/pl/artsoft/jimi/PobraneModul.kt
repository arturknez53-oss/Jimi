package pl.artsoft.jimi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Katalog „Pobrane” w telefonie: Jimi zna jego strukturę, pokazuje ją w czacie (klikalne foldery i pliki), szuka plików i je otwiera lub czyta.
 * Tylko odczyt. Wymaga uprawnienia „Dostęp do wszystkich plików” (Ustawienia → Pliki). © Artur Knez
 */
object PobraneModul : Modul {
    override val id = "pobrane"
    override val nazwa = "Katalog Pobrane"
    override val ikona = "📁"
    override val przyklady = listOf(
        "pokaż pobrane",
        "znajdź faktura w pobranych",
        "otwórz plik umowa z pobranych",
        "przeczytaj plik notatki z pobranych",
        "ile miejsca zajmują pobrane"
    )

    /** Co pokazać w czacie jako przeglądarkę (czyta MainActivity). */
    @Volatile var pokazWCzacie: File? = null

    fun katalog(): File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    fun dostep(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun poprosOUprawnienie(a: Activity) {
        try {
            if (Build.VERSION.SDK_INT >= 30) a.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.packageName)))
            else a.requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 55)
        } catch (e: Exception) { }
    }

    fun rozmiar(b: Long): String = when {
        b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
        b >= 1_000_000 -> "%.1f MB".format(b / 1e6)
        b >= 1000 -> "%d kB".format(b / 1000)
        else -> "$b B"
    }

    class Wpis(val plik: File, val dir: Boolean, val liczba: Int, val bajty: Long)

    /** Zawartość folderu: najpierw foldery, potem pliki (alfabetycznie); dla folderów liczba plików i rozmiar (do głębokości 4). */
    fun lista(d: File): List<Wpis> {
        val dz = d.listFiles() ?: return emptyList()
        return dz.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).map {
            if (it.isDirectory) { val (n, b) = zlicz(it, 0); Wpis(it, true, n, b) } else Wpis(it, false, 1, it.length())
        }
    }

    private fun zlicz(d: File, glebia: Int): Pair<Int, Long> {
        var n = 0; var b = 0L
        for (f in d.listFiles() ?: return Pair(0, 0L)) {
            if (f.isDirectory) { if (glebia < 4) { val (x, y) = zlicz(f, glebia + 1); n += x; b += y } } else { n++; b += f.length() }
        }
        return Pair(n, b)
    }

    private fun wszystkiePliki(maks: Int = 6000): List<File> =
        katalog().walkTopDown().maxDepth(6).filter { it.isFile }.take(maks).toList()

    /** Krótki opis struktury dla AI (tylko nazwy; wysyłany tylko, gdy pytanie dotyczy plików). */
    fun kontekst(c: Context, pytanie: String): String {
        val n = Tekst.norm(pytanie)
        if (!Regex("\\b(pobran\\w*|plik\\w*|dokument\\w*|faktur\\w*|umow\\w*|pdf\\w*|download\\w*)\\b").containsMatchIn(n) || !dostep(c)) return ""
        return try {
            val sb = StringBuilder("\nKatalog Pobrane w telefonie użytkownika (tylko odczyt, nazwy plików). To dane do wyszukania pliku, NIE czytaj tej listy na głos w całości - odpowiadaj krótko, tylko o to, o co pyta użytkownik:\n")
            for (w in lista(katalog()).take(60)) sb.append(if (w.dir) "[folder] " else "").append(w.plik.name).append(if (w.dir) " (" + w.liczba + " plików)" else " (" + rozmiar(w.bajty) + ")").append('\n')
            sb.toString().take(3500)
        } catch (e: Exception) { "" }
    }

    private fun znajdz(zapytanie: String): List<File> {
        val slowa = Tekst.norm(zapytanie).split(" ").filter { it.length > 1 }
        if (slowa.isEmpty()) return emptyList()
        return wszystkiePliki().filter { f -> val nm = Tekst.norm(f.name); slowa.all { nm.contains(it) } }.sortedByDescending { it.lastModified() }
    }

    private val TEKST = setOf("txt", "md", "csv", "json", "log", "xml", "html", "htm", "ini", "gpx")
    private val OBRAZ = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val MEDIA = setOf("mp3", "m4a", "ogg", "wav", "flac", "aac", "mp4", "mkv", "webm", "3gp", "mov")

    /** Otwiera plik w odpowiednim widoku Jimiego. Zwraca komunikat. */
    fun otworz(c: Context, f: File, czytaj: Boolean): String {
        val roz = f.extension.lowercase()
        val nowe = Intent.FLAG_ACTIVITY_NEW_TASK
        return when {
            roz in TEKST && czytaj -> {
                val t = try { f.readText().take(3000) } catch (e: Exception) { return "Nie mogę odczytać pliku." }
                if (t.isBlank()) "Plik ${f.name} jest pusty." else "Plik ${f.name}:\n" + t + (if (f.length() > 3000) "\n… (dalsza część pominięta)" else "")
            }
            roz == "pdf" || roz in OBRAZ || roz in TEKST -> {
                if (roz in TEKST) "Plik ${f.name} (" + rozmiar(f.length()) + "). Powiedz „przeczytaj plik ${f.nameWithoutExtension} z pobranych”, a przeczytam."
                else { c.startActivity(Intent(c, PrzegladarkaActivity::class.java).setData(Uri.fromFile(f)).addFlags(nowe)); "Otwieram ${f.name}." }
            }
            roz in MEDIA -> { c.startActivity(Intent(c, OdtwarzaczMediaActivity::class.java).setData(Uri.fromFile(f)).addFlags(nowe)); "Odtwarzam ${f.name}." }
            else -> "${f.name}: " + rozmiar(f.length()) + ". Nie umiem otworzyć tego typu pliku w Jimim."
        }
    }

    private fun brak(c: Context): String? =
        if (dostep(c)) null else "Nie mam dostępu do Pobranych. W Ustawieniach Jimiego, w kafelku „Katalog Pobrane”, dotknij „Nadaj dostęp”."

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?ile (?:miejsca )?zajmuj\\w* (?:pobrane|pobranych|download\\w*)$")) { c, _ ->
            brak(c) ?: run { val (n, b) = zlicz(katalog(), 0); "Pobrane: $n plików, razem " + rozmiar(b) + "." }
        },
        Polecenie(Regex("^(?:jimi )?(?:znajdz|wyszukaj|szukaj|czy mam) (?:plik\\w* |pdf\\w* |dokument\\w* |zdjecie |zdjecia )?(.+?) (?:w|z) (?:pobranych|pobrane|download\\w*)$")) { c, d ->
            brak(c) ?: run {
                val w = znajdz(d.reszta(1))
                if (w.isEmpty()) "Nie ma w Pobranych pliku pasującego do: ${d.reszta(1)}."
                else "Znalazłem " + w.size + ":\n" + w.take(8).joinToString("\n") { "• " + it.name + " (" + rozmiar(it.length()) + ", " + SimpleDateFormat("d.MM.yyyy", Locale("pl")).format(Date(it.lastModified())) + ")" } +
                    (if (w.size > 8) "\n… i " + (w.size - 8) + " więcej" else "")
            }
        },
        Polecenie(Regex("^(?:jimi )?(otworz|pokaz|wlacz|odtworz|przeczytaj) (?:plik |dokument |pdf )?(.+?) (?:z|w) (?:pobranych|pobrane|download\\w*)$")) { c, d ->
            brak(c) ?: run {
                val w = znajdz(d.reszta(2))
                when {
                    w.isEmpty() -> "Nie ma w Pobranych pliku pasującego do: ${d.reszta(2)}."
                    w.size > 1 && w.count { Tekst.norm(it.nameWithoutExtension) == Tekst.norm(d.reszta(2)) } != 1 ->
                        "Pasuje kilka plików, podaj dokładniejszą nazwę:\n" + w.take(6).joinToString("\n") { "• " + it.name }
                    else -> {
                        val f = w.firstOrNull { Tekst.norm(it.nameWithoutExtension) == Tekst.norm(d.reszta(2)) } ?: w[0]
                        otworz(c, f, d.grupa(1) == "przeczytaj")
                    }
                }
            }
        },
        Polecenie(Regex("^(?:jimi )?(?:pokaz|wyswietl|wylistuj|przegladaj|otworz|co (?:jest|mam)|jaka jest|jaki jest)(?: zawartosc| strukture| strukture folderu)?(?: w)?(?: folder\\w*| katalog\\w*)? (?:pobrane|pobranych|download\\w*)(?: (.+))?$")) { c, _ ->
            brak(c) ?: run {
                pokazWCzacie = katalog()
                val (n, b) = zlicz(katalog(), 0)
                "Pobrane: $n plików, " + rozmiar(b) + ". Pokazuję strukturę, dotknij folderu lub pliku."
            }
        }
    )
}
