package pl.artsoft.jimi

import android.Manifest
import android.app.Activity
import android.os.Bundle

/** Niewidoczny ekran, który tylko prosi o uprawnienia (kontakty i telefon albo kalendarz), po czym się zamyka. */
class UprawnienieActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val lista = intent.getStringArrayExtra("uprawnienia")
            ?: arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
        requestPermissions(lista, 7)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        finish()
    }
}
