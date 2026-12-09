# Katalog plików aplikacji Jimi (kod)

Wygenerowany z kodu (stan gałęzi `razem`, 9.12.2026): nazwa pliku, liczba linii i pierwszy komentarz dokumentacyjny, jeśli jest. Opis modułów i sposób ich dodawania: `docs/MODULY.md`.


## Pakiet `pl.artsoft.jimi` (121 plików, 22654 linii)

| Plik | Linii | Opis (z komentarza w kodzie) |
| --- | --- | --- |
| `Ai.kt` | 337 | Notatki i przypomnienia doklejane do polecenia systemowego (ustawia MainActivity przed pytaniem). |
| `Akcje.kt` | 134 | Czynności na telefonie wywoływane znacznikami [[rodzaj: argument]] z odpowiedzi AI. |
| `AngielskiActivity.kt` | 827 | Kurs angielskiego dokładnie jak na CM5 (dane i zasady z eksportu): poziomy A1–B2, grupy wiekowe, blokada lekcji (70%), Lekcja z 10 ćwiczeniami (słuchaj, tłumacz, klocki, luka, pary, wpisz), serca, XP, seria, odznaki, Powtórka, Fis |
| `AngielskiModul.kt` | 28 | Kurs angielskiego: fiszki z wymową i quizem wyboru (poziomy od najprostszego). |
| `AutostartModul.kt` | 63 | Uruchamianie Jimiego razem z systemem. Po starcie telefonu (BOOT_COMPLETED) otwiera okno Jimiego, a to wznawia nasłuch hasła. Android pozwala otworzyć okno z tła tylko aplikacji z uprawnieniem „Wyświetlaj nad innymi aplikacjami”.  |
| `BiblioteczkaActivity.kt` | 478 | Biblioteczka: książki (darmowe lektury z Wolnych Lektur, własne pliki txt; czytnik i czytanie na głos) oraz filmy z telefonu (odtwarzane w domyślnym odtwarzaczu). |
| `BiblioteczkaModul.kt` | 28 | Biblioteczka: książki (Wolne Lektury, własne pliki, czytanie na głos) i filmy z telefonu. |
| `CastOptionsProvider.kt` | 17 | Wymagana przez Google Cast SDK konfiguracja: używamy domyślnego odbiornika (umie pokazywać zdjęcia). © Artur Knez |
| `CastPomocnik.kt` | 127 | Wysyłanie zdjęć na telewizor (Android TV/Chromecast) w tej samej sieci Wi-Fi: samo znajduje telewizor, łączy się i wczytuje obraz - bez dotykania telefonu. Trwa to kilka-kilkanaście sekund (wyszukiwanie w sieci), więc działa w tle |
| `CzasModul.kt` | 30 | Godzina i data (lokalnie, bez internetu). |
| `CzuwanieStraznik.kt` | 80 | Strażnik czuwania: co kilkanaście minut (także w Doze) sprawdza, czy usługa nasłuchu hasła „Jimi” żyje, i wznawia ją, gdy system ją zabił. Gdy Android nie pozwala wznowić w tle, pokazuje powiadomienie do dotknięcia. © Artur Knez |
| `DaneModul.kt` | 43 | Zużycie danych komórkowych per karta SIM (Lebara / Plus) z ostrzeżeniem przy 5% i przełączaniem karty. |
| `DiagnozaModul.kt` | 39 | „Test dostawców AI”: każdy dostawca dostaje krótkie pytanie, a wynik (czas, model, błąd) trafia do odpowiedzi. |
| `DowcipyModul.kt` | 170 | Dowcipy: baza pobierana jednorazowo z Hugging Face (licencja MIT), potem działa offline. |
| `Garmin.kt` | 178 | Pomocnicze: daty, nazwy rodzajów aktywności, formaty liczb oraz obliczanie statystyk okresu (jak „Statystyki” w CM5). © Artur Knez |
| `GarminActivity.kt` | 584 | Garmin Connect w Jimim (jak w CM5): Ostatnia aktywność (mapa trasy) i Statystyki. Tylko odczyt. © Artur Knez |
| `GarminKlient.kt` | 335 | Klient Garmin Connect (nieoficjalne API, to samo logowanie co biblioteka „garth”): login + hasło wpisane raz w telefonie, tylko odczyt danych. Dane logowania i tokeny zostają wyłącznie w ustawieniach Jimiego na telefonie. © Artur  |
| `GarminModul.kt` | 52 | Garmin Connect: ekran z mapą trasy i statystykami oraz proste pytania głosowe. © Artur Knez |
| `GlosAlert.kt` | 31 | Krótkie, samodzielne zapowiedzi ważnych zdarzeń (np. SMS od operatora o końcu danych lub ważności karty), niezależne od głównego nasłuchu - działają, nawet gdy nikt akurat nie rozmawia z Jimim. © Artur Knez |
| `GlosModul.kt` | 38 | Wybór głosu Jimiego: przełącza kolejne zainstalowane głosy syntezatora mowy, aż trafisz na męski. © Artur Knez |
| `GryActivity.kt` | 48 | Grupa „Gry” w programach: lista gier (moduły z grupa = "Gry"). © Artur Knez |
| `HasloVosk.kt` | 189 | Lokalne wykrywanie hasła „Jimi” (Vosk, bez internetu i bez Google) - oszczędna alternatywa dla pętli rozpoznawania mowy Google. Nasłuchuje tylko hasła; po jego usłyszeniu Nasluch przejmuje zwykłe rozpoznawanie poleceń. Oszczędność |
| `ImapPoczta.kt` | 182 | Odczyt poczty przez IMAP (np. Gmail z hasłem aplikacji). TYLKO ODCZYT: skrzynka otwierana poleceniem EXAMINE, treść pobierana jako BODY.PEEK, więc wiadomości nie są oznaczane jako przeczytane. Jimi niczego nie wysyła, nie usuwa an |
| `JimiApp.kt` | 26 | Zapisuje ślad awarii do pliku, żeby przy następnym starcie można go pokazać. © Artur Knez |
| `JimiDostepnosc.kt` | 264 | Usługa dostępności: wykonuje polecenia Jimiego na ekranie (przyciski systemu, klikanie po nazwie, przewijanie, wpisywanie, odczyt ekranu, kafelki szybkich ustawień). Działa tylko na polecenie. © Artur Knez |
| `JimiPowiadomienia.kt` | 92 | Odczyt i czyszczenie powiadomień na polecenie („przeczytaj powiadomienia”). Nic nie jest zapisywane ani wysyłane. © Artur Knez |
| `KalendarzModul.kt` | 329 | Kalendarz telefonu (odczyt, dodawanie, usuwanie własnych wpisów) z pomocą AI przy swobodnych poleceniach. |
| `KomendyActivity.kt` | 115 | Wszystkie komendy głosowe w podziale na programy: wbudowane oraz z rejestru modułów. |
| `KopiaModul.kt` | 166 | Kopia zapasowa Jimiego (tylko kafelki w Ustawieniach, bez poleceń głosowych): pełna (wszystkie dane) i przyrostowa (tylko pliki zmienione od ostatniej kopii). Zapis: Pobrane/JimiKopie (widoczne w Moje pliki i po USB), skąd kopiuje |
| `KrzyzowkaActivity.kt` | 255 | Krzyzowka z opisami (po polsku), port z CM5-Jimi. Litery wpisujesz klawiatura na ekranie (A = Ą itd.). © Artur Knez |
| `KrzyzowkaGra.kt` | 338 | Krzyzowka z opisami - dane, generator i stan gry (port z CM5-Jimi: gra_krzyzowka.py). © Artur Knez |
| `KrzyzowkaModul.kt` | 24 | Gry: krzyzowka z opisami (port z CM5-Jimi). © Artur Knez |
| `KrzyzowkaView.kt` | 105 | Siatka krzyzowki: rysowanie i dotyk. © Artur Knez |
| `LebaraModul.kt` | 116 | Pilnuje ważności karty Lebara. Na hasło "doładowałem Lebarę" Jimi liczy od dzisiejszej daty: koniec danych komórkowych (miesiąc) i koniec ważności numeru (dwa miesiące), i ostrzega głosem tydzień przed każdym z tych terminów, nawe |
| `LicznikDanych.kt` | 162 | Własny licznik danych komórkowych. Android nie pokazuje aplikacjom zużycia per karta SIM, więc co ok. 15 minut dodajemy przyrost licznika danych komórkowych do karty, która jest wtedy domyślną kartą do internetu. |
| `LicznikView.kt` | 167 | Zegary jak zakładka „Licznik” w OBDscan: obroty (0–7 ×1000), prędkość, paliwo, dystans, spalanie, temperatura silnika. |
| `MainActivity.kt` | 713 | Obraz w czacie (miniatura z Wikipedii); stuknięcie otwiera go w przeglądarce Jimiego z powiększaniem. |
| `MapaView.kt` | 190 | Mapa OpenStreetMap z trasą: przeciąganie, szczypanie, przyciski +/-, dopasowanie do trasy. © Artur Knez |
| `Mikrofon.kt` | 119 | Mikrofon słuchawek Bluetooth: gdy są podłączone słuchawki z mikrofonem (profil rozmów), Jimi słucha przez nie zamiast przez mikrofon telefonu - ale TYLKO, gdy Jimi jest już obudzony (patrz Nasluch.czuwa), nie podczas ciągłego nasł |
| `MikrofonBt.kt` | 66 | Nagrywa z mikrofonu słuchawek Bluetooth i podaje dźwięk rozpoznawaniu mowy przez potok (EXTRA_AUDIO_SOURCE, Android 13+). Dzięki temu rozpoznawanie nie zależy od tego, który mikrofon wybierze system. |
| `Moduly.kt` | 121 | Dane przekazywane do obsługi polecenia: dopasowanie w tekście znormalizowanym i dostęp do oryginału. |
| `Mowa.kt` | 93 | Czytanie tekstu głosem w dowolnym języku, także poza oknem aplikacji (usługa nasłuchu, tłumacz, kurs). |
| `Mp3Modul.kt` | 19 | „Odtwórz mp3”: wybierasz pliki, a odtwarzacz (play, pauza, następny, poprzedni) pojawia się w czacie. © Artur Knez |
| `MuzykaModul.kt` | 111 | Muzyka z telefonu: otwiera Samsung Music i steruje odtwarzaniem klawiszami multimedialnymi. |
| `Nasluch.kt` | 504 | Ciągłe nasłuchiwanie po hasłach. Dwa stany: - czuwa: Jimi słucha poleceń bez hasła; po 3,5 min bez mówienia zasypia, - śpi: słucha tylko hasła "Jimi" (reszta jest odrzucana, nic nie jest wysyłane do AI). Działa, gdy aplikacja jest |
| `NasluchUsluga.kt` | 297 | Czuwanie w tle, także przy wyłączonym ekranie: słucha hasła "Jimi", odpowiada na głos i wykonuje polecenia (minutnik, budzik, notatki, przypomnienia, uruchamianie aplikacji). Działa, gdy okno Jimiego nie jest na ekranie; po otwarc |
| `NawigacjaModul.kt` | 269 | Własna nawigacja Artura (aplikacja „Nawigacja” na telefonie): uruchamianie i (gdy aplikacja to obsługuje) cel podróży. |
| `NoweModul.kt` | 183 | „Czy ktoś dzwonił?” i „czy mam nowe wiadomości?”: odpowiedź tak lub nie z nazwami. Tylko odczyt. Nieodebrane połączenia z dziennika połączeń (uprawnienie), SMS, WhatsApp i e-mail z bieżących powiadomień telefonu (Jimi widzi nadawc |
| `Obd.kt` | 248 | Połączenie z adapterem ELM327 przez Bluetooth (profil SPP) i odczyt danych OBD-II. Wołać z wątku tła. |
| `ObdActivity.kt` | 1278 | Prosty wykres jednej wartości w czasie (ostatnie ok. 120 próbek). |
| `ObdCan.kt` | 315 | Diagnostyka UDS (ISO 14229) i KWP2000 po CAN dla Grupy VW i Hyundaia ix35 na adapterze ELM327. Przeniesione z OBDscan na CM5 (vag_modules.py, hyundai_modules.py). TYLKO ODCZYT: - VW: usługi 22 (odczyt DID) i 19 (kody usterek), - H |
| `ObdDane.kt` | 70 | Opis parametru OBD (tryb 01) z tabeli OBDscan na CM5: nazwa po polsku, jednostka i wzór (wartość = bajty·k + o). |
| `ObdKwp.kt` | 316 | Moduły Suzuki Grand Vitara II przez KWP2000 (ISO 14230-4, szybka inicjalizacja) na adapterze ELM327. TYLKO ODCZYT. Do auta trafia wyłącznie to, co przepuszcza [dozwolone]: biała lista z Jimiego na CM5 (usługi 18, 1A, 3E, 82; komen |
| `ObdModul.kt` | 75 | Diagnostyka OBD-II przez adapter ELM327 (Bluetooth): dane na żywo, kody usterek. |
| `ObdProfil.kt` | 40 | Profil pojazdu w ekranie OBD (jak menu „Pojazd” w OBDscan na CM5). Wybór jest zapamiętany. |
| `ObrazModul.kt` | 88 | „Pokaż zdjęcie konia”: szuka obrazu w Wikipedii i Wikimedia Commons (wolne licencje) i pokazuje go w czacie. Podpis zawiera źródło, autora i licencję. © Artur Knez |
| `Odtwarzacz.kt` | 157 | Wspólny odtwarzacz strumieni (radio, później także miś, TV i muzyka z gier). Jeden ExoPlayer na cały proces; metody można wołać z dowolnego wątku. |
| `OdtwarzaczMediaActivity.kt` | 285 | Odtwarzacz plików mp3 i filmów (z telefonu albo z adresu w internecie: mp4, mp3, strumienie m3u8). Otwiera się poleceniem „odtwórz mp3” / „film z internetu” albo z innej aplikacji („Otwórz za pomocą Jimi”). Linków YouTube nie odtw |
| `OdtwarzaczMediaModul.kt` | 21 | Odtwarzanie plików mp3 i filmów (także z adresu w internecie). © Artur Knez |
| `OsadaActivity.kt` | 458 | Osada - RTS na telefon. © Artur Knez |
| `OsadaEpoki.kt` | 71 | Epoki i ulepszenia Osady (tabele z rts_epoki.py CM5-Jimi). © Artur Knez |
| `OsadaKampania.kt` | 114 | Kampania Osady: 6 misji (tresci i cele z rts_kampania.py CM5-Jimi). © Artur Knez |
| `OsadaModul.kt` | 24 | Gry: Osada - strategia czasu rzeczywistego (zwarta wersja CM5-Jimi). © Artur Knez |
| `OsadaSprity.kt` | 48 | Sprity 3D Osady (rendery z CM5-Jimi, zmniejszone do skali gry). © Artur Knez |
| `OsadaSwiat.kt` | 932 | Strategia „Osada” (RTS) - silnik. Zwarta wersja na telefon, zasady i tabele z CM5-Jimi (gra_rts.py). © Artur Knez Mapa 48x48, punktowo symetryczna. Gracz = druzyna 0 (niebieski, lewy gorny rog), komputer = druzyna 1. Krok = DT 0,1 |
| `OsadaView.kt` | 1363 | Mapa Osady w rzucie izometrycznym (2:1) ze spritami 3D, przesuwanie, zoom, zaznaczanie, rozkazy. © Artur Knez |
| `Pamiec.kt` | 217 | Notatki zapamiętane przez Jimiego oraz przypomnienia z powiadomieniem. Dane tylko w telefonie. |
| `PasjansActivity.kt` | 119 | Pasjans Klondike (port z CM5-Jimi). © Artur Knez |
| `PasjansGra.kt` | 155 | Ruch pasjansa: t = dobierz / odrz_kol(a=do) / odrz_baza / kol_kol(a=z,b=ile,c=do) / kol_baza(a=z) / baza_kol(a=kolor,b=do). |
| `PasjansModul.kt` | 24 | Gry: pasjans Klondike (port z CM5-Jimi). © Artur Knez |
| `PasjansView.kt` | 178 | Stol pasjansa: rysowanie kart i dotyk. © Artur Knez |
| `PlayerService.kt` | 23 | Usługa z powiadomieniem i sesją multimedialną: radio gra dalej po zablokowaniu ekranu. |
| `PlynyModul.kt` | 187 | Dobór olejów i płynów do aut popularnych w Europie: silnik, skrzynia, mosty i reduktory, chłodzenie, hamulce, wspomaganie, sprzęgło. Dane szuka AI z wyszukiwaniem w internecie (Gemini pierwszy), bez zgadywania. Odpowiedzi zapamięt |
| `PobraneModul.kt` | 150 | Katalog „Pobrane” w telefonie: Jimi zna jego strukturę, pokazuje ją w czacie (klikalne foldery i pliki), szuka plików i je otwiera lub czyta. Tylko odczyt. Wymaga uprawnienia „Dostęp do wszystkich plików” (Ustawienia → Pliki). © A |
| `Podrecznik.kt` | 87 | Wbudowana instrukcja serwisowa Suzuki Grand Vitara II JB420 2.0 benzyna (angielska) w assets/podrecznik. Przy pytaniu o samochód: AI podaje angielskie słowa kluczowe, tu szukamy najlepszych stron (ważone rzadkością słowa) i dokład |
| `PogodaModul.kt` | 165 | Pogoda, temperatura i ciśnienie (Open-Meteo, bez klucza). Miejsce domyślne: ustawienie „pogoda_miasto” (domyślnie Lublin). |
| `Postep.kt` | 19 | Wspólny rejestr długich zadań (pobieranie, nauka, budowa bazy). Ekran czatu pokazuje je jako paski postępu. © Artur Knez |
| `ProgramyActivity.kt` | 95 | Lista modułów z rejestru: dotknięcie otwiera ekran modułu albo pokazuje jego polecenia głosowe. |
| `PrzegladarkaActivity.kt` | 157 | Widok obrazu z powiększaniem dwoma palcami, przesuwaniem i dwukrotnym stuknięciem (dopasuj). |
| `PrzegladarkaModul.kt` | 26 | Wyświetlanie obrazów i plików PDF: „pokaż pdf”, „pokaż zdjęcie”, „otwórz plik”. © Artur Knez |
| `PrzepisyActivity.kt` | 158 | Przepisy kulinarne (dane w plikach txt w katalogu assets/przepisy, własne sformułowania). |
| `PrzepisyModul.kt` | 36 | Przepisy kulinarne: kuchnia polska, kuchnie świata, pory dnia, produkty główne, wyszukiwarka. |
| `RadioActivity.kt` | 177 |  |
| `RadioModul.kt` | 101 |  |
| `RozmowkiModul.kt` | 30 | Rozmówki angielsko-łotewsko-polskie: słuchanie zdań, słuchanie ciągłe, quiz. Osobny element obok kursu angielskiego. |
| `Stacje.kt` | 132 | Lista stacji: start z assets/stacje.json, potem kopia w prywatnej pamięci (można dodawać i usuwać). |
| `SterowanieActivity.kt` | 262 | Dotykowy panel sterowania telefonem: te same czynności co polecenia głosowe, jako duże kafelki i suwaki. Każdy kafelek wykonuje polecenie przez [Moduly.sprobuj], więc działają te same grupy i zgody. © Artur Knez |
| `SterowanieModul.kt` | 841 | Sterowanie telefonem: aplikacje, ustawienia systemu, dźwięk, ekran, komunikacja, aparat, internet, przyciski systemu i klikanie (usługa dostępności), powiadomienia, informacje o telefonie, budzik i minutnik. Każdą grupę można wyłą |
| `SzachyActivity.kt` | 183 | Szachy z komputerem (3 poziomy), port z CM5-Jimi. © Artur Knez |
| `SzachyGra.kt` | 477 | Szachy - logika i wlasny silnik (port z CM5-Jimi: gra_szachy.py). © Artur Knez Plansza: 64 pola, 0 = a8, 63 = h1. Bierki: 1 pion, 2 skoczek, 3 goniec, 4 wieza, 5 hetman, 6 krol; biale dodatnie, czarne ujemne. Ruch (Int) = z / na<< |
| `SzachyModul.kt` | 23 | Gry: szachy z komputerem (port z CM5-Jimi). © Artur Knez |
| `SzachyView.kt` | 109 | Szachownica: rysowanie (czcionka DejaVu z assets) i dotyk. © Artur Knez |
| `Szukanie.kt` | 259 | Wyszukiwanie w internecie bez otwierania przeglądarki: Jimi sam pobiera wyniki (DuckDuckGo, wersja HTML) i dokleja je do pytania jako dane, a AI odpowiada w oknie czatu. |
| `Tekst.kt` | 39 | Normalizacja tekstu do dopasowywania poleceń: małe litery, bez ogonków, tylko a-z, 0-9 i pojedyncze spacje. |
| `TelefonModul.kt` | 146 | Pakiet telefonu: latarka, głośność, bateria, Wi-Fi/Bluetooth/jasność (otwiera ustawienia), dzwonienie po nazwie. |
| `TelewizjaModul.kt` | 77 | Telewizja WP Pilot: otwiera kanał w aplikacji WP Pilot (lub przeglądarce). Logowanie i odtwarzanie robi tamta aplikacja. |
| `TelewizorModul.kt` | 27 | "Wyślij obraz na telewizor": wysyła ostatnio pokazane w czacie zdjęcie na telewizor z Chromecast (np. Android TV) w tej samej sieci Wi-Fi - w pełni automatycznie, bez dotykania telefonu. Trwa to chwilę (szukanie telewizora w sieci |
| `TloWideo.kt` | 76 | Zapętlone, wyciszone wideo jako tło czatu (wypełnia ekran, przycięte do środka). © Artur Knez |
| `TlumaczModul.kt` | 103 | Tłumacz: tłumaczy przez AI (to samo połączenie co czat) i czyta wynik w języku docelowym. |
| `UprawnienieActivity.kt` | 19 | Niewidoczny ekran, który tylko prosi o uprawnienia (kontakty i telefon albo kalendarz), po czym się zamyka. |
| `Uspienie.kt` | 80 | Diagnostyka: czy system może uśpić Jimiego w tle (Doze, ograniczenia baterii, kubełki, Samsung „głęboko uśpione aplikacje”). © Artur Knez |
| `Ustawienia.kt` | 90 | Klucze i modele zapisane tylko w prywatnej pamięci aplikacji na telefonie (nigdy w repozytorium). |
| `UstawieniaActivity.kt` | 785 | Ustawienia jako duże, czytelne menu (jak w CM5): lista działów, każdy dział na osobnym ekranie. © Artur Knez |
| `VinDekoder.kt` | 97 | Dekoder numeru VIN offline (cyfra kontrolna, rok, producent, region) i opcjonalnie online (NHTSA vPIC, tylko za zgodą). |
| `WalutaModul.kt` | 95 | Przelicznik walut: PLN <-> EUR/USD/GBP/CHF, po aktualnym kursie średnim NBP (Narodowy Bank Polski, dane publiczne, bez klucza). Przy każdym pytaniu Jimi pobiera świeży kurs z internetu (bez zapamiętywania starego). © Artur Knez |
| `WarcabyActivity.kt` | 160 | Warcaby polskie 10x10 z komputerem (3 poziomy). © Artur Knez |
| `WarcabyGra.kt` | 222 | Warcaby polskie 10x10 - sama logika (port z CM5-Jimi: gra_warcaby.py). © Artur Knez Plansza: 100 liczb, pole (wiersz r, kolumna k) = r*10+k, wiersz 0 u gory (czarne), 9 na dole (biale). 0 puste, 1 bialy pion, 2 biala damka, -1 cza |
| `WarcabyModul.kt` | 24 | Gry: warcaby polskie z komputerem (port z CM5-Jimi). © Artur Knez |
| `WarcabyView.kt` | 125 | Plansza warcabow: rysowanie i dotyk. © Artur Knez |
| `Wersja.kt` | 20 | Numer wersji (etap i kompilacja) oraz informacja o prawach autorskich. |
| `WiadomosciLog.kt` | 69 | Lokalny zapis treści powiadomień z WhatsAppa, SMS-ów i poczty (14 dni, do 500 pozycji), żeby Jimi mógł je przeczytać także po zamknięciu powiadomienia. Plik zostaje tylko w telefonie (nie trafia do kopii zapasowej ani do AI, chyba |
| `WiadomosciModul.kt` | 75 | Wiadomości: nagłówki z RSS (TVN24 i Polsat News dla kraju i świata, Google News dla miejscowości i działów). |
| `WiedzaModul.kt` | 227 | Lokalna wiedza Jimiego: uczy się z polskiej Wikipedii i zapisuje hasła w telefonie (filesDir/wiedza.json). Najpierw szuka u siebie (działa bez internetu), dopiero potem w Wikipedii i zapisuje wynik. |
| `WifiActivity.kt` | 222 | Lista widocznych sieci Wi-Fi w zasięgu + logowanie do nich (polecenia "pokaż sieci wifi", "wifi", "połącz z wifi"). Android nie pozwala aplikacjom łączyć się z siecią po cichu bez zgody użytkownika - przy pierwszym dodaniu sugesti |
| `WifiModul.kt` | 21 | Lista sieci Wi-Fi w zasięgu i logowanie do nich. © Artur Knez |
| `WykresSlupkowy.kt` | 46 | Poziome słupki z podpisami (jak wykres w Statystykach CM5). © Artur Knez |
| `YtModul.kt` | 60 | Filmy z YouTube w czacie (oficjalny odtwarzacz osadzony). „Pokaż film z YouTube o koniach” albo „pokaż film” + wklejony link. Adres szuka AI z wyszukiwaniem (Gemini), a każdy kandydat jest sprawdzany w YouTube (oEmbed), czy istnie |
| `ZegarekGlos.kt` | 86 | Czyta odpowiedź na głośniku zegarka (Bluetooth, jak przy rozmowie). Gdy zegarek nie jest dostępny jako urządzenie audio, czyta zwykłym głosem na telefonie. © Artur Knez |
| `ZegarekModul.kt` | 115 | Powiadomienia Jimiego dla zegarka Garmin (Fenix). Zegarek lustrzanie pokazuje powiadomienia telefonu (aplikacja Garmin Connect), więc Jimi wysyła zwykłe powiadomienie „Jimi” z krótką treścią. Opcja włącz/wyłącz i godziny w ustawie |
| `ZegarekMost.kt` | 291 | Most do aplikacji „Jimi” na zegarku Garmin (Connect IQ), przez Garmin Connect na telefonie. Z zegarka przychodzi polecenie (słownik {"t": "tekst"}), Jimi wykonuje je jak wpisane i odsyła odpowiedź na ekran zegarka. Działa, gdy pro |
| `Zuzycie.kt` | 82 | Licznik użycia dostawców AI: zapytania, błędy, tokeny i przesłane bajty, w podziale na dni. Dane tylko w telefonie. © Artur Knez |

## Pakiet `pl.artsoft.rozmowki` (2 plików, 811 linii)

| Plik | Linii | Opis (z komentarza w kodzie) |
| --- | --- | --- |
| `MainActivity.kt` | 803 |  |
| `R.kt` | 8 | Przekierowanie zasobów: oryginalny MainActivity.kt (bez zmian) odwołuje się do R.drawable.donate_qr z własnego pakietu. |
