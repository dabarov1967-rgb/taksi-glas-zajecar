package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val ZLATNA_GLAS = Color(0xFFFFC400)
private val CRNA_GLAS = Color(0xFF000000)
private val DIJALOG_GLAS = Color(0xFF1A1A1A)

private const val NAJSPORIJE = 0.5f
private const val NAJBRZE = 1.6f
private const val KORAK = 0.1f
private const val NAJTISE = 10
private const val NAJGLASNIJE = 100
private const val KORAK_JACINE = 10

/**
 * Prozor za izbor glasa kojim aplikacija govori i brzine govora.
 * Klik na glas ga odmah bira i izgovara probu.
 */
@Composable
fun GlasDijalog(
    glasovi: List<GlasOpis>,
    izabran: String?,
    brzina: Float,
    jacina: Int,
    naIzaberi: (String) -> Boolean,
    naBrzinu: (Float) -> Unit,
    naJacinu: (Int) -> Unit,
    naProbaj: () -> Unit,
    naPodrazumevano: () -> Unit,
    naZatvori: () -> Unit
) {
    var izabranLokalno by remember { mutableStateOf(izabran) }
    var brzinaLokalno by remember { mutableStateOf(brzina) }
    var jacinaLokalno by remember { mutableStateOf(jacina) }
    var poruka by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_GLAS,
        titleContentColor = ZLATNA_GLAS,
        textContentColor = ZLATNA_GLAS,
        title = { Text(text = "Glas govora") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Dodirni glas da ga izabereš. Odmah ćeš čuti probu.",
                    fontSize = 15.sp,
                    color = ZLATNA_GLAS
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (glasovi.isEmpty()) {
                    Text(
                        text = "Telefon trenutno ne nudi nijedan glas. Probaj kasnije ili " +
                            "proveri podešavanja govora u telefonu.",
                        fontSize = 16.sp,
                        color = ZLATNA_GLAS
                    )
                }
                for (glas in glasovi) {
                    val jeIzabran = glas.ime == izabranLokalno
                    Button(
                        onClick = {
                            if (naIzaberi(glas.ime)) {
                                izabranLokalno = glas.ime
                                poruka = ""
                                naProbaj()
                            } else {
                                poruka = "Telefon ne prihvata taj glas."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (jeIzabran) ZLATNA_GLAS else Color(0xFF333333),
                            contentColor = if (jeIzabran) CRNA_GLAS else ZLATNA_GLAS
                        )
                    ) {
                        Text(
                            text = if (jeIzabran) glas.naslov + "  [izabran]" else glas.naslov,
                            fontSize = 16.sp,
                            fontWeight = if (jeIzabran) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (poruka.isNotEmpty()) {
                    Text(text = poruka, fontSize = 15.sp, color = ZLATNA_GLAS)
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Brzina govora",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZLATNA_GLAS
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = {
                            val nova = brzinaLokalno - KORAK
                            brzinaLokalno = ((maxOf(nova, NAJSPORIJE)) * 10f).roundToInt() / 10f
                            naBrzinu(brzinaLokalno)
                            naProbaj()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF333333),
                            contentColor = ZLATNA_GLAS
                        )
                    ) {
                        Text(text = "SPORIJE", fontSize = 15.sp)
                    }
                    Text(
                        text = brzinaLokalno.toString(),
                        fontSize = 20.sp,
                        color = ZLATNA_GLAS,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            val nova = brzinaLokalno + KORAK
                            brzinaLokalno = ((minOf(nova, NAJBRZE)) * 10f).roundToInt() / 10f
                            naBrzinu(brzinaLokalno)
                            naProbaj()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF333333),
                            contentColor = ZLATNA_GLAS
                        )
                    ) {
                        Text(text = "BRŽE", fontSize = 15.sp)
                    }
                }
                Text(
                    text = "1.0 je normalna brzina.",
                    fontSize = 14.sp,
                    color = ZLATNA_GLAS
                )

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Jačina glasa",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZLATNA_GLAS
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = {
                            jacinaLokalno = maxOf(jacinaLokalno - KORAK_JACINE, NAJTISE)
                            naJacinu(jacinaLokalno)
                            naProbaj()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF333333),
                            contentColor = ZLATNA_GLAS
                        )
                    ) {
                        Text(text = "TIŠE", fontSize = 15.sp)
                    }
                    Text(
                        text = "$jacinaLokalno%",
                        fontSize = 20.sp,
                        color = ZLATNA_GLAS,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            jacinaLokalno = minOf(jacinaLokalno + KORAK_JACINE, NAJGLASNIJE)
                            naJacinu(jacinaLokalno)
                            naProbaj()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF333333),
                            contentColor = ZLATNA_GLAS
                        )
                    ) {
                        Text(text = "GLASNIJE", fontSize = 15.sp)
                    }
                }
                Text(
                    text = "100% je najglasnije. Aplikacija sama podešava zvuk medija " +
                        "na telefonu na ovu jačinu kad govori.",
                    fontSize = 14.sp,
                    color = ZLATNA_GLAS
                )

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = naProbaj,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0D47A1),
                        contentColor = ZLATNA_GLAS
                    )
                ) {
                    Text(text = "PROBAJ GLAS", fontSize = 17.sp)
                }
                TextButton(
                    onClick = {
                        naPodrazumevano()
                        izabranLokalno = null
                        poruka = ""
                    }
                ) {
                    Text(text = "VRATI PODRAZUMEVANI GLAS", fontSize = 15.sp, color = ZLATNA_GLAS)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_GLAS)
            }
        }
    )
}
