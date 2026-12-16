package rs.taksiglas.zajecar

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Traži koordinate adrese samo unutar granica grada Zaječara,
 * da navigacija ne završi u istoj ulici u drugom gradu.
 * Odgovor uvek stiže na glavnoj niti i tačno jednom; null znači "nije nađeno".
 */
object GeokoderZajecar {

    // Granice grada Zaječara (grad, ne cela opština).
    private const val JUG = 43.865
    private const val SEVER = 43.945
    private const val ZAPAD = 22.185
    private const val ISTOK = 22.345

    private const val ROK_MS = 4_000L

    fun nadji(context: Context, adresa: String, povratno: (Pair<Double, Double>?) -> Unit) {
        val glavna = Handler(Looper.getMainLooper())
        val jednom = AtomicBoolean(false)
        val zavrsi: (Pair<Double, Double>?) -> Unit = { rezultat ->
            if (jednom.compareAndSet(false, true)) {
                glavna.post { povratno(rezultat) }
            }
        }
        glavna.postDelayed({ zavrsi(null) }, ROK_MS)
        try {
            if (!Geocoder.isPresent()) {
                zavrsi(null)
                return
            }
            val geokoder = Geocoder(context.applicationContext, Locale.forLanguageTag("sr-Latn-RS"))
            geokoder.getFromLocationName(
                adresa + ", Zaječar",
                5,
                JUG,
                ZAPAD,
                SEVER,
                ISTOK,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        zavrsi(izaberi(addresses))
                    }

                    override fun onError(errorMessage: String?) {
                        zavrsi(null)
                    }
                }
            )
        } catch (e: Exception) {
            zavrsi(null)
        }
    }

    /** Prva adresa koja je stvarno u gradu i ima ulicu. Ne izmišlja: bez ulice nema koordinata. */
    private fun izaberi(adrese: List<Address>): Pair<Double, Double>? {
        for (a in adrese) {
            if (!a.hasLatitude() || !a.hasLongitude()) continue
            if (a.latitude < JUG || a.latitude > SEVER) continue
            if (a.longitude < ZAPAD || a.longitude > ISTOK) continue
            if (a.thoroughfare.isNullOrBlank()) continue
            return Pair(a.latitude, a.longitude)
        }
        return null
    }
}
