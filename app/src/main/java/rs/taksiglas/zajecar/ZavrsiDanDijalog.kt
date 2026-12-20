package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_DAN = Color(0xFFFFC400)
private val CRNA_DAN = Color(0xFF000000)
private val CRVENA_DAN = Color(0xFFEF5350)
private val DIJALOG_DAN = Color(0xFF1A1A1A)

/**
 * Prvo traži PIN (isti kao za istoriju), pa prikazuje presek dana sa potvrdom dodirom. Dan se zatvara tek kad se pritisne DA, ZAVRŠI.
 */
@Composable
fun ZavrsiDanDijalog(
    brojVoznji: Int,
    ukupno: Int,
    bezCene: Int,
    neplaceno: Int = 0,
    neplacenoIznos: Int = 0,
    naZavrsi: () -> Unit,
    naZatvori: () -> Unit
) {
    var otkljucano by remember { mutableStateOf(false) }
    if (!otkljucano) {
        PinDijalog(
            nazivDana = "Dugme ZAVRŠI DAN",
            naPotvrdi = { otkljucano = true },
            naZatvori = naZatvori
        )
        return
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_DAN,
        titleContentColor = ZLATNA_DAN,
        textContentColor = ZLATNA_DAN,
        title = { Text(text = "Završi dan?") },
        text = {
            Column {
                Text(text = "Vožnji: $brojVoznji", fontSize = 22.sp, color = ZLATNA_DAN)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "Ukupno: $ukupno RSD", fontSize = 26.sp, color = ZLATNA_DAN)
                if (bezCene > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Bez cene: $bezCene (nisu u zbiru)",
                        fontSize = 18.sp,
                        color = CRVENA_DAN
                    )
                }
                if (neplaceno > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Nije označeno kao plaćeno: $neplaceno" +
                            (if (neplacenoIznos > 0) " ($neplacenoIznos RSD)" else "") +
                            ", nije u zbiru",
                        fontSize = 18.sp,
                        color = CRVENA_DAN
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = naZavrsi,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CRVENA_DAN,
                    contentColor = CRNA_DAN
                )
            ) {
                Text(text = "DA, ZAVRŠI", fontSize = 18.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "NE", fontSize = 16.sp, color = ZLATNA_DAN)
            }
        }
    )
}
