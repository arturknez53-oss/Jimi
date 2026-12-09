import Toybox.Application;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.WatchUi;

// Jimi na zegarku: menu poleceń (lista z telefonu), przycisk Mów i ekran z odpowiedzią Jimiego. (c) Artur Knez
class JimiApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state) {
        Communications.registerForPhoneAppMessages(method(:naWiadomosc));
    }

    function onStop(state) {
        Communications.registerForPhoneAppMessages(null);
    }

    function getInitialView() {
        var menu = new MenuPolecen();
        Ekran.menu = menu;
        menu.ustaw(Application.Storage.getValue("menu"));
        // prosimy telefon o aktualną listę poleceń (gdy telefon jest poza zasięgiem, zostaje ostatnia zapamiętana)
        Communications.transmit({ "c" => "menu" }, null, new CichyListener());
        return [ menu, new MenuPolecenDelegate() ];
    }

    // Wiadomość z telefonu: {"t" => odpowiedź} albo {"m" => lista poleceń "Etykieta|polecenie"}.
    function naWiadomosc(msg as Communications.PhoneAppMessage) as Void {
        var dane = msg.data;
        if (dane instanceof Lang.Dictionary) {
            var lista = dane["m"];
            if (lista != null) {
                Application.Storage.setValue("menu", lista);
                if (Ekran.menu != null) {
                    Ekran.menu.ustaw(lista);
                    WatchUi.requestUpdate();
                }
                return;
            }
            var tekst = dane["t"];
            if (tekst != null) {
                Ekran.pokaz(tekst.toString(), true);
            }
        } else if (dane instanceof Lang.String) {
            Ekran.pokaz(dane, true);
        }
    }
}

// Wysyłka, której wynik nas nie obchodzi (np. prośba o listę poleceń).
class CichyListener extends Communications.ConnectionListener {
    function initialize() {
        Communications.ConnectionListener.initialize();
    }
    function onComplete() {
    }
    function onError() {
    }
}
