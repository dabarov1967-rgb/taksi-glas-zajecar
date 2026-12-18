package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val ZLATNA_CV = Color(0xFFFFC400)
private val CRNA_CV = Color(0xFF000000)
private val TEKST_CV = Color(0xFFF3EFE4)
private val CRVENA_CV = Color(0xFFEF5350)
private val DIJALOG_CV = Color(0xFF1A1A1A)

@Composable
private fun poljeBojeCena() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_CV,
    unfocusedTextColor = ZLATNA_CV,
    focusedBorderColor = ZLATNA_CV,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_CV,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_CV
)

/**
 * Ručni unos cene za vožnju iz spiska koja još nema cenu.
 * Glasovna komanda i dugme CENA rade kao i pre.
 * naUpisi vraća poruku o grešci ili null ako je cena upisana.
 */
@Composable
fun CenaVoznjeDijalog(
    broj: Int,
    adresa: String,
    naUpisi: (String) -> String?,
    naZatvori: () -> Unit
) {
    var cena by remember { mutableStateOf("") }
    var greska by remember { mutableStateOf("") }
    val fokus = remember { FocusRequester() }

    // Kratka pauza da se polje prikaže, pa se otvara tastatura.
    LaunchedEffect(Unit) {
        delay(200)
        fokus.requestFocus()
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_CV,
        titleContentColor = ZLATNA_CV,
        textContentColor = TEKST_CV,
        title = { Text(text = "Cena za vožnju $broj") },
        text = {
            Column {
                Text(text = adresa, fontSize = 20.sp, color = TEKST_CV)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = cena,
                    onValueChange = { novo ->
                        cena = novo.filter { c -> c.isDigit() }
                        greska = ""
                    },
                    label = { Text("Cena (RSD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBojeCena(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(fokus)
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = CRVENA_CV)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val poruka = naUpisi(cena)
                    if (poruka == null) naZatvori() else greska = poruka
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_CV,
                    contentColor = CRNA_CV
                )
            ) {
                Text(text = "UPIŠI CENU", fontSize = 18.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_CV)
            }
        }
    )
}
