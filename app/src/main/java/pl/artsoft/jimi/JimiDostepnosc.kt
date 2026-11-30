package pl.artsoft.jimi

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Usługa dostępności: wykonuje polecenia Jimiego na ekranie (przyciski systemu, klikanie po nazwie,
 * przewijanie, wpisywanie, odczyt ekranu, kafelki szybkich ustawień). Działa tylko na polecenie. © Artur Knez
 */
class JimiDostepnosc : AccessibilityService() {

    override fun onServiceConnected() {
        inst = this
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (inst === this) inst = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (inst === this) inst = null
        super.onDestroy()
    }

    // ---------- okna i drzewo ekranu ----------

    private fun korzenie(): List<AccessibilityNodeInfo> {
        val l = ArrayList<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { l.add(it) }
        try {
            for (w in windows) {
                val r = w.root ?: continue
                if (l.none { it == r }) l.add(r)
            }
        } catch (e: Exception) {
        }
        return l
    }

    fun naWierzchuJimi(): Boolean = rootInActiveWindow?.packageName?.toString() == packageName

    fun pakietNaWierzchu(): String? = rootInActiveWindow?.packageName?.toString()

    fun tekstyEkranu(max: Int = 50): List<String> {
        val out = ArrayList<String>()
        val r = rootInActiveWindow ?: return out
        zbierz(r, out, max, 0)
        return out
    }

    private fun zbierz(n: AccessibilityNodeInfo?, out: MutableList<String>, max: Int, g: Int) {
        if (n == null || out.size >= max || g > 30) return
        val t = (n.text ?: n.contentDescription)?.toString()?.trim()
        if (!t.isNullOrEmpty() && n.isVisibleToUser && (out.isEmpty() || out[out.size - 1] != t)) out.add(t)
        for (i in 0 until n.childCount) zbierz(n.getChild(i), out, max, g + 1)
    }

    /** Najlepiej pasujący widoczny element: dokładny > zaczyna się > zawiera (tekst bez ogonków). */
    private fun znajdz(korzenie: List<AccessibilityNodeInfo>, szukane: List<String>): AccessibilityNodeInfo? {
        var najlepszy: AccessibilityNodeInfo? = null
        var ocena = 0
        var licznik = 0
        for (k in korzenie) {
            val kolejka = kotlin.collections.ArrayDeque<AccessibilityNodeInfo>()
            kolejka.add(k)
            while (kolejka.isNotEmpty() && licznik < 4000) {
                val n = kolejka.removeFirst()
                licznik++
                val surowy = listOfNotNull(n.text?.toString(), n.contentDescription?.toString()).joinToString(" ")
                if (surowy.isNotEmpty() && n.isVisibleToUser) {
                    val t = Tekst.norm(surowy)
                    for (s in szukane) {
                        if (s.isEmpty()) continue
                        val o = when {
                            t == s -> 4
                            t.startsWith("$s ") || t.startsWith(s) -> 3
                            t.contains(s) -> 2
                            else -> 0
                        }
                        if (o > ocena) {
                            ocena = o
                            najlepszy = n
                        }
                    }
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { kolejka.add(it) }
            }
        }
        return najlepszy
    }

    // ---------- działania ----------

    fun global(akcja: Int): Boolean = performGlobalAction(akcja)

    fun stuknij(x: Float, y: Float): Boolean {
        val p = Path()
        p.moveTo(x, y)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 70)).build()
        return dispatchGesture(g, null, null)
    }

    private fun przeciagnij(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val p = Path()
        p.moveTo(x1, y1)
        p.lineTo(x2, y2)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build()
        return dispatchGesture(g, null, null)
    }

    private fun kliknijWezel(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        var g = 0
        while (x != null && g < 8) {
            if (x.isClickable && x.isEnabled && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            x = x.parent
            g++
        }
        val r = Rect()
        n.getBoundsInScreen(r)
        return r.width() > 0 && r.height() > 0 && stuknij(r.exactCenterX(), r.exactCenterY())
    }

    /** Klika element o podanej nazwie (tekst lub opis). Zwraca true, gdy się udało. */
    fun kliknijTekst(fraza: String): Boolean {
        val s = Tekst.norm(fraza)
        if (s.isEmpty()) return false
        val w = znajdz(korzenie(), listOf(s)) ?: return false
        return kliknijWezel(w)
    }

    fun przewin(dol: Boolean, poziomo: Boolean = false): Boolean {
        val kor = rootInActiveWindow
        if (kor != null) {
            val p = pierwszyPrzewijalny(kor, 0)
            if (p != null) {
                val akcja = if (dol || poziomo && dol) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                if (p.performAction(akcja)) return true
            }
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        return if (poziomo) {
            if (dol) przeciagnij(w * 0.8f, h / 2, w * 0.2f, h / 2) else przeciagnij(w * 0.2f, h / 2, w * 0.8f, h / 2)
        } else {
            if (dol) przeciagnij(w / 2, h * 0.72f, w / 2, h * 0.28f) else przeciagnij(w / 2, h * 0.28f, w / 2, h * 0.72f)
        }
    }

    private fun pierwszyPrzewijalny(n: AccessibilityNodeInfo?, g: Int): AccessibilityNodeInfo? {
        if (n == null || g > 25) return null
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val r = pierwszyPrzewijalny(n.getChild(i), g + 1)
            if (r != null) return r
        }
        return null
    }

    /** Dopisuje tekst w aktywnym polu tekstowym. */
    fun wpisz(tekst: String): Boolean {
        val f = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val stary = if (f.isShowingHintText) "" else (f.text?.toString() ?: "")
        val b = Bundle()
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, stary + tekst)
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
    }

    /** Zatwierdza pole tekstowe (klawisz Enter/Szukaj klawiatury). Wymaga Androida 11+. */
    fun enter(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val f = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    /** Otwiera szybkie ustawienia i dotyka kafelka o jednej z etykiet. Etykiety już bez ogonków. */
    fun przelaczKafel(etykiety: List<String>): Boolean {
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        var w: AccessibilityNodeInfo? = null
        for (i in 0 until 9) {
            Thread.sleep(300)
            w = znajdz(korzenie(), etykiety)
            if (w != null) break
        }
        if (w == null) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return false
        }
        val ok = kliknijWezel(w)
        Thread.sleep(450)
        performGlobalAction(GLOBAL_ACTION_BACK)
        return ok
    }

    companion object {
        @Volatile
        var inst: JimiDostepnosc? = null

        fun dziala(): Boolean = inst != null

        private fun nazwy(c: Context): List<String> {
            val k = ComponentName(c, JimiDostepnosc::class.java)
            return listOf(k.flattenToString(), k.flattenToShortString())
        }

        /** Czy usługa jest zaznaczona w ustawieniach systemu (mogła jeszcze się nie połączyć). */
        fun wlaczona(c: Context): Boolean {
            val v = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val ja = nazwy(c)
            return v.split(':').any { w -> ja.any { it.equals(w, true) } }
        }

        fun maUprawnienieSecure(c: Context): Boolean =
            c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

        /** Włącza usługę bez klikania w ustawieniach, o ile nadano uprawnienie przez ADB. */
        fun wlaczAuto(c: Context): Boolean {
            if (!maUprawnienieSecure(c)) return false
            return try {
                val cr = c.contentResolver
                val nazwa = nazwy(c)[0]
                val teraz = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
                if (!wlaczona(c)) {
                    val nowe = if (teraz.isBlank()) nazwa else "$teraz:$nazwa"
                    Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, nowe)
                }
                Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                true
            } catch (e: Exception) {
                false
            }
        }

        /** Czeka (do ok. 3 s) aż usługa się połączy. Wątek tła. */
        fun poczekaj(): JimiDostepnosc? {
            for (i in 0 until 10) {
                inst?.let { return it }
                try {
                    Thread.sleep(300)
                } catch (e: InterruptedException) {
                    return null
                }
            }
            return inst
        }
    }
}
