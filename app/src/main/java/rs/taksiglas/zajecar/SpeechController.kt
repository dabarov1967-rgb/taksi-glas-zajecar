package rs.taksiglas.zajecar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

enum class Stanje { MIRUJE, SLUSA, OBRADJUJE, GOVORI, GRESKA, BEZ_DOZVOLE, NEDOSTUPNO }

data class Prepoznato(
    val tekst: String,
    val alternative: List<String>,
    val pouzdanost: Float?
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
    private var brojGresaka = 0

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
        if (pauzirano) {
            naStanje(Stanje.GOVORI)
        } else {
            slusaj()
        }
    }

    fun zaustavi() {
        if (!aktivan) return
        aktivan = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        naStanje(Stanje.MIRUJE)
    }

    /** Pauzira slušanje dok telefon govori, da ne čuje sam sebe. */
    fun pauziraj() {
        pauzirano = true
        handler.removeCallbacksAndMessages(null)
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
            // Ako otkazivanje ne uspe, slušanje se svakako ne nastavlja dok je pauzirano.
        }
        if (aktivan) naStanje(Stanje.GOVORI)
    }

    /** Nastavlja slušanje kad telefon završi sa govorom. */
    fun nastavi() {
        pauzirano = false
        if (aktivan) zakazi(600L)
    }

    private fun napraviRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also {
            it.setRecognitionListener(this)
        }
    }

    private fun napraviIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "sr-RS")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "sr-RS")
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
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
        try {
            recognizer?.startListening(napraviIntent())
        } catch (e: Exception) {
            naGresku("Greška pri slušanju: ${e.message}")
            naStanje(Stanje.GRESKA)
            brojGresaka++
            zakazi(kasnjenje(), true)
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
                zakazi(5000L, true)
            }
        }, kasnjenjeMs)
    }

    private fun zaustaviZbogGreske(novoStanje: Stanje) {
        handler.post {
            aktivan = false
            handler.removeCallbacksAndMessages(null)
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
        if (!aktivan || pauzirano) return
        naGresku("Greška $error: ${opisGreske(error)}")
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                brojGresaka = 0
                zakazi(300L)
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                zaustaviZbogGreske(Stanje.BEZ_DOZVOLE)
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                zaustaviZbogGreske(Stanje.NEDOSTUPNO)
            else -> {
                naStanje(Stanje.GRESKA)
                brojGresaka++
                zakazi(kasnjenje(), true)
            }
        }
    }

    override fun onResults(results: Bundle?) {
        if (!aktivan) return
        val lista = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val pouzdanosti = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
        if (lista.isNotEmpty() && lista[0].isNotBlank()) {
            brojGresaka = 0
            naRezultat(
                Prepoznato(
                    tekst = TekstLatinica.izCirilice(lista[0]),
                    alternative = lista.drop(1).map { TekstLatinica.izCirilice(it) },
                    pouzdanost = pouzdanosti?.firstOrNull()?.takeIf { it >= 0f }
                )
            )
        }
        zakazi(300L)
    }

    override fun onPartialResults(partialResults: Bundle?) {}

    override fun onEvent(eventType: Int, params: Bundle?) {}

    companion object {
        fun offlineServisPostoji(context: Context): Boolean {
            return try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (e: Exception) {
                false
            }
        }
    }
}
