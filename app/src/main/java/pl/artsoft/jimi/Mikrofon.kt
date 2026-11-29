package pl.artsoft.jimi

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Mikrofon słuchawek Bluetooth: gdy są podłączone słuchawki z mikrofonem (profil rozmów), Jimi słucha przez nie,
 * a nie przez mikrofon telefonu. Cena: w czasie słuchania słuchawki grają jakością rozmowy.
 */
object Mikrofon {
    private var wlaczony = false

    fun uzyj(c: Context, wlacz: Boolean) {
        if (!Ustawienia.mikrofonSluchawek(c)) return
        val a = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (wlacz) {
                if (wlaczony) return
                if (Build.VERSION.SDK_INT >= 31) {
                    val d = a.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    } ?: return
                    wlaczony = a.setCommunicationDevice(d)
                } else if (a.isBluetoothScoAvailableOffCall) {
                    @Suppress("DEPRECATION") a.startBluetoothSco()
                    @Suppress("DEPRECATION") a.isBluetoothScoOn = true
                    wlaczony = true
                }
            } else if (wlaczony) {
                if (Build.VERSION.SDK_INT >= 31) a.clearCommunicationDevice()
                else {
                    @Suppress("DEPRECATION") a.stopBluetoothSco()
                    @Suppress("DEPRECATION") a.isBluetoothScoOn = false
                }
                wlaczony = false
            }
        } catch (e: Exception) { wlaczony = false }
    }
}
