package rs.taksiglas.zajecar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

class MainActivity : ComponentActivity() {

    private var stanje by mutableStateOf(Stanje.MIRUJE)
    private var poslednje by mutableStateOf<Prepoznato?>(null)
    private var poslednjaGreska by mutableStateOf("")
    private var imaDozvolu by mutableStateOf(false)
    private var trajnoOdbijeno by mutableStateOf(false)
    private var offlineServis by mutableStateOf(false)

    private var dozvolaVecTrazena = false
    private lateinit var kontroler: SpeechController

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
            naRezultat = { poslednje = it },
            naGresku = { poslednjaGreska = it }
        )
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
                        naDozvolu = { traziIliOtvoriPostavke() }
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
        kontroler.zaustavi()
        super.onDestroy()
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
}

@Composable
private fun Ekran(
    stanje: Stanje,
    poslednje: Prepoznato?,
    poslednjaGreska: String,
    imaDozvolu: Boolean,
    offlineServis: Boolean,
    naDozvolu: () -> Unit
) {
    val bojaIndikatora = when (stanje) {
        Stanje.MIRUJE -> Color(0xFF9E9E9E)
        Stanje.SLUSA -> Color(0xFF2E7D32)
        Stanje.OBRADJUJE -> Color(0xFFF57C00)
        Stanje.GRESKA, Stanje.BEZ_DOZVOLE, Stanje.NEDOSTUPNO -> Color(0xFFC62828)
    }

    val tekstStanja = when (stanje) {
        Stanje.MIRUJE -> ""
        Stanje.SLUSA -> stringResource(R.string.status_slusam)
        Stanje.OBRADJUJE -> stringResource(R.string.status_obradjujem)
        Stanje.GRESKA -> stringResource(R.string.status_greska)
        Stanje.BEZ_DOZVOLE -> stringResource(R.string.status_bez_dozvole)
        Stanje.NEDOSTUPNO -> stringResource(R.string.status_nedostupno)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))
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

        Spacer(modifier = Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
                .background(bojaIndikatora)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = tekstStanja,
            fontSize = 26.sp,
            textAlign = TextAlign.Center
        )

        if (!imaDozvolu) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = naDozvolu) {
                Text(text = stringResource(R.string.dugme_dozvola), fontSize = 20.sp)
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = stringResource(R.string.label_poslednje),
            fontSize = 18.sp
        )
        Text(
            text = poslednje?.tekst ?: stringResource(R.string.label_nista),
            fontSize = 30.sp,
            textAlign = TextAlign.Center
        )

        val pouzdanost = poslednje?.pouzdanost
        if (pouzdanost != null) {
            Text(
                text = "Pouzdanost: ${(pouzdanost * 100).toInt()}%",
                fontSize = 18.sp
            )
        }
        if (poslednje != null && poslednje.alternative.isNotEmpty()) {
            Text(
                text = "Druge verzije: " + poslednje.alternative.joinToString(" | "),
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }

        if (poslednjaGreska.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = stringResource(R.string.label_greska), fontSize = 16.sp)
            Text(text = poslednjaGreska, fontSize = 18.sp, textAlign = TextAlign.Center)
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.label_offline_servis) + " " +
                stringResource(
                    if (offlineServis) R.string.offline_postoji else R.string.offline_ne_postoji
                ),
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}
