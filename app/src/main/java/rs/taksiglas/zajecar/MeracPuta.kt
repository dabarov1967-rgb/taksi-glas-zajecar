package rs.taksiglas.zajecar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Kako se meri vožnja koja je upisana ručno (nezavisno od toga ko je vožnju započeo). */
enum class MerenjeRucno { ODMAH, PO_PUTNIKA, BEZ }

/**
 * Stanje merenja kilometara. Vožnja se prepoznaje po vremenu unosa (ne menja se s brojem).
 * Kilometri vožnje se mere od prijave vožnje do upisa cene. Pored toga, od ulaska u smenu do
 * kraja dana teče i brojač cele smene (i kad nema vožnje), koji se čuva na telefonu.
 */
object Merac {
    var aktivan by mutableStateOf(false)
    var ceka by mutableStateOf(false)
    var metri by mutableStateOf(0.0)

    /** Brojač cele smene: teče od ulaska u smenu do kraja dana, i između vožnji. */
    var smenaAktivna by mutableStateOf(false)
        private set
    var smenaMetri by mutableStateOf(0.0)
        private set
    private var smenaOznaka = ""

    /** Vreme unosa vožnje koja se trenutno meri ili čeka putnika (0 ako nijedna). */
    var unos by mutableStateOf(0L)
        private set
    private var imalaCenu = false
    private var poslednjiUnos = 0L
    private val poPutnika = HashSet<Long>()
    private var armiranoDo = 0L
    // Ručni unos: ko je započeo vožnju (dispečar ili vozač) i da li se kilometri mere.
    private var rucnoDo = 0L
    private var rucnoDispecar = false
    private var rucnoBezMerenja = false
    private val bezMerenja = HashSet<Long>()

    /** Vreme unosa vožnje za koju se čeka izbor VOZAČ / BAZA (0 ako se ne čeka). */
    var biraSeZa by mutableStateOf(0L)
        private set
    private var startDo = 0L

    /** Pritisnuto je START: posle upisa adrese pita se vozač ili baza. */
    fun startSledeca() {
        startDo = System.currentTimeMillis() + 3 * 60_000L
        armiranoDo = 0L
    }

    /** Izbor iz okvira VOZAČ / BAZA. */
    fun izaberiPoreklo(context: Context, baza: Boolean) {
        val vreme = biraSeZa
        if (vreme == 0L) return
        PorekloVoznji.zabelezi(context, vreme, baza)
        biraSeZa = 0L
        PorekloVoznji.osvezi()
        posleprebacivanja(context, vreme)
    }

    /** Tačno dok aplikacija pita da li je putnik ušao (samo vožnje od baze). */
    var pitajPutnika by mutableStateOf(false)
        private set
    private const val RAZMAK_PITANJA_MS = 20_000L
    private val rukovalac by lazy { Handler(Looper.getMainLooper()) }
    private val podsetnik: Runnable = object : Runnable {
        override fun run() {
            if (!pitajPutnika) return
            // Ne upada dok vozač govori posle pritiska na dugme.
            if (!SpeechController.slusaPoDugmetu) {
                TrenutnaUlica.govor?.reci("Da li je putnik ušao?")
            }
            rukovalac.postDelayed(this, RAZMAK_PITANJA_MS)
        }
    }

    private fun pocniPitanje() {
        zaustaviPitanje()
        pitajPutnika = true
        rukovalac.postDelayed(podsetnik, RAZMAK_PITANJA_MS)
    }

    /** Prestaje da pita; merenje vožnje teče dalje kao i pre. */
    fun zaustaviPitanje() {
        if (!pitajPutnika) return
        pitajPutnika = false
        rukovalac.removeCallbacks(podsetnik)
    }

    /** Putnik je ušao: pamti koliko je pređeno do njega. Ukupni kilometri se ne diraju. */
    fun potvrdiPutnika(context: Context) {
        if (aktivan) upisiDoPutnika(context, unos, metri.toFloat())
        zaustaviPitanje()
    }

    private var verzijaDoPutnika by mutableStateOf(0)

    /** Ručni upis po sećanju; null briše podatak. Ukupni kilometri vožnje se ne diraju. */
    fun upisiDoPutnika(context: Context, vremeUnosa: Long, metriDo: Float?) {
        val izmena = postavke(context).edit()
        if (metriDo == null) izmena.remove("put_$vremeUnosa")
        else izmena.putFloat("put_$vremeUnosa", metriDo)
        izmena.apply()
        if (vremeUnosa == unos) zaustaviPitanje()
        verzijaDoPutnika++
    }

    /** Posle prebacivanja vozač/baza: za vožnju koja se još meri pali ili gasi pitanje. */
    fun posleprebacivanja(context: Context, vremeUnosa: Long) {
        if (!aktivan || unos != vremeUnosa) return
        if (PorekloVoznji.poreklo(context, vremeUnosa) == "D" &&
            metriDoPutnika(context, vremeUnosa) == null
        ) {
            pocniPitanje()
        } else {
            zaustaviPitanje()
        }
    }

    /** Metri do ulaska putnika, ili null ako ulazak nije potvrđen. */
    fun metriDoPutnika(context: Context, vremeUnosa: Long): Float? {
        verzijaDoPutnika // ekran prati ručne ispravke
        val m = postavke(context).getFloat("put_$vremeUnosa", -1f)
        return if (m < 0f) null else m
    }

    fun kilometri(m: Double): String = String.format(java.util.Locale.GERMANY, "%.1f", m / 1000.0)

    /**
     * Počinje merenje cele smene. Svaka smena ima svoje sačuvane kilometre: kad se vratiš u
     * smenu koja je već merena (ili je aplikacija bila ugašena), nastavlja od njih.
     * Vraća poruku ako merenje nije moglo da krene.
     */
    fun pocniSmenu(context: Context, oznaka: String): String? {
        if (smenaAktivna && smenaOznaka == oznaka) return null
        // Prelazak iz jedne smene u drugu: kilometri prve se prvo sačuvaju.
        if (smenaOznaka.isNotEmpty() && smenaOznaka != oznaka) sacuvajSmenu(context)
        smenaMetri = postavke(context).getFloat("smena_m_$oznaka", 0f).toDouble()
        smenaOznaka = oznaka
        val poruka = proveriGps(context)
        if (poruka != null) {
            smenaAktivna = false
            return poruka
        }
        smenaAktivna = true
        if (!pokreniServis(context)) {
            smenaAktivna = false
            return "Kilometri smene se ne mere: servis za merenje nije mogao da se pokrene."
        }
        return null
    }

    /** Kraj dana: čuva kilometre smene i zaustavlja merenje ako se ne meri ni vožnja. */
    fun zavrsiSmenu(context: Context) {
        sacuvajSmenu(context)
        smenaAktivna = false
        zaustaviServisAkoTreba(context)
    }

    /** Poziva servis kad ne može da meri (nema dozvole): gasi oba merenja. */
    fun stopiraj() {
        zaustaviPitanje()
        aktivan = false
        smenaAktivna = false
    }

    /** Upisuje trenutne kilometre smene na telefon. */
    fun sacuvajSmenu(context: Context) {
        if (smenaOznaka.isEmpty()) return
        postavke(context).edit().putFloat("smena_m_$smenaOznaka", smenaMetri.toFloat()).apply()
    }

    /**
     * Ručna ispravka brojača smene iz podešavanja (0 = reset). Kilometri pojedinačnih vožnji
     * se ne menjaju. Merenje, ako teče, nastavlja se od nove vrednosti.
     */
    fun postaviSmenu(context: Context, metriSmene: Double) {
        if (!smenaAktivna) return
        smenaMetri = metriSmene
        sacuvajSmenu(context)
    }

    /** Poziva servis za svaki prelazni put: dodaje ga vožnji koja se meri i smeni. */
    fun dodajMetre(put: Double) {
        if (aktivan) metri += put
        if (smenaAktivna) smenaMetri += put
    }

    /** Sledeća vožnja je po putnika (dispečer): kilometri se ipak mere od prijave vožnje. */
    fun poPutnikaSledeca() {
        armiranoDo = System.currentTimeMillis() + 3 * 60_000L
    }

    /** Sledeća vožnja je sa putnikom u kolima: kilometri kreću odmah. */
    fun voznjaOdmah() {
        armiranoDo = 0L
    }

    /**
     * Sledeća vožnja se upisuje ručno. [dispecar] određuje na kom dugmetu se broji vožnja,
     * a [merenje] posebno određuje da li i kada se mere kilometri.
     */
    fun rucnaSledeca(dispecar: Boolean, merenje: MerenjeRucno) {
        rucnoDo = System.currentTimeMillis() + 60_000L
        rucnoDispecar = dispecar
        rucnoBezMerenja = merenje == MerenjeRucno.BEZ
        armiranoDo = if (merenje == MerenjeRucno.PO_PUTNIKA) {
            System.currentTimeMillis() + 3 * 60_000L
        } else {
            0L
        }
    }

    /** Ručni upis nije uspeo: ništa od pripremljenog ne sme da ostane za sledeću vožnju. */
    fun otkaziRucnu() {
        rucnoDo = 0L
        rucnoBezMerenja = false
        armiranoDo = 0L
    }

    /** Zapisani kilometri vožnje za prikaz pored cene, npr. ", 5,0 km". */
    fun tekst(context: Context, vremeUnosa: Long): String {
        val m = postavke(context).getFloat("km_$vremeUnosa", -1f)
        return if (m < 0f) "" else ", ${kilometri(m.toDouble())} km"
    }

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences("taksi_glas_km", Context.MODE_PRIVATE)

    /** Izmereni metri jedne vožnje, ili null ako vožnja nije merena. */
    fun metriVoznje(context: Context, vremeUnosa: Long): Float? {
        val m = postavke(context).getFloat("km_$vremeUnosa", -1f)
        return if (m < 0f) null else m
    }

    /** Zbir izmerenih metara; vožnje bez merenja se ne računaju. */
    fun zbirMetara(context: Context, voznje: List<Voznja>): Double {
        val p = postavke(context)
        var zbir = 0.0
        for (v in voznje) {
            val m = p.getFloat("km_${v.vremeUnosa}", -1f)
            if (m >= 0f) zbir += m
        }
        return zbir
    }

    /**
     * Poziva se posle svake promene vožnji: nova adresa pokreće merenje (ili čekanje putnika),
     * a upisana cena ga zaustavlja i čuva kilometre.
     * Vraća poruku ako merenje nije moglo da krene.
     */
    fun uskladi(context: Context, voznje: List<Voznja>): String? {
        val sada = System.currentTimeMillis()
        val nova = voznje
            .filter { it.vremeUnosa > poslednjiUnos && sada - it.vremeUnosa < 60_000 }
            .maxByOrNull { it.vremeUnosa }
        if (nova != null) {
            val cekaPutnika = sada < armiranoDo
            val rucno = sada < rucnoDo
            // Kod ručnog unosa poreklo se bira posebno; inače ga određuje pritisnuto dugme.
            val dispecarDugme = if (rucno) rucnoDispecar else cekaPutnika
            // Prethodna vožnja bez izbora ostaje vozačeva.
            if (biraSeZa != 0L && biraSeZa != nova.vremeUnosa) izaberiPoreklo(context, false)
            if (!rucno && sada < startDo) {
                startDo = 0L
                biraSeZa = nova.vremeUnosa
            } else {
                PorekloVoznji.zabelezi(context, nova.vremeUnosa, dispecarDugme)
            }
            if (cekaPutnika) {
                // Merenje kreće odmah i kad idem po putnika.
                armiranoDo = 0L
            }
            if (rucno) {
                if (rucnoBezMerenja) {
                    bezMerenja.add(nova.vremeUnosa)
                    poslednjiUnos = maxOf(poslednjiUnos, nova.vremeUnosa)
                }
                rucnoDo = 0L
                rucnoBezMerenja = false
            }
        }
        // Vožnja upisana bez merenja ne dira merenje koje je u toku.
        val merimo: Voznja? = if (nova != null && nova.vremeUnosa in bezMerenja) null else nova

        if (aktivan || ceka) {
            val merena = voznje.firstOrNull { it.vremeUnosa == unos }
            val gotova = merena == null ||
                (!imalaCenu && merena.cena != null) ||
                // Posle vožnje koja već ima cenu (selo), nova adresa je kraj te vožnje.
                (imalaCenu && merimo != null)
            if (!gotova) return null
            val prethodna = unos
            zavrsi(context)
            // Adresa zadata tokom prethodne vožnje, još bez cene, meri se sledeća.
            val sledeca = merimo ?: voznje
                .filter { it.cena == null && it.vremeUnosa > prethodna && it.vremeUnosa !in bezMerenja }
                .minByOrNull { it.vremeUnosa }
            return if (sledeca == null) null else pokreni(context, sledeca)
        }
        return if (merimo == null) null else pokreni(context, merimo)
    }

    /** Stavka koja se ne meri (čekanje): ne dira merenje vožnje koje je u toku. */
    fun preskoci(vremeUnosa: Long) {
        bezMerenja.add(vremeUnosa)
        poslednjiUnos = maxOf(poslednjiUnos, vremeUnosa)
    }

    private fun pokreni(context: Context, voznja: Voznja): String? {
        poslednjiUnos = maxOf(poslednjiUnos, voznja.vremeUnosa)
        unos = voznja.vremeUnosa
        imalaCenu = voznja.cena != null
        metri = 0.0
        if (unos in poPutnika) {
            ceka = true
            aktivan = false
            return null
        }
        return pocniMerenje(context)
    }

    /** Poruka ako GPS ne može da se koristi (nema dozvole ili je lokacija isključena), inače null. */
    private fun proveriGps(context: Context): String? {
        val dozvola = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val upravnik = context.getSystemService(LocationManager::class.java)
        if (dozvola != android.content.pm.PackageManager.PERMISSION_GRANTED ||
            !upravnik.isProviderEnabled(LocationManager.GPS_PROVIDER)
        ) {
            return "Kilometri se ne mere: uključi lokaciju i dozvoli preciznu lokaciju."
        }
        return null
    }

    private fun pocniMerenje(context: Context): String? {
        val poruka = proveriGps(context)
        if (poruka != null) {
            ceka = false
            aktivan = false
            return poruka
        }
        metri = 0.0
        ceka = false
        aktivan = true
        pokreniServis(context)
        if (PorekloVoznji.poreklo(context, unos) == "D") pocniPitanje() else zaustaviPitanje()
        return null
    }

    /**
     * Putnik je ušao. Ako se čekao putnik, merenje kreće. Ako se već meri, ništa se ne menja:
     * kilometri vožnje se mere od prijave do upisa cene i ne vraćaju se na nulu.
     * Vraća poruku ako merenje nije moglo da krene.
     */
    fun putnikUsao(context: Context): String? {
        if (ceka) {
            poPutnika.remove(unos)
            return pocniMerenje(context)
        }
        return null
    }

    /** Pokreće servis za merenje. Vraća false ako Android nije dozvolio pokretanje. */
    private fun pokreniServis(context: Context): Boolean {
        return try {
            context.startForegroundService(Intent(context, MeracServis::class.java))
            true
        } catch (e: Exception) {
            aktivan = false
            false
        }
    }

    /** Servis radi dok se meri vožnja ili smena; kad se ne meri ništa, gasi se. */
    private fun zaustaviServisAkoTreba(context: Context) {
        if (!aktivan && !smenaAktivna) {
            context.stopService(Intent(context, MeracServis::class.java))
        }
    }

    /** Čuva kilometre uz vožnju i zaustavlja merenje. Ako se samo čekalo, odustaje od čekanja. */
    fun zavrsi(context: Context) {
        zaustaviPitanje()
        if (aktivan) {
            postavke(context).edit().putFloat("km_$unos", metri.toFloat()).apply()
            aktivan = false
            zaustaviServisAkoTreba(context)
        }
        if (ceka) {
            ceka = false
            poPutnika.remove(unos)
        }
    }
}

/** Meri pređeni put preko GPS-a i kad je ekran ugašen ili je otvorena druga aplikacija. */
class MeracServis : Service(), LocationListener {

    private var prethodna: Location? = null
    private var budnost: PowerManager.WakeLock? = null
    private var registrovan = false
    private var poslednjiUpisMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val kanal = NotificationChannel(KANAL, "Merenje vožnje", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(kanal)
            val obavestenje = Notification.Builder(this, KANAL)
                .setContentTitle("Merenje kilometara je uključeno")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .build()
            startForeground(1, obavestenje, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)

            // GPS se uključuje samo jednom; novo pokretanje usluge ne briše pređeni put.
            if (!registrovan) {
                val upravnik = getSystemService(Context.LOCATION_SERVICE) as LocationManager
                prethodna = null
                upravnik.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper()
                )
                registrovan = true
            }
            if (budnost == null) {
                budnost = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "taksiglas:merac")
                    .apply { acquire(14 * 60 * 60 * 1000L) }
            }
        } catch (e: SecurityException) {
            Merac.stopiraj()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        // Neprecizna očitavanja se preskaču.
        if (!location.hasAccuracy() || location.accuracy > 30f) return
        val pre = prethodna
        if (pre == null) {
            prethodna = location
            return
        }
        val put = pre.distanceTo(location)
        // Sitno pomeranje dok auto stoji se ne sabira.
        if (put < 15f) return
        val sekunde = (location.elapsedRealtimeNanos - pre.elapsedRealtimeNanos) / 1_000_000_000.0
        prethodna = location
        // Nemoguć skok (brže od 216 km/h) se ne sabira.
        if (sekunde <= 0 || put / sekunde > 60) return
        Merac.dodajMetre(put.toDouble())
        val sada = SystemClock.elapsedRealtime()
        if (sada - poslednjiUpisMs > 10_000L) {
            poslednjiUpisMs = sada
            Merac.sacuvajSmenu(this)
        }
    }

    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        Merac.sacuvajSmenu(this)
        registrovan = false
        (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        budnost?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val KANAL = "merac"
    }
}

/** Gornja ivica krugova 1 i 2 na ekranu, u pikselima. */
var vrhSmenaPx by mutableStateOf(0f)

/** Stavlja kocku preko krugova smena i mikrofona, a da ne izađe iz ekrana. */
@Composable
private fun PrekoSmena(sadrzaj: @Composable (Modifier) -> Unit) {
    var vrhOkvira by androidx.compose.runtime.remember { mutableStateOf(0f) }
    var visinaOkvira by androidx.compose.runtime.remember { mutableStateOf(0) }
    var visinaKocke by androidx.compose.runtime.remember { mutableStateOf(0) }
    val iznad = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(12.dp)
            .onGloballyPositioned {
                vrhOkvira = it.positionInWindow().y
                visinaOkvira = it.size.height
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val najnize = (visinaOkvira - visinaKocke).coerceAtLeast(0)
        val pomak = (vrhSmenaPx - vrhOkvira - iznad).toInt().coerceIn(0, najnize)
        sadrzaj(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(0, pomak) }
                .onGloballyPositioned { visinaKocke = it.size.height }
        )
    }
}

/** Okvir preko krugova smena koji stoji dok se ne potvrdi da je putnik ušao. */
@Composable
fun PitanjePutnika() {
    if (Merac.biraSeZa != 0L) {
        IzborPorekla()
        return
    }
    if (!Merac.pitajPutnika) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val zlatna = Color(0xFFD4AF37)
    PrekoSmena { polozaj ->
        Column(
            modifier = polozaj
                .fillMaxWidth()
                .background(Color.Black, RoundedCornerShape(18.dp))
                .border(2.dp, zlatna, RoundedCornerShape(18.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Da li je putnik ušao?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = zlatna)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { Merac.potvrdiPutnika(context) },
                    modifier = Modifier.weight(1f).height(64.dp)
                ) {
                    Text("DA, UŠAO JE", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { Merac.zaustaviPitanje() }) {
                    Text("NE PITAJ", color = Color.White)
                }
            }
        }
    }
}

/** Posle START: dva velika dugmeta, VOZAČ i BAZA. */
@Composable
private fun IzborPorekla() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val zlatna = Color(0xFFD4AF37)
    PrekoSmena { polozaj ->
        Column(
            modifier = polozaj
                .fillMaxWidth()
                .background(Color.Black, RoundedCornerShape(18.dp))
                .border(2.dp, zlatna, RoundedCornerShape(18.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Čija je vožnja?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = zlatna)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { Merac.izaberiPoreklo(context, false) },
                    modifier = Modifier.weight(1f).height(88.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFC400), contentColor = Color.Black
                    )
                ) { Text("VOZAČ", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
                Button(
                    onClick = { Merac.izaberiPoreklo(context, true) },
                    modifier = Modifier.weight(1f).height(88.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E6BFF), contentColor = Color.White
                    )
                ) { Text("BAZA", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

/** Dugme na vožnji od baze: ručni upis ili ispravka kilometara do putnika. */
@Composable
fun DoPutnikaDugme(vremeUnosa: Long, ukupnoMetri: Double) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val postojece = Merac.metriDoPutnika(context, vremeUnosa)
    var otvoreno by androidx.compose.runtime.remember { mutableStateOf(false) }
    var tekst by androidx.compose.runtime.remember { mutableStateOf("") }
    var greska by androidx.compose.runtime.remember { mutableStateOf("") }
    TextButton(onClick = {
        tekst = postojece?.let { Merac.kilometri(it.toDouble()) } ?: ""
        greska = ""
        otvoreno = true
    }) {
        Text(if (postojece == null) "UPIŠI KM DO PUTNIKA" else "ISPRAVI KM DO PUTNIKA")
    }
    if (!otvoreno) return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { otvoreno = false },
        title = { Text("Kilometri do putnika") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cela vožnja: ${Merac.kilometri(ukupnoMetri)} km. Prazno polje briše podatak.")
                androidx.compose.material3.OutlinedTextField(
                    value = tekst,
                    onValueChange = { tekst = it },
                    singleLine = true,
                    label = { Text("km, npr. 2,0") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                    )
                )
                if (greska.isNotEmpty()) Text(greska, color = Color(0xFFFF4D4D))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val uneto = tekst.trim().replace(',', '.')
                val km = uneto.toFloatOrNull()
                if (uneto.isEmpty()) {
                    Merac.upisiDoPutnika(context, vremeUnosa, null)
                    otvoreno = false
                } else if (km == null || !(km >= 0f) || km * 1000f > ukupnoMetri + 50) {
                    greska = "Upiši broj od 0 do ${Merac.kilometri(ukupnoMetri)}."
                } else {
                    Merac.upisiDoPutnika(context, vremeUnosa, km * 1000f)
                    otvoreno = false
                }
            }) { Text("SAČUVAJ") }
        },
        dismissButton = { TextButton(onClick = { otvoreno = false }) { Text("ODUSTANI") } }
    )
}

/**
 * Prikaz dok merenje vožnje traje ili se čeka putnik. Dugme PUTNIK UŠAO se vidi samo dok se
 * čeka putnik; kad se meri, vožnja se meri od prijave do upisa cene.
 */
@Composable
fun MeracKartica(naUsao: () -> Unit, naKraj: () -> Unit) {
    if (!Merac.aktivan && !Merac.ceka) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (Merac.ceka) "Čekam putnika" else "${Merac.kilometri(Merac.metri)} km",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD4AF37)
        )
        if (Merac.ceka) {
            Button(onClick = naUsao, modifier = Modifier.fillMaxWidth()) {
                Text("PUTNIK UŠAO", fontSize = 18.sp)
            }
        }
        TextButton(onClick = naKraj) {
            Text(if (Merac.ceka) "Odustani od merenja" else "Završi merenje")
        }
    }
}
