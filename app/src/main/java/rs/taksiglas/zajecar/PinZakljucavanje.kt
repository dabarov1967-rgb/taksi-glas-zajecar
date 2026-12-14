package rs.taksiglas.zajecar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PIN_ZLATNA = Color(0xFFFFC400)
private val PIN_DIJALOG = Color(0xFF1A1A1A)
private val PIN_CRVENA = Color(0xFFEF5350)

/**
 * PIN za otključavanje završenih dana u istoriji. Isti je za sve dane.
 * Služi da se dan slučajno ne obriše ili ne izmeni, nije zaštita podataka.
 * Za promenu PIN-a menja se samo ova jedna vrednost.
 */
object PinIstorije {
    const val PIN: String = "2611"
    const val DUZINA: Int = 4

    fun jeIspravan(unos: String): Boolean = unos == PIN
}

/** Stanje dana u istoriji: zaključan, privremeno otključan ili još traje (nije završen). */
enum class StanjeKatanca { ZAKLJUCAN, OTKLJUCAN, U_TOKU }

/** Katanac nacrtan linijama: zatvoren kad je zaključan, otvoren kad nije. */
@Composable
fun Katanac(zakljucan: Boolean, boja: Color, modifier: Modifier = Modifier.size(28.dp)) {
    Canvas(modifier = modifier) {
        val sirina = size.width
        val visina = size.height
        val debljina = sirina * 0.1f

        drawRoundRect(
            color = boja,
            topLeft = Offset(sirina * 0.15f, visina * 0.45f),
            size = Size(sirina * 0.7f, visina * 0.5f),
            cornerRadius = CornerRadius(sirina * 0.1f, sirina * 0.1f)
        )

        val levo = sirina * 0.3f
        val desno = sirina * 0.7f
        val gore = if (zakljucan) visina * 0.07f else 0f
        val poluprecnik = (desno - levo) / 2f
        val sredinaLuka = gore + poluprecnik

        drawArc(
            color = boja,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(levo, gore),
            size = Size(desno - levo, poluprecnik * 2f),
            style = Stroke(width = debljina, cap = StrokeCap.Round)
        )
        drawLine(
            color = boja,
            start = Offset(levo, sredinaLuka),
            end = Offset(levo, visina * 0.45f),
            strokeWidth = debljina,
            cap = StrokeCap.Round
        )
        // Desna noga: kad je zaključan spaja se sa telom, kad je otključan ostaje kratka.
        val krajDesne = if (zakljucan) visina * 0.45f else sredinaLuka + visina * 0.1f
        drawLine(
            color = boja,
            start = Offset(desno, sredinaLuka),
            end = Offset(desno, krajDesne),
            strokeWidth = debljina,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun poljePin() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PIN_ZLATNA,
    unfocusedTextColor = PIN_ZLATNA,
    focusedBorderColor = PIN_ZLATNA,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = PIN_ZLATNA,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = PIN_ZLATNA
)

/** Prozor za upis PIN-a. naPotvrdi se poziva samo kad je PIN tačan. */
@Composable
fun PinDijalog(
    nazivDana: String,
    naPotvrdi: () -> Unit,
    naZatvori: () -> Unit
) {
    var unos by remember { mutableStateOf("") }
    var greska by remember { mutableStateOf("") }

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
        containerColor = PIN_DIJALOG,
        titleContentColor = PIN_ZLATNA,
        textContentColor = PIN_ZLATNA,
        title = { Text(text = "Dan je zaključan") },
        text = {
            Column {
                Text(text = nazivDana, fontSize = 18.sp, color = PIN_ZLATNA)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Upiši PIN od ${PinIstorije.DUZINA} cifre da otvoriš ovaj dan.",
                    fontSize = 15.sp,
                    color = PIN_ZLATNA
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
                    colors = poljePin(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 15.sp, color = PIN_CRVENA)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { proveri(unos) }) {
                Text(text = "OTKLJUČAJ", fontSize = 18.sp, color = PIN_ZLATNA)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ODUSTANI", fontSize = 18.sp, color = PIN_ZLATNA)
            }
        }
    )
}
