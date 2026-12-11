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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_RUCNO = Color(0xFFFFC400)
private val CRNA_RUCNO = Color(0xFF000000)
private val CRVENA_RUCNO = Color(0xFFEF5350)
private val DIJALOG_RUCNO = Color(0xFF1A1A1A)

@Composable
private fun poljeBojeRucno() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_RUCNO,
    unfocusedTextColor = ZLATNA_RUCNO,
    focusedBorderColor = ZLATNA_RUCNO,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_RUCNO,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_RUCNO
)

/**
 * Ručni unos vožnje kad nema glasa ili interneta.
 * naUpisi vraća poruku o grešci ili null ako je vožnja upisana.
 */
@Composable
fun RucniUnosDijalog(
    naUpisi: (String, String) -> String?,
    naZatvori: () -> Unit
) {
    var adresa by remember { mutableStateOf("") }
    var cena by remember { mutableStateOf("") }
    var greska by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_RUCNO,
        titleContentColor = ZLATNA_RUCNO,
        textContentColor = ZLATNA_RUCNO,
        title = { Text(text = "Ručni unos") },
        text = {
            Column {
                OutlinedTextField(
                    value = adresa,
                    onValueChange = { adresa = it },
                    label = { Text("Adresa") },
                    singleLine = true,
                    colors = poljeBojeRucno(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cena,
                    onValueChange = { novo -> cena = novo.filter { c -> c.isDigit() } },
                    label = { Text("Cena (RSD), nije obavezno") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBojeRucno(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = CRVENA_RUCNO)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val poruka = naUpisi(adresa, cena)
                    if (poruka == null) naZatvori() else greska = poruka
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_RUCNO,
                    contentColor = CRNA_RUCNO
                )
            ) {
                Text(text = "UPIŠI", fontSize = 18.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_RUCNO)
            }
        }
    )
}
