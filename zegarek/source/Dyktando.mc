import Toybox.Audio;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;
import Toybox.Timer;

// Przycisk "Mów": nagranie z mikrofonu zegarka (Ogg/Opus 16 kHz mono), potem wysyłka kawałkami na telefon.
// Telefon (Jimi) rozpoznaje mowę i odsyła odpowiedź. Nagranie trwa do stuknięcia/START albo maksymalnie 9 s.
class Dyktando {
    var kawalki = [];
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
        if (aktywne) {
            kawalki.add(dane);
        } else if (!wyslano) {
            kawalki.add(dane);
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
        if (kawalki.size() == 0) {
            Ekran.pokaz("Nic nie nagrano. Spróbuj jeszcze raz.", true);
            return;
        }
        var sesja = System.getTimer();
        new WysylkaNagrania(kawalki, sesja).nastepny();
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

// Wysyła kawałki jeden po drugim (następny dopiero po potwierdzeniu poprzedniego).
class WysylkaNagrania extends Communications.ConnectionListener {
    var lista;
    var sesja;
    var idx = 0;

    function initialize(l, s) {
        Communications.ConnectionListener.initialize();
        lista = l;
        sesja = s;
    }

    function nastepny() {
        if (idx >= lista.size()) {
            Ekran.pokaz("Wysłano nagranie. Czekam na Jimiego…", false);
            return;
        }
        var kawalek = { "a" => sesja, "i" => idx, "n" => lista.size(), "d" => lista[idx] };
        idx += 1;
        Communications.transmit(kawalek, null, self);
    }

    function onComplete() {
        nastepny();
    }

    function onError() {
        Ekran.pokaz("Błąd wysyłania nagrania na telefon.", true);
    }
}
