package rs.taksiglas.zajecar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Boje tamne teme: crna pozadina i zlatno žuta slova. */
private val ZLATNA = Color(0xFFFFC400)
private val CRNA = Color(0xFF000000)

private val TAMNA_SEMA = darkColorScheme(
    primary = ZLATNA,
    onPrimary = CRNA,
    background = CRNA,
    onBackground = ZLATNA,
    surface = CRNA,
    onSurface = ZLATNA
)

private enum class EkranTip { GLAVNI, ISTORIJA, CENE }

/** Oznaka dana je datum i sat početka smene, npr. 2026-12-07 22:00. */
private val FORMAT_OZNAKE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

class MainActivity : ComponentActivity() {

    private var stanje by mutableStateOf(Stanje.MIRUJE)
    private var poslednje by mutableStateOf<Prepoznato?>(null)
    private var poslednjaGreska by mutableStateOf("")
    private var imaDozvolu by mutableStateOf(false)
    private var trajnoOdbijeno by mutableStateOf(false)
    private var offlineServis by mutableStateOf(false)
    private var voznje by mutableStateOf<List<Voznja>>(emptyList())
    private var govorOpis by mutableStateOf("")
    private var cekaCenu by mutableStateOf(false)
    private var stalnoSlusanje by mutableStateOf(false)

    private var ekran by mutableStateOf(EkranTip.GLAVNI)
    private var istorijaDani by mutableStateOf<List<SmenaPregled>>(emptyList())
    private var istorijaDan by mutableStateOf<String?>(null)
    private var istorijaVoznje by mutableStateOf<List<Voznja>>(emptyList())
    private var ceneSela by mutableStateOf<Map<String, Int>>(emptyMap())
    private var rucniUnos by mutableStateOf(false)
    private var zavrsiDanProzor by mutableStateOf(false)
    private var popisProzor by mutableStateOf(false)
    private var glasProzor by mutableStateOf(false)
    private var glasLista by mutableStateOf<List<GlasOpis>>(emptyList())
    private var komandeProzor by mutableStateOf(false)
    private var komandaRezim = false
    private var popisPodaci by mutableStateOf(PopisPodaci())
    private var popisOznaka: String? = null
    private var popisPazar by mutableStateOf(0)

    private var dozvolaVecTrazena = false
    private val glavna = Handler(Looper.getMainLooper())
    private val postavke by lazy {
        getSharedPreferences("taksi_glas_postavke", Context.MODE_PRIVATE)
    }
    private lateinit var kontroler: SpeechController
    private lateinit var govor: AndroidGovor
    private var skladiste: SkladisteSqlite? = null
    private var popisSkladiste: PopisSkladiste? = null
    private var upravljac: UpravljacVoznji? = null

    private val trazenjeDozvole = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { odobreno ->
        imaDozvolu = odobreno
        if (odobreno) {
            trajnoOdbijeno = false
            if (ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor && !popisProzor && !glasProzor) {
                kontroler.pocni()
            }
        } else {
            trajnoOdbijeno =
                !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            stanje = Stanje.BEZ_DOZVOLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        kontroler = SpeechController(
            context = this,
            naStanje = { stanje = it },
            naRezultat = { rezultat -> obradi(rezultat) },
            naGresku = { poslednjaGreska = it }
        )

        stalnoSlusanje = postavke.getBoolean(KLJUC_STALNO, false)
        kontroler.postaviStalno(stalnoSlusanje)

        govor = AndroidGovor(
            context = this,
            naPocetak = { kontroler.pauziraj() },
            naKraj = {
                val trebaOdgovor = upravljac?.let { it.cekaPotvrdu || it.cekaCenu } ?: false
                kontroler.nastavi(trebaOdgovor)
            },
            naOpis = { govorOpis = it }
        )

        popisSkladiste = PopisSkladiste(this)

        try {
            skladiste = SkladisteSqlite(this)
            upravljac = napraviUpravljac()
            voznje = upravljac?.voznje ?: emptyList()
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da otvorim bazu vožnji: ${e.message}"
        }

        offlineServis = SpeechController.offlineServisPostoji(this)

        setContent {
            MaterialTheme(colorScheme = TAMNA_SEMA) {
                Surface(modifier = Modifier.fillMaxSize(), color = CRNA, contentColor = ZLATNA) {
                    BackHandler(enabled = ekran != EkranTip.GLAVNI) { nazad() }
                    if (ekran == EkranTip.ISTORIJA) {
                        IstorijaEkran(
                            dani = istorijaDani,
                            izabraniDan = istorijaDan,
                            voznje = istorijaVoznje,
                            naNazad = { nazad() },
                            naDan = { otvoriDan(it) },
                            naSacuvaj = { stara, unos -> sacuvajIzmenu(stara, unos) },
                            naObrisi = { obrisiIzIstorije(it) },
                            naIzvoz = { izvezi(it) }
                        )
                    } else if (ekran == EkranTip.CENE) {
                        CeneEkran(
                            cene = ceneSela,
                            naNazad = { nazad() },
                            naSacuvaj = { kljuc, iznos -> sacuvajCenuSela(kljuc, iznos) },
                            naObrisi = { obrisiCenuSela(it) }
                        )
                    } else {
                        Ekran(
                            stanje = stanje,
                            poslednje = poslednje,
                            poslednjaGreska = poslednjaGreska,
                            imaDozvolu = imaDozvolu,
                            offlineServis = offlineServis,
                            voznje = voznje,
                            govorOpis = govorOpis,
                            cekaCenu = cekaCenu,
                            stalnoSlusanje = stalnoSlusanje,
                            naDozvolu = { traziIliOtvoriPostavke() },
                            naVoznju = {
                                komandaRezim = false
                                kontroler.slusajSada()
                            },
                            naCenu = { pritisnutoDugmeCena() },
                            naNavigaciju = { navigacijaDoPoslednje() },
                            naRucno = { otvoriRucniUnos() },
                            naKomande = { otvoriKomande() },
                            naGlas = { otvoriGlas() },
                            naZavrsiDan = { otvoriZavrsiDan() },
                            naPopis = { otvoriPopis() },
                            naIstoriju = { otvoriIstoriju() },
                            naCeneSela = { otvoriCene() },
                            naStalno = { promeniStalno(it) }
                        )
                        if (rucniUnos) {
                            RucniUnosDijalog(
                                naUpisi = { adresa, cena -> upisiRucno(adresa, cena) },
                                naZatvori = { zatvoriRucniUnos() }
                            )
                        }
                        if (zavrsiDanProzor) {
                            ZavrsiDanDijalog(
                                brojVoznji = voznje.size,
                                ukupno = voznje.sumOf { it.cena ?: 0 },
                                bezCene = voznje.count { it.cena == null },
                                naZavrsi = { potvrdiZavrsiDan() },
                                naZatvori = { zatvoriZavrsiDan() }
                            )
                        }
                        if (komandeProzor) {
                            KomandeDijalog(
                                slusa = stanje == Stanje.SLUSA,
                                poslednjeCuo = poslednje?.tekst ?: "",
                                naSlusaj = { slusajKomandu() },
                                naZatvori = { zatvoriKomande() }
                            )
                        }
                        if (glasProzor) {
                            GlasDijalog(
                                glasovi = glasLista,
                                izabran = govor.izabranGlas(),
                                brzina = govor.brzina(),
                                naIzaberi = { govor.izaberiGlas(it) },
                                naBrzinu = { govor.postaviBrzinu(it) },
                                naProbaj = { govor.probaj() },
                                naPodrazumevano = { govor.vratiPodrazumevaniGlas() },
                                naZatvori = { zatvoriGlas() }
                            )
                        }
                        if (popisProzor) {
                            PopisDijalog(
                                podaci = popisPodaci,
                                pazar = popisPazar,
                                naSacuvaj = { sacuvajPopis(it) },
                                naStampaj = { stampajPopis(it) },
                                naZatvori = { zatvoriPopis() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        imaDozvolu = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (imaDozvolu) {
            if (ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor && !popisProzor && !glasProzor) {
                kontroler.pocni()
            }
        } else {
            stanje = Stanje.BEZ_DOZVOLE
            if (!dozvolaVecTrazena) {
                dozvolaVecTrazena = true
                trazenjeDozvole.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        kontroler.zaustavi()
    }

    override fun onDestroy() {
        glavna.removeCallbacksAndMessages(null)
        kontroler.zaustavi()
        govor.ugasi()
        super.onDestroy()
    }

    private fun napraviUpravljac(): UpravljacVoznji? {
        val s = skladiste ?: return null
        return UpravljacVoznji(
            govor = govor,
            skladiste = s,
            sat = { System.currentTimeMillis() },
            naPromena = {
                upravljac?.let {
                    voznje = it.voznje
                    cekaCenu = it.cekaCenu
                }
            },
            otvoriNavigaciju = { adresa -> otvoriNavigaciju(adresa) }
        )
    }

    private fun obradi(rezultat: Prepoznato) {
        // Posle dugmeta KOMANDE nepoznat tekst nije adresa, pa se ne tretira kao iz dugmeta VOŽNJA.
        val konacan = if (komandaRezim) {
            komandaRezim = false
            rezultat.copy(izDugmeta = false)
        } else {
            rezultat
        }
        poslednje = konacan
        try {
            upravljac?.naRezultat(konacan)
        } catch (e: Exception) {
            poslednjaGreska = "Greška u obradi: ${e.message}"
        }
    }

    /** Dugme CENA: sledeći izgovoreni iznos je cena najstarije vožnje bez cene. */
    private fun pritisnutoDugmeCena() {
        val u = upravljac ?: return
        komandaRezim = false
        try {
            u.pocniCenu()
        } catch (e: Exception) {
            poslednjaGreska = "Greška: ${e.message}"
        }
        cekaCenu = u.cekaCenu
        glavna.removeCallbacksAndMessages(null)
        glavna.postDelayed(
            { cekaCenu = upravljac?.cekaCenu ?: false },
            UpravljacVoznji.TRAJANJE_CENE_MS + 1000L
        )
        kontroler.slusajSada()
    }

    private fun promeniStalno(vrednost: Boolean) {
        stalnoSlusanje = vrednost
        postavke.edit().putBoolean(KLJUC_STALNO, vrednost).apply()
        kontroler.postaviStalno(vrednost)
    }

    // ---- glasovne komande ----

    private fun otvoriKomande() {
        cekaCenu = false
        komandeProzor = true
    }

    private fun zatvoriKomande() {
        komandeProzor = false
        komandaRezim = false
    }

    /** Dugme SLUŠAJ KOMANDU: sluša jednu rečenicu kao komandu (ne kao adresu). */
    private fun slusajKomandu() {
        if (!imaDozvolu) {
            traziIliOtvoriPostavke()
            return
        }
        komandaRezim = true
        kontroler.slusajSada()
    }

    // ---- popis smene ----

    /**
     * Dugme POPIS: otvara prozor popisa za trenutnu smenu. Ako smena ne postoji,
     * počinje nova, da se početna kilometraža može upisati pre prve vožnje.
     */
    /** Otvara Google Maps sa navigacijom do adrese. Bez Mapsa otvara isti cilj u pregledaču. */
    private fun otvoriNavigaciju(adresa: String) {
        val bezSela = adresa.trim().replace(Regex("^selo\\s+", RegexOption.IGNORE_CASE), "")
        // Bez grada u upitu: Maps traži adresu najbliže mestu gde se telefon trenutno nalazi.
        val cilj = Uri.encode(bezSela)
        try {
            val navigacija = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$cilj&mode=d"))
                .setPackage("com.google.android.apps.maps")
            startActivity(navigacija)
        } catch (e: Exception) {
            try {
                val link = "https://www.google.com/maps/dir/?api=1&destination=$cilj&travelmode=driving"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
            } catch (e2: Exception) {
                govor.reci("Mape nisu dostupne.")
            }
        }
    }

    /** Dugme NAVIGACIJA: odmah otvara navigaciju do poslednje vožnje u nizu. */
    private fun navigacijaDoPoslednje() {
        val poslednja = voznje.maxByOrNull { it.broj }
        if (poslednja == null) {
            govor.reci("Nema vožnji.")
            return
        }
        govor.reci("Navigacija do ${poslednja.adresa}")
        otvoriNavigaciju(poslednja.adresa)
    }

    private fun otvoriGlas() {
        cekaCenu = false
        kontroler.zaustavi()
        glasLista = govor.dostupniGlasovi()
        glasProzor = true
    }

    private fun zatvoriGlas() {
        glasProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor &&
            !popisProzor
        ) {
            kontroler.pocni()
        }
    }

    private fun otvoriPopis() {
        val u = upravljac
        val ps = popisSkladiste
        if (u == null || ps == null) {
            poslednjaGreska = "Baza nije otvorena."
            return
        }
        var oznaka: String? = u.oznakaSmene
        var pazar = 0
        try {
            if (oznaka != null) {
                // Smena je u toku (ma koliko dugo traje): popis ide u nju.
                pazar = u.voznje.sumOf { it.cena ?: 0 }
            } else {
                // Dan je već završen: popis ide u poslednju smenu ako je skorašnja.
                val poslednja = skladiste?.smene()?.firstOrNull()
                if (poslednja != null) {
                    val voznjeSmene = skladiste?.ucitaj(poslednja.oznaka) ?: emptyList()
                    val poslednjiUnos = voznjeSmene.maxOfOrNull { it.vremeUnosa } ?: 0L
                    if (System.currentTimeMillis() - poslednjiUnos <= SKORASNJA_SMENA_MS) {
                        oznaka = poslednja.oznaka
                        pazar = voznjeSmene.sumOf { it.cena ?: 0 }
                    }
                }
                if (oznaka == null) {
                    oznaka = u.obezbediSmenu()
                    pazar = 0
                }
            }
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da otvorim popis: ${e.message}"
            return
        }
        val izabrana = oznaka ?: return
        kontroler.zaustavi()
        cekaCenu = false
        popisOznaka = izabrana
        popisPazar = pazar
        popisPodaci = ps.ucitaj(izabrana)
        popisProzor = true
    }

    private fun zatvoriPopis() {
        popisProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor && !glasProzor) {
            kontroler.pocni()
        }
    }

    /** Vraća poruku o grešci ili null ako je popis sačuvan. */
    private fun sacuvajPopis(podaci: PopisPodaci): String? {
        val ps = popisSkladiste ?: return "Baza nije otvorena."
        val oznaka = popisOznaka ?: return "Smena nije izabrana."
        return try {
            if (ps.sacuvaj(oznaka, podaci)) null else "Popis nije sačuvan. Proverite telefon."
        } catch (e: Exception) {
            "Popis nije sačuvan. Proverite telefon."
        }
    }

    /** Čuva popis i otvara štampu obrasca. Vraća poruku o grešci ili null. */
    private fun stampajPopis(podaci: PopisPodaci): String? {
        val poruka = sacuvajPopis(podaci)
        if (poruka != null) return poruka
        val oznaka = popisOznaka ?: return "Smena nije izabrana."
        val datum = datumOznake(oznaka) ?: return "Ne mogu da pročitam datum smene."
        val obracun = PopisPravilo.izracunaj(popisPazar, podaci)
        return try {
            PopisPdf.stampaj(this, "Popis_" + datum.toString(), datum, podaci, obracun)
            null
        } catch (e: Exception) {
            "Ne mogu da otvorim štampu: ${e.message}"
        }
    }

    // ---- završetak dana (prozor sa presekom) ----

    /** Dugme ZAVRŠI DAN: otvara prozor sa presekom, dan se zatvara tek posle DA, ZAVRŠI. */
    private fun otvoriZavrsiDan() {
        kontroler.zaustavi()
        cekaCenu = false
        zavrsiDanProzor = true
    }

    private fun zatvoriZavrsiDan() {
        zavrsiDanProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !popisProzor && !glasProzor) {
            kontroler.pocni()
        }
    }

    private fun potvrdiZavrsiDan() {
        zavrsiDanProzor = false
        val u = upravljac
        if (u != null) {
            try {
                u.zavrsiDanDugmetom()
            } catch (e: Exception) {
                poslednjaGreska = "Greška: ${e.message}"
            }
            cekaCenu = u.cekaCenu
        }
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !popisProzor && !glasProzor) {
            kontroler.pocni()
        }
    }

    // ---- ručni unos ----

    private fun otvoriRucniUnos() {
        kontroler.zaustavi()
        cekaCenu = false
        rucniUnos = true
    }

    private fun zatvoriRucniUnos() {
        rucniUnos = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    /** Vraća poruku o grešci ili null ako je vožnja upisana. */
    private fun upisiRucno(adresa: String, cena: String): String? {
        val u = upravljac ?: return "Baza nije otvorena."
        return try {
            u.upisiRucno(adresa, cena)
        } catch (e: Exception) {
            "Greška: ${e.message}"
        }
    }

    // ---- cene sela ----

    private fun otvoriCene() {
        kontroler.zaustavi()
        cekaCenu = false
        ucitajCene()
        ekran = EkranTip.CENE
    }

    private fun ucitajCene() {
        ceneSela = try {
            skladiste?.stalneCene() ?: emptyMap()
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da učitam cene sela: ${e.message}"
            emptyMap()
        }
    }

    private fun zatvoriCene() {
        ekran = EkranTip.GLAVNI
        cekaCenu = false
        if (imaDozvolu) kontroler.pocni()
    }

    /** Vraća poruku o grešci ili null ako je cena sačuvana. */
    private fun sacuvajCenuSela(kljuc: String, iznos: Int): String? {
        val s = skladiste ?: return "Baza nije otvorena."
        return try {
            s.zapamtiCenu(kljuc, iznos)
            ucitajCene()
            if (ceneSela[kljuc] == iznos) null else "Izmena nije sačuvana. Proverite telefon."
        } catch (e: Exception) {
            "Izmena nije sačuvana. Proverite telefon."
        }
    }

    private fun obrisiCenuSela(kljuc: String) {
        val obrisano = try {
            skladiste?.obrisiCenu(kljuc) == true
        } catch (e: Exception) {
            false
        }
        if (!obrisano) {
            poslednjaGreska = "Cena nije obrisana. Proverite telefon."
        }
        ucitajCene()
    }

    // ---- istorija ----

    private fun otvoriIstoriju() {
        kontroler.zaustavi()
        cekaCenu = false
        istorijaDan = null
        ucitajDane()
        ekran = EkranTip.ISTORIJA
    }

    private fun ucitajDane() {
        istorijaDani = try {
            skladiste?.smene() ?: emptyList()
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da učitam istoriju: ${e.message}"
            emptyList()
        }
    }

    private fun otvoriDan(oznaka: String) {
        istorijaVoznje = try {
            skladiste?.ucitaj(oznaka) ?: emptyList()
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da učitam dan: ${e.message}"
            emptyList()
        }
        istorijaDan = oznaka
    }

    private fun zatvoriIstoriju() {
        ekran = EkranTip.GLAVNI
        istorijaDan = null
        try {
            upravljac = napraviUpravljac()
            voznje = upravljac?.voznje ?: emptyList()
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da obnovim vožnje: ${e.message}"
        }
        cekaCenu = false
        if (imaDozvolu) kontroler.pocni()
    }

    private fun nazad() {
        if (ekran == EkranTip.CENE) {
            zatvoriCene()
        } else if (istorijaDan != null) {
            istorijaDan = null
            ucitajDane()
        } else {
            zatvoriIstoriju()
        }
    }

    /** Vraća poruku o grešci ili null ako je izmena sačuvana. */
    private fun sacuvajIzmenu(stara: Voznja, unos: UnosIzmene): String? {
        val oznaka = istorijaDan ?: return "Dan nije izabran."
        return when (val rezultat = IzmenaVoznje.primeni(stara, unos, ZoneId.systemDefault())) {
            is IzmenaRezultat.Greska -> rezultat.poruka
            is IzmenaRezultat.Uspesno -> {
                val sacuvano = try {
                    skladiste?.azuriraj(oznaka, rezultat.voznja) == true
                } catch (e: Exception) {
                    false
                }
                if (sacuvano) {
                    otvoriDan(oznaka)
                    null
                } else {
                    "Izmena nije sačuvana. Proverite telefon."
                }
            }
        }
    }

    private fun obrisiIzIstorije(voznja: Voznja) {
        val oznaka = istorijaDan ?: return
        val obrisano = try {
            skladiste?.obrisi(oznaka, voznja.broj) == true
        } catch (e: Exception) {
            false
        }
        if (!obrisano) {
            poslednjaGreska = "Vožnja nije obrisana. Proverite telefon."
            return
        }
        otvoriDan(oznaka)
        if (istorijaVoznje.isEmpty()) {
            istorijaDan = null
            ucitajDane()
        }
    }

    // ---- PDF izveštaj ----

    private fun datumOznake(oznaka: String): LocalDate? {
        return try {
            LocalDateTime.parse(oznaka, FORMAT_OZNAKE).toLocalDate()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Pravi PDF izveštaj za dan, nedelju (ponedeljak do nedelje) ili mesec,
     * računato od dana koji je otvoren u istoriji, pa otvara prozor za štampu.
     */
    private fun izvezi(period: PeriodIzvoza) {
        val oznakaDana = istorijaDan ?: return
        val sidro = datumOznake(oznakaDana)
        if (sidro == null) {
            poslednjaGreska = "Ne mogu da pročitam datum dana."
            return
        }
        val s = skladiste
        if (s == null) {
            poslednjaGreska = "Baza nije otvorena."
            return
        }

        val raspon: Pair<LocalDate, LocalDate> = when (period) {
            PeriodIzvoza.DAN -> Pair(sidro, sidro)
            PeriodIzvoza.NEDELJA -> {
                val ponedeljak = sidro.minusDays((sidro.dayOfWeek.value - 1).toLong())
                Pair(ponedeljak, ponedeljak.plusDays(6))
            }
            PeriodIzvoza.MESEC -> {
                val prvi = sidro.withDayOfMonth(1)
                Pair(prvi, prvi.plusMonths(1).minusDays(1))
            }
        }
        val od = raspon.first
        val doDatuma = raspon.second

        val poDatumu = LinkedHashMap<LocalDate, MutableList<Voznja>>()
        for (dan in istorijaDani) {
            val datum = datumOznake(dan.oznaka) ?: continue
            if (datum.isBefore(od) || datum.isAfter(doDatuma)) continue
            val ucitane = try {
                s.ucitaj(dan.oznaka)
            } catch (e: Exception) {
                emptyList()
            }
            poDatumu.getOrPut(datum) { ArrayList() }.addAll(ucitane)
        }

        val dani = ArrayList<DanIzvoza>()
        for ((datum, lista) in poDatumu) {
            val poredjane = lista
                .sortedWith(compareBy<Voznja>({ it.vremeUnosa }, { it.broj }))
                .mapIndexed { i, v -> v.copy(broj = i + 1) }
            if (poredjane.isNotEmpty()) dani.add(DanIzvoza(datum, poredjane))
        }
        if (dani.isEmpty()) {
            poslednjaGreska = "Nema vožnji za izabrani period."
            return
        }

        val naslov = when (period) {
            PeriodIzvoza.DAN -> IzvozPdf.naslovDana(sidro)
            PeriodIzvoza.NEDELJA -> IzvozPdf.naslovNedelje(od, doDatuma)
            PeriodIzvoza.MESEC -> IzvozPdf.naslovMeseca(sidro)
        }
        val mesec = sidro.monthValue.toString().padStart(2, '0')
        val ime = when (period) {
            PeriodIzvoza.DAN -> "Izvestaj_voznji_" + sidro.toString()
            PeriodIzvoza.NEDELJA -> "Izvestaj_voznji_nedelja_" + od.toString()
            PeriodIzvoza.MESEC -> "Izvestaj_voznji_" + sidro.year + "-" + mesec
        }

        try {
            IzvozPdf.stampaj(this, ime, naslov, dani)
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da otvorim štampu: ${e.message}"
        }
    }

    private fun traziIliOtvoriPostavke() {
        if (trajnoOdbijeno) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
            )
        } else {
            trazenjeDozvole.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    companion object {
        private const val KLJUC_STALNO = "stalno_slusanje"

        /** Posle završenog dana, popis ide u poslednju smenu ako je njena poslednja vožnja mlađa od 24 sata. */
        private const val SKORASNJA_SMENA_MS = 24L * 60L * 60L * 1000L
    }
}

private val FORMAT_VREMENA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun vremeTekst(ms: Long): String {
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(FORMAT_VREMENA)
}

@Composable
private fun Ekran(
    stanje: Stanje,
    poslednje: Prepoznato?,
    poslednjaGreska: String,
    imaDozvolu: Boolean,
    offlineServis: Boolean,
    voznje: List<Voznja>,
    govorOpis: String,
    cekaCenu: Boolean,
    stalnoSlusanje: Boolean,
    naDozvolu: () -> Unit,
    naVoznju: () -> Unit,
    naCenu: () -> Unit,
    naNavigaciju: () -> Unit,
    naRucno: () -> Unit,
    naKomande: () -> Unit,
    naGlas: () -> Unit,
    naZavrsiDan: () -> Unit,
    naPopis: () -> Unit,
    naIstoriju: () -> Unit,
    naCeneSela: () -> Unit,
    naStalno: (Boolean) -> Unit
) {
    val bojaIndikatora = when (stanje) {
        Stanje.MIRUJE -> Color(0xFF757575)
        Stanje.SLUSA -> Color(0xFF43A047)
        Stanje.OBRADJUJE -> Color(0xFFFFA000)
        Stanje.GOVORI -> Color(0xFF42A5F5)
        Stanje.GRESKA, Stanje.BEZ_DOZVOLE, Stanje.NEDOSTUPNO -> Color(0xFFEF5350)
    }

    val tekstStanja = when (stanje) {
        Stanje.MIRUJE ->
            if (stalnoSlusanje) "" else stringResource(R.string.status_pritisni)
        Stanje.SLUSA -> stringResource(R.string.status_slusam)
        Stanje.OBRADJUJE -> stringResource(R.string.status_obradjujem)
        Stanje.GOVORI -> stringResource(R.string.status_govorim)
        Stanje.GRESKA -> stringResource(R.string.status_greska)
        Stanje.BEZ_DOZVOLE -> stringResource(R.string.status_bez_dozvole)
        Stanje.NEDOSTUPNO -> stringResource(R.string.status_nedostupno)
    }

    val ukupno = voznje.sumOf { it.cena ?: 0 }
    val bezCene = voznje.count { it.cena == null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CRNA)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.ekran_naslov),
            fontSize = 22.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.ekran_podnaslov),
            fontSize = 16.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(bojaIndikatora)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = tekstStanja,
            fontSize = 24.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )

        if (!imaDozvolu) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = naDozvolu,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA,
                    contentColor = CRNA
                )
            ) {
                Text(text = stringResource(R.string.dugme_dozvola), fontSize = 20.sp)
            }
        } else if (!stalnoSlusanje) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = naVoznju,
                modifier = Modifier
                    .fillMaxWidth(SIRINA_DUGMADI)
                    .height(64.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1B5E20),
                    contentColor = ZLATNA
                )
            ) {
                Text(text = stringResource(R.string.dugme_voznja), fontSize = 21.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naRucno,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1B5E20),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "UPIŠI RUČNO", fontSize = 19.sp)
        }

        if (imaDozvolu) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = naCenu,
                modifier = Modifier
                    .fillMaxWidth(SIRINA_DUGMADI)
                    .height(64.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cekaCenu) ZLATNA else Color(0xFF0D47A1),
                    contentColor = if (cekaCenu) CRNA else ZLATNA
                )
            ) {
                Text(
                    text = stringResource(
                        if (cekaCenu) R.string.dugme_cena_ceka else R.string.dugme_cena
                    ),
                    fontSize = 21.sp
                )
            }
        }

        if (voznje.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = naNavigaciju,
                modifier = Modifier
                    .fillMaxWidth(SIRINA_DUGMADI)
                    .height(64.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0D47A1),
                    contentColor = ZLATNA
                )
            ) {
                Text(text = "NAVIGACIJA", fontSize = 21.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naCeneSela,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4E4000),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "CENE SELA", fontSize = 17.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naPopis,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4E4000),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "POPIS", fontSize = 17.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naIstoriju,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4E4000),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "ISTORIJA", fontSize = 17.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naKomande,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF0D47A1),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "KOMANDE", fontSize = 19.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = naGlas,
            modifier = Modifier
                .fillMaxWidth(SIRINA_DUGMADI)
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4E4000),
                contentColor = ZLATNA
            )
        ) {
            Text(text = "GLAS GOVORA", fontSize = 17.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.label_stalno),
                fontSize = 16.sp,
                color = ZLATNA
            )
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = stalnoSlusanje,
                onCheckedChange = naStalno,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CRNA,
                    checkedTrackColor = ZLATNA,
                    uncheckedThumbColor = ZLATNA,
                    uncheckedTrackColor = Color(0xFF333333)
                )
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.label_voznje) + " " + voznje.size +
                "     " + stringResource(R.string.label_ukupno) + " " + ukupno + " RSD",
            fontSize = 20.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )
        if (bezCene > 0) {
            Text(
                text = "Bez cene: $bezCene",
                fontSize = 16.sp,
                color = ZLATNA,
                textAlign = TextAlign.Center
            )
        }

        if (voznje.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = naZavrsiDan,
                modifier = Modifier
                    .fillMaxWidth(SIRINA_DUGMADI)
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFB71C1C),
                    contentColor = ZLATNA
                )
            ) {
                Text(text = "ZAVRŠI DAN", fontSize = 19.sp)
            }
        }

        if (voznje.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.label_nema_voznji),
                fontSize = 18.sp,
                color = ZLATNA
            )
        } else {
            for (v in voznje) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${v.broj}. ${v.adresa}",
                    fontSize = 26.sp,
                    color = ZLATNA,
                    textAlign = TextAlign.Center
                )
                val pocetak = vremeTekst(v.vremeUnosa)
                val kraj = v.vremeZavrsetka?.let { vremeTekst(it) } ?: "..."
                val cena = v.cena?.let { "$it RSD" } ?: "cena: čeka"
                Text(
                    text = "$pocetak – $kraj  ·  $cena",
                    fontSize = 18.sp,
                    color = ZLATNA,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = stringResource(R.string.label_poslednje), fontSize = 16.sp, color = ZLATNA)
        Text(
            text = poslednje?.tekst ?: stringResource(R.string.label_nista),
            fontSize = 22.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )

        val pouzdanost = poslednje?.pouzdanost
        if (pouzdanost != null) {
            Text(
                text = "Pouzdanost: ${(pouzdanost * 100).toInt()}%",
                fontSize = 16.sp,
                color = ZLATNA
            )
        }

        if (poslednjaGreska.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.label_greska), fontSize = 14.sp, color = ZLATNA)
            Text(
                text = poslednjaGreska,
                fontSize = 16.sp,
                color = ZLATNA,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.label_offline_servis) + " " +
                stringResource(
                    if (offlineServis) R.string.offline_postoji else R.string.offline_ne_postoji
                ),
            fontSize = 14.sp,
            color = ZLATNA,
            textAlign = TextAlign.Center
        )
        if (govorOpis.isNotEmpty()) {
            Text(
                text = stringResource(R.string.label_govor) + " " + govorOpis,
                fontSize = 14.sp,
                color = ZLATNA,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Širina VOŽNJA, CENA i ISTORIJA dugmadi: 67% širine ekrana (33% manje nego ranije). */
private const val SIRINA_DUGMADI = 0.67f
