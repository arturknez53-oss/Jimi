# Jimi na Garmin fenix 8

Folder `zegarek/` (Connect IQ, Monkey C, SDK 9.3.1). Urządzenie `fenix847mm`, minApiLevel 6.0.3, uprawnienia: Communications, AudioInput, Positioning. UUID aplikacji: `b86187ae-0cba-4d95-bdcd-c6e07aac579a`.

## Pliki
- `JimiApp.mc`: start, tworzy menu, prosi telefon o listę poleceń (`{"c":"menu"}`), odbiera `{"m":[…]}` (lista) i `{"t":"…"}` (tekst odpowiedzi).
- `JimiMenu.mc`: `MenuPolecen` (Menu2): „Mów”, polecenia z telefonu („Etykieta|polecenie”), polecenia lokalne („na zegarku”), „O programie” (© Artur Knez). Tytuł z ikoną Jimi.
- `Dyktando.mc`: nagranie `Audio.Capture` (Ogg/Opus 16 kHz mono, maks. 9 s), wysyłka strumieniem.
- `Lokalne.mc`: godzina i data, bateria, kroki i kalorie, tętno, pogoda (z telefonu), GPS, minutnik 5 i 15 min, stoper.
- `Ekran.mc`: ekran odpowiedzi (wibracja), stuknięcie kończy nagranie, Wstecz anuluje.

## Protokół zegarek → telefon
- polecenie: `{"t": "<polecenie>"}`
- kawałek nagrania: `{"a": sesja, "i": numer, "d": "<base64>"}` (kawałki do 600 bajtów surowych; surowy `ByteArray` w payloadzie dochodził pusty, stąd base64)
- koniec: `{"a": sesja, "i": liczba_kawałków, "e": 1}`

## Ograniczenia zegarka
Aplikacja Connect IQ nie zmienia ustawień systemu (jasność, Nie przeszkadzać, budzik), nie odtwarza mowy (tylko sygnały), nie rozpoznaje polskiej mowy lokalnie. Wbudowany asystent Garmina („OK Garmin”) działa po angielsku. Skompilowany `.prg` bez źródeł nie da się edytować.

## Budowa i wgranie
VS Code z rozszerzeniem Monkey C, „Build for Device” `fenix847mm`, plik `.prg` do `GARMIN\Apps` na zegarku. Błędy kompilacji (z dnia): `getItemCount` w Menu2 nie istnieje (licznik `ile`), interfejs odbiornika nagrania wymaga typów `onData(ByteArray)` i `onError(Audio.Capture.Error)`.
