# Telefon: most do zegarka

`ZegarekMost.kt` (Garmin ciq-companion-app-sdk): odbiera wiadomości z zegarka i wysyła odpowiedzi.
- `c:"menu"`: odsyła listę poleceń (`MENU_DOMYSLNE` lub własna z Ustawień).
- `a`/`i`/`d`/`e`: składa nagranie z kawałków (`Nagranie`, obsługa ByteArray, base64, List, Array), co ok. 5 s wysyła częściowe rozpoznanie na ekran zegarka, po końcu odpowiedź „Usłyszałem: …” i wynik polecenia. Gdy kawałków brakuje po ok. 6 s, zegarek dostaje komunikat o niekompletnym nagraniu.
- `t`: zwykłe polecenie tekstowe.
- Rozpoznawanie: Groq Whisper `whisper-large-v3-turbo`, język pl, klucz Groq z Ustawień.
- Czytanie odpowiedzi: `ZegarekGlos.kt` kieruje dźwięk przez Bluetooth (API 31+: `setCommunicationDevice` na urządzenie BLUETOOTH_SCO/BLE_HEADSET, tryb komunikacji; starsze: `startBluetoothSco`), awaryjnie `Mowa.powiedz` z głośnika telefonu.

## Ustawienia w Jimim (Ustawienia → Zegarek Garmin)
Włącznik aplikacji na zegarku (Connect IQ), przycisk „Polecenia w menu zegarka” (wiersze „Etykieta|polecenie”), przełącznik czytania odpowiedzi na głos (`zegarek_mow`, domyślnie włączony). Pasek stanu pokazuje „Ostatnio od zegarka: …” i „Głos na zegarku: …” (diagnostyka urządzeń audio).

## Stan na 9.12.2026
Dyktowanie z zegarka działa (build 368+). Odpowiedź głosowa na głośniku zegarka: zaimplementowana (build 369/370), ale w teście odpowiedział telefon; czeka na wynik diagnostyki „Głos na zegarku”. Wymaga Garmin Connect w tle i otwartego Jimiego albo włączonego czuwania.
