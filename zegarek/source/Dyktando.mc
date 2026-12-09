import Toybox.Audio;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;
import Toybox.StringUtil;
import Toybox.Timer;

// Przycisk "Mów": nagranie z mikrofonu zegarka (Ogg/Opus 16 kHz mono), potem wysyłka kawałkami na telefon.
// Telefon (Jimi) rozpoznaje mowę i odsyła odpowiedź. Nagranie trwa do stuknięcia/START albo maksymalnie 9 s.
class Dyktando {
    var strumien = null;
    var aktywne = false;
    var wyslano = false;
    var zegarMax = null;
    var zegarWysylki = null;

    function initialize() {
    }

    function start() {
        if (!(Toybox has :Audio)) {
            Ekran.pokaz("Ten zegarek nie udostępnia mikrofonu aplikacjom.", true);
            return;
        }
        try {
            var format = {
                :containerFormat => Audio.CONTAINER_OGG,
                :codec => Audio.CODEC_OPUS,
                :frequency => Audio.FREQ_16_KHZ,
                :channels => Audio.CHANNEL_MONO
            };
            var ust = {
                :format => format,
                :windowSize => 2048,
                :windowFilledBehavior => Audio.Capture.WINDOW_FILLED_CONTINUE,
                :filters => []
            };
            Audio.Capture.initializeAudioCapture(new WywolaniaNagrania(self), ust);
            Audio.Capture.start();
            aktywne = true;
            Ekran.pokaz("Mów teraz…\nStuknij ekran albo START, gdy skończysz.", true);
            zegarMax = new Timer.Timer();
            zegarMax.start(method(:koniecCzasu), 9000, false);
        } catch (ex) {
            aktywne = false;
            Ekran.pokaz("Nie mogę włączyć mikrofonu: " + ex.getErrorMessage(), true);
        }
    }

    function koniecCzasu() as Void {
        stop();
    }

    // Koniec nagrywania: reszta danych dojdzie jeszcze do onData, więc wysyłamy z krótkim opóźnieniem.
    function stop() {
        if (!aktywne) {
            return;
        }
        aktywne = false;
        Ekran.pokaz("Przetwarzam nagranie…", false);
        try {
            Audio.Capture.stop();
        } catch (ex) {
        }
        zegarWysylki = new Timer.Timer();
        zegarWysylki.start(method(:wyslij), 700, false);
    }

    // Anulowanie (przycisk wstecz): nic nie wysyłamy.
    function anuluj() {
        if (aktywne) {
            aktywne = false;
            wyslano = true;
            try {
                Audio.Capture.stop();
            } catch (ex) {
            }
        }
    }

    function dodaj(dane) {
        if (!wyslano) {
            if (strumien == null) {
                strumien = new Strumien(System.getTimer());
            }
            strumien.dodaj(dane);
        }
    }

    function blad(kod) {
        if (aktywne) {
            aktywne = false;
            wyslano = true;
            Ekran.pokaz("Błąd nagrywania (kod " + kod + ").", true);
        }
    }

    function wyslij() as Void {
        if (wyslano) {
            return;
        }
        wyslano = true;
        if (strumien == null) {
            Ekran.pokaz("Nic nie nagrano. Spróbuj jeszcze raz.", true);
            return;
        }
        strumien.koniec();
    }
}

class WywolaniaNagrania {
    var wlasciciel;

    function initialize(w) {
        wlasciciel = w;
    }

    function onData(dane as Lang.ByteArray) as Void {
        wlasciciel.dodaj(dane);
    }

    function onError(kod as Audio.Capture.Error) as Void {
        wlasciciel.blad(kod);
    }

    function onComplete() as Void {
    }
}

// Wysyła kawałki na bieżąco, jeden po drugim (następny po potwierdzeniu poprzedniego); na końcu sygnał końca.
class Strumien extends Communications.ConnectionListener {
    var kolejka = [];
    var sesja;
    var idx = 0;
    var zajety = false;
    var koniecZgloszony = false;
    var koniecWyslany = false;

    function initialize(s) {
        Communications.ConnectionListener.initialize();
        sesja = s;
    }

    // Bajty Ogg/Opus tną się na małe kawałki i idą jako tekst base64 (surowe ByteArray w wiadomościach znikały po drodze).
    function dodaj(dane) {
        var n = dane.size();
        var od = 0;
        while (od < n) {
            var do2 = od + 600;
            if (do2 > n) {
                do2 = n;
            }
            kolejka.add(StringUtil.convertEncodedString(dane.slice(od, do2), {
                :fromRepresentation => StringUtil.REPRESENTATION_BYTE_ARRAY,
                :toRepresentation => StringUtil.REPRESENTATION_STRING_BASE64
            }));
            od = do2;
        }
        nastepny();
    }

    function koniec() {
        koniecZgloszony = true;
        nastepny();
    }

    function nastepny() {
        if (zajety) {
            return;
        }
        if (kolejka.size() > 0) {
            var dane = kolejka[0];
            kolejka = kolejka.slice(1, kolejka.size());
            zajety = true;
            Communications.transmit({ "a" => sesja, "i" => idx, "d" => dane }, null, self);
            idx += 1;
        } else if (koniecZgloszony && !koniecWyslany) {
            koniecWyslany = true;
            zajety = true;
            Communications.transmit({ "a" => sesja, "i" => idx, "e" => 1 }, null, self);
        }
    }

    function onComplete() {
        zajety = false;
        if (koniecWyslany && kolejka.size() == 0) {
            Ekran.pokaz("Wysłano nagranie. Czekam na Jimiego…", false);
            return;
        }
        nastepny();
    }

    function onError() {
        zajety = false;
        Ekran.pokaz("Błąd wysyłania nagrania na telefon.", true);
    }
}
