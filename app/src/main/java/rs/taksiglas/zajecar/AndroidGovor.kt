package rs.taksiglas.zajecar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Izgovara tekst preko Android govora.
 * Pre prvog izgovorenog teksta poziva naPocetak (pauza mikrofona),
 * a kad je sve izgovoreno poziva naKraj (nastavak slušanja).
 * Zaštita: ako govor ne javi kraj u 20 sekundi, slušanje se ipak nastavlja.
 */
class AndroidGovor(
    context: Context,
    private val naPocetak: () -> Unit,
    private val naKraj: () -> Unit,
    private val naOpis: (String) -> Unit
) : Govor {

    private val glavna = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var spreman = false
    private var neuspeo = false
    private val cekaju = ArrayList<String>()
    private var uToku = 0
    private var brojac = 0

    private val cuvar = Runnable {
        uToku = 0
        naKraj()
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            glavna.post { naInicijalizaciju(status) }
        }
    }

    override fun reci(tekst: String) {
        uToku++
        if (uToku == 1) naPocetak()
        glavna.removeCallbacks(cuvar)
        glavna.postDelayed(cuvar, 20000L)
        when {
            neuspeo -> zavrsena()
            !spreman -> cekaju.add(tekst)
            else -> izgovori(tekst)
        }
    }

    fun ugasi() {
        glavna.removeCallbacksAndMessages(null)
        tts?.stop()
        tts?.shutdown()
        tts = null
        spreman = false
    }

    private fun naInicijalizaciju(status: Int) {
        val motor = tts
        if (status != TextToSpeech.SUCCESS || motor == null) {
            neuspeo = true
            naOpis("nedostupan")
            zavrsiSve()
            return
        }
        naOpis(izaberiJezik(motor))
        motor.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                glavna.post { zavrsena() }
            }

            override fun onError(utteranceId: String?) {
                glavna.post { zavrsena() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                glavna.post { zavrsena() }
            }
        })
        spreman = true
        val zaIzgovor = ArrayList(cekaju)
        cekaju.clear()
        for (tekst in zaIzgovor) izgovori(tekst)
    }

    private fun izaberiJezik(motor: TextToSpeech): String {
        val kandidati = listOf(
            Locale.forLanguageTag("sr-RS"),
            Locale.forLanguageTag("sr-Latn-RS"),
            Locale.forLanguageTag("hr-HR")
        )
        for (jezik in kandidati) {
            val rezultat = motor.setLanguage(jezik)
            if (rezultat != TextToSpeech.LANG_MISSING_DATA &&
                rezultat != TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                return jezik.toLanguageTag()
            }
        }
        return "podrazumevani jezik telefona"
    }

    private fun izgovori(tekst: String) {
        brojac++
        val rezultat = tts?.speak(tekst, TextToSpeech.QUEUE_ADD, null, "g$brojac")
            ?: TextToSpeech.ERROR
        if (rezultat == TextToSpeech.ERROR) zavrsena()
    }

    private fun zavrsena() {
        if (uToku == 0) return
        uToku--
        if (uToku == 0) {
            glavna.removeCallbacks(cuvar)
            naKraj()
        }
    }

    private fun zavrsiSve() {
        cekaju.clear()
        if (uToku > 0) {
            uToku = 0
            glavna.removeCallbacks(cuvar)
            naKraj()
        }
    }
}
