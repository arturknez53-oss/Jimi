import Toybox.Communications;
import Toybox.Graphics;
import Toybox.Application;
import Toybox.Lang;
import Toybox.WatchUi;

// Menu poleceń. Pierwsza pozycja to "Mów" (nagranie głosu), reszta pochodzi z listy ustawianej w Jimim na telefonie
// (Ustawienia, Zegarek Garmin, Polecenia w menu zegarka). Wiersz listy: "Etykieta|polecenie dla Jimiego".
class MenuPolecen extends WatchUi.Menu2 {
    var ile = 0;

    function initialize() {
        Menu2.initialize({ :title => new TytulMenu() });
    }

    function domyslne() {
        return [
            "Stop|stop",
            "Która godzina|która jest godzina",
            "Jaki dziś dzień|jaki jest dzisiaj dzień",
            "Minutnik 5 min|ustaw minutnik na 5 minut",
            "Minutnik 10 min|ustaw minutnik na 10 minut"
        ];
    }

    function ustaw(lista) {
        if (lista == null || !(lista instanceof Lang.Array) || lista.size() == 0) {
            lista = domyslne();
        }
        while (ile > 0) {
            Menu2.deleteItem(0);
            ile -= 1;
        }
        Menu2.addItem(new WatchUi.MenuItem("Mów", "powiedz polecenie", "__mow", {}));
        ile += 1;
        for (var i = 0; i < lista.size(); i++) {
            var wiersz = lista[i].toString();
            var k = wiersz.find("|");
            var etykieta = wiersz;
            var polecenie = wiersz;
            if (k != null) {
                etykieta = wiersz.substring(0, k);
                polecenie = wiersz.substring(k + 1, wiersz.length());
            }
            Menu2.addItem(new WatchUi.MenuItem(etykieta, null, polecenie, {}));
            ile += 1;
        }
        var lok = Lokalne.lista();
        for (var j = 0; j < lok.size(); j++) {
            var w2 = lok[j].toString();
            var k2 = w2.find("|");
            Menu2.addItem(new WatchUi.MenuItem(w2.substring(0, k2), "na zegarku", w2.substring(k2 + 1, w2.length()), {}));
            ile += 1;
        }
        Menu2.addItem(new WatchUi.MenuItem("O programie", "© Artur Knez", "__info", {}));
        ile += 1;
    }
}

class MenuPolecenDelegate extends WatchUi.Menu2InputDelegate {

    function initialize() {
        Menu2InputDelegate.initialize();
    }

    function onSelect(item) {
        var id = item.getId();
        if (id.equals("__mow")) {
            Ekran.dyktando = new Dyktando();
            Ekran.dyktando.start();
            return;
        }
        if (id.toString().substring(0, 1).equals("@")) {
            Ekran.pokaz(Lokalne.wykonaj(id.toString()), false);
            return;
        }
        if (id.equals("__info")) {
            Ekran.pokaz("Jimi na zegarku\n© Artur Knez\nWszelkie prawa zastrzeżone.", false);
            return;
        }
        Ekran.pokaz("Wysyłam…", false);
        Communications.transmit({ "t" => id }, null, new Wysylka());
    }
}

class Wysylka extends Communications.ConnectionListener {

    function initialize() {
        Communications.ConnectionListener.initialize();
    }

    function onComplete() {
        Ekran.pokaz("Wysłano. Czekam na Jimiego…", false);
    }

    function onError() {
        Ekran.pokaz("Brak połączenia z telefonem. Sprawdź Garmin Connect i Jimiego.", true);
    }
}

// Tytuł menu: ikona Jimiego (jak na telefonie) i napis.
class TytulMenu extends WatchUi.Drawable {
    var ikona;

    function initialize() {
        Drawable.initialize({});
        ikona = WatchUi.loadResource(Rez.Drawables.MenuIcon);
    }

    function draw(dc as Graphics.Dc) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var iw = ikona.getWidth();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        var napis = "Jimi";
        var tw = dc.getTextWidthInPixels(napis, Graphics.FONT_SMALL);
        var razem = iw + 8 + tw;
        var x = (w - razem) / 2;
        dc.drawBitmap(x, (h - ikona.getHeight()) / 2, ikona);
        dc.drawText(x + iw + 8, h / 2, Graphics.FONT_SMALL, napis, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
    }
}
