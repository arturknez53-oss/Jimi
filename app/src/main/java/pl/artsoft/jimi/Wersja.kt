package pl.artsoft.jimi

import android.content.Context

/** Numer wersji (etap i kompilacja) oraz informacja o prawach autorskich. */
object Wersja {

    const val PRAWA = "© 2026 Artur Knez"

    /** Np. "etap3 kompilacja 12" (z versionName ustawianego w build.gradle.kts). */
    fun numer(c: Context): String {
        return try {
            c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
    }

    fun napis(c: Context): String = "Jimi · " + numer(c) + " · " + PRAWA
}
