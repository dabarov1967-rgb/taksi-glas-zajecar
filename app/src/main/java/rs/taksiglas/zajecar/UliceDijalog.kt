package rs.taksiglas.zajecar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_UL = Color(0xFFFFC400)
private val TEKST_UL = Color(0xFFF3EFE4)
private val BLEDO_UL = Color(0xFFA19E94)
private val OKVIR_UL = Color(0xFF2B2B30)
private val POZADINA_UL = Color(0xFF1A1A1A)
private val CRVENA_UL = Color(0xFFEF5350)

@Composable
private fun poljeBojeUlice() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_UL,
    unfocusedTextColor = ZLATNA_UL,
    focusedBorderColor = ZLATNA_UL,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_UL,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_UL
)

/**
 * Prozor sa spiskom ulica Zaječara. Ukucaš deo imena (može i bez kvačica),
 * dodirneš ulicu i ona se odmah upiše kao nova vožnja.
 * Broj kuće je nije obavezan: ako ga upišeš, ide uz ulicu.
 *
 * naIzaberi dobija celu adresu i vraća poruku o grešci ili null ako je vožnja upisana.
 * Bez naIzaberi, spisak služi samo za pregled.
 */
@Composable
fun UliceDijalog(
    naIzaberi: ((String) -> String?)? = null,
    naZatvori: () -> Unit
) {
    var upit by remember { mutableStateOf("") }
    var broj by remember { mutableStateOf("") }
    var greska by remember { mutableStateOf("") }
    val rezultati = remember(upit) { UliceZajecar.trazi(upit) }

    val upisi: (String) -> Unit = { ulica ->
        if (naIzaberi != null) {
            val adresa = if (broj.isBlank()) ulica else ulica + " " + broj.trim()
            val poruka = naIzaberi.invoke(adresa)
            if (poruka == null) {
                naZatvori()
            } else {
                greska = poruka
            }
        }
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = POZADINA_UL,
        titleContentColor = ZLATNA_UL,
        textContentColor = TEKST_UL,
        title = { Text(text = "Ulice Zaječara") },
        text = {
            Column {
                Row {
                    OutlinedTextField(
                        value = upit,
                        onValueChange = {
                            upit = it
                            greska = ""
                        },
                        label = { Text("Ulica (deo imena)") },
                        singleLine = true,
                        colors = poljeBojeUlice(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = broj,
                        onValueChange = { broj = it },
                        label = { Text("Broj") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters
                        ),
                        colors = poljeBojeUlice(),
                        modifier = Modifier.width(92.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (naIzaberi != null) {
                        "Dodirni ulicu da se odmah upiše kao nova vožnja. Broj kuće nije obavezan."
                    } else {
                        "Pronađeno: ${rezultati.size}"
                    },
                    fontSize = 13.sp,
                    color = BLEDO_UL
                )
                if (naIzaberi != null) {
                    Text(
                        text = "Pronađeno: ${rezultati.size}",
                        fontSize = 13.sp,
                        color = BLEDO_UL
                    )
                }
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = greska, fontSize = 14.sp, color = CRVENA_UL)
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (rezultati.isEmpty()) {
                    Text(text = "Nema takve ulice.", fontSize = 16.sp, color = TEKST_UL)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(rezultati) { ulica ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = ulica,
                                    fontSize = 18.sp,
                                    color = TEKST_UL,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { upisi(ulica) }
                                        .padding(vertical = 11.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(OKVIR_UL)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_UL)
            }
        }
    )
}
