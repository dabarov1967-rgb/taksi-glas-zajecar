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
import androidx.compose.material3.Text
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

    private var dozvolaVecTrazena = false
    private val glavna = Handler(Looper.getMainLooper())
    private val postavke by lazy {
        getSharedPreferences("taksi_glas_postavke", Context.MODE_PRIVATE)
    }
    private lateinit var kontroler: SpeechController
    private lateinit var govor: AndroidGovor
    private var upravljac: UpravljacVoznji? = null

    private val trazenjeDozvole = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { odobreno ->
        imaDozvolu = odobreno
        if (odobreno) {
            trajnoOdbijeno = false
            kontroler.pocni()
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
            val novi = UpravljacVoznji(
                govor = govor,
                skladiste = SkladisteSqlite(this),
                sat = { System.currentTimeMillis() },
                naPromena = {
                    upravljac?.let {
                        voznje = it.voznje
                        cekaCenu = it.cekaCenu
                    }
                }
            )
            upravljac = novi
            voznje = novi.voznje
        } catch (e: Exception) {
            poslednjaGreska = "Ne mogu da otvorim bazu vožnji: ${e.message}"
        }

        offlineServis = SpeechController.offlineServisPostoji(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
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
                        naStalno = { promeniStalno(it) }
                    )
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
            kontroler.pocni()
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

    private fun promeniStalno(vrednost: Boolean) {
        stalnoSlusanje = vrednost
        postavke.edit().putBoolean(KLJUC_STALNO, vrednost).apply()
        kontroler.postaviStalno(vrednost)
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
    naStalno: (Boolean) -> Unit
) {
    val bojaIndikatora = when (stanje) {
        Stanje.MIRUJE -> Color(0xFF9E9E9E)
        Stanje.SLUSA -> Color(0xFF2E7D32)
        Stanje.OBRADJUJE -> Color(0xFFF57C00)
        Stanje.GOVORI -> Color(0xFF1565C0)
        Stanje.GRESKA, Stanje.BEZ_DOZVOLE, Stanje.NEDOSTUPNO -> Color(0xFFC62828)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.ekran_naslov),
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.ekran_podnaslov),
            fontSize = 16.sp,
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
            textAlign = TextAlign.Center
        )

        if (!imaDozvolu) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = naDozvolu) {
                Text(text = stringResource(R.string.dugme_dozvola), fontSize = 20.sp)
            }
        } else {
            if (!stalnoSlusanje) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = naVoznju,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(text = stringResource(R.string.dugme_voznja), fontSize = 32.sp)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = naCenu,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cekaCenu) Color(0xFFF57C00) else Color(0xFF1565C0)
                )
            ) {
                Text(
                    text = stringResource(
                        if (cekaCenu) R.string.dugme_cena_ceka else R.string.dugme_cena
                    ),
                    fontSize = 32.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(text = stringResource(R.string.label_stalno), fontSize = 16.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Switch(checked = stalnoSlusanje, onCheckedChange = naStalno)
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.label_voznje) + " " + voznje.size +
                "     " + stringResource(R.string.label_ukupno) + " " + ukupno + " RSD",
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )

        if (voznje.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = stringResource(R.string.label_nema_voznji), fontSize = 18.sp)
        } else {
            for (v in voznje) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${v.broj}. ${v.adresa}",
                    fontSize = 26.sp,
                    textAlign = TextAlign.Center
                )
                val pocetak = vremeTekst(v.vremeUnosa)
                val kraj = v.vremeZavrsetka?.let { vremeTekst(it) } ?: "..."
                val cena = v.cena?.let { "$it RSD" } ?: "cena: čeka"
                Text(
                    text = "$pocetak – $kraj  ·  $cena",
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = stringResource(R.string.label_poslednje), fontSize = 16.sp)
        Text(
            text = poslednje?.tekst ?: stringResource(R.string.label_nista),
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )

        val pouzdanost = poslednje?.pouzdanost
        if (pouzdanost != null) {
            Text(
                text = "Pouzdanost: ${(pouzdanost * 100).toInt()}%",
                fontSize = 16.sp
            )
        }

        if (poslednjaGreska.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.label_greska), fontSize = 14.sp)
            Text(text = poslednjaGreska, fontSize = 16.sp, textAlign = TextAlign.Center)
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.label_offline_servis) + " " +
                stringResource(
                    if (offlineServis) R.string.offline_postoji else R.string.offline_ne_postoji
                ),
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        if (govorOpis.isNotEmpty()) {
            Text(
                text = stringResource(R.string.label_govor) + " " + govorOpis,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
