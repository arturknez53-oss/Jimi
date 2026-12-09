import Toybox.ActivityMonitor;
import Toybox.Attention;
import Toybox.Lang;
import Toybox.Position;
import Toybox.System;
import Toybox.Time;
import Toybox.Time.Gregorian;
import Toybox.Timer;
import Toybox.Weather;

// Polecenia wykonywane lokalnie na zegarku, bez telefonu i internetu. (c) Artur Knez
module Lokalne {
    var stoperStart = 0;
    var minutnik = null;

    function lista() {
        return [
            "Godzina i data|@czas",
            "Bateria|@bateria",
            "Kroki i kalorie|@kroki",
            "Tętno|@tetno",
            "Pogoda|@pogoda",
            "Pozycja GPS|@gps",
            "Minutnik 5 min|@min5",
            "Minutnik 15 min|@min15",
            "Stoper|@stoper"
        ];
    }

    function dwie(n) {
        return n.format("%02d");
    }

    // Zwraca tekst do pokazania na ekranie.
    function wykonaj(id) {
        if (id.equals("@czas")) {
            return czas();
        } else if (id.equals("@bateria")) {
            var st = System.getSystemStats();
            return "Bateria: " + st.battery.format("%d") + "%";
        } else if (id.equals("@kroki")) {
            return kroki();
        } else if (id.equals("@tetno")) {
            return tetno();
        } else if (id.equals("@pogoda")) {
            return pogoda();
        } else if (id.equals("@gps")) {
            return gps();
        } else if (id.equals("@min5")) {
            return uruchomMinutnik(5);
        } else if (id.equals("@min15")) {
            return uruchomMinutnik(15);
        } else if (id.equals("@stoper")) {
            return stoper();
        }
        return "Nieznane polecenie.";
    }

    function czas() {
        var dni = ["niedziela", "poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota"];
        var t = Gregorian.info(Time.now(), Time.FORMAT_SHORT);
        return dwie(t.hour) + ":" + dwie(t.min) + "\n" + dni[t.day_of_week - 1] + "\n" + dwie(t.day) + "." + dwie(t.month) + "." + t.year;
    }

    function kroki() {
        var i = ActivityMonitor.getInfo();
        var w = "Kroki: " + i.steps;
        if (i.stepGoal != null) {
            w += " z " + i.stepGoal;
        }
        if (i.calories != null) {
            w += "\nKalorie: " + i.calories;
        }
        if (i.floorsClimbed != null) {
            w += "\nPiętra: " + i.floorsClimbed;
        }
        return w;
    }

    function tetno() {
        var it = ActivityMonitor.getHeartRateHistory(1, true);
        var p = it.next();
        if (p != null && p.heartRate != ActivityMonitor.INVALID_HR_SAMPLE) {
            return "Tętno: " + p.heartRate + " bpm";
        }
        return "Brak odczytu tętna. Załóż zegarek ściśle na nadgarstek.";
    }

    function pogoda() {
        var c = Weather.getCurrentConditions();
        if (c == null) {
            return "Brak danych pogodowych. Zegarek pobiera je przez telefon.";
        }
        var w = "";
        if (c.temperature != null) {
            w += "Temperatura: " + c.temperature + " °C\n";
        }
        if (c.feelsLikeTemperature != null) {
            w += "Odczuwalna: " + c.feelsLikeTemperature + " °C\n";
        }
        if (c.relativeHumidity != null) {
            w += "Wilgotność: " + c.relativeHumidity + "%\n";
        }
        if (c.windSpeed != null) {
            w += "Wiatr: " + c.windSpeed.format("%.1f") + " m/s";
        }
        if (w.equals("")) {
            return "Brak danych pogodowych.";
        }
        return w;
    }

    function gps() {
        var p = Position.getInfo();
        if (p.position == null) {
            return "Brak pozycji GPS. Wyjdź na zewnątrz i spróbuj ponownie.";
        }
        var d = p.position.toDegrees();
        return "Pozycja:\n" + d[0].format("%.5f") + ", " + d[1].format("%.5f");
    }

    function uruchomMinutnik(minuty) {
        if (minutnik != null) {
            minutnik.stop();
        }
        minutnik = new Timer.Timer();
        minutnik.start(new Method(Lokalne, :minutnikKoniec), minuty * 60 * 1000, false);
        return "Minutnik: " + minuty + " min. Nie zamykaj aplikacji Jimi na zegarku.";
    }

    function minutnikKoniec() as Void {
        minutnik = null;
        if (Attention has :playTone) {
            Attention.playTone(Attention.TONE_ALERT_HI);
        }
        Ekran.pokaz("Minutnik: czas minął!", true);
    }

    function stoper() {
        if (stoperStart == 0) {
            stoperStart = System.getTimer();
            return "Stoper ruszył. Wybierz Stoper ponownie, aby zatrzymać.";
        }
        var ms = System.getTimer() - stoperStart;
        stoperStart = 0;
        var s = ms / 1000;
        return "Stoper: " + (s / 60) + " min " + dwie(s % 60) + " s";
    }
}
