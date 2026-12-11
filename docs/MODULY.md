# Jimi (Android): dokumentacja

© 2026 Artur Knez · repo `arturknez53-oss/Jimi` · pakiet `pl.artsoft.jimi` · budowanie: GitHub Actions
Stan: etap 8, po scaleniu (28.11.2026).

## 1. Jak działa polecenie
1. Tekst (wpisany lub z mikrofonu) trafia najpierw do notatek lokalnych (`Pamiec`, gdy notatki nie idą do AI),
   potem do `Moduly.sprobuj()`. Moduły sprawdzają wzorce na tekście znormalizowanym (małe litery, bez ogonków).
   Pierwsze trafienie wykonuje się w telefonie, bez AI i bez limitów.
2. Gdy nic nie pasuje, pytanie idzie do AI: Claude (opcjonalnie) → Gemini → Groq → OpenRouter.
3. AI może dodać znaczniki akcji: `[[uruchom: …]]`, `[[timer: …]]`, `[[budzik: …]]`, `[[szukaj: …]]`, `[[otworz: …]]`
   (z potwierdzeniem), `[[zapamietaj: …]]`, `[[przypomnij: RRRR-MM-DD GG:MM | tekst]]`.
4. To samo dzieje się w czuwaniu w tle (`NasluchUsluga`), z wyjątkiem `[[otworz]]`: adresów www nie otwiera bez aplikacji na ekranie.

## 2. Co jest w aplikacji

| Funkcja | Pliki | Co robi |
|---|---|---|
| Czat, głos, AI | `MainActivity`, `Ai`, `Akcje`, `Ustawienia*` | Czat, mikrofon, czytanie odpowiedzi, przełączanie dostawców AI, klucze w ⚙ |
| Wersja i prawa | `Wersja` | Etap, numer kompilacji, „© Artur Knez” |
| Notatki i przypomnienia | `Pamiec` | „zapamiętaj…”, „zapomnij…”, przypomnienia z powiadomieniem, przywracane po restarcie; notatki mogą trafiać do AI (ustawienie w ⚙) |
| Czuwanie na hasło „Jimi” | `Nasluch`, `NasluchUsluga` | Dwa stany: czuwa (słucha poleceń) i śpi (tylko hasło „Jimi”, po 3,5 min ciszy). Usługa w tle działa też przy wyłączonym ekranie |
| Programy (☰) | `Moduly`, `ProgramyActivity` | Rejestr modułów, ekran z listą programów |
| Muzyka | `MuzykaModul` | „puść muzykę” otwiera Samsung Music (`com.sec.android.app.music`, zmiana w ⚙) i wysyła klawisz „odtwarzaj”; pauza, wznów, następny, poprzedni |
| Radio | `RadioModul`, `RadioActivity`, `Stacje`, `Odtwarzacz`, `PlayerService` | 20 stacji PL/NL (`assets/stacje.json`), własne stacje z testem adresu, gra w tle (Media3) |
| Telewizja | `TelewizjaModul` | Otwiera `pilot.wp.pl/program/<kanał>` (`assets/tv_kanaly.json`, adresy zgadnięte) |
| Dowcipy | `DowcipyModul` | Baza z Hugging Face (MIT), „pobierz dowcipy”, potem offline, filtr rodzinny |
| Nawigacja | `NawigacjaModul` | Uruchamia Twoją aplikację (nazwa w ⚙); cel przekazuje tylko, gdy aplikacja obsługuje `geo:` |
| Tłumacz | `TlumaczModul`, `Mowa` | „przetłumacz na angielski …”, „jak powiedzieć … po niemiecku”, wynik czytany w języku docelowym (11 języków) |
| Angielski | `AngielskiModul`, `AngielskiActivity` | Quiz słówek z wymową, 3 poziomy (słówka własne, nie z kursu CM5) |
| OBD (auto, moduły Suzuki) | `ObdKwp` | Moduły Grand Vitara II przez KWP: ABS/ESP, 4WD, SRS, BCM, Panel nawiewu (kody i dane na żywo), „sprawdź samochód” (kody + drzwi + pas). Biała lista komend jak Jimi na CM5: usługi 18, 1A, 3E, 82 oraz 21 tylko dla par moduł/ramka z OBDscan; kasowania, zapisu i kodowania nie ma |
| OBD (auto) | `Obd`, `ObdModul`, `ObdActivity` | Adapter ELM327 przez Bluetooth: obroty, prędkość, temperatura, obciążenie, napięcie na żywo; odczyt i kasowanie błędów (kasowanie tylko przyciskiem, z potwierdzeniem) |
| Dane komórkowe | `LicznikDanych`, `DaneModul` | Licznik per SIM (Lebara/Plus), limit, ostrzeżenie przy 5%, próba przełączenia karty |

## 3. Jak dodać nowy moduł
1. Utwórz `XxxModul.kt` z `object XxxModul : Modul` (id, nazwa, ikona, przykłady, lista `Polecenie`).
2. Dopisz go do `Moduly.wszystkie` (kolejność ma znaczenie, pierwszy pasujący wygrywa).
3. Polecenie zwraca tekst odpowiedzi albo `null` („to nie moje, szukaj dalej”). Wołane w wątku tła.
4. Moduł pojawia się sam w ☰. Własny ekran: nadpisz `otworz(activity)` i dopisz aktywność w manifeście.

## 4. Odtwarzacz
Jeden ExoPlayer na proces, sesja multimedialna z powiadomieniem. `Odtwarzacz.graj(c, url, nazwa)` i `stop()` można wołać
z dowolnego wątku. Z niego skorzystają później miś, TV i muzyka z gier.

## 5. Ruch http
`res/xml/network_security_config.xml` zezwala na ruch nieszyfrowany (stacje radiowe), ale hosty AI i Hugging Face są tylko po https,
więc klucze API nigdy nie idą po http.

## 6. Dane lokalne
Klucze API, ustawienia, notatki, przypomnienia, stacje własne, baza dowcipów i licznik danych są tylko w telefonie.
Dziennik rozpoznawania mowy w tym wydaniu nie istnieje (był tylko na starej gałęzi, nie został scalony).

## 7. Znane ograniczenia i do sprawdzenia na S23
- Samsung Music, radio, TV i nasłuch przy grającym radiu: niesprawdzone na telefonie (radio może zagłuszać hasło „Jimi”).
- Adresy kanałów TV zgadnięte; potrzebna lista z CM5.
- Przełączenie karty SIM zwykle nie jest dozwolone dla aplikacji, wtedy otwierają się ustawienia.
- Gdy gra muzyka lub radio, nasłuch na hasło „Jimi” jest wstrzymany (rozpoznawanie mowy zabierałoby fokus audio i ciągle przerywało muzykę); wraca po zatrzymaniu muzyki. Muzykę zatrzymujesz przyciskiem lub w odtwarzaczu.
- Czuwanie w tle: bateria, Android może blokować uruchamianie aplikacji z tła.

## 8. Do zrobienia
- OBD: opisy kodów usterek po polsku (baza z CM5), wykresy, zapis przejazdów. Potem Garmin, gry planszowe, FlyRadar, miś, Osada.
- Ściszanie radia na czas nasłuchu, dziennik i alternatywy rozpoznawania mowy (z gałęzi `etap-3-6`, jeśli będą potrzebne).
- Lokalna encyklopedia o S23 Ultra, przekazywanie celu do własnej nawigacji.

## 9. Historia
- Etapy 1–2: czat, głos, AI z przełączaniem. Wersja i prawa autorskie.
- Etapy 4–6 (drugi czat): notatki, przypomnienia, czuwanie na hasło, czuwanie w tle.
- Etapy 3–7 (ten czat): rejestr modułów, radio, muzyka, TV, dowcipy, nawigacja, tłumacz, angielski, licznik danych.
- 28.11.2026: scalenie obu linii na `main`; z mojej linii pominięto dublujące notatki, przypomnienia i nasłuch.


## Dodane po etapie 8 (nocna sesja)
| Element | Pliki | Opis |
|---|---|---|
| OBD: układ jak OBDscan | ObdActivity | Pasek menu (Plik, Pojazd, OBD-II, Kody błędów, Serwis, Pomoc), zakładki, tabele Opis/Wartość, Szukaj kodu |
| OBD: moduły Suzuki (KWP) | ObdKwp | ABS/ESP, 4WD, SRS, BCM, Nawiew; kody i dane na żywo; „sprawdź samochód”; biała lista komend, tylko odczyt |
| OBD: Licznik | LicznikView | Łuk obrotów 0–7 i prędkości 0–200, paliwo z silnika (2100), zasięg (zbiornik 66 l), zapis dystansu i paliwa |
| OBD: Serwis | ObdActivity, VinDekoder | Dekoder VIN (offline + NHTSA za zgodą), dopisane dane, eksport, hasło, odczyt OBD, nagrywanie silnika i modułów do CSV, logi |
| Kurs angielskiego | AngielskiActivity, assets/kurs.json | A1–B2, 93 lekcje, Lekcja/Powtórka/Fiszki/Quiz, „Uzupełnij lukę”, serca, XP, seria, blokada lekcji. Treść A1 własna, A2–B2 z rozmówek |
| Rozmówki EN–LV–PL | RozmowkiActivity, assets/rozmowki | 2700 zdań z repo English-Latvian-polish-Phrasebook, 14 kategorii, słuchanie ciągłe, quiz |
| Biblioteczka | BiblioteczkaActivity | Książki (12 przygodowych z Wolnych Lektur, dodawanie z pliku i linku, czytnik, czytanie na głos), filmy z telefonu |
| Baza wiedzy: Projekty | WiedzaProjektyActivity, WiedzaProjektyBaza, assets/wiedza_o_projektach.md | Wpisy o Jimim, nawigacji, serwerze map, OBD i Misiu: czytanie, szukanie offline, „Zapytaj Jimiego” (odpowiedź tylko z wpisów), edycja i dodawanie wpisów, „© Artur Knez” w menu. Głos: „w projektach: …”, „do czego jest X w naszym projekcie” |
