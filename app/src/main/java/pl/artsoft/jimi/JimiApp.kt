package pl.artsoft.jimi

import android.app.Application
import java.io.File

/** Zapisuje ślad awarii do pliku, żeby przy następnym starcie można go pokazać. © Artur Knez */
class JimiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TlumaczModul.wczytajTryb(this)
        val stary = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { w, e ->
            try {
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                File(filesDir, "awaria.txt").writeText(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + "\n" + sw.toString().take(3500))
            } catch (x: Throwable) { }
            stary?.uncaughtException(w, e)
        }
    }

    companion object {
        fun zapiszBlad(ctx: android.content.Context, e: Throwable) {
            try { val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw)); File(ctx.filesDir, "awaria.txt").writeText("(przechwycony)\n" + sw.toString().take(3500)) } catch (x: Throwable) { }
        }
    }
}
