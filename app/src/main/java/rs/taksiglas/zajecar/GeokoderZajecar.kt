package rs.taksiglas.zajecar

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Traži koordinate adrese samo u gradu Zaječaru (OpenStreetMap / Nominatim), bez sela,
 * da navigacija ne završi u istoj ulici u drugom mestu.
 * Odgovor uvek stiže na glavnoj niti i tačno jednom; null znači "nije nađeno".
 */
object GeokoderZajecar {

    // Okvir pretrage oko Zaječara. Sela unutar okvira izbacuju se posebno.
    private const val JUG = 43.865
    private const val SEVER = 43.945
    private const val ZAPAD = 22.185
    private const val ISTOK = 22.345

    // Centar grada, približno.
    private const val CENTAR_LAT = 43.904
    private const val CENTAR_LON = 22.278

    private const val ROK_UKUPNO_MS = 9_000L
    private const val ROK_VEZE_MS = 3_000
    private const val PAUZA_IZMEDJU_MS = 1_100L

    private val kes = ConcurrentHashMap<String, Pair<Double, Double>>()
    private val BROJ_NA_KRAJU = Regex("^(.*\\D)\\s+\\d+\\S*$")

    /** "Mihajla Pupina 34" postaje "Mihajla Pupina". Bez kućnog broja ostaje isto. */
    fun bezKucnogBroja(adresa: String): String {
        val tekst = adresa.trim()
        val nadjeno = BROJ_NA_KRAJU.find(tekst) ?: return tekst
        return nadjeno.groupValues[1].trim()
    }

    /** Stariji oblik poziva, ostavljen da se projekat gradi u svakom redosledu. */
    @Suppress("UNUSED_PARAMETER")
    fun nadji(context: Context, adresa: String, povratno: (Pair<Double, Double>?) -> Unit) {
        nadji(adresa, povratno)
    }

    fun nadji(adresa: String, povratno: (Pair<Double, Double>?) -> Unit) {
        val glavna = Handler(Looper.getMainLooper())
        // Višnjar se ne traži na OpenStreetMap: tekst ide pravo u Google Maps.
        if (NaziviNaMapi.jeVisnjar(adresa)) {
            glavna.post { povratno(null) }
            return
        }
        val jednom = AtomicBoolean(false)
        val zavrsi: (Pair<Double, Double>?) -> Unit = { rezultat ->
            if (jednom.compareAndSet(false, true)) {
                glavna.post { povratno(rezultat) }
            }
        }
        glavna.postDelayed({ zavrsi(null) }, ROK_UKUPNO_MS)
        val upiti = upitiZa(adresa)
        Thread {
            try {
                var bioJeUpit = false
                for (upit in upiti) {
                    if (jednom.get()) return@Thread
                    val uKesu = kes[upit]
                    if (uKesu != null) {
                        zavrsi(uKesu)
                        return@Thread
                    }
                    // Javni servis traži najviše jedan upit u sekundi.
                    if (bioJeUpit) Thread.sleep(PAUZA_IZMEDJU_MS)
                    bioJeUpit = true
                    val rezultat = pitaj(upit)
                    if (rezultat != null) {
                        kes[upit] = rezultat
                        zavrsi(rezultat)
                        return@Thread
                    }
                }
                zavrsi(null)
            } catch (e: Exception) {
                zavrsi(null)
            }
        }.start()
    }

    /** Redom: cela adresa, pa ista ulica bez kućnog broja; i jedno i drugo i pod imenom iz spiska. */
    private fun upitiZa(adresa: String): List<String> {
        val imena = listOf(adresa.trim(), NaziviNaMapi.izSpiska(adresa.trim())).distinct()
        val svi = ArrayList<String>()
        for (ime in imena) svi.add(ime)
        for (ime in imena) svi.add(bezKucnogBroja(ime))
        return svi.distinct().filter { it.isNotBlank() }
    }

    /** Tačno ako je rezultat u selu, a ne u gradu. */
    private fun jeSelo(o: JSONObject): Boolean {
        val delovi = o.optJSONObject("address")
        if (delovi != null && (delovi.has("village") || delovi.has("hamlet"))) return true
        val naziv = TekstLatinica.bezDijakritika(
            TekstLatinica.izCirilice(o.optString("display_name"))
        ).lowercase()
        return naziv.contains("veliki izvor")
    }

    /** Uporedna udaljenost od centra (manje znači bliže). */
    private fun odCentra(lat: Double, lon: Double): Double {
        val dy = lat - CENTAR_LAT
        val dx = (lon - CENTAR_LON) * 0.72
        return dx * dx + dy * dy
    }

    private fun pitaj(upit: String): Pair<Double, Double>? {
        try {
            val adresaUrl = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10" +
                "&addressdetails=1&accept-language=sr-Latn" +
                "&countrycodes=rs&viewbox=$ZAPAD,$SEVER,$ISTOK,$JUG&bounded=1&q=" +
                URLEncoder.encode(upit, "UTF-8")
            val veza = URL(adresaUrl).openConnection() as HttpURLConnection
            try {
                veza.connectTimeout = ROK_VEZE_MS
                veza.readTimeout = ROK_VEZE_MS
                veza.setRequestProperty("User-Agent", "TaksiGlasZajecar/1.0 (licna aplikacija taksiste)")
                if (veza.responseCode != 200) return null
                val tekst = veza.inputStream.bufferedReader().use { it.readText() }
                val niz = JSONArray(tekst)
                var najbolji: Pair<Double, Double>? = null
                for (i in 0 until niz.length()) {
                    val o = niz.getJSONObject(i)
                    val lat = o.optString("lat").toDoubleOrNull() ?: continue
                    val lon = o.optString("lon").toDoubleOrNull() ?: continue
                    if (lat < JUG || lat > SEVER || lon < ZAPAD || lon > ISTOK) continue
                    if (jeSelo(o)) continue
                    val dosad = najbolji
                    if (dosad == null || odCentra(lat, lon) < odCentra(dosad.first, dosad.second)) {
                        najbolji = Pair(lat, lon)
                    }
                }
                return najbolji
            } finally {
                veza.disconnect()
            }
        } catch (e: Exception) {
            return null
        }
    }
}
