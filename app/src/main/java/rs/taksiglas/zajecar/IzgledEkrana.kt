package rs.taksiglas.zajecar

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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

/** Izgledi glavnog ekrana. Novi se dodaju u ovaj spisak. */
enum class IzgledEkrana(val kljuc: String, val naziv: String, val opis: String) {
    SWEET(
        "sweet",
        "Taksi Sweet",
        "Slika taksija i grada, logo i sjajni krugovi VOZAČ START i DISPEČAR START."
    ),
    KLASICAN(
        "klasican",
        "Klasičan",
        "Crno i zlatno. Okrugli dugmići VOZAČ START i DISPEČAR START sa brojem vožnji."
    ),
    PREGLEDNI(
        "pregledni",
        "Pregledni",
        "Bez velike slike. Sve za vožnju na jednom ekranu, ostalo je u dugmetu MENI."
    ),
    NOCNI(
        "nocni",
        "Noćni",
        "Tamno plava, ljubičasta i mint boja. Za noćnu smenu."
    ),
    SVETLI(
        "svetli",
        "Svetli",
        "Bela pozadina, START dugmad dole. Za dan i sunce."
    )
}

/** Čuva izabrani izgled među postavkama aplikacije. */
object IzgledPostavka {
    private const val KLJUC = "izgled_ekrana"

    fun ucitaj(postavke: SharedPreferences): IzgledEkrana {
        val sacuvan = postavke.getString(KLJUC, null)
        return IzgledEkrana.values().firstOrNull { it.kljuc == sacuvan } ?: IzgledEkrana.SWEET
    }

    fun sacuvaj(postavke: SharedPreferences, izgled: IzgledEkrana) {
        postavke.edit().putString(KLJUC, izgled.kljuc).apply()
    }
}

private val ZLATNA_IZ = Color(0xFFFFC400)
private val CRNA_IZ = Color(0xFF000000)
private val DIJALOG_IZ = Color(0xFF1A1A1A)
private val DUGME_IZ = Color(0xFF333333)

/** Prozor za izbor izgleda ekrana. Izbor se odmah čuva i primenjuje. */
@Composable
fun IzgledDijalog(
    izabran: IzgledEkrana,
    naIzaberi: (IzgledEkrana) -> Unit,
    naZatvori: () -> Unit
) {
    var trenutni by remember { mutableStateOf(izabran) }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_IZ,
        titleContentColor = ZLATNA_IZ,
        textContentColor = ZLATNA_IZ,
        title = { Text(text = "Izgled ekrana") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                IzgledEkrana.values().forEach { izgled ->
                    val jeIzabran = izgled == trenutni
                    Button(
                        onClick = {
                            trenutni = izgled
                            naIzaberi(izgled)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (jeIzabran) ZLATNA_IZ else DUGME_IZ,
                            contentColor = if (jeIzabran) CRNA_IZ else ZLATNA_IZ
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = izgled.naziv + if (jeIzabran) "  ✓" else "",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = izgled.opis,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_IZ)
            }
        }
    )
}
