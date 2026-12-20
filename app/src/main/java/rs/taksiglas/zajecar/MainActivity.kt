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

/** Boje novog izgleda početnog ekrana. */
private val EK_POVRSINA = Color(0xFF151518)
private val EK_OKVIR = Color(0xFF2B2B30)
private val EK_TEKST = Color(0xFFF3EFE4)
private val EK_BLEDO = Color(0xFFA19E94)
private val EK_PLAVA = Color(0xFF5AA2FF)
private val EK_PLAVA_POZ = Color(0xFF0E1B33)
private val EK_CRVENA = Color(0xFFB71C1C)
private val EK_ZLATNA_POZ = Color(0xFF1B1807)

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
    private var pinPonisti by mutableStateOf(false)
    private var obrisiVoznjaBroj by mutableStateOf<Int?>(null)
    private var zavrsiDanProzor by mutableStateOf(false)
    private var vratiOpis by mutableStateOf<String?>(null)
    private var popisProzor by mutableStateOf(false)
    private var glasProzor by mutableStateOf(false)
    private var uputstvoProzor by mutableStateOf(false)
    private var podesavanjeProzor by mutableStateOf(false)
    private var izgledProzor by mutableStateOf(false)
    private var izgled by mutableStateOf(IzgledEkrana.KLASICAN)
    private var glasLista by mutableStateOf<List<GlasOpis>>(emptyList())
    private var komandeProzor by mutableStateOf(false)
    private var komandaRezim = false

    /** Posle same reči „Piši“ (u stalnom slušanju) sledeća rečenica je komanda ili adresa. */
    private var cekaKomanduPosleBudjenja = false
    private var budjenjeIstice = 0L
    private var popisPodaci by mutableStateOf(PopisPodaci())
    private var popisOznaka: String? = null
    private var popisPazar by mutableStateOf(0)
    private var popisNeplaceno by mutableStateOf(0)

    private var dozvolaVecTrazena
