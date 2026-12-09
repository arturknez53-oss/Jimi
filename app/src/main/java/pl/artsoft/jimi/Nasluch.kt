package pl.artsoft.jimi

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.text.Normalizer
import java.util.Locale

/**
 * Ciągłe nasłuchiwanie po hasłach. Dwa stany:
 *  - czuwa: Jimi słucha poleceń bez hasła; po 3,5 min bez mówienia zasypia,
 *  - śpi: słucha tylko hasła "Jimi" (reszta jest odrzucana, nic nie jest wysyłane do AI).
 * Działa, gdy aplikacja jest na ekranie (tak wymaga Android dla mikrofonu i uruchamiania aplikacji).
 */
class Nasluch(
    private val akt: Context,
    private val naKomende: (String) -> Unit,
    private val naStan: (Boolean) -> Unit,
    private val naObudzenie: () -> Unit,
    private val naSen: () -> Unit = {}
) {
    companion object {
        const val CZAS_BEZCZYNNOSCI_MS = 210_000L // 3,5 minuty
        val STOP = Regex("^(?:stop|przerwij|anuluj|przestan|przestan mowic|cisza|cicho|dosc|zatrzymaj|zamilknij|wystarczy)$")
        private val STOP_SLOWA = setOf("stop", "przerwij", "anuluj", "przestan", "cisza", "cicho", "dosc", "zatrzymaj", "zamilknij", "wystarczy")
        private val HASLA = setOf("jimi", "jimmy", "jimmi", "jimy", "dzimi", "dzimmi", "gimi", "gimmy", "jimie", "jimiego")
        fun dostepne(c: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(c)
        @Volatile var biezacy: Nasluch? = null
    }

    init { biezacy = this }

    private var ostatniBlad = -1
    private var bledow = 0
    private var wynikow = 0
    private var ostatniTekst = ""
    private var startow = 0
    private var ostatniaPetla = 0L
    private var reanimacji = 0
    private var pustychZRzedu = 0
    private var odKiedyCisza = 0L

    /** Lokalne wykrywanie hasła (Vosk) zamiast pętli rozpoznawania Google; włączane w Ustawieniach → Czuwanie. */
    private val vosk by lazy { HasloVosk(akt.applicationContext) }
    @Volatile private var voskBlad = false
    private fun trybVosk(): Boolean =
        !voskBlad && Ustawienia.pobierz(akt, "wykrywanie_hasla", "google") == "vosk" && HasloVosk.gotowy(akt)

    private fun startVosk() {
        if (vosk.pracuje()) return
        ostatniaPetla = System.currentTimeMillis()
        vosk.start({
            // hasło usłyszane: budzimy Jimiego, a polecenia przyjmie zwykłe rozpoznawanie
            if (dziala && !czuwa && !pauza && !tylkoStop) {
                obudz()
                naObudzenie()
                if (!pauza) { ui.removeCallbacks(ponow); ui.postDelayed(ponow, 300) }
            } else if (dziala && !pauza) {
                ui.removeCallbacks(ponow); ui.postDelayed(ponow, 300)
            }
        }, { blad ->
            // Vosk nie działa: wracamy do rozpoznawania Google (do ponownego uruchomienia Jimiego)
            voskBlad = true
            Ustawienia.zapisz(akt, "vosk_blad", CzuwanieStraznik.czas() + " " + blad)
            if (dziala && !pauza) { ui.removeCallbacks(ponow); ui.post(ponow) }
        })
    }

    private fun stopVosk() { try { vosk.stop() } catch (e: Exception) { } }

    /**
     * Oszczędzanie baterii: gdy ekran jest wyłączony, telefon nie ładuje się i od dawna nikt nic nie mówi,
     * przerwa między kolejnymi sesjami nasłuchu rośnie (najpierw 250 ms, po 2 min ciszy 700 ms, po 10 min 1,2 s).
     * Ekran włączony, ładowanie albo rozmowa w toku: zawsze 250 ms, Jimi reaguje od razu.
     */
    private fun przerwaMiedzySesjami(): Long {
        if (czuwa || tylkoStop) return 250L
        try {
            val pm = akt.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (pm.isInteractive) { odKiedyCisza = 0L; return 250L }
            val bat = akt.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val stan = bat?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            if (stan != 0) return 250L
        } catch (e: Exception) { return 250L }
        val teraz = System.currentTimeMillis()
        if (odKiedyCisza == 0L) odKiedyCisza = teraz
        val cisza = teraz - odKiedyCisza
        return if (cisza > 10 * 60_000L) 1200L else if (cisza > 2 * 60_000L) 700L else 250L
    }

    /** Gdy pętla nasłuchu stanęła (system uśpił rozpoznawanie), odtwarzamy rozpoznawanie od zera. */
    private val straznik = object : Runnable {
        override fun run() {
            if (!dziala) return
            if (!pauza && !(trybVosk() && vosk.pracuje()) && ostatniaPetla > 0 && System.currentTimeMillis() - ostatniaPetla > 90_000L) {
                reanimacji++
                Ustawienia.zapisz(akt, "czuw_reanimacji", ((Ustawienia.pobierz(akt, "czuw_reanimacji", "0").toIntOrNull() ?: 0) + 1).toString())
                stworz()
                sluchajZnowu()
            }
            ui.postDelayed(this, 60_000L)
        }
    }

    /** Diagnoza słuchania: co robi rozpoznawanie mowy. */
    fun opis(): String =
        "Słuchanie: " + (if (dziala) "włączone" else "WYŁĄCZONE") + ", " + (if (czuwa) "czuwa" else "śpi (czeka na hasło Jimi)") +
            ", pauza: " + pauza + ", muzyka gra: " + (dzwiek.isMusicActive || Odtwarzacz.graRadio()) +
            "\nStartów: " + startow + ", wyników: " + wynikow + ", błędów: " + bledow + " (ostatni kod: " + ostatniBlad + ")" +
            "\nOstatnio usłyszane: " + (if (ostatniTekst.isBlank()) "nic" else ostatniTekst) +
            "\nWykrywanie hasła: " + (if (trybVosk()) "Vosk (lokalnie), pracuje: " + vosk.pracuje() + ", wykryć: " + vosk.wykryc else "Google" + (if (voskBlad) " (Vosk zgłosił błąd: " + vosk.ostatniBlad + ")" else "")) +
            "\nSłuchawki BT: " + (Mikrofon.urzadzenie(akt)?.productName ?: "brak") + ", mikrofon BT aktywny: " + Mikrofon.aktywny()

    private val ui = Handler(Looper.getMainLooper())
    private var rozpoznawacz: SpeechRecognizer? = null
    private var dziala = false
    private var strumienBt: MikrofonBt? = null
    private var pauza = false
    var czuwa = false
        private set

    private val dzwiek = akt.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val wyciszone = ArrayList<Int>()

    /**
     * Rozpoznawanie mowy piszczy przy każdym starcie i końcu nasłuchu (co kilkanaście sekund).
     * Wyciszamy tylko na chwilę samego pisku (potem przywrocPoPisku), dzwonka, powiadomień i dźwięków systemowych nie ruszamy wcale (na Samsungu są spięte); dźwięki, które sami wyciszył użytkownik, zostają bez zmian.
     * Gdy w tle gra muzyka lub radio, nie wyciszamy muzyki (wolimy pisk niż cisza w odtwarzaczu).
     */
    private fun wycisz() {
        ui.removeCallbacks(przywroc)
        if (wyciszone.isNotEmpty()) return
        val strumienie = ArrayList<Int>()
        if (!dzwiek.isMusicActive && Odtwarzacz.stan == "stop") strumienie.add(AudioManager.STREAM_MUSIC)
        for (st in strumienie) {
            try {
                if (!dzwiek.isStreamMute(st)) {
                    dzwiek.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, 0)
                    wyciszone.add(st)
                }
            } catch (e: Exception) { }
        }
    }

    /** Po pisku: oddaje dźwięk po cichu (bez FLAG_SHOW_UI, żeby panel głośności nie wyskakiwał co chwilę). */
    private val przywroc = Runnable {
        for (st in wyciszone) {
            try { dzwiek.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, 0) } catch (e: Exception) { }
        }
        wyciszone.clear()
    }

    private fun przywrocZa(ms: Long) {
        ui.removeCallbacks(przywroc)
        ui.postDelayed(przywroc, ms)
    }

    private fun wyciszKoniec() {
        if (tylkoStop || pauza) return
        wycisz()
        przywrocZa(700)
    }

    private fun odcisz() {
        ui.removeCallbacks(przywroc)
        for (st in wyciszone) {
            // FLAG_SHOW_UI: tak jak fizyczny przycisk głośności - bez tej flagi odciszenie bywa na tym telefonie
            // "ciche" (nie dociera do sprzętu), aż ktoś naciśnie przycisk naprawdę.
            try { dzwiek.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI) } catch (e: Exception) { }
        }
        wyciszone.clear()
        odblokujMuzyke()
    }

    /** Mowa i radio idą strumieniem muzyki: gdyby został wyciszony (np. przez rozpoznawanie mowy), odblokuj go bez ruszania głośności. */
    private fun odblokujMuzyke() {
        try {
            if (dzwiek.isStreamMute(AudioManager.STREAM_MUSIC)) dzwiek.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
        } catch (e: Exception) { }
    }

    private val odblokuj = Runnable { if (pauza) odblokujMuzyke() }

    /**
     * Na niektórych telefonach (Samsung, ekran wyłączony) mikrofon rozpoznawania mowy "zamarza" po
     * obudzeniu - pomaga dopiero ręczne naciśnięcie fizycznego przycisku głośności. Udaje to naciśnięcie
     * (ADJUST_SAME nic nie zmienia w głośności, tylko "dotyka" ścieżkę audio tak jak zrobiłby to przycisk).
     */
    private fun szturchnijAudio() {
        try { dzwiek.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, 0) } catch (e: Exception) { }
        try { dzwiek.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_SAME, 0) } catch (e: Exception) { }
    }

    private var fokus: AudioFocusRequest? = null

    /** Jawnie prosi o fokus audio na czas nasłuchu (rozpoznawanie mowy samo o to prosi, ale na tym telefonie to bywa niewystarczające). */
    private fun zdobadzFokus() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val atrybuty = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(atrybuty)
                    .build()
                fokus = f
                dzwiek.requestAudioFocus(f)
            } else {
                @Suppress("DEPRECATION")
                dzwiek.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        } catch (e: Exception) { }
    }

    private fun oddajFokus() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                fokus?.let { dzwiek.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                dzwiek.abandonAudioFocus(null)
            }
        } catch (e: Exception) { }
    }

    private val zasnij = Runnable { uspij() }
    private val ponow = Runnable { sluchajZnowu() }

    private fun norm(s: String): String {
        val d = Normalizer.normalize(s.lowercase(Locale("pl", "PL")), Normalizer.Form.NFD)
        return d.replace(Regex("\\p{M}+"), "").replace("ł", "l").replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
    }

    fun start() {
        if (dziala) return
        if (!dostepne(akt)) return
        dziala = true
        pauza = false
        ostatniaPetla = System.currentTimeMillis()
        ui.removeCallbacks(straznik)
        ui.postDelayed(straznik, 30_000L)
        naStan(czuwa)
        // hasło "Jimi" słuchamy zawsze przez mikrofon telefonu (niezależnie od słuchawek Bluetooth) - jest
        // od razu dostępny i nie wymaga czekania na połączenie, które po restarcie telefonu bywa niegotowe.
        stworz()
        sluchajZnowu()
    }

    fun stop() {
        dziala = false
        try { vosk.zwolnij() } catch (e: Exception) { }
        ui.removeCallbacks(straznik)
        Mikrofon.uzyj(akt, false)
        oddajFokus()
        odcisz()
        ui.removeCallbacks(ponow)
        ui.removeCallbacks(zasnij)
        zniszcz()
    }

    /** Jimi mówi lub czeka na odpowiedź: nadal słucha, ale reaguje tylko na „stop” (i podobne), nie na zwykłe polecenia. */
    @Volatile private var tylkoStop = false

    fun sluchajStopu() {
        if (!dziala) return
        tylkoStop = true
        pauza = false
        ui.removeCallbacks(ponow)
        zamknijStrumien()
        try { rozpoznawacz?.cancel() } catch (e: Exception) { }
        // Jimi zaraz zacznie mówić (wołający to robi tuż przed tts.speak()) - strumień mógł zostać
        // wyciszony przez wycisz() na czas poprzedniego nasłuchu; bez odciszenia tutaj mowa była
        // słyszalna dopiero po ręcznym naciśnięciu przycisku głośności (gdy aplikacja jest na ekranie,
        // ta ścieżka - nie pauzuj() - obsługuje mówienie Jimiego).
        odcisz()
        ui.postDelayed(ponow, 700)
    }

    fun wPauzie(): Boolean = pauza

    fun pauzuj() {
        tylkoStop = false
        pauza = true
        stopVosk()
        zamknijStrumien()
        oddajFokus()
        odcisz()
        // rozpoznawanie mowy potrafi wyciszyć strumień chwilę po anulowaniu, więc sprawdzamy jeszcze raz, zanim Jimi zacznie mówić
        ui.removeCallbacks(odblokuj)
        ui.postDelayed(odblokuj, 250)
        ui.postDelayed(odblokuj, 900)
        ui.removeCallbacks(ponow)
        try { rozpoznawacz?.cancel() } catch (e: Exception) { }
    }

    fun wznow() {
        if (!dziala) return
        tylkoStop = false
        pauza = false
        ui.removeCallbacks(ponow)
        ui.postDelayed(ponow, 400)
    }

    /** Wywołuj, gdy użytkownik coś robi ręcznie (pisze, dotyka), żeby nie zasnął w trakcie pracy. */
    fun aktywnosc() {
        if (czuwa) odnowZegar()
    }

    fun obudz() {
        if (!czuwa) {
            czuwa = true
            naStan(true)
            szturchnijAudio()
        }
        odnowZegar()
    }

    fun uspij() {
        ui.removeCallbacks(zasnij)
        if (czuwa) {
            czuwa = false
            naStan(false)
            // koniec rozmowy: oddajemy słuchawkom Bluetooth dobrą jakość dźwięku (A2DP) zamiast trzymać je w trybie rozmowy
            Mikrofon.uzyj(akt, false)
            if (dziala && !pauza && trybVosk()) {
                try { rozpoznawacz?.cancel() } catch (e: Exception) { }
                ui.removeCallbacks(ponow)
                ui.post(ponow)
            }
        }
    }

    private fun odnowZegar() {
        ui.removeCallbacks(zasnij)
        ui.postDelayed(zasnij, CZAS_BEZCZYNNOSCI_MS)
    }

    private fun stworz() {
        zniszcz()
        val r = SpeechRecognizer.createSpeechRecognizer(akt)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { przywrocZa(400) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { wyciszKoniec() }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onResults(wyniki: Bundle?) {
                wyciszKoniec()
                ostatniaPetla = System.currentTimeMillis()
                zamknijStrumien()
                val tekst = wyniki?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!tekst.isNullOrBlank()) { wynikow++; ostatniTekst = tekst; odKiedyCisza = 0L; przetworz(tekst) }
                if (dziala && !pauza) {
                    ui.removeCallbacks(ponow)
                    ui.postDelayed(ponow, przerwaMiedzySesjami())
                }
            }

            override fun onError(blad: Int) {
                wyciszKoniec()
                ostatniaPetla = System.currentTimeMillis()
                ostatniBlad = blad
                if (blad != SpeechRecognizer.ERROR_NO_MATCH && blad != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) bledow++
                zamknijStrumien()
                if (!dziala || pauza) return
                ui.removeCallbacks(ponow)
                when (blad) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        ui.postDelayed(ponow, przerwaMiedzySesjami())
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        dziala = false
                        odcisz()
                        naStan(false)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                        stworz()
                        ui.postDelayed(ponow, 1000)
                    }
                    else -> ui.postDelayed(ponow, 1500)
                }
            }
        })
        rozpoznawacz = r
    }

    private fun zamknijStrumien() {
        strumienBt?.zamknij()
        strumienBt = null
    }

    private fun zniszcz() {
        zamknijStrumien()
        try { rozpoznawacz?.cancel() } catch (e: Exception) { }
        try { rozpoznawacz?.destroy() } catch (e: Exception) { }
        rozpoznawacz = null
    }

    private fun sluchajZnowu() {
        if (!dziala || pauza) return
        ostatniaPetla = System.currentTimeMillis()
        // Śpimy i włączone jest lokalne wykrywanie hasła: słucha Vosk, rozpoznawanie Google zostaje wyłączone.
        if (!czuwa && !tylkoStop && trybVosk()) {
            try { rozpoznawacz?.cancel() } catch (e: Exception) { }
            zamknijStrumien()
            if (Mikrofon.aktywny()) Mikrofon.uzyj(akt, false)
            startVosk()
            return
        }
        stopVosk()
        // Każde uruchomienie rozpoznawania zabiera fokus audio i wstrzymuje muzykę lub radio, co ciągle ją przerywa.
        // Gdy coś gra, nie słuchamy (muzyka i tak zagłuszyłaby hasło) i sprawdzamy ponownie za chwilę.
        if (!tylkoStop && (dzwiek.isMusicActive || Odtwarzacz.graRadio())) {
            ui.removeCallbacks(ponow)
            ui.postDelayed(ponow, 2500)
            return
        }
        val r = rozpoznawacz ?: run { stworz(); rozpoznawacz } ?: return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, akt.packageName)
        if (!tylkoStop) { wycisz(); przywrocZa(1500) }
        szturchnijAudio()
        zdobadzFokus()
        zamknijStrumien()
        // słuchawki Bluetooth włączamy tylko, gdy Jimi jest już obudzony (rozmowa w toku) - w trakcie samego
        // czekania na hasło "Jimi" zostawiamy je w trybie muzyki (A2DP), żeby nie psuć jakości odtwarzania.
        if (czuwa || tylkoStop) Mikrofon.zadbaj(akt) else if (Mikrofon.aktywny()) Mikrofon.uzyj(akt, false)
        if (android.os.Build.VERSION.SDK_INT >= 33 && (czuwa || tylkoStop) && Mikrofon.aktywny()) {
            // słuchawki Bluetooth: dźwięk z ich mikrofonu podajemy rozpoznawaniu sami
            val s = MikrofonBt.otworz(akt)
            if (s != null) {
                strumienBt = s
                i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, s.odczyt)
                i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
                i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, MikrofonBt.PROBKI)
            } else {
                Mikrofon.zglosBlad(akt)
            }
        }
        startow++
        try {
            r.startListening(i)
        } catch (e: Exception) {
            stworz()
            ui.postDelayed(ponow, 1500)
        }
    }

    private fun przetworz(tekst: String) {
        val slowa = norm(tekst).split(" ").filter { it.isNotEmpty() }
        if (slowa.isEmpty()) return
        val poz = slowa.indexOfFirst { it in HASLA }
        if (tylkoStop) {
            // Jimi mówi albo pracuje: ma przerwać BEZWZGLĘDNIE na samo słowo "stop" (lub podobne), nawet gdy
            // rozpoznawanie dorzuci coś jeszcze (np. urywek własnego głosu Jimiego z głośnika) - dlatego
            // sprawdzamy, czy padło gdziekolwiek w wypowiedzi, a nie czy CAŁA wypowiedź to dokładnie "stop".
            if (slowa.any { it in STOP_SLOWA }) naKomende("stop")
            return
        }
        if (!czuwa) {
            // śpi: reaguje tylko na hasło
            if (poz < 0) return
            obudz()
            naObudzenie()
            // polecenie wypowiedziane od razu po haśle, np. "Jimi, ustaw minutnik na 5 minut"
            val reszta = slowa.drop(poz + 1).joinToString(" ")
            if (reszta.length > 2) naKomende(reszta)
            return
        }
        // czuwa: hasło na początku jest zbędne
        val polecenie = if (poz == 0) slowa.drop(1).joinToString(" ") else slowa.joinToString(" ")
        if (polecenie.isBlank()) {
            odnowZegar()
            naObudzenie()
            return
        }
        if (polecenie == "spij" || polecenie == "spac" || polecenie.startsWith("idz spac") || polecenie.startsWith("uspij sie") || polecenie == "do widzenia" ||
            polecenie == "dobranoc" || polecenie == "wystarczy" || polecenie == "koniec" || polecenie == "dziekuje wystarczy") {
            naSen()
            uspij()
            return
        }
        odnowZegar()
        naKomende(polecenie)
    }
}
