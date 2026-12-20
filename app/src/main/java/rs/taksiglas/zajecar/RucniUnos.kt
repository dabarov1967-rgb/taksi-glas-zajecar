package rs.taksiglas.zajecar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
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

/** Dugme za izbor jedne od ponuđenih mogućnosti; izabrano je zlatno, ostalo je tamno sa zlatnim okvirom. */
@Composable
private fun IzborRucno(
    tekst: String,
    izabrano: Boolean,
    naKlik: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = naKlik,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ZLATNA_RUCNO),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (izabrano) ZLATNA_RUCNO else DIJALOG_RUCNO,
            contentColor = if (izabrano) CRNA_RUCNO else ZLATNA_RUCNO
        )
    ) {
        Text(
            text = tekst,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/**
 * Ručni unos vožnje kad nema glasa ili interneta.
 * Poreklo (vozač ili dispečar) i merenje kilometara biraju se posebno.
 * naUpisi vraća poruku o grešci ili null ako je vožnja upisana.
 */
@Composable
fun RucniUnosDijalog(
    naUpisi: (String, String, Boolean, MerenjeRucno) -> String?,
    naZatvori: () -> Unit
) {
    var adresaPolje by remember { mutableStateOf(TextFieldValue("")) }
    val adresa = adresaPolje.text
    var cena by remember { mutableStateOf("") }
    var dispecar by remember { mutableStateOf(false) }
    var merenje by remember { mutableStateOf(MerenjeRucno.ODMAH) }
    var greska by remember { mutableStateOf("") }

    // Predlozi iz spiska ulica: traži se deo adrese bez kućnog broja na kraju.
    val ulicaDeo = adresa.trim().replace(Regex("\\s+\\d\\S*$"), "")
    val predlozi = remember(ulicaDeo) {
        if (ulicaDeo.isEmpty()) emptyList() else UliceZajecar.trazi(ulicaDeo).take(30)
    }
    val vecIzabrana = predlozi.size == 1 &&
        UliceZajecar.normalizuj(predlozi[0]) == UliceZajecar.normalizuj(ulicaDeo)
    val prikaziPredloge = predlozi.isNotEmpty() && !vecIzabrana && ulicaDeo == adresa.trim()

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_RUCNO,
        titleContentColor = ZLATNA_RUCNO,
        textContentColor = ZLATNA_RUCNO,
        title = { Text(text = "Ručni unos") },
        text = {
            Column {
                OutlinedTextField(
                    value = adresaPolje,
                    onValueChange = { adresaPolje = it },
                    label = { Text("Adresa") },
                    singleLine = true,
                    colors = poljeBojeRucno(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (prikaziPredloge) {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                    ) {
                        items(predlozi) { naziv ->
                            Text(
                                text = naziv,
                                fontSize = 18.sp,
                                color = Color(0xFFF3EFE4),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // Ulica + jedan razmak, a kursor na kraj, spreman za kućni broj.
                                        val tekst = "$naziv "
                                        adresaPolje = TextFieldValue(
                                            text = tekst,
                                            selection = TextRange(tekst.length)
                                        )
                                    }
                                    .padding(vertical = 10.dp)
                            )
                        }
                    }
                }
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
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "Ko je započeo vožnju", fontSize = 13.sp, color = ZLATNA_RUCNO)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IzborRucno(
                        tekst = "VOZAČ",
                        izabrano = !dispecar,
                        naKlik = { dispecar = false },
                        modifier = Modifier.weight(1f)
                    )
                    IzborRucno(
                        tekst = "DISPEČAR",
                        izabrano = dispecar,
                        naKlik = { dispecar = true },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "Merenje kilometara", fontSize = 13.sp, color = ZLATNA_RUCNO)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IzborRucno(
                        tekst = "ODMAH",
                        izabrano = merenje == MerenjeRucno.ODMAH,
                        naKlik = { merenje = MerenjeRucno.ODMAH },
                        modifier = Modifier.weight(1f)
                    )
                    IzborRucno(
                        tekst = "PO PUTNIKA",
                        izabrano = merenje == MerenjeRucno.PO_PUTNIKA,
                        naKlik = { merenje = MerenjeRucno.PO_PUTNIKA },
                        modifier = Modifier.weight(1f)
                    )
                    IzborRucno(
                        tekst = "BEZ MERENJA",
                        izabrano = merenje == MerenjeRucno.BEZ,
                        naKlik = { merenje = MerenjeRucno.BEZ },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when (merenje) {
                        MerenjeRucno.ODMAH -> "Kilometri kreću odmah."
                        MerenjeRucno.PO_PUTNIKA -> "Kilometri kreću kad pritisneš PUTNIK UŠAO."
                        MerenjeRucno.BEZ -> "Kilometri se ne mere."
                    },
                    fontSize = 11.sp,
                    color = Color(0xFFB39200)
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
                    val poruka = naUpisi(adresa, cena, dispecar, merenje)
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
