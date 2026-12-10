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

    private var dozvolaVecTrazena = false
    private val glavna = Handler(Looper.getMainLooper())
    private val postavke by lazy {
        getSharedPreferences("taksi_glas_postavke", Context.MODE_PRIVATE)
    }
    private lateinit var kontroler: SpeechController
    private lateinit var govor: AndroidGovor
    private var skladiste: SkladisteSqlite? = null
    private var upravljac: UpravljacVoznji? = null

    private val trazenjeDozvole = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { odobreno ->
        imaDozvolu = odobreno
        if (odobreno) {
            trajnoOdbijeno = false
            if (ekran == EkranTip.GLAVNI) kontroler.pocni()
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
                            naObrisi = { obrisiIzIstorije(it) }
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
                            naVoznju = { kontroler.slusajSada() },
                            naCenu = { pritisnutoDugmeCena() },
                            naZavrsiDan = { pritisnutoZavrsiDan() },
                            naIstoriju = { otvoriIstoriju() },
                            naCeneSela = { otvoriCene() },
                            naStalno = { promeniStalno(it) }
                        )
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
            if (ekran == EkranTip.GLAVNI) kontroler.pocni()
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
            }
        )
    }

    private fun obradi(rezultat: Prepoznato) {
        poslednje = rezultat
        try {
            upravljac?.naRezultat(rezultat)
        } catch (e: Exception) {
            poslednjaGreska = "Greška u obradi: ${e.message}"
        }
    }

    /** Dugme CENA: sledeći izgovoreni iznos je cena najstarije vožnje bez cene. */
    private fun pritisnutoDugmeCena() {
        val u = upravljac ?: return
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

    /** Dugme ZAVRŠI DAN: isto kao glasom "završi dan", pita "da ili ne" pre zatvaranja. */
    private fun pritisnutoZavrsiDan() {
        val u = upravljac ?: return
        try {
            u.pocniZavrsetakDana()
        } catch (e: Exception) {
            poslednjaGreska = "Greška: ${e.message}"
        }
        cekaCenu = u.cekaCenu
    }

    private fun promeniStalno(vrednost: Boolean) {
        stalnoSlusanje = vrednost
        postavke.edit().putBoolean(KLJUC_STALNO, vrednost).apply()
        kontroler.postaviStalno(vrednost)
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
