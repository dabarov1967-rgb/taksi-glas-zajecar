package rs.taksiglas.zajecar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.abs

/**
 * Naziv ulice u kojoj se vozač trenutno nalazi. Dok je glavni ekran na vidiku, GPS šalje
 * položaj na svake sekunde, a ulica se traži tek kad se vozač pomeri više od 15 metara.
 * Kućni broj se ne prikazuje. Ulica se izgovara naglas tek kad se ista ulica očita dva puta
 * zaredom, i to samo kad si skrenuo u nju (smer se promenio) ili kad već voziš pravo
 * dovoljno dugo. Bočne ulice na raskrsnici pri vožnji pravo se ne izgovaraju. Naziv u boksu
 * se menja odmah, bez čekanja. Dugme zvučnika gasi i pali samo izgovor ulica.
 */
object TrenutnaUlica {
    private const val RAZMAK_GPS_MS = 1_000L
    private const val RAZMAK_MREZA_MS = 5_000L
    private const val MIN_POMERAJ_M = 15f
    private const val MAX_GRESKA_M = 100f
    private const val PONOVO_POSLE_NEUSPEHA_MS = 5_000L
    private const val PONOVO_RADI_POTVRDE_MS = 3_000L
    private const val MREZA_POSLE_BEZ_GPS_MS = 20_000L
    private const val GPS_IMA_PREDNOST_MS = 10_000L
    private const val BEZ_SIGNALA_DO_BRISANJA_MS = 60_000L
    private const val PROVERA_MS = 5_000L
    private const val MAX_STAROST_POZNATE_NS = 60_000_000_000L
    private const val PRAG_SKRETANJA_STEPENI = 35f
    private const val PRAVO_NASTAVAK_M = 40f
    private const val MIN_BRZINA_ZA_SMER_MS = 2f
    private const val PODESAVANJA = "ulica_podesavanja"
    private const val KLJUC_ZVUK = "zvuk_ulice"

    var naziv by mutableStateOf("")
        private set

    /** Govor kojim se ulica izgovara. Postavlja ga AndroidGovor kad se napravi. */
    @Volatile
    var govor: Govor? = null

    /** Tačno dok je izgovor ulica uključen (dugme zvučnika). Ne utiče na ostali govor. */
    var zvukUkljucen by mutableStateOf(true)
        private set

    private var poslednjaIzgovorena = ""

    /** Nova ulica koja je očitana jednom i čeka još jedno isto očitavanje. */
    private var kandidat = ""
    private var kandidatPocetak: Location? = null
    private var cekaPotvrdu = false

    /** Poslednji poznat smer kretanja (stepeni) i smer na ulici koja je poslednja izgovorena. */
    private var trenutniSmer: Float? = null
    private var smerUlice: Float? = null

    private val glavna = Handler(Looper.getMainLooper())
    private var aplikacija: Context? = null
    private var upravnik: LocationManager? = null
    private var izvor: AndroidLokacija? = null
    private var radi = false
    private var registrovan = false
    private var mrezaDodata = false
    private var geokodiranjeUToku = false
    private var poslednjaGeokodirana: Location? = null
    private var poslednjiPokusajMs = 0L
    private var poslednjiPokusajNeuspeo = false
    private var poslednjiFixMs = 0L
    private var poslednjiGpsMs = 0L

    private val slusalac = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            naLokaciji(location)
        }

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    /** Na svakih pet sekundi: briše staru ulicu bez signala i dopunjuje praćenje ako treba. */
    private val provera = object : Runnable {
        override fun run() {
            if (!radi) return
            val sada = SystemClock.elapsedRealtime()
            if (!registrovan) {
                registruj()
            } else if (!mrezaDodata && sada - poslednjiFixMs > MREZA_POSLE_BEZ_GPS_MS) {
                dodajMrezu()
            }
            if (naziv.isNotEmpty() && sada - poslednjiFixMs > BEZ_SIGNALA_DO_BRISANJA_MS) {
                naziv = ""
            }
            glavna.postDelayed(this, PROVERA_MS)
        }
    }

    fun pocni(context: Context) {
        if (radi) return
        val app = context.applicationContext
        val u = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        aplikacija = app
        upravnik = u
        izvor = AndroidLokacija(app)
        radi = true
        registrovan = false
        mrezaDodata = false
        geokodiranjeUToku = false
        poslednjaGeokodirana = null
        poslednjiPokusajNeuspeo = false
        kandidat = ""
        kandidatPocetak = null
        cekaPotvrdu = false
        trenutniSmer = null
        smerUlice = null
        zvukUkljucen = try {
            app.getSharedPreferences(PODESAVANJA, Context.MODE_PRIVATE).getBoolean(KLJUC_ZVUK, true)
        } catch (e: Exception) {
            true
        }
        poslednjiFixMs = SystemClock.elapsedRealtime()
        poslednjiGpsMs = 0L
        registruj()
        glavna.postDelayed(provera, PROVERA_MS)
    }

    fun stani() {
        radi = false
        glavna.removeCallbacks(provera)
        try {
            upravnik?.removeUpdates(slusalac)
        } catch (e: Exception) {
            // Nema šta da se ukloni.
        }
        registrovan = false
        mrezaDodata = false
        geokodiranjeUToku = false
    }

    /** Dugme zvučnika: uključuje ili isključuje izgovor ulica i pamti izbor. */
    fun promeniZvuk(context: Context) {
        zvukUkljucen = !zvukUkljucen
        try {
            context.applicationContext
                .getSharedPreferences(PODESAVANJA, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KLJUC_ZVUK, zvukUkljucen)
                .apply()
        } catch (e: Exception) {
            // Izbor važi dok je aplikacija otvorena, ali se ne pamti.
        }
    }

    private fun imaTacnuDozvolu(app: Context): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun imaGrubuDozvolu(app: Context): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Uključuje praćenje: GPS ako može, inače mrežna lokacija. Odmah koristi svež poznat položaj. */
    private fun registruj() {
        if (registrovan) return
        val u = upravnik ?: return
        val app = aplikacija ?: return
        val tacna = imaTacnuDozvolu(app)
        val gruba = imaGrubuDozvolu(app)
        try {
            if (tacna && u.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                u.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, RAZMAK_GPS_MS, 0f, slusalac, Looper.getMainLooper()
                )
                registrovan = true
            } else if ((tacna || gruba) && u.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                u.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, RAZMAK_MREZA_MS, 0f, slusalac, Looper.getMainLooper()
                )
                registrovan = true
                mrezaDodata = true
            }
            if (registrovan) poznataLokacija(u)?.let { naLokaciji(it) }
        } catch (e: Exception) {
            registrovan = false
        }
    }

    /** Kad GPS dugo nema signal (na primer u zgradi), uključuje i mrežnu lokaciju. */
    private fun dodajMrezu() {
        val u = upravnik ?: return
        val app = aplikacija ?: return
        mrezaDodata = true
        try {
            if ((imaTacnuDozvolu(app) || imaGrubuDozvolu(app)) &&
                u.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            ) {
                u.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, RAZMAK_MREZA_MS, 0f, slusalac, Looper.getMainLooper()
                )
            }
        } catch (e: Exception) {
            // Mrežna lokacija nije dostupna, ostaje samo GPS.
        }
    }

    /** Najpreciznija poznata lokacija mlađa od minut, ili null. */
    private fun poznataLokacija(u: LocationManager): Location? {
        val sada = SystemClock.elapsedRealtimeNanos()
        val kandidati = ArrayList<Location>()
        for (dobavljac in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                u.getLastKnownLocation(dobavljac)?.let { kandidati.add(it) }
            } catch (e: Exception) {
                // Nema dozvole za tog dobavljača ili nije dostupan.
            }
        }
        return kandidati
            .filter { sada - it.elapsedRealtimeNanos <= MAX_STAROST_POZNATE_NS }
            .minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
    }

    /** Svaki novi položaj: ulica se traži samo ako se vozač pomerio dovoljno (ili prethodno nije uspelo). */
    private fun naLokaciji(location: Location) {
        if (!radi) return
        val sada = SystemClock.elapsedRealtime()
        if (location.provider == LocationManager.GPS_PROVIDER) {
            poslednjiGpsMs = sada
        } else if (sada - poslednjiGpsMs < GPS_IMA_PREDNOST_MS) {
            return
        }
        if (!location.hasAccuracy() || location.accuracy > MAX_GRESKA_M) return
        if (location.hasBearing() && location.hasSpeed() && location.speed >= MIN_BRZINA_ZA_SMER_MS) {
            trenutniSmer = location.bearing
        }
        poslednjiFixMs = sada
        if (geokodiranjeUToku) return

        val pre = poslednjaGeokodirana
        val pomereno = pre == null || pre.distanceTo(location) >= MIN_POMERAJ_M
        val ponovoNeuspeh = poslednjiPokusajNeuspeo && sada - poslednjiPokusajMs >= PONOVO_POSLE_NEUSPEHA_MS
        val ponovoPotvrda = cekaPotvrdu && sada - poslednjiPokusajMs >= PONOVO_RADI_POTVRDE_MS
        val ponovo = ponovoNeuspeh || ponovoPotvrda
        if (!pomereno && !ponovo) return

        val i = izvor ?: return
        geokodiranjeUToku = true
        poslednjiPokusajMs = sada
        try {
            i.ulicaZa(location) { adresa ->
                geokodiranjeUToku = false
                if (radi) {
                    val ulica = adresa?.let { imeIzSpiska(bezKucnogBroja(it)) }
                    if (!ulica.isNullOrEmpty()) {
                        poslednjaGeokodirana = location
                        poslednjiPokusajNeuspeo = false
                        naziv = ulica
                        izgovoriAkoSeMenja(ulica, location)
                    } else {
                        poslednjiPokusajNeuspeo = true
                    }
                }
            }
        } catch (e: Exception) {
            geokodiranjeUToku = false
        }
    }

    /** Razlika dva smera u stepenima, od 0 do 180. */
    private fun razlikaSmera(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** Tačno ako se smer kretanja promenio dovoljno (skretanje) ili se smer ne zna. */
    private fun skrenuo(): Boolean {
        val a = trenutniSmer
        val b = smerUlice
        return a == null || b == null || razlikaSmera(a, b) >= PRAG_SKRETANJA_STEPENI
    }

    /**
     * Izgovara ulicu tek kad je ista ulica očitana dva puta zaredom, nije ista kao poslednja
     * izgovorena i ispunjen je jedan od uslova: skrenuo si u nju (smer se promenio) ili već
     * voziš pravo nekoliko desetina metara po njoj. Bočne ulice pri vožnji pravo ostaju
     * neizgovorene. Dok vozač govori adresu posle pritiska na dugme, izgovaranje se odlaže.
     */
    private fun izgovoriAkoSeMenja(ulica: String, location: Location) {
        if (ulica == poslednjaIzgovorena) {
            kandidat = ""
            kandidatPocetak = null
            cekaPotvrdu = false
            trenutniSmer?.let { smerUlice = it }
            return
        }
        if (ulica != kandidat) {
            kandidat = ulica
            kandidatPocetak = location
            cekaPotvrdu = true
            return
        }
        // Ista ulica očitana dva puta zaredom.
        cekaPotvrdu = false
        val pocetak = kandidatPocetak
        val predjeno = if (pocetak == null) Float.MAX_VALUE else pocetak.distanceTo(location)
        if (!skrenuo() && predjeno < PRAVO_NASTAVAK_M) return

        if (!zvukUkljucen) {
            // Bez zvuka: ulica se samo upisuje kao izgovorena, da se ne izgovori kad se zvuk upali.
            poslednjaIzgovorena = ulica
            smerUlice = trenutniSmer
            kandidat = ""
            kandidatPocetak = null
            return
        }
        if (SpeechController.slusaPoDugmetu) {
            // Pokušaće ponovo čim se vozač pomeri ili posle sledeće provere.
            poslednjaGeokodirana = null
            return
        }
        val g = govor ?: return
        poslednjaIzgovorena = ulica
        smerUlice = trenutniSmer
        kandidat = ""
        kandidatPocetak = null
        g.reci(ulica)
    }

    /**
     * Dodir na boks: izgovara naziv ulice naglas, na zahtev. Radi i kad je dugme zvučnika
     * ugašeno (to gasi samo automatsko čitanje). Ne radi dok vozač govori adresu.
     */
    fun izgovoriSada() {
        val ulica = naziv
        if (ulica.isEmpty()) return
        if (SpeechController.slusaPoDugmetu) return
        govor?.reci(ulica)
    }

    /**
     * GPS ponekad vrati ime drugačije napisano (ćirilica, velika slova, "AVNOJ"), pa ga glas
     * pogrešno pročita. Zato se koristi ime iz spiska ulica, kad ga tamo ima.
     */
    private fun imeIzSpiska(ulica: String): String {
        val trazi = kljucUlice(ulica)
        UliceZajecar.SVE.firstOrNull { kljucUlice(it) == trazi }?.let { return it }
        if (trazi.contains("avnoj") && !trazi.contains("nova")) return "Avnojska"
        return ulica
    }

    private fun kljucUlice(ime: String): String {
        val cirilica = "абвгдђежзијклљмнњопрстћуфхцчџш"
        val latinica = listOf(
            "a", "b", "v", "g", "d", "dj", "e", "z", "z", "i", "j", "k", "l", "lj", "m",
            "n", "nj", "o", "p", "r", "s", "t", "c", "u", "f", "h", "c", "c", "dz", "s"
        )
        return buildString {
            for (z in ime.lowercase()) {
                val i = cirilica.indexOf(z)
                when {
                    i >= 0 -> append(latinica[i])
                    z == 'đ' -> append("dj")
                    z == 'č' || z == 'ć' -> append('c')
                    z == 'š' -> append('s')
                    z == 'ž' -> append('z')
                    z.isLetterOrDigit() -> append(z)
                }
            }
        }
    }

    private fun bezKucnogBroja(adresa: String): String =
        adresa.trim().replace(Regex("\\s+\\d+\\S*$"), "")
}

/**
 * Zlatno uokvireni boks (oko 50 mm) sa nazivom ulice u kojoj se nalaziš, belim slovima. Dodir na
 * boks izgovara ulicu naglas. Iza njega je malo dugme zvučnika koje gasi i pali samo automatsko
 * izgovaranje ulica.
 */
@Composable
fun UlicaBoks() {
    val context = LocalContext.current
    val vlasnik = context as? LifecycleOwner
    DisposableEffect(vlasnik) {
        val posmatrac = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                TrenutnaUlica.pocni(context)
            }

            override fun onStop(owner: LifecycleOwner) {
                TrenutnaUlica.stani()
            }
        }
        if (vlasnik == null) {
            TrenutnaUlica.pocni(context)
        } else {
            vlasnik.lifecycle.addObserver(posmatrac)
        }
        onDispose {
            vlasnik?.lifecycle?.removeObserver(posmatrac)
            TrenutnaUlica.stani()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 359.dp)
                .fillMaxWidth()
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .border(2.dp, Color(0xFFFFC400), RoundedCornerShape(8.dp))
                    .clickable { TrenutnaUlica.izgovoriSada() }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = TrenutnaUlica.naziv,
                    fontSize = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .fillMaxHeight()
                    .border(
                        2.dp,
                        if (TrenutnaUlica.zvukUkljucen) Color(0xFFFFC400) else Color(0xFF888888),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { TrenutnaUlica.promeniZvuk(context) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (TrenutnaUlica.zvukUkljucen) "\uD83D\uDD0A" else "\uD83D\uDD07",
                    fontSize = 18.sp
                )
            }
        }
    }
}
