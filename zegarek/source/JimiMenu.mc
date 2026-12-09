import Toybox.Communications;
import Toybox.Lang;
import Toybox.WatchUi;

// Menu poleceń. Pierwsza pozycja to "Mów" (nagranie głosu), reszta pochodzi z listy ustawianej w Jimim na telefonie
// (Ustawienia, Zegarek Garmin, Polecenia w menu zegarka). Wiersz listy: "Etykieta|polecenie dla Jimiego".
class MenuPolecen extends WatchUi.Menu2 {

    function initialize() {
        Menu2.initialize({ :title => "Jimi" });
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
        while (Menu2.getItemCount() > 0) {
            Menu2.deleteItem(0);
        }
        Menu2.addItem(new WatchUi.MenuItem("Mów", "powiedz polecenie", "__mow", {}));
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
        }
        Menu2.addItem(new WatchUi.MenuItem("O programie", "© Artur Knez", "__info", {}));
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
