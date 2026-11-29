package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.os.Bundle

/** Niewidoczny ekran, który tylko prosi o uprawnienia do kontaktów i telefonu, po czym się zamyka. */
class UprawnienieActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE), 7)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        finish()
    }
}
