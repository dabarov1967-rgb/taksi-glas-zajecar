package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_KOM = Color(0xFFFFC400)
private val CRNA_KOM = Color(0xFF000000)
private val DIJALOG_KOM = Color(0xFF1A1A1A)

/** Spisak komandi koje aplikacija stvarno razume: naslov i primer. */
private val SPISAK_KOMANDI = listOf(
    "Nova vožnja" to "nova vožnja Durmitorska 62",
    "Cena (najstarija vožnja bez cene)" to "cena petsto dinara",
    "Cena za određenu vožnju" to "promeni cenu vožnja 3 na 450",
    "Ukupno za dan" to "napravi total",
    "Broj vožnji" to "koliko imam vožnji",
    "Kraj vožnje sada" to "gotovo",
    "Promena kraja vožnje" to "promeni kraj vožnje 3 na 14:30",
    "Ispravka adrese" to "ispravi poslednju adresu",
    "Brisanje vožnje" to "obriši poslednju vožnju",
    "Završetak dana" to "završi dan"
)

/**
 * Prozor sa glasovnim komandama: dugme za slušanje jedne komande
 * i spisak svih komandi koje aplikacija razume.
 */
@Composable
fun KomandeDijalog(
    slusa: Boolean,
    poslednjeCuo: String,
    naSlusaj: () -> Unit,
    naZatvori: () -> Unit
) {
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_KOM,
        titleContentColor = ZLATNA_KOM,
        textContentColor = ZLATNA_KOM,
        title = { Text(text = "Glasovne komande") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Button(
                    onClick = naSlusaj,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (slusa) ZLATNA_KOM else Color(0xFF0D47A1),
                        contentColor = if (slusa) CRNA_KOM else ZLATNA_KOM
                    )
                ) {
                    Text(
                        text = if (slusa) "SLUŠAM..." else "SLUŠAJ KOMANDU",
                        fontSize = 16.sp,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (poslednjeCuo.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = "Čuo sam:", fontSize = 14.sp, color = ZLATNA_KOM)
                    Text(text = poslednjeCuo, fontSize = 20.sp, color = ZLATNA_KOM)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Šta možeš da kažeš:", fontSize = 16.sp, color = ZLATNA_KOM)
                for ((naslov, primer) in SPISAK_KOMANDI) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = naslov, fontSize = 16.sp, color = ZLATNA_KOM)
                    Text(text = "„$primer“", fontSize = 18.sp, color = ZLATNA_KOM)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_KOM)
            }
        }
    )
}
