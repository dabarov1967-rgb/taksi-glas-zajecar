package rs.taksiglas.zajecar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

enum class Stanje { MIRUJE, SLUSA, OBRADJUJE, GOVORI, GRESKA, BEZ_DOZVOLE, NEDOSTUPNO }

/**
 * Rezultat prepoznavanja govora.
 * izDugmeta je tačno kad je slušanje pokrenuto pritiskom na dugme (VOŽNJA ili CENA).
 */
data class Prepoznato(
    val tekst: String,
    val alternative: List<String>,
    val pouzdanost: Float?,
    val izDugmeta: Boolean = false
)

class SpeechController(
    context: Context,
    private val naStanje: (Stanje) -> Unit,
    private val naRezultat: (Prepoznato) -> Unit,
    private val naGresku: (String) -> Unit
) : RecognitionListener {

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var aktivan = false
    private var pauzirano = false
    private var stalno = false
    private var pojacan = false
    private var zvuk: PojacanZvuk? = null
    private var brojGresaka = 0
    private var izDugmetaSledeca = false
    private var sesijaIzDugmeta = false

    fun pocni() {
        if (aktivan) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            naStanje(Stanje.NEDOSTUPNO)
            return
        }
        aktivan = true
        brojGresaka = 0
        try {
            napraviRecognizer()
        } catch (e: Exception) {
            aktivan = false
            naGresku("Ne mogu da pokrenem prepoznavanje: ${e.message}")
            naStanje(Stanje.NEDOSTUPNO)
            return
        }
        when {
            pauzirano -> naStanje(Stanje.GOVORI)
            stalno -> slusaj()
            else -> naStanje(Stanje.MIRUJE)
        }
    }

    fun zaustavi() {
        if (!aktivan) return
        aktivan = false
        izDugmetaSledeca = false
        slusaPoDugmetu = false
        handler.removeCallbacksAndMessages(null)
        zaustaviZvuk()
        recognizer?.destroy()
        recognizer = null
        naStanje(Stanje.MIRUJE)
    }

    /** Pojačan mikrofon (uključeno) ili običan mikrofon telefona (isključeno). */
    fun postaviPojacanje(vrednost: Boolean) {
        pojacan = vrednost
        if (!vrednost) zaustaviZvuk()
    }

    private fun zaustaviZvuk() {
        zvuk?.zaustavi()
        zvuk = null
    }

    /** Stalno slušanje (uključeno) ili slušanje samo posle pritiska na dugme (isključeno). */
    fun postaviStalno(vrednost: Boolean) {
        stalno = vrednost
        if (!aktivan) return
        if (vrednost) {
            if (!pauzirano) zakazi(300L)
        } else {
            handler.removeCallbacksAndMessages(null)
            zaustaviZvuk()
            try {
                recognizer?.cancel()
            } catch (e: Exception) {
                // Nije bitno: slušanje se ionako više ne nastavlja samo od sebe.
            }
            if (!pauzirano) naStanje(Stanje.MIRUJE)
        }
    }

    /** Pritisak na dugme: sluša jednu rečenicu (kad nije uključeno stalno slušanje). */
    fun slusajSada() {
        if (!aktivan || pauzirano || stalno) return
        zaustaviZvuk()
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
            // Ako nema šta da se otkaže, nastavljamo dalje.
        }
        brojGresaka = 0
        izDugmetaSledeca = true
        zakazi(150L)
    }

    /** Pauzira slušanje dok telefon govori, da ne čuje sam sebe. */
    fun pauziraj() {
        pauzirano = true
        izDugmetaSledeca = false
        slusaPoDugmetu = false
        handler.removeCallbacksAndMessages(null)
        zaustaviZvuk()
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
            // Ako otkazivanje ne uspe, slušanje se svakako ne nastavlja dok je pauzirano.
        }
        if (aktivan) naStanje(Stanje.GOVORI)
    }

    /**
     * Nastavlja posle govora telefona. Kad stalno slušanje nije uključeno,
     * sluša se ponovo samo ako je potreban odgovor (forsiraj = true).
     */
    fun nastavi(forsiraj: Boolean = false) {
        pauzirano = false
        if (!aktivan) return
        if (stalno || forsiraj) {
            zakazi(600L)
        } else {
            naStanje(Stanje.MIRUJE)
        }
    }

    private fun napraviRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also {
            it.setRecognitionListener(this)
        }
    }

    private fun napraviIntent(izvorZvuka: ParcelFileDescriptor?): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            if (izvorZvuka != null) {
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, izvorZvuka)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(
                    RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,
                    android.media.AudioFormat.ENCODING_PCM_16BIT
                )
                putExtra(
                    RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,
                    PojacanZvuk.UZORAKA_U_SEKUNDI
                )
            }
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "sr-RS")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "sr-RS")
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                1500L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                1500L
            )
        }
    }

    private fun slusaj() {
        if (!aktivan || pauzirano) return
        sesijaIzDugmeta = izDugmetaSledeca
        slusaPoDugmetu = sesijaIzDugmeta
        izDugmetaSledeca = false
        try {
            zaustaviZvuk()
            var izvor: ParcelFileDescriptor? = null
            if (pojacan) {
                val novi = PojacanZvuk()
                izvor = novi.pokreni()
                if (izvor != null) {
                    zvuk = novi
                } else {
                    naGresku("Pojačan mikrofon nije dostupan, koristim običan.")
                }
            }
            recognizer?.startListening(napraviIntent(izvor))
        } catch (e: Exception) {
            zaustaviZvuk()
            naGresku("Greška pri slušanju: ${e.message}")
            naStanje(Stanje.GRESKA)
            if (stalno) {
                brojGresaka++
                zakazi(kasnjenje(), true)
            }
        }
    }

    private fun kasnjenje(): Long = minOf(500L * (brojGresaka + 1), 5000L)

    private fun zakazi(kasnjenjeMs: Long, ponovoNapravi: Boolean = false) {
        if (pauzirano) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (!aktivan || pauzirano) return@postDelayed
            try {
                if (ponovoNapravi) napraviRecognizer()
                slusaj()
            } catch (e: Exception) {
                naGresku("Greška pri ponovnom pokretanju: ${e.message}")
                naStanje(Stanje.GRESKA)
                if (stalno) zakazi(5000L, true)
            }
        }, kasnjenjeMs)
    }

    private fun zaustaviZbogGreske(novoStanje: Stanje) {
        slusaPoDugmetu = false
        handler.post {
            aktivan = false
            handler.removeCallbacksAndMessages(null)
            zaustaviZvuk()
            recognizer?.destroy()
            recognizer = null
            naStanje(novoStanje)
        }
    }

    private fun opisGreske(kod: Int): String = when (kod) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "isteklo vreme mreže"
        SpeechRecognizer.ERROR_NETWORK -> "nema mreže"
        SpeechRecognizer.ERROR_AUDIO -> "problem sa zvukom"
        SpeechRecognizer.ERROR_SERVER -> "greška servera"
        SpeechRecognizer.ERROR_CLIENT -> "greška klijenta"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "nije se čuo govor"
        SpeechRecognizer.ERROR_NO_MATCH -> "govor nije prepoznat"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "prepoznavač je zauzet"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "nema dozvole za mikrofon"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "previše zahteva"
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "server je prekinuo vezu"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "jezik nije podržan"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "jezik trenutno nije dostupan"
        else -> "nepoznata greška"
    }

    override fun onReadyForSpeech(params: Bundle?) {
        if (aktivan && !pauzirano) naStanje(Stanje.SLUSA)
    }

    override fun onBeginningOfSpeech() {}

    override fun onRmsChanged(rmsdB: Float) {}

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        if (aktivan && !pauzirano) naStanje(Stanje.OBRADJUJE)
    }

    override fun onError(error: Int) {
        zaustaviZvuk()
        slusaPoDugmetu = false
        if (!aktivan || pauzirano) return
        if (!stalno && error == SpeechRecognizer.ERROR_CLIENT) {
            naStanje(Stanje.MIRUJE)
            return
        }
        naGresku("Greška $error: ${opisGreske(error)}")
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                brojGresaka = 0
                if (stalno) zakazi(300L) else naStanje(Stanje.MIRUJE)
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                zaustaviZbogGreske(Stanje.BEZ_DOZVOLE)
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                zaustaviZbogGreske(Stanje.NEDOSTUPNO)
            else -> {
                naStanje(Stanje.GRESKA)
                if (stalno) {
                    brojGresaka++
                    zakazi(kasnjenje(), true)
                } else {
                    try {
                        napraviRecognizer()
                    } catch (e: Exception) {
                        naGresku("Greška pri obnavljanju prepoznavača: ${e.message}")
                    }
                }
            }
        }
    }

    override fun onResults(results: Bundle?) {
        zaustaviZvuk()
        slusaPoDugmetu = false
        if (!aktivan) return
        val lista = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val pouzdanosti = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
        val izDugmeta = sesijaIzDugmeta
        sesijaIzDugmeta = false
        if (lista.isNotEmpty() && lista[0].isNotBlank()) {
            brojGresaka = 0
            naRezultat(
                Prepoznato(
                    tekst = TekstLatinica.izCirilice(lista[0]),
                    alternative = lista.drop(1).map { TekstLatinica.izCirilice(it) },
                    pouzdanost = pouzdanosti?.firstOrNull()?.takeIf { it >= 0f },
                    izDugmeta = izDugmeta
                )
            )
        }
        if (stalno) {
            zakazi(300L)
        } else if (!pauzirano) {
            naStanje(Stanje.MIRUJE)
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {}

    override fun onEvent(eventType: Int, params: Bundle?) {}

    companion object {
        /**
         * Tačno dok traje slušanje pokrenuto dugmetom (VOZAČ START, DISPEČAR START, CENA).
         * Tada se ulica ne izgovara, da ne prekine vozača dok govori adresu.
         */
        @Volatile
        var slusaPoDugmetu = false

        fun offlineServisPostoji(context: Context): Boolean {
            return try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (e: Exception) {
                false
            }
        }
    }
}
