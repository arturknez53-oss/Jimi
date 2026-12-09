# Stan aplikacji Jimi (9.12.2026, gałąź razem)

Sekcja uzupełnia dokument „Jimi (Android): dokumentacja” (jego opis architektury kończy się na etapie 2). Stan z kodu:

- Aktywności: 22; usługi: 5; odbiorniki: 4.
- Zależności (build.gradle.kts): `androidx.media3:media3-exoplayer:1.4.1`, `androidx.media3:media3-session:1.4.1`, `com.google.android.gms:play-services-cast-framework:21.3.0`, `androidx.mediarouter:mediarouter:1.6.0`, `com.alphacephei:vosk-android:0.3.47`, `net.java.dev.jna:jna:5.13.0@aar`, `com.garmin.connectiq:ciq-companion-app-sdk:2.0.3@aar`.
- Dwa pakiety: `pl.artsoft.jimi` (aplikacja) i `pl.artsoft.rozmowki` (rozmówki angielsko-łotewskie, wbudowane).

## Uprawnienia (AndroidManifest.xml)
`READ_MEDIA_VIDEO`, `READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `INTERNET`, `READ_CONTACTS`, `READ_CALL_LOG`, `CALL_PHONE`, `ACCESS_COARSE_LOCATION`, `READ_CALENDAR`, `WRITE_CALENDAR`, `SET_ALARM`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `WAKE_LOCK`, `BLUETOOTH_CONNECT`, `BLUETOOTH`, `KILL_BACKGROUND_PROCESSES`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `SYSTEM_ALERT_WINDOW`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECEIVE_BOOT_COMPLETED`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE`, `ACCESS_FINE_LOCATION`, `ANSWER_PHONE_CALLS`, `WRITE_SETTINGS`, `WRITE_SECURE_SETTINGS`, `CHANGE_WIFI_MULTICAST_STATE`, `NEARBY_WIFI_DEVICES`

Uwaga: m.in. `WRITE_SECURE_SETTINGS` i `WRITE_SETTINGS` wymagają nadania przez ADB lub użytkownika (przełączanie karty SIM, ustawienia); `MANAGE_EXTERNAL_STORAGE` dla plików (biblioteczka, kopie).

## Aktywności
`UprawnienieActivity`, `MainActivity`, `UstawieniaActivity`, `ProgramyActivity`, `ObdActivity`, `GarminActivity`, `GryActivity`, `PasjansActivity`, `SzachyActivity`, `KrzyzowkaActivity`, `WarcabyActivity`, `OsadaActivity`, `SterowanieActivity`, `KomendyActivity`, `RadioActivity`, `AngielskiActivity`, `pl.artsoft.rozmowki.MainActivity`, `BiblioteczkaActivity`, `PrzepisyActivity`, `WifiActivity`, `PrzegladarkaActivity`, `OdtwarzaczMediaActivity`

## Usługi i odbiorniki
`PlayerService`, `LicznikJob`, `NasluchUsluga`, `JimiDostepnosc`, `JimiPowiadomienia`, `CzuwanieStraznik`, `ZegarekOdbiornik`, `PrzypomnienieOdbiornik`, `LebaraOdbiornik`

## Dane w assets
`DejaVuSans.ttf`, `daily.tsv`, `dtc_pl.json`, `food.tsv`, `greenhouse.tsv`, `health.tsv`, `hotel.tsv`, `interview.tsv`, `krzyzowka_hasla.tsv`, `ksiazki`, `kurs.json`, `lab.tsv`, `obd_pidy.json`, `office.tsv`, `osada`, `podrecznik`, `przepisy`, `school.tsv`, `shop.tsv`, `stacje.json`, `transport.tsv`, `travel.tsv`, `tv_kanaly.json`, `words.tsv`, `work.tsv`

## Rozbieżności względem dokumentu
- Dokument opisuje stan „etap 2” i „bez zewnętrznych bibliotek”; aplikacja ma od tego czasu m.in. moduły OBD, rozmówki, kurs angielskiego, radio (Media3), grę Osada, szachy, warcaby, pasjansa, krzyżówki, Garmin (aplikacja Garmin Connect IQ i most), Vosk.
- Numeracja etapów w dokumencie (3 = wyszukiwanie, 4 = pamięć, 5 = nawigacja, 6 = OBD) różni się od numeracji z `docs/MODULY.md` (etap 8 po scaleniu). Wiążące są commity i `docs/MODULY.md`.
