package rs.taksiglas.zajecar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Trenutna lokacija i naziv ulice pomoću Androida, bez plaćenih servisa i ključeva.
 * Lokacija se očitava samo na zahtev, nema neprekidnog praćenja.
 */
class AndroidLokacija(context: Context) : LokacijaIzvor {

    private val app = context.applicationContext
    private val glavna = Handler(Looper.getMainLooper())
    private val izvrsilac = ContextCompat.getMainExecutor(app)

    override fun zatrazi(povratno: (MestoVozaca?) -> Unit) {
        val gotovo = AtomicBoolean(false)
        // Odgovor uvek stiže na glavnoj niti i tačno jednom.
        val zavrsi: (MestoVozaca?) -> Unit = { mesto ->
            if (gotovo.compareAndSet(false, true)) {
                glavna.post { povratno(mesto) }
            }
        }
        try {
            if (!imaDozvolu()) {
                zavrsi(null)
                return
            }
            val upravnik = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (upravnik == null) {
                zavrsi(null)
                return
            }
            val dobavljaci = ArrayList<String>()
            if (imaTacnuDozvolu() && upravnik.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                dobavljaci.add(LocationManager.GPS_PROVIDER)
            }
            if (upravnik.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                dobavljaci.add(LocationManager.NETWORK_PROVIDER)
            }
            probaj(upravnik, dobavljaci, 0) { lokacija ->
                if (lokacija == null) {
                    zavrsi(null)
                } else {
                    adresaZa(lokacija) { zavrsi(it) }
                }
            }
        } catch (e: Exception) {
            zavrsi(null)
        }
    }

    /**
     * Naziv ulice (sa kućnim brojem ako ga ima) za već poznatu lokaciju.
     * Vraća null kad adresa ne može da se odredi. Odgovor stiže na glavnoj niti.
     */
    fun ulicaZa(lokacija: Location, povratno: (String?) -> Unit) {
        adresaZa(lokacija) { mesto -> glavna.post { povratno(mesto.adresa) } }
    }

    private fun imaTacnuDozvolu(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun imaDozvolu(): Boolean =
        imaTacnuDozvolu() ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Probava dobavljače redom (GPS pa mreža); na kraju uzima sasvim svežu poslednju poznatu lokaciju. */
    private fun probaj(
        upravnik: LocationManager,
        dobavljaci: List<String>,
        indeks: Int,
        gotovo: (Location?) -> Unit
    ) {
        if (indeks >= dobavljaci.size) {
            gotovo(poslednjaPoznata(upravnik))
            return
        }
        val dobavljac = dobavljaci[indeks]
        if (dobavljac == LocationManager.GPS_PROVIDER) {
            najboljiGps(upravnik) { lokacija ->
                if (lokacija != null) gotovo(lokacija)
                else probaj(upravnik, dobavljaci, indeks + 1, gotovo)
            }
            return
        }
        val ovajGotov = AtomicBoolean(false)
        val signal = CancellationSignal()
        val dalje: (Location?) -> Unit = { lokacija ->
            if (ovajGotov.compareAndSet(false, true)) {
                if (lokacija != null) {
                    gotovo(lokacija)
                } else {
                    probaj(upravnik, dobavljaci, indeks + 1, gotovo)
                }
            }
        }
        glavna.postDelayed({
            if (!ovajGotov.get()) {
                signal.cancel()
                dalje(null)
            }
        }, ROK_MREZA_MS)
        try {
            upravnik.getCurrentLocation(dobavljac, signal, izvrsilac) { lokacija -> dalje(lokacija) }
        } catch (e: Exception) {
            dalje(null)
        }
    }

    /**
     * Sluša GPS dok ne stigne očitavanje tačnosti do desetak metara; ako ne stigne,
     * posle isteka roka uzima najpreciznije koje je stiglo (ili null).
     */
    private fun najboljiGps(upravnik: LocationManager, gotovo: (Location?) -> Unit) {
        var najbolja: Location? = null
        val kraj = AtomicBoolean(false)
        var slusalac: LocationListener? = null
        val zavrsi: () -> Unit = {
            if (kraj.compareAndSet(false, true)) {
                slusalac?.let { upravnik.removeUpdates(it) }
                gotovo(najbolja)
            }
        }
        val novi = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (kraj.get() || !location.hasAccuracy()) return
                val dosad = najbolja
                if (dosad == null || location.accuracy < dosad.accuracy) najbolja = location
                if (location.accuracy <= CILJNA_TACNOST_M) zavrsi()
            }

            override fun onProviderEnabled(provider: String) {}

            override fun onProviderDisabled(provider: String) {}

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        slusalac = novi
        try {
            upravnik.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 500L, 0f, novi, Looper.getMainLooper()
            )
            glavna.postDelayed({ zavrsi() }, ROK_GPS_MS)
        } catch (e: Exception) {
            zavrsi()
        }
    }

    private fun poslednjaPoznata(upravnik: LocationManager): Location? {
        val kandidati = ArrayList<Location>()
        for (dobavljac in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                upravnik.getLastKnownLocation(dobavljac)?.let { kandidati.add(it) }
            } catch (e: Exception) {
                // Nema dozvole za tog dobavljača ili nije dostupan.
            }
        }
        val sada = SystemClock.elapsedRealtimeNanos()
        return kandidati
            .filter { sada - it.elapsedRealtimeNanos <= MAX_STAROST_NS }
            .minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
    }

    /**
     * Obrnuto geokodiranje. Adresa se traži samo za dovoljno preciznu lokaciju.
     * Kad adresa ne može da se odredi, vraća se samo lokacija bez adrese.
     */
    private fun adresaZa(lokacija: Location, gotovo: (MestoVozaca) -> Unit) {
        val lat = lokacija.latitude
        val lon = lokacija.longitude
        val dovoljnoPrecizna = lokacija.hasAccuracy() && lokacija.accuracy <= MAX_GRESKA_ADRESE_M
        if (!dovoljnoPrecizna || !Geocoder.isPresent()) {
            gotovo(MestoVozaca(lat, lon, null))
            return
        }
        val jednom = AtomicBoolean(false)
        val zavrsi: (String?) -> Unit = { adresa ->
            if (jednom.compareAndSet(false, true)) gotovo(MestoVozaca(lat, lon, adresa))
        }
        glavna.postDelayed({ zavrsi(null) }, ROK_GEOKODER_MS)
        try {
            val geokoder = Geocoder(app, Locale.forLanguageTag("sr-Latn-RS"))
            geokoder.getFromLocation(
                lat,
                lon,
                5,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        zavrsi(nazivUlice(addresses, lokacija))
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

    /**
     * Uzima prvu adresu koja ima ulicu. Ako ona nema kućni broj, traži broj iste ulice
     * najviše 30 m od vozača. Ne izmišlja ništa: bez ulice nema adrese.
     */
    private fun nazivUlice(adrese: List<Address>, mesto: Location): String? {
        val prva = adrese.firstOrNull { !it.thoroughfare.isNullOrBlank() } ?: return null
        val ulica = prva.thoroughfare.trim()
        var broj = prva.subThoroughfare?.trim()
        if (broj.isNullOrEmpty()) {
            broj = adrese.firstOrNull {
                it.thoroughfare?.trim() == ulica && !it.subThoroughfare.isNullOrBlank() &&
                    it.hasLatitude() && it.hasLongitude() && udaljenost(it, mesto) <= 30f
            }?.subThoroughfare?.trim()
        }
        val tekst = if (broj.isNullOrEmpty()) ulica else "$ulica $broj"
        return TekstLatinica.izCirilice(tekst)
    }

    private fun udaljenost(a: Address, mesto: Location): Float {
        val rezultat = FloatArray(1)
        Location.distanceBetween(a.latitude, a.longitude, mesto.latitude, mesto.longitude, rezultat)
        return rezultat[0]
    }

    companion object {
        private const val ROK_GPS_MS = 10_000L
        private const val CILJNA_TACNOST_M = 10f
        private const val ROK_MREZA_MS = 4_000L
        private const val ROK_GEOKODER_MS = 8_000L
        private const val MAX_STAROST_NS = 60_000_000_000L
        private const val MAX_GRESKA_ADRESE_M = 100f
    }
}
