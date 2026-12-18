package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val ZLATNA_PP = Color(0xFFFFC400)
private val DIJALOG_PP = Color(0xFF1A1A1A)
private val CRVENA_PP = Color(0xFFEF5350)

@Composable
private fun poljePinPonisti() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_PP,
    unfocusedTextColor = ZLATNA_PP,
    focusedBorderColor = ZLATNA_PP,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_PP,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_PP
)

/**
 * PIN pre dugmeta PONIŠTI, da se vožnja ne poništi slučajno.
 * Koristi isti PIN kao istorija (PinIstorije). naPotvrdi se poziva samo kad je PIN tačan.
 */
@Composable
fun PinPonistiDijalog(
    naPotvrdi: () -> Unit,
    naZatvori: () -> Unit
) {
    var unos by remember { mutableStateOf("") }
    var greska by remember { mutableStateOf("") }
    val fokus = remember { FocusRequester() }

    // Kratka pauza da se polje prikaže, pa se otvara tastatura.
    LaunchedEffect(Unit) {
        delay(200)
        fokus.requestFocus()
    }

    fun proveri(vrednost: String) {
        if (PinIstorije.jeIspravan(vrednost)) {
            naPotvrdi()
        } else {
            unos = ""
            greska = "Pogrešan PIN. Probaj ponovo."
        }
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_PP,
        titleContentColor = ZLATNA_PP,
        textContentColor = ZLATNA_PP,
        title = { Text(text = "Poništi") },
        text = {
            Column {
                Text(
                    text = "Upiši PIN od ${PinIstorije.DUZINA} cifre da poništiš poslednju radnju.",
                    fontSize = 15.sp,
                    color = ZLATNA_PP
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = unos,
                    onValueChange = { novo ->
                        val cifre = novo.filter { it.isDigit() }.take(PinIstorije.DUZINA)
                        unos = cifre
                        greska = ""
                        if (cifre.length == PinIstorije.DUZINA) proveri(cifre)
                    },
                    label = { Text("PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = poljePinPonisti(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(fokus)
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 15.sp, color = CRVENA_PP)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { proveri(unos) }) {
                Text(text = "PONIŠTI", fontSize = 18.sp, color = ZLATNA_PP)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ODUSTANI", fontSize = 18.sp, color = ZLATNA_PP)
            }
        }
    )
}
