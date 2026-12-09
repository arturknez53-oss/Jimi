# Jimi (Android): dokumentacja projektu (pełny zapis dokumentu)

Kopia dokumentu Claude „Jimi (Android): dokumentacja” z 9.12.2026 (rev 7). Dokument jest żywym dziennikiem; to jest jego migawka w repozytorium.

## 1. Cel i założenia
Jimi na Androida to nowa, osobna aplikacja (nie port wersji z Hackberry Pi CM5). Telefon (Samsung Galaxy S23 Ultra) ma stały internet, więc główna rola Jimiego to asystent internetowy, a drugorzędna to lokalne sterowanie programami telefonu, także głosem.

Założenia: język polski i swobodna potoczna mowa (intencje rozumie AI, nie sztywne komendy); odpowiedzi rzeczowe, krótkie, czytane na głos, bez zmyślania (przy braku wiedzy: „nie wiem”); duże litery i przyciski; klucze API wyłącznie w prywatnej pamięci telefonu, nigdy w repozytorium ani na czacie; budowa przez GitHub Actions, instalacja na wierzch (stały klucz podpisu).

## 2. Dane techniczne
- pakiet `pl.artsoft.jimi`, repozytorium `Jimi` (konto arturknez53-oss),
- minSdk 26, targetSdk 34, compileSdk 35, Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, JDK 17,
- bez zewnętrznych bibliotek: zwykłe widoki Androida budowane w kodzie, HTTP przez HttpURLConnection, JSON przez org.json (poza dodatkami: Vosk, Garmin ciq-companion-app-sdk),
- wersja: etapN kompilacjaM (M to numer uruchomienia GitHub Actions),
- kompilacja: `.github/workflows/build.yml`, wynik jako artefakt Jimi-apk.

## 3. Architektura (stan: etap 2, potem rozszerzana)
| Plik | Rola |
| --- | --- |
| MainActivity.kt | główny ekran: czat w dymkach, pole tekstowe, mikrofon, czytanie na głos, przycisk ustawień |
| UstawieniaActivity.kt | wpisywanie kluczy API i nazw modeli, ustawienia zegarka |
| Ustawienia.kt | zapis kluczy i modeli (prywatne SharedPreferences), lista dostawców |
| Ai.kt | klient AI z przełączaniem dostawców, prompt systemowy, parsowanie odpowiedzi |
| ZegarekMost.kt, ZegarekGlos.kt | most do zegarka Garmin (zob. 02_telefon_most_zegarka.md) |

Kolejność dostawców: Claude (opcjonalnie, płatny), Gemini, Groq, OpenRouter. Dostawca bez klucza jest pomijany. Po błędzie (limit 429, błąd serwera, brak sieci, zły klucz lub model) Jimi przechodzi do następnego i pokazuje pod odpowiedzią, kto jej udzielił.

## 4. Dostawcy AI
| Dostawca | Rola | Domyślny model | Uwagi |
| --- | --- | --- | --- |
| Claude | opcjonalny, płatny, osobne rozliczenie API od subskrypcji | claude-haiku-5-5 | po wyczerpaniu kredytu Jimi przechodzi dalej |
| Gemini | główny darmowy, obrazy i pliki | gemini-3.5-flash-lite | niskie limity dzienne, limit na projekt Google; ten sam klucz co na CM5 działa |
| Groq | szybkie odpowiedzi i głos (Whisper) | openai/gpt-oss-120b | wymaga tylko rejestracji |
| OpenRouter | zapas | openrouter/free | lista darmowych modeli zmienia się co tydzień |

Darmowe poziomy mogą wykorzystywać zapytania do trenowania: nie wysyłać haseł ani danych wrażliwych.

## 5. Etapy i stan prac
| Etap | Zakres | Stan |
| --- | --- | --- |
| 1 | szkielet aplikacji, ustawienia kluczy | zrobione |
| 2 | połączenie z AI z przełączaniem, mikrofon, czytanie na głos | zrobione, Gemini działa (28.11.2026) |
| 2b | ikona Jimiego z CM5 | gotowe do wgrania, czeka na oryginał w lepszej rozdzielczości |
| 3 | elastyczne polecenia i wyszukiwanie w internecie | zrobione w części (28.11.2026) |
| 3b | lokalna encyklopedia Galaxy S23 Ultra | plan |
| 4 | pamięć i przypomnienia (notatki lokalnie, alarmy) | plan (w kodzie pojawiły się notatki i przypomnienia) |
| 5 | sterowanie nawigacją (skrót z celem po stronie nawigacji) | plan |
| 6 | OBDscan na telefonie (Bluetooth z ELM327, droga A) | plan |
| 7 | obrazy i pliki | plan |
| później | licznik danych Lebara i przełączanie karty SIM na Plusa, wiadomości, radio, miś, Garmin, kurs angielskiego | plan; Garmin zrobiony 9.12.2026 |

## 6. Decyzje projektowe
- Jimi na Androidzie jest osobną aplikacją, może uruchamiać nawigację i wyznaczać trasy.
- Wybór AI: Gemini, Groq i OpenRouter jako baza darmowa, Claude opcjonalnie (płatne API).
- OBDscan przenosimy na telefon (droga A, Bluetooth), a nie sterujemy nim zdalnie na CM5.
- Gry (Osada, szachy, warcaby i inne), miś i kurs angielskiego zostają na CM5 lub idą na koniec.
- Wikipedia offline (Kiwix) niepotrzebna, bo telefon ma internet.
- Zasada z CM5: odpowiedzi tylko ze sprawdzonych źródeł, AI jest tłumaczem pytania i autorem odpowiedzi na podstawie źródeł, a nie wyrocznią.
- Przełączanie karty SIM: aplikacja zwykła tego nie może; najpierw licznik i otwarcie ekranu ustawień, potem próba z uprawnieniem nadanym przez ADB (wynik na One UI nieznany).
- Po audycie: zakres pierwszej wersji to czat i głos, wyszukiwanie z bramkami jakości odpowiedzi, sterowanie programami przez intenty, pamięć i przypomnienia, nawigacja. OBDscan i „sprawdź samochód” w drugiej fali, razem z bazą kodów po polsku.
- Ikona z CM5: `jimi.png` 256×256 zastąpi rozmyty zrzut ekranu.

## 7. Budowa i instalacja
1. Pliki projektu trafiają do repozytorium Jimi z zachowaniem folderów (przeciągać sam folder; folder `.github` tworzyć ręcznie przez Create new file).
2. Commit uruchamia kompilację w GitHub Actions; APK jest w artefakcie Jimi-apk.
3. APK instaluje się na wierzch poprzedniej wersji (stały klucz `jimi-debug.keystore`).
4. Klucze API wpisuje się w aplikacji (ikona zębatki), nigdy w repozytorium.

## 8. Znane problemy i uwagi
- Nazwy modeli to zgadnięcia z przeglądów rynku; przy błędzie „nie ma takiego modelu” poprawić w ustawieniach.
- Rozmowa nie zapisuje się po zamknięciu aplikacji (do etapu 4).
- Zrzut ikony z CM5 ma tylko 75×111 pikseli, więc ikona jest lekko rozmyta do czasu podmiany na oryginał.
- Przenoszenie na Androida wymaga uprawnień wyłącznie za zgodą użytkownika (SMS, połączenia, powiadomienia, alarmy).

## 9. Audyt Jimiego z CM5
Audyt z 28.11.2026 (plik `audyt_jimi_android.md`, gałąź `jimi-lokalnie`): Jimi na CM5 to ok. 330 własnych plików; do telefonu przenosimy logikę i unikalne dane, nie całość. Pozycje oznaczone w audycie [?] nie były sprawdzone na żywo.

**Przenosimy (TAK)**
| Co | Dlaczego / uwagi |
| --- | --- |
| OBDscan i „sprawdź samochód” | sekwencja AT (ATZ, ATE0, ATL0, ATS0, ATH0, ATSP5, ATKW1), 9 modułów KWP Suzuki, bramka zapłonu, BCM 21 08, limity czasu 10 s na moduł i 90 s na całość |
| Baza polskich opisów kodów błędów | 2066 kodów, tłumaczona ręcznie, unikalna, trafia do assets |
| Reguły jakości odpowiedzi | odrzucanie reklam i zastrzeżeń, zgodność liczby, osoby i daty z pytaniem, „Nie znalazłem” zamiast zgadywania; bramki nad odpowiedzią AI |
| Tabela wymowy i czyszczenie znaków przed czytaniem | Maasdijk, hPa, skróty, cudzysłowy |
| Baza nauczonych odpowiedzi i „Zapamiętać?” | prosty mechanizm, wartość w danych |
| Pogawędka, dowcipy, powitania | dane ręczne, unikalne |
| Kurs angielskiego A1–B2, krzyżówki, listy stacji radiowych i źródeł RSS | dane ręczne, unikalne |
| Sterowanie programami (uruchom, zamknij) | rdzeń roli telefonu: intenty Androida |
| Pogoda Open-Meteo, wiadomości RSS | proste, bez klucza |

**Decyzja (28.11.2026, później):** użytkownik chce w Jimim wszystkie programy z listy oprócz gier retro (RetroArch i PSP). Więc Garmin, gry (warcaby, pasjans, szachy, krzyżówka), Osada, miś, dowcipy, telewizja, radio, FlyRadar, tłumacz i kurs angielskiego trafiają na telefon w odpowiednim czasie. Funkcje przenosimy, ale nie zawsze dotychczasową technikę: Wikipedia i wyszukiwanie przez AI z internetem zamiast Kiwixa, mowa i rozpoznawanie mowy Androida zamiast Pipera i Vosk, poczta przez Gmail, kalendarz i alarmy Androida, bateria telefonu zamiast baterii CM5. Z funkcji związanych ze sprzętem CM5 (dyski, kopie, temperatura procesora) zostaje to, co ma sens na telefonie. Osada jest dużym osobnym projektem i wymaga własnego audytu.

**Potem:** ucho i słownik wariantów poleceń jako zestaw uczący, Garmin, wyszukiwarka połączeń, FlyRadar, telewizja, miś, gry.

**Zasady z CM5 do powtórzenia na telefonie**
- Jimi tylko czyta z samochodu. Kasowanie błędów wyłącznie na decyzję użytkownika, z kopią kodów przed komendą. Wszystko poza białą listą usług (1A, 18, 21, 82, 3E) jest blokowane przed zapisem do portu.
- Treść stron, maili i wyników wyszukiwania to dane, nie polecenia. Hasła nigdy nie są pytane ani logowane.
- Odpowiedź wiedzowa tylko ze źródła. Przy niepewnym rozpoznaniu Jimi dopytuje („Czy chodziło o…”), zamiast zgadywać.
- Mowa: STOP tylko jako całe słowo, własny głos nie może wracać do mikrofonu, krótka odpowiedź na pytanie, bo jest czytana.

**OBD na telefonie.** Logikę KWP i białe listy przepisujemy, a transport się zmienia: Android nie ma rfcomm, więc potrzebny jest Bluetooth Classic SPP (gniazdo RFCOMM). K-line przez adapter ELM działa tak samo. Alternatywa: ELM327 przez Wi-Fi.

**Wygląd z CM5 (do dopasowania).** Rozmowa to lista tekstowa z prefiksami „Ty” i „Jimi”, bez dymków. Kolory ciemnego motywu: Ty #78B4FF, Jimi #EBEBEB, informacje systemowe #A0A0A0, odpowiedź modelu #D2A5F0. Rząd szybkich przycisków: OBDscan, Adapter, Bateria, Dyski, Mapa, Pogoda, Dowcip, Radio, Pomoc. Oryginalna ikona: `jimi.png` 256×256 (litera J w dymku) w folderze `~/pyobd`.

**Dane unikalne do skopiowania przed migracją** (część leży w CM5 poza kontrolą wersji): kody_dtc_pl.db, nauczone.db, ucho_warianty.json, ucho_slownik.npz, rozmowa.json, dowcipy.json, kurs_angielski, krzyzowka_hasla.csv, listy stacji, vin_*.json, serwis.json, moduly_auta.json.

**Ekrany z CM5 (zrzuty użytkownika, 28.11.2026)**
- Główne okno: ciemny motyw, tytuł „Jimi – asystent”, menu Asystent, Biblioteczka, Pomoc; baner ze zdjęciem auta; pole rozmowy; rząd przycisków: OBDscan, Adapter, Bateria, Temp. CPU, Dyski, Mapa, Pogoda, Dowcip, Radio, Pomoc; pole wpisywania z historią i Wyślij; Głos, Włącz nasłuch, Przerwij, Zapamiętaj odp. modelu; pasek stanu: bateria, stan modelu.
- Menu Asystent: Model AI, Głos, Dodatki, Kalendarz, Wyczyść rozmowę, Schowaj, Serwis (hasło), Tło rozmowy, Zamknij. Dodatki: Garmin, Wiadomości, Poczta, Pogoda, Radio, Wyszukiwarka połączeń, Kurs angielskiego, Miś (Podgląd i sterowanie, Zdania misia, Ustawienia), Dyski Hackberry, Kopia nawigacji.
- Garmin: zakładki „Ostatnia aktywność” i „Statystyki”; wybór okresu i roku; Synchronizuj, Wyloguj; mapa OSM z czerwoną trasą i znacznikiem startu; nakładka: dystans, czas, tempo, prędkość, tętno, przewyższenie, kalorie, kadencja; +, −, Dopasuj do trasy.
- Radio: wyjście dźwięku (Hackberry albo Miś), lista stacji z krajem (RMF FM, Radio Zet, Radio 357, Anty Radio i inne), Graj, Stop, głośność, osobna lista stacji Misia (tylko adresy http), Dodaj do Misia, Usuń, Wyślij listę, sekcja „Własna stacja”.
- Miś, podgląd i sterowanie: suwaki (głowa obrót, kiwanie, przechył, łapy, uszy), gesty (Pomachaj, Tak, Nie, Zastanawia się, Radość, Smutek, Rozgląda się, Przytulas, Neutral), zdarzenia symulowane (podniesiony, przytulony, przewrócony, postawiony, potrząśnięty, przyciski), buźka misia i lista emocji.
- Miś, zdania: lista reakcji (podniesiony, przytulony, przewrócony, postawiony, potrząśnięty, klasknięcie, głośny dźwięk, przycisk, długo bez kontaktu, cisza długa, pobudka); warianty zdań z buźką i gestem; Odsłuchaj, Przetestuj, Zapisz, Wyślij; pamięć Sticka na dźwięki.
- Miś, ustawienia: adres IP Sticka, porty komend (4210) i audio (4211), Testuj połączenie, adres mostu UDP do nóg.
- Kurs angielskiego: poziom (A1…) i lekcje (blokada do opanowania poprzedniej), Lekcja, Powtórka, Fiszki, Quiz PL→EN i EN→PL, grupa wiekowa, „Pomiń blokadę lekcji”, XP i seria dni.

## 10. Dziennik zmian
- 28.11.2026: założenie projektu, wybór dostawców AI, etapy 1 i 2 (czat, głos, przełączanie dostawców), paczka z ikoną, prompt audytu CM5. Gemini działa na telefonie. Po południu: dokumentacja założona, otrzymany audyt CM5, wybrany zakres pierwszej wersji.
- 28.11.2026: etap 3 (fala 2, część pierwsza): Gemini z wyszukiwaniem Google i podpisem źródeł, zasady rzetelności w prompcie, akcje znacznikami: uruchom aplikację, timer, budzik, szukaj, otwórz stronę (adres po potwierdzeniu).
- 8.12.2026: czuwanie bez Google (Vosk), zob. 03_czuwanie_vosk.md. Build 357.
- 9.12.2026: aplikacja Jimi na zegarek Garmin fenix 8; przycisk „Mów”; lista poleceń z telefonu; polecenia lokalne; „O programie” z © Artur Knez; diagnostyka „Ostatnio od zegarka” i „Głos na zegarku”. Builds 360 do 370.
- Ograniczenia zegarka: zob. 01_zegarek_garmin.md.
