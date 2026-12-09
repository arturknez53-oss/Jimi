# Jimi na zegarek Garmin Fenix 8 (Connect IQ)

Aplikacja na zegarek: przycisk „Mów” (nagranie z mikrofonu zegarka), menu poleceń z listy ustawianej w Jimim na telefonie
i ekran z odpowiedzią Jimiego. Polecenie leci przez Garmin Connect na telefon, odpowiedź wraca na ekran zegarka z wibracją
i jest czytana na głos z telefonu.

Mów: nagranie (do 9 s, koniec stuknięciem ekranu albo START) idzie na telefon, Jimi rozpoznaje mowę przez Groq (klucz Groq w Ustawieniach
Jimiego) i wykonuje polecenie. Wymaga SDK Connect IQ 9.3 lub nowszego i uprawnienia mikrofonu dla aplikacji.
Lista poleceń: w Jimim, Ustawienia, Zegarek Garmin, Polecenia w menu zegarka (nie trzeba nic kompilować).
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


Polecenia lokalne (bez telefonu i internetu): godzina i data, bateria, kroki i kalorie, tętno, pogoda (dane z telefonu), pozycja GPS, minutnik 5 i 15 min, stoper.
Minutnik działa, gdy aplikacja Jimi jest otwarta na zegarku. Zegarek nie pozwala aplikacjom zmieniać swoich ustawień (jasność, nie przeszkadzać, budzik systemowy).
