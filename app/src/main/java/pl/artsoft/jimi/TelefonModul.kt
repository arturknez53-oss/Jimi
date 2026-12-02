package pl.artsoft.jimi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.ContactsContract
import android.provider.Settings

/** Pakiet telefonu: latarka, głośność, bateria, Wi-Fi/Bluetooth/jasność (otwiera ustawienia), dzwonienie po nazwie. */
object TelefonModul : Modul {
    override val id = "telefon"
    override val nazwa = "Telefon"
    override val ikona = "📱"
    override val przyklady = listOf(
        "włącz latarkę / wyłącz latarkę",
        "głośniej / ciszej / głośność na 60 procent / wycisz",
        "ile mam baterii",
        "włącz wifi / bluetooth / jasność (otwiera ustawienia)",
        "zadzwoń do Marka / zadzwoń na numer 123456789"
    )

    private var latarka = false

    private fun nowa(c: Context, flaga: Int = Intent.FLAG_ACTIVITY_NEW_TASK) = Intent().addFlags(flaga)

    private fun ustawLatarke(c: Context, on: Boolean): String {
        val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return "Ten telefon nie ma latarki."
        cm.setTorchMode(id, on)
        latarka = on
        return if (on) "Latarka włączona." else "Latarka wyłączona."
    }

    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun procent(c: Context): Int {
        val a = audio(c)
        return a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    private fun zmienGlosnosc(c: Context, krok: Int): String {
        val a = audio(c)
        val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val nowa = (a.getStreamVolume(AudioManager.STREAM_MUSIC) + krok * Math.max(1, max / 7)).coerceIn(0, max)
        a.setStreamVolume(AudioManager.STREAM_MUSIC, nowa, 0)
        return "Głośność " + procent(c) + " procent."
    }

    private fun bateria(c: Context): String {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "Nie mogę odczytać baterii."
        val poziom = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val lad = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        return "Bateria $poziom procent" + (if (lad) ", ładuje się." else ".")
    }

    private fun ustawienia(c: Context, akcja: String, opis: String): String {
        c.startActivity(Intent(akcja).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Otwieram $opis. Android nie pozwala aplikacji przełączać tego samodzielnie."
    }

    internal fun brakUprawnien(c: Context): String {
        c.startActivity(Intent(c, UprawnienieActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Potrzebuję uprawnień do kontaktów i telefonu. Zezwól na ekranie i powtórz polecenie."
    }

    internal fun ma(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun zgodne(a: String, b: String): Boolean {
        val l = Math.min(a.length, b.length)
        if (l < 3) return a == b
        val need = Math.max(3, l - 2)
        var i = 0
        while (i < l && a[i] == b[i]) i++
        return i >= need
    }

    internal fun znajdzNumer(c: Context, imie: String): Pair<String, String>? {
        val q = Tekst.slowa(imie)
        if (q.isEmpty()) return null
        val k = c.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        ) ?: return null
        k.use {
            while (it.moveToNext()) {
                val nazwa = it.getString(0) ?: continue
                val t = Tekst.slowa(nazwa)
                if (q.all { w -> t.any { x -> zgodne(w, x) } }) return Pair(nazwa, it.getString(1) ?: continue)
            }
        }
        return null
    }

    private fun zadzwon(c: Context, numer: String, kto: String): String {
        val uri = Uri.parse("tel:" + Uri.encode(numer))
        return if (ma(c, Manifest.permission.CALL_PHONE)) {
            c.startActivity(Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Dzwonię do $kto."
        } else {
            c.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Wybieram numer: $kto. Naciśnij zieloną słuchawkę."
        }
    }

    override val polecenia: List<Polecenie> = listOf(
        Polecenie(Regex("^(?:jimi )?(?:wlacz|zapal|odpal) latark\\w*$|^(?:jimi )?latarka$")) { c, _ -> ustawLatarke(c, true) },
        Polecenie(Regex("^(?:jimi )?(?:wylacz|zgas|zgasn) latark\\w*$")) { c, _ -> ustawLatarke(c, false) },
        Polecenie(Regex("^(?:jimi )?(?:ustaw )?glosnosc (?:na )?(\\d{1,3})(?: procent| proc)?$")) { c, d ->
            val a = audio(c)
            val p = d.grupa(1).toInt().coerceIn(0, 100)
            a.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(a.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * p / 100f), 0)
            "Głośność " + procent(c) + " procent."
        },
        Polecenie(Regex("^(?:jimi )?(?:zrob )?(?:troche |duzo )?glosniej$|^(?:jimi )?(?:podglos|zwieksz glosnosc)$")) { c, _ -> zmienGlosnosc(c, 1) },
        Polecenie(Regex("^(?:jimi )?(?:zrob )?(?:troche |duzo )?ciszej$|^(?:jimi )?(?:sciszyc|scisz|zmniejsz glosnosc)$")) { c, _ -> zmienGlosnosc(c, -1) },
        Polecenie(Regex("^(?:jimi )?(?:wycisz|wylacz dzwiek)$")) { c, _ ->
            audio(c).setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0); "Wyciszone."
        },
        Polecenie(Regex("^(?:jimi )?(?:jaka (?:jest )?glosnosc|jak glosno)$")) { c, _ -> "Głośność " + procent(c) + " procent." },
        Polecenie(Regex("^(?:jimi )?(?:(?:ile|jaki|jaka|jak|sprawdz|podaj|powiedz)\\b.*\\b(?:bateri\\w*|akumulator\\w*|naladowan\\w*|procent\\w*)(?: .*)?|(?:stan|poziom) (?:mojej )?(?:baterii|naladowania)|bateria|czy sie laduje|czy telefon sie laduje|ile (?:mi )?zostalo baterii)$")) { c, _ -> bateria(c) },
        Polecenie(Regex("^(?:jimi )?(?:wlacz|wylacz|ustaw|zmien|otworz) wi ?fi$|^(?:jimi )?wi ?fi$")) { c, _ -> ustawienia(c, Settings.Panel.ACTION_WIFI, "panel Wi-Fi") },
        Polecenie(Regex("^(?:jimi )?(?:wlacz|wylacz|ustaw|zmien|otworz) bluetooth$|^(?:jimi )?bluetooth$")) { c, _ -> ustawienia(c, Settings.ACTION_BLUETOOTH_SETTINGS, "ustawienia Bluetooth") },
        Polecenie(Regex("^(?:jimi )?(?:ustaw|zmien|zwieksz|zmniejsz|otworz)? ?jasnosc(?: ekranu)?$")) { c, _ -> ustawienia(c, Settings.ACTION_DISPLAY_SETTINGS, "ustawienia ekranu") },
        Polecenie(Regex("^(?:jimi )?(?:zadzwon|dzwon|wykonaj telefon|polacz mnie) na numer ([0-9 +]{5,})$")) { c, d ->
            zadzwon(c, d.grupa(1).replace(" ", ""), d.grupa(1).trim())
        },
        Polecenie(Regex("^(?:jimi )?(?:zadzwon|dzwon|zatelefonuj|polacz mnie) do (.+)$")) { c, d ->
            if (!ma(c, Manifest.permission.READ_CONTACTS)) brakUprawnien(c)
            else {
                val imie = d.reszta(1)
                val w = znajdzNumer(c, imie)
                if (w == null) "Nie znalazłem w kontaktach: $imie." else zadzwon(c, w.second, w.first)
            }
        }
    )
}
