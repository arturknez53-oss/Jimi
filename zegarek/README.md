# Jimi na zegarek Garmin Fenix 8 (Connect IQ)

Aplikacja na zegarek: menu poleceń (Stop, Która godzina, Minutnik…) i ekran z odpowiedzią Jimiego.
Polecenie leci przez Garmin Connect na telefon do Jimiego, odpowiedź wraca na ekran zegarka z wibracją.
Zegarek: Fenix 8 47 mm (`fenix847mm`). © Artur Knez

## Jednorazowa instalacja na laptopie (Windows)
1. Zainstaluj Connect IQ SDK (developer.garmin.com/connect-iq/sdk, SDK Manager) i VS Code z rozszerzeniem „Monkey C”.
2. W VS Code: Ctrl+Shift+P, „Monkey C: Verify Installation”, potem „Monkey C: Generate a Developer Key”.
3. Sklonuj/pobierz repo Jimi (gałąź `razem`), otwórz w VS Code folder `zegarek`.

## Zbudowanie i wgranie
1. Ctrl+Shift+P, „Monkey C: Build for Device”, wybierz `fenix847mm`. Powstaje plik `bin\jimi.prg` (lub `zegarek.prg`).
2. Podłącz zegarek kablem USB. W Eksploratorze: Ten komputer, fenix 8, Internal Storage, `GARMIN\Apps`.
3. Skopiuj tam plik `.prg`, odłącz zegarek, poczekaj aż się zrestartuje widok. Aplikacja „Jimi” jest na liście aplikacji (przytrzymaj przycisk GÓRA/START).

## Po stronie telefonu
W Jimim: Ustawienia, Zegarek Garmin, włącz „Aplikacja Jimi na zegarku (Connect IQ)”. Garmin Connect musi działać w tle,
a Jimi musi żyć (otwarty albo Czuwanie włączone). Aplikacja zegarka wysyła wtedy polecenia do Jimiego.
