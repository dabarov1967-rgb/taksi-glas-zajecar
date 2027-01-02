package rs.taksiglas.zajecar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
private val ZELENA_START = Color(0xFF4CAF50)
private val CRNA = Color(0xFF000000)

private val TAMNA_SEMA = darkColorScheme(
    primary = ZLATNA,
    onPrimary = CRNA,
    background = CRNA,
    onBackground = ZLATNA,
    surface = CRNA,
    onSurface = ZLATNA
)

/** Boje novog izgleda početnog ekrana. */
private val EK_POVRSINA = Color(0xFF151518)
private val EK_OKVIR = Color(0xFF2B2B30)
private val EK_TEKST = Color(0xFFF3EFE4)
private val EK_BLEDO = Color(0xFFA19E94)
private val EK_PLAVA = Color(0xFF5AA2FF)
private val EK_PLAVA_POZ = Color(0xFF0E1B33)
private val EK_CRVENA = Color(0xFFB71C1C)
private val EK_ZLATNA_POZ = Color(0xFF1B1807)
private val CEKANJE_ZELENA_POZ = Color(0xFF0F1F12)
private val CEKANJE_CRVENA = Color(0xFFFF4D4D)
private val CEKANJE_CRVENA_POZ = Color(0xFF2A0A0A)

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
    private var aktivnaSmena by mutableStateOf<Int?>(null)
    private var smenaPin by mutableStateOf<Int?>(null)
    private var govorOpis by mutableStateOf("")
    private var cekaCenu by mutableStateOf(false)
    private var stalnoSlusanje by mutableStateOf(false)
    private var moguPonistiti by mutableStateOf(false)

    private var ekran by mutableStateOf(EkranTip.GLAVNI)
    private var istorijaDani by mutableStateOf<List<SmenaPregled>>(emptyList())
    private var istorijaDan by mutableStateOf<String?>(null)
    private var otkljucaniDani by mutableStateOf<Set<String>>(emptySet())
    private var istorijaVoznje by mutableStateOf<List<Voznja>>(emptyList())
    private var ceneSela by mutableStateOf<Map<String, Int>>(emptyMap())
    private var rucniUnos by mutableStateOf(false)
    private var cenaVoznjaBroj by mutableStateOf<Int?>(null)
    private var ispravkaCeneBroj by mutableStateOf<Int?>(null)
    private var ispravkaCeneOdobrena by mutableStateOf(false)
    private var pinPonisti by mutableStateOf(false)
    private var obrisiVoznjaBroj by mutableStateOf<Int?>(null)
    private var zavrsiDanProzor by mutableStateOf(false)
    private var vratiOpis by mutableStateOf<String?>(null)
    private var popisProzor by mutableStateOf(false)
    private var glasProzor by mutableStateOf(false)
    private var uputstvoProzor by mutableStateOf(false)
    private var podesavanjeProzor by mutableStateOf(false)
    private var izgledProzor by mutableStateOf(false)
    private var izgled by mutableStateOf(IzgledEkrana.SWEET)
    private var glasLista by mutableStateOf<List<GlasOpis>>(emptyList())
    private var komandeProzor by mutableStateOf(false)
    private var komandaRezim = false

    /** Posle same reči „Piši“ (u stalnom slušanju) sledeća rečenica je komanda ili adresa. */
    private var cekaKomanduPosleBudjenja = false
    private var budjenjeIstice = 0L
    private var popisPodaci by mutableStateOf(PopisPodaci())
    private var popisOznaka: String? = null
    private var popisSmena by mutableStateOf<Int?>(null)
    private var popisKm by mutableStateOf(0.0)
    private var istorijaKm by mutableStateOf<Map<String, Double>>(emptyMap())
    private var popisPazar by mutableStateOf(0)
    private var popisNeplaceno by mutableStateOf(0)
    private var popisVoznje by mutableStateOf<List<Voznja>>(emptyList())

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
            if (ekran == EkranTip.GLAVNI && !rucniUnos && cenaVoznjaBroj == null && ispravkaCeneBroj == null && obrisiVoznjaBroj == null && !pinPonisti && !zavrsiDanProzor && !popisProzor && !glasProzor && !uputstvoProzor && !podesavanjeProzor && !izgledProzor) {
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
        Dug.ucitaj(applicationContext)
        Dalja.ucitaj(applicationContext)

        kontroler = SpeechController(
            context = this,
            naStanje = { stanje = it },
            naRezultat = { rezultat -> obradi(rezultat) },
            naGresku = { poslednjaGreska = it }
        )

        stalnoSlusanje = postavke.getBoolean(KLJUC_STALNO, false)
        izgled = IzgledPostavka.ucitaj(postavke)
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
            aktivnaSmena = upravljac?.aktivnaSmena()
            uskladiMerenjeSmene()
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
                            kmPoDanu = istorijaKm,
                            izabraniDan = istorijaDan,
                            voznje = istorijaVoznje,
                            naNazad = { nazad() },
                            naDan = { otvoriDan(it) },
                            naSacuvaj = { stara, unos -> sacuvajIzmenu(stara, unos) },
                            naObrisi = { obrisiIzIstorije(it) },
                            naIzvoz = { period, naImejl -> izvezi(period, naImejl) },
                            stanjeDana = { stanjeKatanca(it) },
                            naOtkljucaj = { otkljucaniDani = otkljucaniDani + it },
                            naZakljucaj = { otkljucaniDani = otkljucaniDani - it },
                            naPromeniDatum = { promeniDatumSmene(it) }
                        )
                    } else if (ekran == EkranTip.CENE) {
                        CeneEkran(
                            cene = ceneSela,
                            naNazad = { nazad() },
                            naSacuvaj = { kljuc, iznos -> sacuvajCenuSela(kljuc, iznos) },
                            naObrisi = { obrisiCenuSela(it) },
                            naDodaj = { dodajSeloUVoznje(it) }
                        )
                    } else {
                        Ekran(
                            stanje = stanje,
                            poslednje = poslednje,
                            poslednjaGreska = poslednjaGreska,
                            imaDozvolu = imaDozvolu,
                            offlineServis = offlineServis,
                            voznje = voznje,
                            aktivnaSmena = aktivnaSmena,
                            naSmenu = { pritisnutaSmena(it) },
                            izgled = izgled,
                            govorOpis = govorOpis,
                            cekaCenu = cekaCenu,
                            stalnoSlusanje = stalnoSlusanje,
                            moguPonistiti = moguPonistiti,
                            naDozvolu = { traziIliOtvoriPostavke() },
                            naVoznju = {
                                Merac.voznjaOdmah()
                                komandaRezim = false
                                kontroler.slusajSada()
                            },
                            naPoPutnika = {
                                Merac.poPutnikaSledeca()
                                komandaRezim = false
                                kontroler.slusajSada()
                            },
                            naCenu = { pritisnutoDugmeCena() },
                            naCekanje = { pritisnutoCekanje() },
                            naNavigaciju = { navigacijaDoPoslednje() },
                            naPonisti = { otvoriPinPonisti() },
                            naRucno = { otvoriRucniUnos() },
                            naZavrsiDan = { otvoriZavrsiDan() },
                            naPodesavanje = { otvoriPodesavanje() },
                            naPopis = { otvoriPopis() },
                            naIstoriju = { otvoriIstoriju() },
                            naCeneSela = { otvoriCene() },
                            naUsao = { Merac.putnikUsao(this)?.let { poruka -> poslednjaGreska = poruka } },
                            naKraj = { Merac.zavrsi(this) },
                            naCenuVoznje = { otvoriCenuVoznje(it) },
                            naObrisiVoznju = { otvoriBrisanje(it) },
                            naIspraviCenu = { otvoriIspravkuCene(it) }
                        )
                        PitanjePutnika()
                        if (rucniUnos) {
                            RucniUnosDijalog(
                                naUpisi = { adresa, cena, dispecar, merenje ->
                                    Merac.rucnaSledeca(dispecar, merenje)
                                    val poruka = upisiRucno(adresa, cena)
                                    if (poruka != null) Merac.otkaziRucnu()
                                    poruka
                                },
                                naZatvori = { zatvoriRucniUnos() }
                            )
                        }
                        cenaVoznjaBroj?.let { brojVoznje ->
                            val izabrana = voznje.firstOrNull { it.broj == brojVoznje }
                            if (izabrana != null) {
                                CenaVoznjeDijalog(
                                    broj = brojVoznje,
                                    adresa = izabrana.adresa,
                                    naUpisi = { cena -> upisiCenuVoznje(brojVoznje, cena) },
                                    naZatvori = { zatvoriCenuVoznje() }
                                )
                            }
                        }
                        ispravkaCeneBroj?.let { brojVoznje ->
                            if (!ispravkaCeneOdobrena) {
                                PinDijalog(
                                    nazivDana = "Ispravka cene ",
                                    naPotvrdi = { ispravkaCeneOdobrena = true },
                                    naZatvori = { zatvoriIspravkuCene() }
                                )
                            } else {
                                val izabrana = voznje.firstOrNull { it.broj == brojVoznje }
                                if (izabrana != null) {
                                    CenaVoznjeDijalog(
                                        broj = brojVoznje,
                                        adresa = izabrana.adresa,
                                        naUpisi = { cena -> ispraviCenuVoznje(brojVoznje, cena) },
                                        naZatvori = { zatvoriIspravkuCene() }
                                    )
                                }
                            }
                        }
                        obrisiVoznjaBroj?.let { brojVoznje ->
                            val zaBrisanje = voznje.firstOrNull { it.broj == brojVoznje }
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { zatvoriBrisanje() },
                                title = { Text("Obrisati vožnju $brojVoznje?") },
                                text = { Text(zaBrisanje?.adresa.orEmpty(), fontSize = 20.sp) },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { potvrdiBrisanje() }) {
                                        Text("DA, OBRIŠI", fontSize = 18.sp, color = Color(0xFFFF4D4D))
                                    }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { zatvoriBrisanje() }) {
                                        Text("NE", fontSize = 18.sp)
                                    }
                                }
                            )
                        }
                        GlasDodatne.Prozori()
                        if (pinPonisti) {
                            PinPonistiDijalog(
                                naPotvrdi = { potvrdiPonisti() },
                                naZatvori = { zatvoriPinPonisti() }
                            )
                        }
                        smenaPin?.let { slot ->
                            PinDijalog(
                                nazivDana = "Ulazak u smenu $slot",
                                naPotvrdi = { potvrdiSmenu(slot) },
                                naZatvori = { zatvoriSmenuPin() }
                            )
                        }
                        vratiOpis?.let { opis ->
                            VratiSmenuDijalog(
                                opis = opis,
                                naPotvrdi = { potvrdiVracanje() },
                                naZatvori = { zatvoriVracanje() }
                            )
                        }
                        if (zavrsiDanProzor) {
                            ZavrsiDanDijalog(
                                brojVoznji = voznje.size,
                                ukupno = voznje.sumOf { Dug.iznos(it) },
                                bezCene = voznje.count { it.cena == null },
                                neplaceno = voznje.count { Dug.jeNeplaceno(it) },
                                neplacenoIznos = voznje.sumOf { Dug.dug(it) },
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
                        if (podesavanjeProzor) {
                            PodesavanjeDijalog(
                                stalnoSlusanje = stalnoSlusanje,
                                naStalno = { promeniStalno(it) },
                                naGlas = {
                                    podesavanjeProzor = false
                                    otvoriGlas()
                                },
                                naKomande = {
                                    podesavanjeProzor = false
                                    if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
                                    otvoriKomande()
                                },
                                naIzgled = {
                                    podesavanjeProzor = false
                                    otvoriIzgled()
                                },
                                naVratiSmenu = {
                                    podesavanjeProzor = false
                                    otvoriVracanje()
                                },
                                naUputstvo = {
                                    podesavanjeProzor = false
                                    otvoriUputstvo()
                                },
                                naZatvori = { zatvoriPodesavanje() }
                            )
                        }
                        if (izgledProzor) {
                            IzgledDijalog(
                                izabran = izgled,
                                naIzaberi = {
                                    izgled = it
                                    IzgledPostavka.sacuvaj(postavke, it)
                                },
                                naZatvori = { zatvoriIzgled() }
                            )
                        }
                        if (uputstvoProzor) {
                            UputstvoDijalog(naZatvori = { zatvoriUputstvo() })
                        }
                        if (glasProzor) {
                            GlasDijalog(
                                glasovi = glasLista,
                                izabran = govor.izabranGlas(),
                                brzina = govor.brzina(),
                                jacina = govor.jacina(),
                                naIzaberi = { govor.izaberiGlas(it) },
                                naBrzinu = { govor.postaviBrzinu(it) },
                                naJacinu = { govor.postaviJacinu(it) },
                                naProbaj = { govor.probaj() },
                                naPodrazumevano = { govor.vratiPodrazumevaniGlas() },
                                naZatvori = { zatvoriGlas() }
                            )
                        }
                        if (ekran == EkranTip.GLAVNI) PodsetnikUpozorenje()
                        if (popisProzor) {
                            PopisDijalog(
                                podaci = popisPodaci,
                                pazar = popisPazar,
                                neplaceno = popisNeplaceno,
                                smena = popisSmena,
                                kmVoznje = popisKm,
                                voznje = popisVoznje,
                                naSacuvaj = { sacuvajPopis(it) },
                                naStampaj = { stampajPopis(it) },
                                naPosalji = { stampajPopis(it, true) },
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
            if (ekran == EkranTip.GLAVNI && !rucniUnos && cenaVoznjaBroj == null && ispravkaCeneBroj == null && obrisiVoznjaBroj == null && !pinPonisti && !zavrsiDanProzor && !popisProzor && !glasProzor && !uputstvoProzor && !podesavanjeProzor && !izgledProzor) {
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
        AutoKopija.zatrazi(applicationContext, odmah = true)
    }

    override fun onDestroy() {
        glavna.removeCallbacksAndMessages(null)
        kontroler.zaustavi()
        govor.ugasi()
        super.onDestroy()
    }

    /**
     * Merenje cele smene: teče dok je smena otvorena (i posle ponovnog pokretanja aplikacije),
     * a staje kad se dan završi. Svaka smena ima svoje kilometre.
     */
    private fun uskladiMerenjeSmene() {
        val oznaka = upravljac?.oznakaSmene
        if (oznaka == null) {
            if (Merac.smenaAktivna) Merac.zavrsiSmenu(applicationContext)
        } else {
            Merac.pocniSmenu(applicationContext, oznaka)?.let { poslednjaGreska = it }
        }
    }

    /** Kad vožnja dobije prvu cenu, gase se njeno čekanje i vođenje. */
    private fun posleCene(pre: List<Voznja>, sada: List<Voznja>) {
        for (nova in sada) {
            val stara = pre.firstOrNull { it.vremeUnosa == nova.vremeUnosa } ?: continue
            if (stara.adresa != nova.adresa) {
                IzborUlice.zapamti(applicationContext, stara.adresa, nova.adresa, UliceZajecar.SVE)
            }
            if (stara.cena != null || nova.cena == null) continue
            ugasiVodjenje(nova.adresa)
            if (!CekanjeSat.radi(this) || CekanjeSat.voznja(this) != nova.vremeUnosa) continue
            // Tek kad se upis cene završi, da se najpre izgovori cena pa čekanje.
            android.os.Handler(android.os.Looper.getMainLooper()).post { zavrsiCekanjeUzCenu() }
        }
    }

    private fun zavrsiCekanjeUzCenu() {
        val u = upravljac ?: return
        if (!CekanjeSat.radi(this)) return
        val voznja = u.voznjaPoUnosu(CekanjeSat.voznja(this)) ?: return
        val minuti = CekanjeSat.minuti(CekanjeSat.pocetak(this), System.currentTimeMillis())
        if (minuti < 1) {
            CekanjeSat.ugasi(this)
            return
        }
        val iznos = CekanjeSat.iznos(minuti, CekanjeSat.cenaSata(this))
        val greska = u.upisiCekanje(voznja.broj, minuti, iznos)
        if (greska == null) CekanjeSat.ugasi(this) else poslednjaGreska = greska
    }

    private fun napraviUpravljac(): UpravljacVoznji? {
        val s = skladiste ?: return null
        return UpravljacVoznji(
            govor = govor,
            skladiste = s,
            sat = { System.currentTimeMillis() },
            ulice = UliceZajecar.SVE.also { IzborUlice.ucitaj(applicationContext) },
            naPlaceno = { v, placeno ->
                if (placeno) Dug.oznaciPlaceno(applicationContext, v)
                else Dug.postavi(applicationContext, v, true)
            },
            naPromena = {
                upravljac?.let {
                    posleCene(voznje, it.voznje)
                    voznje = it.voznje
                    aktivnaSmena = it.aktivnaSmena()
                    cekaCenu = it.cekaCenu
                    moguPonistiti = it.mozePonistiti
                    Merac.uskladi(applicationContext, it.voznje)?.let { p -> poslednjaGreska = p }
                    uskladiMerenjeSmene()
                }
                AutoKopija.zatrazi(applicationContext)
            },
            otvoriNavigaciju = { adresa -> otvoriNavigaciju(adresa) },
            naNovaVoznja = { nova ->
                if (CekanjeSat.jeCekanje(nova.adresa)) Merac.preskoci(nova.vremeUnosa)
                Dug.postavi(applicationContext, nova, true)
            }
        )
    }

    private fun obradi(rezultat: Prepoznato) {
        // Posle dugmeta KOMANDE nepoznat tekst nije adresa, pa se ne tretira kao iz dugmeta VOŽNJA.
        val izKomandnogDugmeta = komandaRezim
        var konacan = if (komandaRezim) {
            komandaRezim = false
            rezultat.copy(izDugmeta = false)
        } else {
            rezultat
        }
        poslednje = konacan

        // Stalno slušanje: aplikacija reaguje samo posle reči „Piši“.
        if (stalnoSlusanje && !izKomandnogDugmeta) {
            val u = upravljac
            val cekaOdgovor = u != null && (u.cekaPotvrdu || u.cekaCenu)
            if (cekaOdgovor) {
                // Odgovor na pitanje (da/ne, nova adresa) ili cena posle dugmeta CENA: bez reči „Piši“.
                cekaKomanduPosleBudjenja = false
            } else {
                val sada = System.currentTimeMillis()
                val ostatak = ReciBudjenja.skini(konacan.tekst)
                if (ostatak != null) {
                    // „Piši, nova adresa ...“: komanda u istoj rečenici, reč „Piši“ se ne upisuje.
                    cekaKomanduPosleBudjenja = false
                    konacan = konacan.copy(
                        tekst = ostatak,
                        alternative = konacan.alternative.mapNotNull { ReciBudjenja.skini(it) }
                    )
                } else if (jeSamoBudjenje(konacan.tekst)) {
                    // Samo „Piši“: otvara slušanje, a sledeća rečenica je komanda ili adresa.
                    cekaKomanduPosleBudjenja = true
                    budjenjeIstice = sada + TRAJANJE_BUDJENJA_MS
                    kratakZvuk()
                    return
                } else if (cekaKomanduPosleBudjenja && sada <= budjenjeIstice) {
                    // Rečenica posle „Piši“: tretira se kao da je pritisnuto dugme VOŽNJA.
                    cekaKomanduPosleBudjenja = false
                    konacan = konacan.copy(izDugmeta = true)
                } else {
                    // Razgovor bez reči „Piši“ se ignoriše.
                    cekaKomanduPosleBudjenja = false
                    return
                }
            }
        }

        // „prebaci vožnju 3 na dispečara“ i „gorivo“.
        if (GlasDodatne.obradi(konacan.tekst, upravljac?.voznje ?: emptyList()) { poslednjaGreska = it }) {
            komandeProzor = false
            return
        }

        try {
            upravljac?.naRezultat(konacan)
        } catch (e: Exception) {
            poslednjaGreska = "Greška u obradi: ${e.message}"
        }
    }

    /** Tačno kad je izgovorena samo reč „Piši“ (ili „Piše“), bez ičega posle nje. */
    private fun jeSamoBudjenje(tekst: String): Boolean {
        val ciste = TekstLatinica.bezDijakritika(TekstLatinica.izCirilice(tekst))
            .lowercase()
            .trim { it == ' ' || it == ',' || it == '.' || it == ':' || it == ';' || it == '-' || it == '!' || it == '?' }
        return ciste == "pisi" || ciste == "pise"
    }

    /** Kratak zvučni signal: „Piši“ je čuto, sada govori adresu ili komandu. */
    private fun kratakZvuk() {
        try {
            val ton = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            ton.startTone(ToneGenerator.TONE_PROP_ACK, 150)
            glavna.postDelayed({ ton.release() }, 500L)
        } catch (e: Exception) {
            // Bez zvuka se sve ostalo normalno nastavlja.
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

    // ---- podešavanje ----

    private fun otvoriPodesavanje() {
        cekaCenu = false
        kontroler.zaustavi()
        podesavanjeProzor = true
    }

    private fun zatvoriPodesavanje() {
        podesavanjeProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    private fun otvoriIzgled() {
        cekaCenu = false
        kontroler.zaustavi()
        izgledProzor = true
    }

    private fun zatvoriIzgled() {
        izgledProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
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
    /**
     * Otvara Google Maps sa navigacijom do adrese. Adresa iz grada prvo se traži samo unutar
     * granica Zaječara (GeokoderZajecar, OpenStreetMap), pa se u Maps šalju koordinate. Ako to ne
     * uspe, ide tekst "ulica, Zaječar, Srbija" bez kućnog broja, da Maps ne pogodi isti broj u
     * drugom gradu. Sela idu odmah kao tekst.
     */
    private fun otvoriNavigaciju(adresa: String) {
        val jeSelo = adresa.trim().startsWith("selo ", ignoreCase = true)
        val bezSela = adresa.trim().replace(Regex("^selo\\s+", RegexOption.IGNORE_CASE), "")
        // Neke ulice Google Maps zove drugačije nego spisak (npr. "27. mart"): vidi NaziviNaMapi.
        val zaMapu = NaziviNaMapi.zaNavigaciju(bezSela)
        // Grad se uvek dodaje; ako je "Zaječar" već u adresi, ne dodaje se dvaput.
        val saGradom: (String) -> String = { tekst ->
            if (UliceZajecar.normalizuj(tekst).contains("zajecar")) tekst else "$tekst, Zaječar, Srbija"
        }
        // Drugi grad: ne dodaje se Zaječar.
        val drugiGrad = StalneCene.grad(adresa)
        if (drugiGrad != null) {
            pokreniNavigaciju(Uri.encode("$drugiGrad, Srbija"))
            return
        }
        if (jeSelo) {
            pokreniNavigaciju(Uri.encode(saGradom(zaMapu)))
            return
        }
        GeokoderZajecar.nadji(bezSela) { koordinate ->
            if (koordinate != null) {
                pokreniNavigaciju("${koordinate.first},${koordinate.second}")
            } else {
                pokreniNavigaciju(Uri.encode(saGradom(GeokoderZajecar.bezKucnogBroja(zaMapu))))
            }
        }
    }

    /** Šalje cilj (već kodiran tekst ili koordinate "lat,lon") u Google Maps; bez Mapsa u pregledač. */
    private fun pokreniNavigaciju(cilj: String) {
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
        val poslednja = voznje.filterNot { CekanjeSat.jeCekanje(it.adresa) }.maxByOrNull { it.broj }
        if (poslednja == null) {
            govor.reci("Nema vožnji.")
            return
        }
        govor.reci("Navigacija do ${poslednja.adresa}")
        otvoriNavigaciju(poslednja.adresa)
    }

    /** Dugme PONIŠTI: vraća poslednju radnju, isto kao glasovna komanda "poništi". */
    private fun ponistiPoslednje() {
        val u = upravljac ?: return
        komandaRezim = false
        try {
            u.ponisti()
        } catch (e: Exception) {
            poslednjaGreska = "Greška: ${e.message}"
        }
        voznje = u.voznje
        cekaCenu = u.cekaCenu
        moguPonistiti = u.mozePonistiti
    }

    /** Dugme PONIŠTI traži PIN; tek posle tačnog PIN-a vraća poslednju radnju. */
    private fun otvoriPinPonisti() {
        kontroler.zaustavi()
        cekaCenu = false
        pinPonisti = true
    }

    private fun zatvoriPinPonisti() {
        pinPonisti = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    private fun potvrdiPonisti() {
        pinPonisti = false
        ponistiPoslednje()
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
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
            !popisProzor && !uputstvoProzor && !podesavanjeProzor
        ) {
            kontroler.pocni()
        }
    }

    private fun otvoriUputstvo() {
        cekaCenu = false
        kontroler.zaustavi()
        uputstvoProzor = true
    }

    private fun zatvoriUputstvo() {
        uputstvoProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor &&
            !popisProzor && !glasProzor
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
        var neplaceno = 0
        var voznjePopisa: List<Voznja> = emptyList()
        Dalja.ucitaj(applicationContext)
        try {
            if (oznaka != null) {
                // Smena je u toku (ma koliko dugo traje): popis ide u nju.
                voznjePopisa = u.voznje.toList()
                pazar = u.voznje.sumOf { Dug.iznos(it) }
                neplaceno = u.voznje.sumOf { Dug.dug(it) }
            } else {
                // Dan je već završen: popis ide u poslednju smenu ako je skorašnja.
                val poslednja = skladiste?.smene()?.firstOrNull()
                if (poslednja != null) {
                    val voznjeSmene = skladiste?.ucitaj(poslednja.oznaka) ?: emptyList()
                    val poslednjiUnos = voznjeSmene.maxOfOrNull { it.vremeUnosa } ?: 0L
                    if (System.currentTimeMillis() - poslednjiUnos <= SKORASNJA_SMENA_MS) {
                        oznaka = poslednja.oznaka
                        voznjePopisa = voznjeSmene
                        pazar = voznjeSmene.sumOf { Dug.iznos(it) }
                        neplaceno = voznjeSmene.sumOf { Dug.dug(it) }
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
        popisKm = try { Merac.zbirMetara(this, skladiste?.ucitaj(izabrana) ?: emptyList()) } catch (e: Exception) { 0.0 }
        popisSmena = try { skladiste?.brojSmene(izabrana) } catch (e: Exception) { null }
        popisPazar = pazar
        popisVoznje = voznjePopisa
        popisNeplaceno = neplaceno
        popisPodaci = ps.ucitaj(izabrana)
        popisProzor = true
    }

    private fun zatvoriPopis() {
        popisProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !zavrsiDanProzor && !glasProzor && !uputstvoProzor && !podesavanjeProzor) {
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

    /** Čuva popis i otvara štampu ili slanje obrasca. Vraća poruku o grešci ili null. */
    private fun stampajPopis(podaci: PopisPodaci, posalji: Boolean = false): String? {
        val poruka = sacuvajPopis(podaci)
        if (poruka != null) return poruka
        val oznaka = popisOznaka ?: return "Smena nije izabrana."
        val datum = datumOznake(oznaka) ?: return "Ne mogu da pročitam datum smene."
        val obracun = PopisPravilo.izracunaj(
            popisPazar, podaci, PopisPravilo.posebanPazar(popisVoznje, podaci)
        ).copy(neplaceno = popisNeplaceno)
        return try {
            val smena = popisSmena
            val ime = "Popis_" + datum.toString() + (if (smena != null) "_smena" + smena else "")
            if (posalji) {
                PopisPdf.posalji(this, ime, datum, podaci, obracun, smena, popisKm)
            } else {
                PopisPdf.stampaj(this, ime, datum, podaci, obracun, smena, popisKm)
            }
            null
        } catch (e: Exception) {
            (if (posalji) "Ne mogu da pošaljem popis: " else "Ne mogu da otvorim štampu: ") + e.message
        }
    }

    // ---- završetak dana (prozor sa presekom) ----

    /** Dugme ZAVRŠI DAN: otvara prozor sa presekom, dan se zatvara tek posle DA, ZAVRŠI. */
    private fun otvoriZavrsiDan() {
        if (CekanjeSat.radi(this)) {
            govor.reci("Prvo zaustavi čekanje.")
            return
        }
        kontroler.zaustavi()
        cekaCenu = false
        zavrsiDanProzor = true
    }

    private fun zatvoriZavrsiDan() {
        zavrsiDanProzor = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !popisProzor && !glasProzor && !uputstvoProzor && !podesavanjeProzor) {
            kontroler.pocni()
        }
    }

    private fun potvrdiZavrsiDan() {
        zavrsiDanProzor = false
        val u = upravljac
        if (u != null) {
            val bilaSmena = u.oznakaSmene
            try {
                u.zavrsiDanDugmetom()
            } catch (e: Exception) {
                poslednjaGreska = "Greška: ${e.message}"
            }
            cekaCenu = u.cekaCenu
            // Dan je stvarno zatvoren (smena više ne postoji): šalje kopiju na imejl.
            if (bilaSmena != null && u.oznakaSmene == null) posaljiKopijuNaMejl()
        }
        if (imaDozvolu && ekran == EkranTip.GLAVNI && !rucniUnos && !popisProzor && !glasProzor && !uputstvoProzor && !podesavanjeProzor) {
            kontroler.pocni()
        }
    }

    /**
     * Posle završenog dana šalje kopiju poslovanja na imejl, ali samo ako su adresa i lozinka
     * upisane (ekran Rezervna kopija). Slanje ide u pozadini; ishod se javi glasom, a greška i na ekranu.
     */
    private fun posaljiKopijuNaMejl() {
        if (!MejlKopija.spremno(applicationContext)) return
        MejlKopija.posaljiKopiju(applicationContext) { greska ->
            if (greska == null) {
                govor.reci("Kopija je poslata na imejl.")
            } else {
                poslednjaGreska = "Kopija na imejl nije poslata: $greska"
                govor.reci("Kopija nije poslata na imejl.")
            }
        }
    }

    // ---- smena 1 i smena 2 ----

    /** Krug smene: ako druga smena radi, traži PIN; inače odmah ulazi u izabranu smenu. */
    private fun pritisnutaSmena(slot: Int) {
        val u = upravljac ?: return
        if (CekanjeSat.radi(this)) {
            govor.reci("Prvo zaustavi čekanje.")
            return
        }
        if (Merac.aktivan || Merac.ceka) {
            govor.reci("Prvo završi merenje vožnje.")
            return
        }
        val aktivna = u.aktivnaSmena()
        when {
            aktivna == slot -> govor.reci("Smena $slot već radi.")
            aktivna == null -> udjiUSmenu(slot)
            else -> {
                kontroler.zaustavi()
                cekaCenu = false
                smenaPin = slot
            }
        }
    }

    private fun udjiUSmenu(slot: Int) {
        val u = upravljac ?: return
        try {
            u.udjiUSmenu(slot)
        } catch (e: Exception) {
            poslednjaGreska = "Greška: ${e.message}"
        }
        cekaCenu = u.cekaCenu
        aktivnaSmena = u.aktivnaSmena()
    }

    private fun potvrdiSmenu(slot: Int) {
        smenaPin = null
        udjiUSmenu(slot)
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    private fun zatvoriSmenuPin() {
        smenaPin = null
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    // ---- vraćanje prethodne smene ----

    private fun otvoriVracanje() {
        val s = skladiste ?: return
        if (Merac.aktivan || Merac.ceka) {
            govor.reci("Prvo završi merenje vožnje.")
            return
        }
        kontroler.zaustavi()
        cekaCenu = false
        vratiOpis = VratiSmenu.opis(s)
    }

    private fun zatvoriVracanje() {
        vratiOpis = null
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    private fun potvrdiVracanje() {
        val s = skladiste
        if (s != null) {
            try {
                val poruka = VratiSmenu.vrati(s)
                upravljac = napraviUpravljac()
                voznje = upravljac?.voznje ?: emptyList()
                aktivnaSmena = upravljac?.aktivnaSmena()
                moguPonistiti = upravljac?.mozePonistiti ?: false
                govor.reci(poruka)
            } catch (e: Exception) {
                poslednjaGreska = "Greška: ${e.message}"
            }
        }
        zatvoriVracanje()
    }

    // ---- čekanje ----

    /** Dugme ČEKANJE: prvi pritisak pali sat na tekućoj vožnji, drugi ga gasi i dodaje iznos. */
    private fun pritisnutoCekanje() {
        val u = upravljac ?: return
        if (!CekanjeSat.radi(this)) {
            val tekuca = u.tekucaVoznja()
            if (tekuca == null) {
                govor.reci("Nema vožnje u toku.")
                return
            }
            CekanjeSat.pocni(this, tekuca.vremeUnosa)
            govor.reci("Čekanje počinje, vožnja ${tekuca.broj}.")
            return
        }
        val pocetak = CekanjeSat.pocetak(this)
        val minuti = CekanjeSat.minuti(pocetak, System.currentTimeMillis())
        if (minuti < 1) {
            CekanjeSat.ugasi(this)
            govor.reci("Čekanje kraće od minuta nije upisano.")
            return
        }
        // Vožnja na kojoj je sat upaljen; ako je u međuvremenu obrisana, ide na tekuću.
        val voznja = u.voznjaPoUnosu(CekanjeSat.voznja(this)) ?: u.tekucaVoznja()
        if (voznja == null) {
            CekanjeSat.ugasi(this)
            govor.reci("Vožnja više ne postoji, čekanje nije upisano.")
            return
        }
        val iznos = CekanjeSat.iznos(minuti, CekanjeSat.cenaSata(this))
        try {
            val greska = u.upisiCekanje(voznja.broj, minuti, iznos)
            if (greska == null) {
                CekanjeSat.ugasi(this)
            } else {
                poslednjaGreska = greska
            }
        } catch (e: Exception) {
            poslednjaGreska = "Greška: ${e.message}"
        }
        cekaCenu = u.cekaCenu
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

    // ---- brisanje vožnje sa spiska ----

    private fun otvoriBrisanje(v: Voznja) {
        kontroler.zaustavi()
        cekaCenu = false
        obrisiVoznjaBroj = v.broj
    }

    private fun zatvoriBrisanje() {
        obrisiVoznjaBroj = null
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    /** Posle potvrde vožnja se briše. Brisanje može da se poništi dugmetom PONIŠTI. */
    private fun potvrdiBrisanje() {
        val broj = obrisiVoznjaBroj
        obrisiVoznjaBroj = null
        if (broj != null) {
            try {
                upravljac?.obrisiIzSpiska(broj)
            } catch (e: Exception) {
                poslednjaGreska = "Greška: ${e.message}"
            }
        }
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    // ---- cena za vožnju iz spiska ----

    private fun otvoriCenuVoznje(v: Voznja) {
        kontroler.zaustavi()
        cekaCenu = false
        cenaVoznjaBroj = v.broj
    }

    private fun zatvoriCenuVoznje() {
        cenaVoznjaBroj = null
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    /** Vraća poruku o grešci ili null ako je cena upisana. */
    private fun upisiCenuVoznje(broj: Int, cena: String): String? {
        val u = upravljac ?: return "Baza nije otvorena."
        return try {
            u.upisiCenuVoznji(broj, cena)
        } catch (e: Exception) {
            "Greška: ${e.message}"
        }
    }

    // ---- ispravka cene vožnje (dodir na cenu, uz PIN) ----

    private fun otvoriIspravkuCene(v: Voznja) {
        kontroler.zaustavi()
        cekaCenu = false
        ispravkaCeneOdobrena = false
        ispravkaCeneBroj = v.broj
    }

    private fun zatvoriIspravkuCene() {
        ispravkaCeneBroj = null
        ispravkaCeneOdobrena = false
        if (imaDozvolu && ekran == EkranTip.GLAVNI) kontroler.pocni()
    }

    /** Vraća poruku o grešci ili null ako je cena promenjena. */
    private fun ispraviCenuVoznje(broj: Int, cena: String): String? {
        val u = upravljac ?: return "Baza nije otvorena."
        return try {
            u.ispraviCenuVoznji(broj, cena)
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

    /**
     * Dugme DODAJ u spisku sela: upisuje selo kao sledeću vožnju današnjeg dana.
     * Cenu sela upisuje sam upravljač vožnji (zapamćena cena). Ako dan nije počeo, počinje nov.
     * Vraća par: tačno ako je upisano i poruka za prikaz.
     */
    private fun dodajSeloUVoznje(adresa: String): Pair<Boolean, String> {
        val u = upravljac ?: return Pair(false, "Baza nije otvorena.")
        return try {
            val greska = u.upisiRucno(adresa, "")
            if (greska != null) {
                Pair(false, greska)
            } else {
                val nova = u.voznje.maxByOrNull { it.broj }
                val broj = nova?.broj
                Pair(true, if (broj != null) "Upisano: vožnja $broj, $adresa" else "Upisano: $adresa")
            }
        } catch (e: Exception) {
            Pair(false, "Greška: ${e.message}")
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

    /**
     * Dan koji traje nema katanac. Završen dan je zaključan dok se ne upiše PIN,
     * a otključani dani se ponovo zaključaju čim se izađe iz istorije.
     */
    private fun stanjeKatanca(oznaka: String): StanjeKatanca {
        if (oznaka == upravljac?.oznakaSmene || oznaka in (skladiste?.otvoreneOznake() ?: emptySet())) {
            return StanjeKatanca.U_TOKU
        }
        return if (oznaka in otkljucaniDani) StanjeKatanca.OTKLJUCAN else StanjeKatanca.ZAKLJUCAN
    }

    private fun otvoriIstoriju() {
        kontroler.zaustavi()
        cekaCenu = false
        istorijaDan = null
        otkljucaniDani = emptySet()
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
        istorijaKm = try {
            val s = skladiste
            val mapa = HashMap<String, Double>()
            if (s != null) {
                for (dan in istorijaDani) {
                    mapa[dan.oznaka] = Merac.zbirMetara(this, s.ucitaj(dan.oznaka))
                }
            }
            mapa
        } catch (e: Exception) {
            emptyMap()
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

    /** Menja datum izabranog dana. Vraća poruku o grešci ili null ako je uspelo. */
    private fun promeniDatumSmene(tekst: String): String? {
        val stara = istorijaDan ?: return "Dan nije izabran."
        val s = skladiste ?: return "Baza nije otvorena."
        val nova = PromenaDatuma.oznaka(tekst)
            ?: return "Upiši datum i vreme, npr. 17.12.2026 06:44."
        if (nova == stara) return "Datum je već takav."
        if (stara in s.otvoreneOznake()) return "Prvo završi dan koji je u toku."
        return try {
            if (!s.preimenujSmenu(stara, nova)) {
                "Već postoji dan sa tim datumom i vremenom."
            } else {
                popisSkladiste?.preimenuj(stara, nova)
                otkljucaniDani = otkljucaniDani - stara + nova
                ucitajDane()
                otvoriDan(nova)
                null
            }
        } catch (e: Exception) {
            "Greška: ${e.message}"
        }
    }

    private fun zatvoriIstoriju() {
        ekran = EkranTip.GLAVNI
        istorijaDan = null
        otkljucaniDani = emptySet()
        try {
            upravljac = napraviUpravljac()
            voznje = upravljac?.voznje ?: emptyList()
            aktivnaSmena = upravljac?.aktivnaSmena()
            moguPonistiti = upravljac?.mozePonistiti ?: false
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
                    IzborUlice.zapamti(
                        applicationContext, stara.adresa, rezultat.voznja.adresa, UliceZajecar.SVE
                    )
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
            skladiste?.obrisiIPoravnaj(oznaka, voznja.broj) == true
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
    private fun izvezi(period: PeriodIzvoza, naImejl: Boolean) {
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

        // Svaka smena je poseban deo izveštaja, čak i kad imaju isti datum.
        val dani = ArrayList<DanIzvoza>()
        for (dan in istorijaDani) {
            val datum = datumOznake(dan.oznaka) ?: continue
            if (datum.isBefore(od) || datum.isAfter(doDatuma)) continue
            if (period == PeriodIzvoza.DAN && dan.oznaka != oznakaDana) continue
            val ucitane = try {
                s.ucitaj(dan.oznaka)
            } catch (e: Exception) {
                emptyList()
            }
            val poredjane = ucitane.sortedWith(compareBy<Voznja>({ it.vremeUnosa }, { it.broj }))
            if (poredjane.isEmpty()) continue
            val smena = try { s.brojSmene(dan.oznaka) } catch (e: Exception) { null }
            dani.add(DanIzvoza(datum, poredjane, dan.oznaka, smena))
        }
        if (dani.isEmpty()) {
            poslednjaGreska = "Nema vožnji za izabrani period."
            return
        }

        val naslov = when (period) {
            PeriodIzvoza.DAN -> dani.firstOrNull()?.let { IzvozPdf.naslovSmene(it) } ?: IzvozPdf.naslovDana(sidro)
            PeriodIzvoza.NEDELJA -> IzvozPdf.naslovNedelje(od, doDatuma)
            PeriodIzvoza.MESEC -> IzvozPdf.naslovMeseca(sidro)
        }
        val mesec = sidro.monthValue.toString().padStart(2, '0')
        val ime = when (period) {
            PeriodIzvoza.DAN -> "Izvestaj_voznji_" + sidro.toString() +
                (dani.firstOrNull()?.smena?.let { "_smena$it" } ?: "")
            PeriodIzvoza.NEDELJA -> "Izvestaj_voznji_nedelja_" + od.toString()
            PeriodIzvoza.MESEC -> "Izvestaj_voznji_" + sidro.year + "-" + mesec
        }

        if (naImejl) {
            posaljiIzvestajNaMejl(ime, naslov, dani)
            return
        }

        try {
            IzvozPdf.stampaj(this, ime, naslov, dani)
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da otvorim štampu: ${e.message}"
        }
    }

    /** Šalje samo PDF izveštaj na sačuvanu imejl adresu (ekran Rezervna kopija). */
    private fun posaljiIzvestajNaMejl(ime: String, naslov: String, dani: List<DanIzvoza>) {
        if (!MejlKopija.spremno(applicationContext)) {
            javi("Prvo sačuvaj imejl adresu i lozinku u ekranu Rezervna kopija.")
            return
        }
        javi("Šaljem izveštaj na imejl...")
        MejlKopija.posaljiIzvestaj(applicationContext, "$ime.pdf", naslov, dani) { greska ->
            if (greska == null) {
                javi("Izveštaj je poslat na ${MejlKopija.adresa(applicationContext)}.")
                govor.reci("Izveštaj je poslat na imejl.")
            } else {
                javi("Izveštaj nije poslat: $greska")
                govor.reci("Izveštaj nije poslat.")
            }
        }
    }

    private fun javi(poruka: String) {
        android.widget.Toast
            .makeText(applicationContext, poruka, android.widget.Toast.LENGTH_LONG)
            .show()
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

        /** Posle same reči „Piši“ ima ovoliko vremena da se izgovori adresa ili komanda. */
        private const val TRAJANJE_BUDJENJA_MS = 10_000L

        /** Posle završenog dana, popis ide u poslednju smenu ako je njena poslednja vožnja mlađa od 24 sata. */
        private const val SKORASNJA_SMENA_MS = 24L * 60L * 60L * 1000L
    }
}

private val FORMAT_VREMENA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun vremeTekst(ms: Long): String {
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(FORMAT_VREMENA)
}

/** Iznos sa tačkom za hiljade, na primer 1.350. */
private fun iznosTekst(v: Int): String {
    return v.toString().reversed().chunked(3).joinToString(".").reversed()
}

private enum class EkIkonaTip { MIK, NAV, CENA, OLOVKA, PIN, ISPIS, SAT, LISTA, ZVUK, PONISTI }

/** Jednostavne linijske ikone, nacrtane bez dodatnih biblioteka. */
@Composable
private fun EkIkona(tip: EkIkonaTip, boja: Color, velicina: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(velicina)) {
        val u = size.minDimension / 24f
        val deb = 2f * u
        val linija = Stroke(width = deb, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun t(x: Float, y: Float): Offset = Offset(x * u, y * u)
        fun zatvorena(vararg tacke: Pair<Float, Float>): Path {
            val putanja = Path()
            tacke.forEachIndexed { i, tacka ->
                if (i == 0) putanja.moveTo(tacka.first * u, tacka.second * u)
                else putanja.lineTo(tacka.first * u, tacka.second * u)
            }
            putanja.close()
            return putanja
        }
        when (tip) {
            EkIkonaTip.MIK -> {
                drawRoundRect(
                    color = boja,
                    topLeft = t(9f, 3f),
                    size = Size(6f * u, 11f * u),
                    cornerRadius = CornerRadius(3f * u, 3f * u),
                    style = linija
                )
                drawArc(
                    color = boja,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = t(5f, 7f),
                    size = Size(14f * u, 12f * u),
                    style = linija
                )
                drawLine(boja, t(12f, 19f), t(12f, 22f), strokeWidth = deb, cap = StrokeCap.Round)
            }
            EkIkonaTip.NAV -> {
                drawPath(
                    zatvorena(3f to 11f, 21f to 3f, 13f to 21f, 11f to 13f),
                    color = boja,
                    style = linija
                )
            }
            EkIkonaTip.CENA -> {
                drawPath(
                    zatvorena(3f to 12f, 3f to 4f, 11f to 4f, 21f to 14f, 13f to 22f),
                    color = boja,
                    style = linija
                )
                drawCircle(boja, radius = 1.3f * u, center = t(7.5f, 8.5f), style = linija)
            }
            EkIkonaTip.OLOVKA -> {
                drawPath(
                    zatvorena(4f to 20f, 8f to 19f, 19f to 8f, 16f to 5f, 5f to 16f),
                    color = boja,
                    style = linija
                )
            }
            EkIkonaTip.PIN -> {
                drawCircle(boja, radius = 7f * u, center = t(12f, 10f), style = linija)
                drawLine(boja, t(7.2f, 14.6f), t(12f, 21f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(16.8f, 14.6f), t(12f, 21f), strokeWidth = deb, cap = StrokeCap.Round)
                drawCircle(boja, radius = 2.2f * u, center = t(12f, 10f), style = linija)
            }
            EkIkonaTip.ISPIS -> {
                drawRoundRect(
                    color = boja,
                    topLeft = t(6f, 4f),
                    size = Size(12f * u, 17f * u),
                    cornerRadius = CornerRadius(2f * u, 2f * u),
                    style = linija
                )
                drawLine(boja, t(9f, 9f), t(15f, 9f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(9f, 13f), t(15f, 13f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(9f, 17f), t(13f, 17f), strokeWidth = deb, cap = StrokeCap.Round)
            }
            EkIkonaTip.SAT -> {
                drawCircle(boja, radius = 9f * u, center = t(12f, 12f), style = linija)
                drawLine(boja, t(12f, 7f), t(12f, 12f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(12f, 12f), t(15f, 14f), strokeWidth = deb, cap = StrokeCap.Round)
            }
            EkIkonaTip.LISTA -> {
                drawLine(boja, t(5f, 7f), t(19f, 7f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(5f, 12f), t(19f, 12f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(5f, 17f), t(14f, 17f), strokeWidth = deb, cap = StrokeCap.Round)
            }
            EkIkonaTip.PONISTI -> {
                drawLine(boja, t(14f, 10f), t(5f, 10f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(5f, 10f), t(9f, 6f), strokeWidth = deb, cap = StrokeCap.Round)
                drawLine(boja, t(5f, 10f), t(9f, 14f), strokeWidth = deb, cap = StrokeCap.Round)
                drawArc(
                    color = boja,
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = t(10f, 10f),
                    size = Size(8f * u, 8f * u),
                    style = linija
                )
                drawLine(boja, t(14f, 18f), t(8f, 18f), strokeWidth = deb, cap = StrokeCap.Round)
            }
            EkIkonaTip.ZVUK -> {
                drawPath(
                    zatvorena(4f to 10f, 8f to 10f, 13f to 6f, 13f to 18f, 8f to 14f, 4f to 14f),
                    color = boja,
                    style = linija
                )
                drawArc(
                    color = boja,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = t(9f, 8f),
                    size = Size(8f * u, 8f * u),
                    style = linija
                )
            }
        }
    }
}

/** Naslov sa 3D efektom: slojevi tamnije zlatne boje ispod, svetla zlatna na vrhu, meka senka. */
@Composable
private fun EkNaslov3D(tekst: String) {
    val stil = TextStyle(
        fontSize = 44.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 2.sp,
        textAlign = TextAlign.Center
    )
    val slojevi = listOf(
        Color(0xFF5F4A00),
        Color(0xFF795E00),
        Color(0xFF937200),
        Color(0xFFAD8600),
        Color(0xFFC79A00),
        Color(0xFFE0AE00)
    )
    Box(
        modifier = Modifier.padding(bottom = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        slojevi.forEachIndexed { i, boja ->
            val dubina = (slojevi.size - i).dp
            val sloj = if (i == 0) {
                stil.copy(
                    color = boja,
                    shadow = Shadow(
                        color = Color(0xCC000000),
                        offset = Offset(0f, 16f),
                        blurRadius = 22f
                    )
                )
            } else {
                stil.copy(color = boja)
            }
            Text(text = tekst, style = sloj, modifier = Modifier.offset(y = dubina))
        }
        Text(text = tekst, style = stil.copy(color = Color(0xFFFFD633)))
    }
}

/** Veliko dugme sa ikonom (VOZAČ START, DISPEČAR START, CENA). */
@Composable
private fun EkVelikoDugme(
    ikona: EkIkonaTip,
    tekst: String,
    pozadina: Color,
    bojaTeksta: Color,
    bojaIkone: Color,
    bojaOkvira: Color,
    visina: Dp,
    slovo: TextUnit,
    naKlik: () -> Unit,
    modifier: Modifier = Modifier,
    broj: Int? = null,
    uspravno: Boolean = false
) {
    Button(
        onClick = naKlik,
        modifier = modifier.height(visina),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, bojaOkvira),
        colors = ButtonDefaults.buttonColors(
            containerColor = pozadina,
            contentColor = bojaTeksta
        ),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        if (uspravno) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EkIkona(ikona, bojaIkone, 22.dp)
                Text(text = tekst, fontSize = slovo, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        } else {
            EkIkona(ikona, bojaIkone, 24.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = tekst, fontSize = slovo, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        if (broj != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = broj.toString(),
                fontSize = slovo * 1.25f,
                fontWeight = FontWeight.Black,
                color = EK_CRVENA,
                maxLines = 1
            )
        }
    }
}

/** Dugme ČEKANJE: zeleno dok ne radi; dok sat teče sve je crveno i pokazuje vreme i iznos. */
@Composable
private fun DugmeCekanje(naKlik: () -> Unit, modifier: Modifier = Modifier) {
    val kontekst = androidx.compose.ui.platform.LocalContext.current
    var sada by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            sada = System.currentTimeMillis()
            kotlinx.coroutines.delay(500L)
        }
    }
    // Čita se posle "sada", pa se dugme osvežava i odmah posle paljenja i gašenja.
    val pocetak = if (sada > 0L) CekanjeSat.pocetak(kontekst) else 0L
    val radi = pocetak > 0L
    Button(
        onClick = {
            naKlik()
            sada = System.currentTimeMillis()
        },
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (radi) 2.5.dp else 1.5.dp, if (radi) CEKANJE_CRVENA else ZELENA_START),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (radi) CEKANJE_CRVENA_POZ else CEKANJE_ZELENA_POZ,
            contentColor = if (radi) CEKANJE_CRVENA else Color.White
        ),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (radi) {
                val minuti = CekanjeSat.minuti(pocetak, sada)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EkIkona(EkIkonaTip.SAT, CEKANJE_CRVENA, 18.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = CekanjeSat.vreme(sada - pocetak),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Text(
                    text = "${CekanjeSat.iznos(minuti, CekanjeSat.cenaSata(kontekst))} RSD",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            } else {
                EkIkona(EkIkonaTip.SAT, ZELENA_START, 22.dp)
                Text(text = "ČEKANJE", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

/** Okrugli dugmić za početak vožnje; u njemu je broj vožnji koje su počele baš tim dugmetom. */
@Composable
private fun EkOkruglo(
    ikona: EkIkonaTip,
    naslov: String,
    broj: Int,
    naKlik: () -> Unit,
    modifier: Modifier = Modifier,
    aktivno: Boolean = false
) {
    val boja = if (aktivno) ZELENA_START else ZLATNA
    Button(
        onClick = naKlik,
        modifier = modifier.aspectRatio(1f),
        shape = CircleShape,
        border = BorderStroke(1.5.dp, boja),
        colors = ButtonDefaults.buttonColors(
            containerColor = boja,
            contentColor = CRNA
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            EkIkona(ikona, CRNA, 26.dp)
            Text(
                text = broj.toString(),
                fontSize = 40.sp,
                fontWeight = FontWeight.Black,
                color = EK_CRVENA,
                maxLines = 1
            )
            Text(
                text = naslov,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

/** Izgled "Taksi Sweet": razmera slike pozadine (širina / visina) i boja zlatnog okvira. */
private const val SWEET_ODNOS = 841f / 1870f
private val SWEET_OKVIR = Color(0xFFD9A400)

/** Slika iz res/drawable po imenu; ako je nema u aplikaciji vraća null pa ekran radi i bez nje. */
@Composable
private fun slikaIzResursa(ime: String): Painter? {
    val kontekst = androidx.compose.ui.platform.LocalContext.current
    val id = remember(ime) { kontekst.resources.getIdentifier(ime, "drawable", kontekst.packageName) }
    return if (id != 0) painterResource(id) else null
}

/**
 * Gornji deo izgleda "Taksi Sweet": slika taksija i grada preko cele širine, logo i dva velika
 * kruga VOZAČ START i DISPEČAR START. Slika se pomera zajedno sa ekranom i na dnu se utapa u crno.
 */
@Composable
private fun SweetVrh(
    imaStart: Boolean,
    brojVozac: Int,
    brojDispecar: Int,
    porekloAktivne: String?,
    naVoznju: () -> Unit,
    naPoPutnika: () -> Unit
) {
    val sirina = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val visina = (sirina / SWEET_ODNOS * 0.56f).dp
    val pozadina = slikaIzResursa("pozadina_taksi")
    val logo = slikaIzResursa("logo_taksi")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(visina)
    ) {
        if (pozadina != null) {
            Image(
                painter = pozadina,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x59000000),
                        0.22f to Color.Transparent,
                        0.85f to Color.Transparent,
                        1f to CRNA
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (logo != null) {
                Image(
                    painter = logo,
                    contentDescription = "Taksi Sweet",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                EkNaslov3D(stringResource(R.string.ekran_naslov))
            }
            if (imaStart) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SweetKrug(
                            ikona = EkIkonaTip.MIK,
                            naslov = "VOZAČ\nSTART",
                            broj = brojVozac,
                            plava = false,
                            aktivno = porekloAktivne == "V",
                            naKlik = naVoznju,
                            modifier = Modifier.fillMaxWidth(0.75f)
                        )
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SweetKrug(
                            ikona = EkIkonaTip.NAV,
                            naslov = "BAZA\nSTART",
                            broj = brojDispecar,
                            plava = true,
                            aktivno = porekloAktivne == "D",
                            naKlik = naPoPutnika,
                            modifier = Modifier.fillMaxWidth(0.75f)
                        )
                    }
                }
            }
        }
    }
}

/** Veliki sjajni krug: žut (vozač) ili plav (dispečar); kad vožnja traje postaje zelen. */
@Composable
private fun SweetKrug(
    ikona: EkIkonaTip,
    naslov: String,
    broj: Int,
    plava: Boolean,
    aktivno: Boolean,
    naKlik: () -> Unit,
    modifier: Modifier = Modifier
) {
    val svetla = when {
        aktivno -> Color(0xFF8CF0A8)
        plava -> Color(0xFF6FB1FF)
        else -> Color(0xFFFFE680)
    }
    val srednja = when {
        aktivno -> Color(0xFF2FBF5B)
        plava -> Color(0xFF1E6BFF)
        else -> Color(0xFFFFC400)
    }
    val tamna = when {
        aktivno -> Color(0xFF14833A)
        plava -> Color(0xFF1247B8)
        else -> Color(0xFFDE9E00)
    }
    val rub = when {
        aktivno -> Color(0xFFB9F6CB)
        plava -> Color(0xFF7DB8FF)
        else -> Color(0xFFFFD54A)
    }
    val tekst = if (plava && !aktivno) Color.White else CRNA
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(16.dp, CircleShape, ambientColor = srednja, spotColor = srednja)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(svetla, srednja, tamna)))
            .border(3.dp, rub, CircleShape)
            .clickable(onClick = naKlik),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            EkIkona(ikona, tekst, 22.dp)
            Text(
                text = broj.toString(),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tekst,
                maxLines = 1
            )
            Text(
                text = naslov,
                fontSize = 12.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                color = tekst,
                maxLines = 2
            )
        }
    }
}

/** Manja pločica sa ikonom (UPIŠI RUČNO, CENE SELA, POPIS, ISTORIJA, KOMANDE, GLAS GOVORA). */
@Composable
private fun EkPlocica(
    ikona: EkIkonaTip,
    tekst: String,
    naKlik: () -> Unit,
    modifier: Modifier = Modifier,
    zlatniOkvir: Boolean = false
) {
    Button(
        onClick = naKlik,
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(if (zlatniOkvir) 30.dp else 16.dp),
        border = BorderStroke(
            if (zlatniOkvir) 2.dp else 1.dp,
            if (zlatniOkvir) SWEET_OKVIR else EK_OKVIR
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = EK_POVRSINA,
            contentColor = EK_TEKST
        ),
        contentPadding = PaddingValues(horizontal = 14.dp)
    ) {
        EkIkona(ikona, ZLATNA, 22.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = tekst, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Kartica jedne vožnje. Poslednja vožnja ima zlatni rub: na nju ide dugme NAVIGACIJA. */
@Composable
private fun EkKarticaVoznje(
    v: Voznja,
    poslednja: Boolean,
    naUpisiCenu: () -> Unit,
    naObrisi: () -> Unit,
    naIspraviCenu: () -> Unit,
    siroko: Boolean = false
) {
    val pocetak = vremeTekst(v.vremeUnosa)
    val kraj = v.vremeZavrsetka?.let { vremeTekst(it) } ?: "..."
    val kontekst = androidx.compose.ui.platform.LocalContext.current
    val dug = Dug.jeDug(v)
    val crvena = Color(0xFFFF4D4D)
    val cena = v.cena?.let { "$it RSD" } ?: "cena: čeka"
    // Kilometri vožnje od prijave do upisa cene; dok se vožnja meri, prikazuju se uživo.
    val metriVoznje: Double? = if (Merac.aktivan && Merac.unos == v.vremeUnosa) {
        Merac.metri
    } else {
        Merac.metriVoznje(kontekst, v.vremeUnosa)?.toDouble()
    }
    val oblik = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(oblik)
            .background(if (poslednja) EK_ZLATNA_POZ else EK_POVRSINA)
            // Potvrđeno naplaćena vožnja dobija deblji zeleni okvir.
            .border(
                if (Dug.jePlacenoNaknadno(v) || Dug.jeDug(v)) 3.dp else if (poslednja) 1.5.dp else 1.dp,
                if (Dug.jePlacenoNaknadno(v)) Color(0xFF4CAF50)
                else if (Dug.jeDug(v)) Color(0xFFFF4D4D)
                else if (poslednja) ZLATNA else EK_OKVIR,
                oblik
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .border(1.5.dp, ZLATNA, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = v.broj.toString(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = ZLATNA
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (poslednja) {
                Text(
                    text = "POSLEDNJA · ZA NAVIGACIJU",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZLATNA
                )
            }
            Text(
                text = v.adresa,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (dug) crvena else EK_TEKST
            )
            Text(text = "$pocetak – $kraj", fontSize = 13.sp, color = EK_BLEDO)
            if (v.cekanjeMin > 0) {
                Text(
                    text = "Čekanje: ${v.cekanjeMin} min · ${v.cekanjeIznos} RSD" +
                        (if (v.cena != null) " (u ceni)" else " (dodaje se na cenu)"),
                    fontSize = 13.sp,
                    color = ZLATNA
                )
            }
            if (metriVoznje != null) {
                Text(
                    text = "Pređeno: ${Merac.kilometri(metriVoznje)} km" +
                        (if (Merac.aktivan && Merac.unos == v.vremeUnosa) " (meri se)" else ""),
                    fontSize = 13.sp,
                    color = EK_BLEDO
                )
            }
            val doPutnika = Merac.metriDoPutnika(kontekst, v.vremeUnosa)
            val odBaze = PorekloVoznji.poreklo(kontekst, v.vremeUnosa) == "D"
            if (odBaze && doPutnika != null && metriVoznje != null) {
                Text(
                    text = "Do putnika: ${Merac.kilometri(doPutnika.toDouble())} km · sa putnikom: " +
                        "${Merac.kilometri((metriVoznje - doPutnika).coerceAtLeast(0.0))} km",
                    fontSize = 13.sp,
                    color = EK_BLEDO
                )
            }
            if (odBaze && metriVoznje != null) DoPutnikaDugme(v.vremeUnosa, metriVoznje)
            if (siroko) {
                Text(
                    text = cena,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (dug) crvena else ZLATNA,
                    modifier = if (v.cena != null) Modifier.clickable { naIspraviCenu() } else Modifier
                )
            }
            if (v.cena == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = naUpisiCenu,
                    modifier = Modifier.height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ZLATNA),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EK_ZLATNA_POZ,
                        contentColor = ZLATNA
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "UPIŠI CENU",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        if (!siroko) {
            Spacer(modifier = Modifier.width(10.dp))
            // Dodir na cenu vožnje koja je već ima otvara ispravku (traži PIN).
            Text(
                text = cena,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (dug) crvena else if (v.cena != null) Color(0xFF4CAF50) else EK_BLEDO,
                modifier = if (v.cena != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { naIspraviCenu() }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                } else {
                    Modifier
                }
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    DugKontrole(v, false, naObrisi)
    // Vođenje samo za tekuću vožnju (još nema cenu).
    if (v.cena == null) VodiMeDugme(v.adresa)

    // Na naplaćenoj vožnji se ne nudi "DALJA VOŽNJA?". Već označena dalja (25%) ostaje da se vidi.
    if (!Dug.jePlacenoNaknadno(v) || Dalja.je(v.vremeUnosa)) {
        Spacer(modifier = Modifier.height(6.dp))
        DaljaDugme(v)
    }
    }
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
    moguPonistiti: Boolean,
    naDozvolu: () -> Unit,
    naVoznju: () -> Unit,
    naCenu: () -> Unit,
    naCekanje: () -> Unit,
    naNavigaciju: () -> Unit,
    naPonisti: () -> Unit,
    naRucno: () -> Unit,
    naZavrsiDan: () -> Unit,
    naPodesavanje: () -> Unit,
    naPopis: () -> Unit,
    naIstoriju: () -> Unit,
    naCeneSela: () -> Unit,
    naUsao: () -> Unit,
    naKraj: () -> Unit,
    naCenuVoznje: (Voznja) -> Unit,
    naObrisiVoznju: (Voznja) -> Unit,
    naIspraviCenu: (Voznja) -> Unit,
    naPoPutnika: () -> Unit,
    aktivnaSmena: Int?,
    naSmenu: (Int) -> Unit,
    izgled: IzgledEkrana
) {
    val bojaIndikatora = when (stanje) {
        Stanje.MIRUJE -> Color(0xFF757575)
        Stanje.SLUSA -> Color(0xFF43A047)
        Stanje.OBRADJUJE -> Color(0xFFFFA000)
        Stanje.GOVORI -> Color(0xFF42A5F5)
        Stanje.GRESKA, Stanje.BEZ_DOZVOLE, Stanje.NEDOSTUPNO -> Color(0xFFEF5350)
    }

    val sweetIzgled = izgled != IzgledEkrana.KLASICAN
    val tekstStanja = when (stanje) {
        Stanje.MIRUJE ->
            if (stalnoSlusanje || sweetIzgled) "" else stringResource(R.string.status_pritisni)
        Stanje.SLUSA -> stringResource(R.string.status_slusam)
        Stanje.OBRADJUJE -> stringResource(R.string.status_obradjujem)
        Stanje.GOVORI -> stringResource(R.string.status_govorim)
        Stanje.GRESKA -> stringResource(R.string.status_greska)
        Stanje.BEZ_DOZVOLE -> stringResource(R.string.status_bez_dozvole)
        Stanje.NEDOSTUPNO -> stringResource(R.string.status_nedostupno)
    }

    val ukupno = voznje.sumOf { Dug.iznos(it) }
    val bezCene = voznje.count { it.cena == null }
    val brojPoslednje = voznje.filterNot { CekanjeSat.jeCekanje(it.adresa) }.maxByOrNull { it.broj }?.broj
    val kontekstEkrana = androidx.compose.ui.platform.LocalContext.current
    val (brojDispecar, brojVozac) = PorekloVoznji.brojevi(kontekstEkrana, voznje)
    // Kilometri cele smene (non-stop merenje); bez merenja smene zbir izmerenih vožnji.
    val metriSmene = if (Merac.smenaAktivna) {
        Merac.smenaMetri
    } else {
        Merac.zbirMetara(kontekstEkrana, voznje) +
            (if (Merac.aktivan && voznje.any { it.vremeUnosa == Merac.unos }) Merac.metri else 0.0)
    }
    // Dugme kojim je počela vožnja koja se sada meri (ili čeka putnika) je zeleno.
    val porekloAktivne = if (Merac.aktivan || Merac.ceka) {
        PorekloVoznji.poreklo(kontekstEkrana, Merac.unos)
    } else {
        null
    }

    // Položen ekran (telefon u nosaču, tablet, ekran u autu) dobija auto raspored.
    val konfiguracija = androidx.compose.ui.platform.LocalConfiguration.current
    val polozen = konfiguracija.screenWidthDp > konfiguracija.screenHeightDp
    val moderni = izgled == IzgledEkrana.NOCNI || izgled == IzgledEkrana.SVETLI
    if (polozen || moderni) {
        val meni = mutableListOf(
            AutoStavka("RUČNO", naKlik = naRucno),
            AutoStavka("POPIS", naKlik = naPopis),
            AutoStavka("ISTORIJA", naKlik = naIstoriju),
            AutoStavka("CENE", naKlik = naCeneSela),
            AutoStavka("PODEŠAVANJE", naKlik = naPodesavanje)
        )
        if (moguPonistiti) meni.add(AutoStavka("PONIŠTI", naKlik = naPonisti))
        if (voznje.isNotEmpty()) meni.add(AutoStavka("ZAVRŠI DAN", EK_CRVENA, naZavrsiDan))
        RasporedZaEkran(
            stil = izgled,
            polozen = polozen,
            voznje = voznje,
            ukupno = ukupno,
            kmSmene = Merac.kilometri(metriSmene),
            porukaStanja = if (stanje == Stanje.MIRUJE) "" else tekstStanja,
            poruka = poslednjaGreska,
            startDugmad = !stalnoSlusanje,
            imaDozvolu = imaDozvolu,
            cekaCenu = cekaCenu,
            brojVozac = brojVozac,
            brojDispecar = brojDispecar,
            porekloAktivne = porekloAktivne,
            naDozvolu = naDozvolu,
            naVoznju = naVoznju,
            naPoPutnika = naPoPutnika,
            naCenu = naCenu,
            naCekanje = naCekanje,
            naNavigaciju = naNavigaciju,
            naUsao = naUsao,
            naKraj = naKraj,
            meni = meni,
            smena = { broj ->
                SmenaKrug(broj = broj, radi = aktivnaSmena == broj, naPritisak = { naSmenu(broj) })
            },
            kartica = { v ->
                EkKarticaVoznje(
                    v,
                    v.broj == brojPoslednje,
                    naUpisiCenu = { naCenuVoznje(v) },
                    naObrisi = { naObrisiVoznju(v) },
                    naIspraviCenu = { naIspraviCenu(v) },
                    siroko = !polozen
                )
            }
        )
        return
    }

    val skrol = rememberScrollState()
    val korutina = rememberCoroutineScope()
    val sweet = izgled == IzgledEkrana.SWEET
    val pregledni = izgled == IzgledEkrana.PREGLEDNI
    var meni by remember { mutableStateOf(false) }
    if (meni) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { meni = false },
            containerColor = EK_POVRSINA,
            titleContentColor = ZLATNA,
            title = { Text("Meni") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "Cene sela" to naCeneSela,
                        "Popis" to naPopis,
                        "Istorija" to naIstoriju,
                        "Podešavanje" to naPodesavanje
                    ).forEach { (naziv, akcija) ->
                        Button(
                            onClick = { meni = false; akcija() },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ZLATNA, contentColor = CRNA)
                        ) { Text(naziv, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { meni = false }) {
                    Text("ZATVORI", color = ZLATNA)
                }
            }
        )
    }
    val sadrzaj: @Composable ColumnScope.() -> Unit = {
        if (pregledni) {
            Text("TAKSI SWEET", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = ZLATNA)
        } else if (!sweet) {
            EkNaslov3D(stringResource(R.string.ekran_naslov))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(ZLATNA)
            )
        }

        // Ulica u kojoj se trenutno nalaziš (iz GPS-a), ispod slike, iznad smena i mikrofona.
        UlicaBoks()

        // Status: prsten u boji stanja sa mikrofonom, levo smena 1, desno smena 2.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
        SmenaKrug(broj = 1, radi = aktivnaSmena == 1, naPritisak = { naSmenu(1) })
        Box(
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(bojaIndikatora.copy(alpha = 0.07f))
            )
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(bojaIndikatora.copy(alpha = 0.13f))
            )
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CRNA)
                    .border(3.dp, bojaIndikatora, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                EkIkona(EkIkonaTip.MIK, ZLATNA, 32.dp)
            }
        }
        SmenaKrug(broj = 2, radi = aktivnaSmena == 2, naPritisak = { naSmenu(2) })
        }
        if (tekstStanja.isNotEmpty()) {
            Text(
                text = tekstStanja,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = EK_TEKST,
                textAlign = TextAlign.Center
            )
        }

        // Pregled dana: oba broja i oba opisa su u istoj horizontali (isti raspored, jedan red opisa).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (sweet) 28.dp else 20.dp))
                .background(EK_POVRSINA)
                .border(
                    if (sweet) 2.dp else 1.dp,
                    if (sweet) SWEET_OKVIR else EK_OKVIR,
                    RoundedCornerShape(if (sweet) 28.dp else 20.dp)
                )
                .padding(horizontal = 8.dp, vertical = if (sweet) 6.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.height(42.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = voznje.count { !CekanjeSat.jeCekanje(it.adresa) }.toString(),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ZLATNA
                    )
                }
                Text(
                    text = "Vožnji",
                    fontSize = 12.sp,
                    color = EK_BLEDO,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(52.dp)
                    .background(EK_OKVIR)
            )
            Column(
                modifier = Modifier.weight(1.5f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.height(42.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = iznosTekst(ukupno),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ZLATNA
                    )
                    Text(
                        text = " RSD",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EK_BLEDO,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Text(
                    text = if (bezCene > 0) "Ukupno · bez cene: $bezCene" else "Ukupno",
                    fontSize = 12.sp,
                    color = EK_BLEDO,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(52.dp)
                    .background(EK_OKVIR)
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.height(42.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = Merac.kilometri(metriSmene),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ZLATNA,
                        maxLines = 1
                    )
                }
                Text(
                    text = "km u smeni",
                    fontSize = 12.sp,
                    color = EK_BLEDO,
                    maxLines = 1
                )
            }
        }

        // Glavne akcije.
        if (!imaDozvolu) {
            Button(
                onClick = naDozvolu,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA,
                    contentColor = CRNA
                )
            ) {
                Text(text = stringResource(R.string.dugme_dozvola), fontSize = 20.sp)
            }
        } else if (!stalnoSlusanje) {
            when (izgled) {
                IzgledEkrana.SWEET -> {}
                // Noćni i Svetli imaju svoj ekran i do ovde ne stižu.
                IzgledEkrana.NOCNI, IzgledEkrana.SVETLI -> {}
                IzgledEkrana.PREGLEDNI -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        Triple("VOZAČ START\n$brojVozac", naVoznju, true),
                        Triple("BAZA START\n$brojDispecar", naPoPutnika, false)
                    ).forEach { (natpis, akcija, vozac) ->
                        Button(
                            onClick = akcija,
                            modifier = Modifier.weight(1f).height(96.dp),
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (vozac) Color(0xFFFFC400) else Color(0xFF1E6BFF),
                                contentColor = if (vozac) CRNA else Color.White
                            )
                        ) {
                            Text(natpis, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                        }
                    }
                }
                IzgledEkrana.KLASICAN -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    EkOkruglo(
                        ikona = EkIkonaTip.MIK,
                        naslov = "VOZAČ\nSTART",
                        broj = brojVozac,
                        naKlik = naVoznju,
                        modifier = Modifier.weight(1f),
                        aktivno = porekloAktivne == "V"
                    )
                    EkOkruglo(
                        ikona = EkIkonaTip.NAV,
                        naslov = "BAZA\nSTART",
                        broj = brojDispecar,
                        naKlik = naPoPutnika,
                        modifier = Modifier.weight(1f),
                        aktivno = porekloAktivne == "D"
                    )
                }
            }
        }

        if (imaDozvolu || voznje.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (imaDozvolu) {
                    EkVelikoDugme(
                        ikona = EkIkonaTip.CENA,
                        tekst = stringResource(
                            if (cekaCenu) R.string.dugme_cena_ceka else R.string.dugme_cena
                        ),
                        pozadina = if (cekaCenu) ZLATNA else EK_PLAVA_POZ,
                        bojaTeksta = if (cekaCenu) CRNA else EK_TEKST,
                        bojaIkone = if (cekaCenu) CRNA else EK_PLAVA,
                        bojaOkvira = if (cekaCenu) ZLATNA else EK_PLAVA,
                        visina = 64.dp,
                        slovo = 13.sp,
                        naKlik = naCenu,
                        modifier = Modifier.weight(1f),
                        uspravno = true
                    )
                }
                DugmeCekanje(naCekanje, Modifier.weight(1f))
                if (voznje.isNotEmpty()) {
                    EkVelikoDugme(
                        ikona = EkIkonaTip.NAV,
                        tekst = "NAVIGACIJA",
                        pozadina = EK_PLAVA_POZ,
                        bojaTeksta = EK_TEKST,
                        bojaIkone = EK_PLAVA,
                        bojaOkvira = EK_PLAVA,
                        visina = 64.dp,
                        slovo = 13.sp,
                        naKlik = naNavigaciju,
                        modifier = Modifier.weight(1f),
                        uspravno = true
                    )
                }
            }
        }

        if (moguPonistiti) {
            EkVelikoDugme(
                ikona = EkIkonaTip.PONISTI,
                tekst = "PONIŠTI",
                pozadina = EK_ZLATNA_POZ,
                bojaTeksta = EK_TEKST,
                bojaIkone = ZLATNA,
                bojaOkvira = ZLATNA,
                visina = 52.dp,
                slovo = 17.sp,
                naKlik = naPonisti,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (pregledni) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EkPlocica(EkIkonaTip.OLOVKA, "Upiši ručno", naRucno, Modifier.weight(1f), zlatniOkvir = true)
                EkPlocica(EkIkonaTip.LISTA, "Meni", { meni = true }, Modifier.weight(1f), zlatniOkvir = true)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EkPlocica(EkIkonaTip.OLOVKA, "Upiši ručno", naRucno, Modifier.weight(1f), zlatniOkvir = sweet)
                EkPlocica(EkIkonaTip.PIN, "Cene sela", naCeneSela, Modifier.weight(1f), zlatniOkvir = sweet)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EkPlocica(EkIkonaTip.ISPIS, "Popis", naPopis, Modifier.weight(1f), zlatniOkvir = sweet)
                EkPlocica(EkIkonaTip.SAT, "Istorija", naIstoriju, Modifier.weight(1f), zlatniOkvir = sweet)
            }
            EkPlocica(EkIkonaTip.LISTA, "Podešavanje", naPodesavanje, Modifier.fillMaxWidth(), zlatniOkvir = sweet)
        }

        MeracKartica(naUsao, naKraj)

        // Vožnje u smeni.
        if (voznje.isEmpty()) {
            Text(
                text = stringResource(R.string.label_nema_voznji),
                fontSize = 18.sp,
                color = ZLATNA
            )
        } else {
            Text(
                text = "VOŽNJE U SMENI",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = EK_BLEDO,
                modifier = Modifier.fillMaxWidth()
            )
            // Završena vožnja (ima cenu) je kratak red. Dodir otvara celu karticu.
            var otvorena by remember { mutableStateOf<Long?>(null) }
            voznje.forEach { v ->
                val zavrsena = v.cena != null
                if (zavrsena) {
                    RedZavrseneVoznje(v, otvorena == v.vremeUnosa) {
                        otvorena = if (otvorena == v.vremeUnosa) null else v.vremeUnosa
                    }
                }
                if (!zavrsena || otvorena == v.vremeUnosa) {
                    EkKarticaVoznje(
                        v,
                        v.broj == brojPoslednje,
                        naUpisiCenu = { naCenuVoznje(v) },
                        naObrisi = { naObrisiVoznju(v) },
                        naIspraviCenu = { naIspraviCenu(v) },
                        siroko = pregledni
                    )
                }
            }
            Button(
                onClick = naZavrsiDan,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EK_CRVENA,
                    contentColor = Color(0xFFFFF4D6)
                )
            ) {
                Text(
                    text = "ZAVRŠI DAN",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
            }
        }

        // Tehnički podaci, sitno na dnu.
        Text(
            text = stringResource(R.string.label_poslednje) + " " +
                (poslednje?.tekst ?: stringResource(R.string.label_nista)),
            fontSize = 13.sp,
            color = EK_BLEDO,
            textAlign = TextAlign.Center
        )
        val pouzdanost = poslednje?.pouzdanost
        if (pouzdanost != null) {
            Text(
                text = "Pouzdanost: ${(pouzdanost * 100).toInt()}%",
                fontSize = 12.sp,
                color = EK_BLEDO
            )
        }
        if (poslednjaGreska.isNotEmpty()) {
            Text(
                text = stringResource(R.string.label_greska) + " " + poslednjaGreska,
                fontSize = 13.sp,
                color = ZLATNA,
                textAlign = TextAlign.Center
            )
        }
        if (!pregledni) {
            Text(
                text = stringResource(R.string.label_offline_servis) + " " +
                    stringResource(
                        if (offlineServis) R.string.offline_postoji else R.string.offline_ne_postoji
                    ),
                fontSize = 12.sp,
                color = EK_BLEDO,
                textAlign = TextAlign.Center
            )
            if (govorOpis.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.label_govor) + " " + govorOpis,
                    fontSize = 12.sp,
                    color = EK_BLEDO,
                    textAlign = TextAlign.Center
                )
            }
        }
        PotpisJedanRed(
            tekst = "Aplikaciju napravili Zoran Marić & Claude",
            modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)
        )
    }
    Box(modifier = Modifier.fillMaxSize()) {
    if (sweet) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CRNA)
                .verticalScroll(skrol)
        ) {
            SweetVrh(
                imaStart = imaDozvolu && !stalnoSlusanje,
                brojVozac = brojVozac,
                brojDispecar = brojDispecar,
                porekloAktivne = porekloAktivne,
                naVoznju = naVoznju,
                naPoPutnika = naPoPutnika
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = sadrzaj
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CRNA)
                .verticalScroll(skrol)
                .padding(horizontal = if (pregledni) 14.dp else 20.dp, vertical = if (pregledni) 8.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (pregledni) 8.dp else 14.dp),
            content = sadrzaj
        )
    }
    // Malo dugme "na vrh": pojavi se kad se spusti niže i odmah vraća na početak, ništa ne briše.
    if (skrol.value > 800) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 84.dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(ZLATNA.copy(alpha = 0.92f))
                .clickable { korutina.launch { skrol.scrollTo(0) } },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▲",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = CRNA
            )
        }
    }
    }
}

/** Potpis zlatnim običnim slovima u jednom redu. Slova se smanje taman toliko da red stane na ekran. */
@Composable
private fun PotpisJedanRed(tekst: String, modifier: Modifier = Modifier) {
    var velicina by remember { mutableStateOf(14f) }
    Text(
        text = tekst,
        fontSize = velicina.sp,
        color = ZLATNA,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { rezultat ->
            if (rezultat.didOverflowWidth && velicina > 8f) {
                velicina -= 0.5f
            }
        },
        modifier = modifier
    )
}

/**
 * Krug smene: zelen kad ta smena radi, crven kad ne radi. Broj je crn i zadebljan,
 * a ispod kruga sitnim slovima piše "smena".
 */
@Composable
private fun SmenaKrug(broj: Int, radi: Boolean, naPritisak: () -> Unit) {
    val boja = if (radi) Color(0xFF43A047) else Color(0xFFE53935)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(boja)
                .clickable(onClick = naPritisak),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = broj.toString(),
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.Black
            )
        }
        Text(
            text = "smena",
            fontSize = 11.sp,
            color = Color(0xFFBDBDBD)
        )
    }
}

/** Broj, adresa i cena. Zeleni okvir je naplaćena, crvena slova su neplaćena vožnja. */
@Composable
private fun RedZavrseneVoznje(v: Voznja, otvorena: Boolean, naKlik: () -> Unit) {
    val placeno = Dug.jePlacenoNaknadno(v)
    val boja = if (Dug.jeDug(v)) Color(0xFFFF4D4D) else Color.White
    val oblik = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(oblik)
            .background(EK_POVRSINA)
            .border(
                if (placeno || Dug.jeDug(v)) 2.dp else 1.dp,
                if (placeno) Color(0xFF4CAF50) else if (Dug.jeDug(v)) Color(0xFFFF4D4D) else EK_OKVIR,
                oblik
            )
            .clickable { naKlik() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${v.broj}.", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ZLATNA)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            v.adresa,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = boja,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("${v.cena} RSD", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = boja, maxLines = 1)
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (otvorena) "▲" else "▼", fontSize = 12.sp, color = EK_BLEDO)
    }
}
