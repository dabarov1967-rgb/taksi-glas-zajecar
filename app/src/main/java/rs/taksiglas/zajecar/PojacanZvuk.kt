package rs.taksiglas.zajecar

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.ParcelFileDescriptor
import kotlin.math.sqrt

/**
 * Sam snima mikrofon, pojačava zvuk i šalje ga prepoznavaču govora (Android 13 i novije).
 * Svaki objekat je jedna rečenica: pokreni() otvara snimanje, a kad se rečenica završi
 * (ili posle zaustavi()) snimanje se samo zatvara i prepoznavač dobija kraj zvuka.
 */
class PojacanZvuk(private val pojacanje: Float = POJACANJE) {

    @Volatile
    private var radi = false
    private var nit: Thread? = null
    private var citanje: ParcelFileDescriptor? = null

    /**
     * Pokreće snimanje. Vraća kraj cevi koji se predaje prepoznavaču, ili null ako
     * snimanje ne može da se otvori (tada se koristi običan mikrofon).
     */
    fun pokreni(): ParcelFileDescriptor? {
        zaustavi()
        val minimum = AudioRecord.getMinBufferSize(
            UZORAKA_U_SEKUNDI,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minimum <= 0) return null
        val snimak = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                UZORAKA_U_SEKUNDI,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, VELIKINA_OKVIRA * 8) * 2
            )
        } catch (e: Exception) {
            return null
        }
        if (snimak.state != AudioRecord.STATE_INITIALIZED) {
            snimak.release()
            return null
        }
        val cev = try {
            ParcelFileDescriptor.createPipe()
        } catch (e: Exception) {
            snimak.release()
            return null
        }
        val kraceCitanje = cev[0]
        val pisanje = cev[1]
        citanje = kraceCitanje
        radi = true
        val novaNit = Thread({ snimaj(snimak, pisanje) }, "pojacan-zvuk")
        nit = novaNit
        novaNit.start()
        return kraceCitanje
    }

    /** Prekida snimanje i zatvara cev. Može da se zove više puta. */
    fun zaustavi() {
        radi = false
        nit = null
        try {
            citanje?.close()
        } catch (e: Exception) {
            // Već je zatvoreno.
        }
        citanje = null
    }

    private fun snimaj(snimak: AudioRecord, pisanje: ParcelFileDescriptor) {
        var potiskivanje: NoiseSuppressor? = null
        var izravnavanje: AutomaticGainControl? = null
        val izlaz = ParcelFileDescriptor.AutoCloseOutputStream(pisanje)
        try {
            try {
                if (NoiseSuppressor.isAvailable()) {
                    potiskivanje = NoiseSuppressor.create(snimak.audioSessionId)?.also {
                        it.enabled = true
                    }
                }
                if (AutomaticGainControl.isAvailable()) {
                    izravnavanje = AutomaticGainControl.create(snimak.audioSessionId)?.also {
                        it.enabled = true
                    }
                }
            } catch (e: Exception) {
                // Efekti nisu obavezni: bez njih se samo pojačava.
            }

            snimak.startRecording()
            val uzorci = ShortArray(VELIKINA_OKVIRA)
            val bajtovi = ByteArray(VELIKINA_OKVIRA * 2)
            val pocetak = System.currentTimeMillis()
            var buka = 0.0
            var okvira = 0
            var govorPocet = false
            var uzastopnihGlasnih = 0
            var tisinaOd = 0L

            while (radi) {
                val procitano = snimak.read(uzorci, 0, uzorci.size)
                if (procitano <= 0) break
                val sada = System.currentTimeMillis()

                var zbir = 0.0
                for (i in 0 until procitano) {
                    val pojacan = (uzorci[i] * pojacanje).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    zbir += pojacan.toDouble() * pojacan
                    bajtovi[2 * i] = (pojacan and 0xFF).toByte()
                    bajtovi[2 * i + 1] = ((pojacan shr 8) and 0xFF).toByte()
                }
                val glasnoca = sqrt(zbir / procitano)

                try {
                    izlaz.write(bajtovi, 0, procitano * 2)
                } catch (e: Exception) {
                    break // Prepoznavač je zatvorio cev.
                }

                // Prvih nekoliko okvira određuje koliko je buke u okolini.
                if (okvira < OKVIRA_ZA_BUKU) {
                    buka += glasnoca
                    okvira++
                    continue
                }
                val prag = maxOf(buka / OKVIRA_ZA_BUKU * 2.5, MIN_PRAG)

                if (!govorPocet) {
                    if (glasnoca > prag) uzastopnihGlasnih++ else uzastopnihGlasnih = 0
                    if (uzastopnihGlasnih >= OKVIRA_ZA_POCETAK) {
                        govorPocet = true
                        tisinaOd = 0L
                    } else if (sada - pocetak > MAKS_CEKANJE_GOVORA_MS) {
                        break
                    }
                } else {
                    if (glasnoca > prag) {
                        tisinaOd = 0L
                    } else {
                        if (tisinaOd == 0L) tisinaOd = sada
                        if (sada - tisinaOd >= TISINA_ZA_KRAJ_MS) break
                    }
                    if (sada - pocetak > MAKS_TRAJANJE_MS) break
                }
            }
        } catch (e: Exception) {
            // Svaka greška samo završava snimanje; prepoznavač dobija kraj zvuka.
        } finally {
            radi = false
            try {
                snimak.stop()
            } catch (e: Exception) {
                // Nije ni počelo.
            }
            try {
                potiskivanje?.release()
                izravnavanje?.release()
            } catch (e: Exception) {
                // Nije bitno.
            }
            snimak.release()
            try {
                izlaz.close()
            } catch (e: Exception) {
                // Već je zatvoreno.
            }
        }
    }

    companion object {
        const val UZORAKA_U_SEKUNDI = 16000

        /** Koliko puta se zvuk pojačava. */
        const val POJACANJE = 3f

        private const val VELIKINA_OKVIRA = 320 // 20 milisekundi zvuka
        private const val OKVIRA_ZA_BUKU = 10
        private const val OKVIRA_ZA_POCETAK = 3
        private const val MIN_PRAG = 600.0
        private const val TISINA_ZA_KRAJ_MS = 1500L
        private const val MAKS_CEKANJE_GOVORA_MS = 8000L
        private const val MAKS_TRAJANJE_MS = 15000L
    }
}
