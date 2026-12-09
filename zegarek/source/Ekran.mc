import Toybox.Attention;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

// Ekran z tekstem (odpowiedź Jimiego albo stan wysyłania), z przewijaniem przyciskami góra/dół.
module Ekran {
    var tekst = "";
    var otwarty = false;
    var przesuniecie = 0;
    var menu = null;       // menu poleceń (żeby telefon mógł je odświeżyć)
    var dyktando = null;   // trwające nagranie (przycisk Mów)

    function pokaz(t, wibruj) {
        tekst = t;
        przesuniecie = 0;
        if (wibruj && (Attention has :vibrate)) {
            Attention.vibrate([ new Attention.VibeProfile(60, 250) ]);
        }
        if (otwarty) {
            WatchUi.requestUpdate();
        } else {
            otwarty = true;
            WatchUi.pushView(new OdpowiedzWidok(), new OdpowiedzDelegate(), WatchUi.SLIDE_UP);
        }
    }

    // Dzieli tekst na wiersze mieszczące się w podanej szerokości.
    function zawin(dc, t, szer, font) {
        var wynik = [];
        var znaki = t.toCharArray();
        var slowo = "";
        var linia = "";
        for (var i = 0; i <= znaki.size(); i++) {
            var c = (i < znaki.size()) ? znaki[i] : ' ';
            if (c == ' ' || c == '\n') {
                if (slowo.length() > 0) {
                    var proba = (linia.length() == 0) ? slowo : (linia + " " + slowo);
                    if (linia.length() == 0 || dc.getTextWidthInPixels(proba, font) <= szer) {
                        linia = proba;
                    } else {
                        wynik.add(linia);
                        linia = slowo;
                    }
                    slowo = "";
                }
                if (c == '\n') {
                    wynik.add(linia);
                    linia = "";
                }
            } else {
                slowo = slowo + c.toString();
            }
        }
        if (linia.length() > 0) {
            wynik.add(linia);
        }
        return wynik;
    }
}

class OdpowiedzWidok extends WatchUi.View {

    function initialize() {
        View.initialize();
    }

    function onUpdate(dc) {
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();
        var szer = dc.getWidth();
        var wys = dc.getHeight();
        var font = Graphics.FONT_SMALL;
        var h = dc.getFontHeight(font);
        var wiersze = Ekran.zawin(dc, Ekran.tekst, (szer * 76) / 100, font);
        var ileMiesci = ((wys * 66) / 100) / h;
        if (ileMiesci < 1) {
            ileMiesci = 1;
        }
        var maxPrzes = wiersze.size() - ileMiesci;
        if (maxPrzes < 0) {
            maxPrzes = 0;
        }
        if (Ekran.przesuniecie > maxPrzes) {
            Ekran.przesuniecie = maxPrzes;
        }
        var y = (wys * 17) / 100;
        for (var i = Ekran.przesuniecie; i < wiersze.size() && i < Ekran.przesuniecie + ileMiesci; i++) {
            dc.drawText(szer / 2, y, font, wiersze[i], Graphics.TEXT_JUSTIFY_CENTER);
            y += h;
        }
    }
}

class OdpowiedzDelegate extends WatchUi.BehaviorDelegate {

    function initialize() {
        BehaviorDelegate.initialize();
    }

    function onNextPage() {
        Ekran.przesuniecie += 1;
        WatchUi.requestUpdate();
        return true;
    }

    function onPreviousPage() {
        if (Ekran.przesuniecie > 0) {
            Ekran.przesuniecie -= 1;
        }
        WatchUi.requestUpdate();
        return true;
    }

    // Stuknięcie ekranu albo START: koniec nagrywania.
    function onSelect() {
        if (Ekran.dyktando != null) {
            Ekran.dyktando.stop();
        }
        return true;
    }

    function onBack() {
        if (Ekran.dyktando != null) {
            Ekran.dyktando.anuluj();
        }
        Ekran.otwarty = false;
        WatchUi.popView(WatchUi.SLIDE_DOWN);
        return true;
    }
}
