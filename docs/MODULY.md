# Jimi (Android): moduły i polecenia

© 2026 Artur Knez

## Jak działa polecenie
1. Tekst (wpisany lub z mikrofonu) trafia najpierw do `Moduly.sprobuj()`. Moduły sprawdzają swoje wzorce na tekście
   znormalizowanym (małe litery, bez ogonków). Pierwsze trafienie wykonuje się lokalnie, bez AI i bez limitów.
2. Gdy żaden moduł nie pasuje, pytanie idzie do AI (Gemini, Groq, OpenRouter, opcjonalnie Claude).
3. AI może dodać znaczniki akcji: `[[uruchom: …]]`, `[[timer: …]]`, `[[budzik: …]]`, `[[szukaj: …]]`, `[[otworz: …]]`,
   `[[zapamietaj: …]]`, `[[przypomnij: RRRR-MM-DD GG:MM | tekst]]`.

## Jak dodać nowy moduł
1. Utwórz `XxxModul.kt` z `object XxxModul : Modul` (id, nazwa, ikona, przykłady, lista `Polecenie`).
2. Dopisz go do listy `Moduly.wszystkie` (kolejność ma znaczenie, pierwszy pasujący wygrywa).
3. Polecenie zwraca tekst odpowiedzi albo `null` („to nie moje, szukaj dalej”).
4. Moduł pojawia się sam na ekranie ☰ „Programy”. Własny ekran: nadpisz `otworz(activity)`.

## Moduły (stan: etap 6)
- **Muzyka**: „puść muzykę” otwiera Samsung Music (pakiet `com.sec.android.app.music`, zmiana w ⚙) i wysyła klawisz
  „odtwarzaj”; „pauza”, „wznów”, „następny/poprzedni utwór” to klawisze multimedialne. Radio internetowe jest wtedy wyłączane.
- **Radio**: 20 stacji (PL i NL) z `assets/stacje.json`, własne stacje z testem adresu, odtwarzanie w tle (Media3).
- **Telewizja**: otwiera `https://pilot.wp.pl/program/<kanał>` (aplikacja WP Pilot albo przeglądarka). Lista kanałów:
  `assets/tv_kanaly.json` (adresy kanałów zgadnięte, do poprawienia wg listy z CM5).
- **Dowcipy**: baza z Hugging Face (MIT) pobierana poleceniem „pobierz dowcipy”, potem działa offline; filtr rodzinny.
- **Notatki i przypomnienia**: „zapamiętaj…”, „przypomnij za 20 minut…”, „przypomnij jutro o 8:30…”.
  Przypomnienia: `AlarmManager.setAlarmClock` + powiadomienie, przeżywają restart telefonu.
- **Nawigacja**: „włącz nawigację”, „nawiguj do …” (cel przekazywany, jeśli aplikacja obsługuje `geo:`).

## Odtwarzacz (`Odtwarzacz`, `PlayerService`)
Jeden ExoPlayer na proces, sesja multimedialna z powiadomieniem. `Odtwarzacz.graj(c, url, nazwa)` i `stop()` można wołać
z dowolnego wątku. Z niego skorzystają później miś, TV i muzyka z gier.

## Ruch http
`res/xml/network_security_config.xml` zezwala na ruch nieszyfrowany (stacje radiowe), ale hosty AI i Hugging Face
są zawsze tylko po https, więc klucze API nigdy nie idą po http.

## Rozpoznawanie mowy (`Rozpoznawanie`)
Rozpoznawanie w aplikacji (bez okna systemowego), tekst na żywo w polu, procent pewności i alternatywy pod wiadomością,
dziennik w `files/rozpoznawanie.log` (długie przytrzymanie 🎤 pokazuje ostatnie wpisy).

## Etap 7
- **Tłumacz**: „przetłumacz na angielski …”, „jak powiedzieć … po niemiecku”; tłumaczy AI i czyta wynik w języku docelowym (`Mowa`).
- **Angielski**: quiz słówek z wymową (3 poziomy), ekran `AngielskiActivity`.
- **Dane komórkowe** (`LicznikDanych`): co ok. 15 min (JobScheduler) doliczany przyrost do karty będącej domyślną do internetu;
  „to jest Lebara / Plus” nazywa kartę, „limit lebary 20 gb”, ostrzeżenie przy 5%. Przełączenie karty: próba przez refleksję,
  zwykle odmowa, wtedy otwierane są ustawienia.
- **Nasłuch na hasło** (`NasluchService`, przycisk 👂): usługa z mikrofonem, pętla SpeechRecognizer szuka „Jimi”, po nim „Słucham.”
  i jedno polecenie. Ograniczenia: bateria, możliwe piknięcia, nie startuje po restarcie telefonu, aplikacje z tła mogą być
  blokowane przez Androida.

## Scalenie (28.11.2026)
`main` ma własne notatki, przypomnienia i czuwanie na hasło „Jimi” (`Pamiec`, `Nasluch`, `NasluchUsluga`); to zostaje bez zmian.
Moduły z rejestru (`Moduly`) są dołożone obok: `Moduly.sprobuj` jest wołane w `MainActivity` i `NasluchUsluga` przed AI.
Pominięte jako dublujące: `PamiecModul`, `Notatki`, `Przypomnienia`, `NasluchService`, `NaslychModul`, `Rozpoznawanie`.
Znane: gdy gra radio, może zagłuszać nasłuch hasła (do poprawienia: ściszanie radia w `Nasluch`).
