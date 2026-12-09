import Toybox.Communications;
import Toybox.Lang;
import Toybox.WatchUi;

// Lista poleceń: etykieta na zegarku i tekst, który trafia do Jimiego tak, jakbyś go wpisał.
// Chcesz inne polecenie? Dopisz tu wiersz addPolecenie("Etykieta", "tekst dla Jimiego").
class MenuPolecen extends WatchUi.Menu2 {

    function initialize() {
        Menu2.initialize({ :title => "Jimi" });
        addPolecenie("Stop", "stop");
        addPolecenie("Która godzina", "która jest godzina");
        addPolecenie("Jaki dziś dzień", "jaki jest dzisiaj dzień");
        addPolecenie("Minutnik 5 min", "ustaw minutnik na 5 minut");
        addPolecenie("Minutnik 10 min", "ustaw minutnik na 10 minut");
    }

    function addPolecenie(etykieta, tekst) {
        Menu2.addItem(new WatchUi.MenuItem(etykieta, null, tekst, {}));
    }
}

class MenuPolecenDelegate extends WatchUi.Menu2InputDelegate {

    function initialize() {
        Menu2InputDelegate.initialize();
    }

    function onSelect(item) {
        var polecenie = item.getId();
        Ekran.pokaz("Wysyłam…", false);
        Communications.transmit({ "t" => polecenie }, null, new Wysylka());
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
