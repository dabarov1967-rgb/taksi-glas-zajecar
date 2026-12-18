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
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Promena datuma i vremena početka smene (oznake dana). */
object PromenaDatuma {

    private val OZNAKA: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val PRIKAZ: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    private val UZORAK = Regex("""^(\d{1,2})\.(\d{1,2})\.(\d{4})\.?\s+(\d{1,2})[:.](\d{2})$""")

    /** Oznaka dana iz teksta 17.12.2026 06:44. Vraća null ako tekst nije jasan datum. */
    fun oznaka(tekst: String): String? {
        val m = UZORAK.find(tekst.trim().replace(Regex("\\s+"), " ")) ?: return null
        return try {
            LocalDateTime.of(
                m.groupValues[3].toInt(),
                m.groupValues[2].toInt(),
                m.groupValues[1].toInt(),
                m.groupValues[4].toInt(),
                m.groupValues[5].toInt()
            ).format(OZNAKA)
        } catch (e: Exception) {
            null
        }
    }

    /** Predlog: datum i vreme prve vožnje u danu. */
    fun predlog(voznje: List<Voznja>, oznaka: String): String {
        val prva = voznje.minByOrNull { it.vremeUnosa }
        if (prva != null) {
            return Instant.ofEpochMilli(prva.vremeUnosa)
                .atZone(ZoneId.systemDefault()).format(PRIKAZ)
        }
        return IzmenaVoznje.lepaOznaka(oznaka)
    }
}

/** Prvo PIN, pa unos novog datuma. naPotvrdi vraća poruku o grešci ili null ako je uspelo. */
@Composable
fun PromenaDatumaDijalog(
    predlog: String,
    naPotvrdi: (String) -> String?,
    naZatvori: () -> Unit
) {
    var otkljucano by remember { mutableStateOf(false) }
    if (!otkljucano) {
        PinDijalog(
            nazivDana = "Promena datuma smene",
            naPotvrdi = { otkljucano = true },
            naZatvori = naZatvori
        )
        return
    }

    val zlatna = Color(0xFFFFC400)
    var tekst by remember { mutableStateOf(predlog) }
    var greska by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = zlatna,
        textContentColor = zlatna,
        title = { Text("Datum smene") },
        text = {
            Column {
                OutlinedTextField(
                    value = tekst,
                    onValueChange = {
                        tekst = it
                        greska = ""
                    },
                    label = { Text("Datum i vreme (npr. 17.12.2026 06:44)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = zlatna,
                        unfocusedTextColor = zlatna,
                        focusedBorderColor = zlatna,
                        unfocusedBorderColor = Color(0xFF8A7000),
                        focusedLabelColor = zlatna,
                        unfocusedLabelColor = Color(0xFFB39200),
                        cursorColor = zlatna
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Vožnje, cene i popis ove smene prelaze na novi datum.",
                    fontSize = 13.sp,
                    color = zlatna
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = Color(0xFFEF5350))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val poruka = naPotvrdi(tekst)
                    if (poruka == null) naZatvori() else greska = poruka
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = zlatna,
                    contentColor = Color.Black
                )
            ) { Text("PROMENI", fontSize = 18.sp) }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) { Text("OTKAŽI", fontSize = 16.sp, color = zlatna) }
        }
    )
}
