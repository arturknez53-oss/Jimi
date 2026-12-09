import Toybox.Application;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.WatchUi;

// Jimi na zegarku: menu poleceń + ekran z odpowiedzią Jimiego. (c) Artur Knez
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
        return [ new MenuPolecen(), new MenuPolecenDelegate() ];
    }

    // Odpowiedź od Jimiego z telefonu: słownik {"t" => "tekst"} albo sam tekst.
    function naWiadomosc(msg as Communications.PhoneAppMessage) as Void {
        var dane = msg.data;
        var tekst = null;
        if (dane instanceof Lang.Dictionary) {
            tekst = dane["t"];
        } else if (dane instanceof Lang.String) {
            tekst = dane;
        }
        if (tekst == null) {
            return;
        }
        Ekran.pokaz(tekst.toString(), true);
    }
}
