package rs.taksiglas.zajecar

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import kotlin.math.roundToInt

/** Jedan glas koji telefon nudi: tehničko ime (za čuvanje) i naslov za prikaz. */
class GlasOpis(val ime: String, val naslov: String)

/**
 * Izgovara tekst preko Android govora.
 * Pre prvog izgovorenog teksta poziva naPocetak (pauza mikrofona),
 * a kad je sve izgovoreno poziva naKraj (nastavak slušanja).
 * Zaštita: ako govor ne javi kraj u 20 sekundi, slušanje se ipak nastavlja.
 * Jačinu zvuka ne menja sama od sebe: važi jačina koju postavi korisnik tasterima telefona.
 * Dugmad TIŠE i GLASNIJE u prozoru za glas postavljaju jačinu medija na telefonu samo kad se pritisnu.
 */
class AndroidGovor(
    context: Context,
    private val naPocetak: () -> Unit,
    private val naKraj: () -> Unit,
    private val naOpis: (String) -> Unit
) : Govor {

    private val glavna = Handler(Looper.getMainLooper())
    private val zvuk =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val postavke =
        context.applicationContext.getSharedPreferences("taksi_glas_postavke", Context.MODE_PRIVATE)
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
        TrenutnaUlica.govor = this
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
        if (TrenutnaUlica.govor === this) TrenutnaUlica.govor = null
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
        primeniSacuvanGlas(motor)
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

    // ---- izbor glasa i brzine ----

    /** Vraća sačuvanu brzinu govora (1.0 je normalna). */
    fun brzina(): Float = postavke.getFloat(KLJUC_BRZINA, 1.0f)

    /** Tehničko ime izabranog glasa, ili null kad se koristi podrazumevani. */
    fun izabranGlas(): String? = postavke.getString(KLJUC_GLAS, null)

    /** Glasovi koje telefon nudi: srpski prvo, pa hrvatski i bosanski. */
    fun dostupniGlasovi(): List<GlasOpis> {
        val motor = tts ?: return emptyList()
        if (!spreman) return emptyList()
        val svi: List<Voice> = try {
            motor.voices?.toList() ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val instalirani = svi.filter {
            it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        }
        val jezici = setOf("sr", "hr", "bs")
        val nasi = instalirani.filter { it.locale.language in jezici }
        val lista = nasi.ifEmpty { instalirani }
        val sortirano = lista.sortedWith(
            compareBy<Voice>(
                { it.locale.language != "sr" },
                { it.isNetworkConnectionRequired },
                { it.name }
            )
        )
        return sortirano.mapIndexed { i, glas ->
            val internet = if (glas.isNetworkConnectionRequired) ", internet" else ""
            GlasOpis(glas.name, "Glas ${i + 1} (${glas.locale.toLanguageTag()}$internet)")
        }
    }

    /** Postavlja i pamti glas. Vraća false ako telefon taj glas ne prihvata. */
    fun izaberiGlas(ime: String): Boolean {
        val motor = tts ?: return false
        if (!spreman) return false
        val glas = nadjiGlas(motor, ime) ?: return false
        val rezultat = try {
            motor.setVoice(glas)
        } catch (e: Exception) {
            TextToSpeech.ERROR
        }
        if (rezultat != TextToSpeech.SUCCESS) return false
        postavke.edit().putString(KLJUC_GLAS, ime).apply()
        naOpis(glas.locale.toLanguageTag())
        return true
    }

    /** Briše izabrani glas i vraća podrazumevani za srpski. */
    fun vratiPodrazumevaniGlas() {
        postavke.edit().remove(KLJUC_GLAS).apply()
        val motor = tts ?: return
        if (!spreman) return
        naOpis(izaberiJezik(motor))
    }

    /** Vraća trenutnu jačinu zvuka medija na telefonu u procentima (10 do 100). */
    fun jacina(): Int {
        val audio = zvuk ?: return 100
        return try {
            val najvise = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (najvise <= 0) {
                100
            } else {
                (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100.0 / najvise)
                    .roundToInt()
                    .coerceIn(10, 100)
            }
        } catch (e: Exception) {
            100
        }
    }

    /**
     * Jednom postavlja zvuk medija na telefonu na dati procenat najveće jačine (kad se pritisne
     * TIŠE ili GLASNIJE). Posle toga jačinu menjaju samo tasteri telefona.
     * Ako telefon to odbije, ne radi ništa.
     */
    fun postaviJacinu(procenat: Int) {
        val audio = zvuk ?: return
        try {
            val najvise = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val cilj = (najvise * procenat.coerceIn(10, 100) / 100.0).roundToInt().coerceIn(1, najvise)
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != cilj) {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, cilj, 0)
            }
        } catch (e: Exception) {
            // Neki telefoni ne dozvoljavaju promenu jačine, tada ostaje kako jeste.
        }
    }

    /** Postavlja i pamti brzinu govora (od 0.5 do 1.6). */
    fun postaviBrzinu(vrednost: Float) {
        val brzina = vrednost.coerceIn(0.5f, 1.6f)
        postavke.edit().putFloat(KLJUC_BRZINA, brzina).apply()
        tts?.setSpeechRate(brzina)
    }

    /** Izgovara kratku probu, preko iste putanje kao svaki drugi govor. */
    fun probaj() {
        reci("Ovo je proba glasa. Vožnja tri, cena petsto dinara.")
    }

    private fun nadjiGlas(motor: TextToSpeech, ime: String): Voice? {
        return try {
            motor.voices?.firstOrNull { it.name == ime }
        } catch (e: Exception) {
            null
        }
    }

    private fun primeniSacuvanGlas(motor: TextToSpeech) {
        motor.setSpeechRate(brzina())
        val ime = izabranGlas() ?: return
        val glas = nadjiGlas(motor, ime) ?: return
        try {
            motor.setVoice(glas)
        } catch (e: Exception) {
            // Ako telefon odbije sačuvani glas, ostaje podrazumevani.
        }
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
        // Tačka odmah posle broja ("Evropska 2.") glas čita kao redni broj ("drugi").
        // Zato se tačka posle cifre menja zarezom, pa glas kaže običan broj ("dva").
        // Kosa crta u kućnom broju (34/12, 25/2a) se izgovara kao "kroz", ne kao razlomak.
        val zaGovor = KOSA_U_BROJU.replace(TACKA_POSLE_BROJA.replace(tekst, "\$1,"), " kroz ")
        val rezultat = tts?.speak(zaGovor, TextToSpeech.QUEUE_ADD, null, "g$brojac")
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

    private companion object {
        const val KLJUC_GLAS = "glas_govora"
        const val KLJUC_BRZINA = "brzina_govora"
        val TACKA_POSLE_BROJA = Regex("(\\d)\\.(?=\\s|\$)")
        /** Kosa crta posle cifre, ispred cifre ili slova: 34/12, 25/2a, 25/a. */
        val KOSA_U_BROJU = Regex("(?<=\\d)/(?=[\\p{L}\\p{N}])")
    }
}
