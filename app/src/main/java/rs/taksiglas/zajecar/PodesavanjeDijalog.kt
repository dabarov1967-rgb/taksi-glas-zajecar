package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_POD = Color(0xFFFFC400)
private val CRNA_POD = Color(0xFF000000)
private val DIJALOG_POD = Color(0xFF1A1A1A)
private val DUGME_POD = Color(0xFF333333)

/**
 * Podešavanje: sve što se ne koristi tokom vožnje na jednom mestu.
 * Svako dugme zatvara ovaj prozor i otvara svoj (ekran se prepušta onome što je izabrano).
 */
@Composable
fun PodesavanjeDijalog(
    stalnoSlusanje: Boolean,
    naStalno: (Boolean) -> Unit,
    naGlas: () -> Unit,
    naKomande: () -> Unit,
    naIzgled: () -> Unit,
    naVratiSmenu: () -> Unit,
    naUputstvo: () -> Unit,
    naZatvori: () -> Unit
) {
    var stalnoLokalno by remember { mutableStateOf(stalnoSlusanje) }
    var kilometriProzor by remember { mutableStateOf(false) }
    var cekanjeProzor by remember { mutableStateOf(false) }

    var podsetniciProzor by remember { mutableStateOf(false) }

    if (podsetniciProzor) {
        PodsetniciDijalog(naZatvori = { podsetniciProzor = false })
        return
    }

    if (cekanjeProzor) {
        CenaCekanjaDijalog(naZatvori = { cekanjeProzor = false })
        return
    }

    if (kilometriProzor) {
        KilometriDijalog(naZatvori = { kilometriProzor = false })
        return
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_POD,
        titleContentColor = ZLATNA_POD,
        textContentColor = ZLATNA_POD,
        title = { Text(text = "Podešavanje") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                var gorivoProzor by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(false)
                }
                DugmePodesavanja("GORIVO") { gorivoProzor = true }
                if (gorivoProzor) GorivoProzor { gorivoProzor = false }
                Spacer(modifier = Modifier.height(8.dp))
                val kontekstIzvestaja = androidx.compose.ui.platform.LocalContext.current
                DugmePodesavanja("TEKUĆI IZVEŠTAJ") { TekuciIzvestaj.stampaj(kontekstIzvestaja) }
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("GLAS GOVORA", naGlas)
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("KOMANDE", naKomande)
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("IZGLED EKRANA", naIzgled)
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("KILOMETRI U SMENI") { kilometriProzor = true }
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("CENA ČEKANJA") { cekanjeProzor = true }
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("PODSETNICI ZA AUTO") { podsetniciProzor = true }
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("VRATI PRETHODNU SMENU", naVratiSmenu)
                Spacer(modifier = Modifier.height(8.dp))
                DugmePodesavanja("UPUTSTVO", naUputstvo)
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.label_stalno),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZLATNA_POD,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = stalnoLokalno,
                        onCheckedChange = {
                            stalnoLokalno = it
                            naStalno(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CRNA_POD,
                            checkedTrackColor = ZLATNA_POD,
                            uncheckedThumbColor = ZLATNA_POD,
                            uncheckedTrackColor = Color(0xFF333338)
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_POD)
            }
        }
    )
}

/** Cena jednog sata čekanja u dinarima. */
@Composable
private fun CenaCekanjaDijalog(naZatvori: () -> Unit) {
    val context = LocalContext.current
    var unos by remember { mutableStateOf(CekanjeSat.cenaSata(context).toString()) }
    val cena = unos.trim().toIntOrNull()?.takeIf { it in 1..20000 }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_POD,
        titleContentColor = ZLATNA_POD,
        textContentColor = ZLATNA_POD,
        title = { Text(text = "Cena čekanja") },
        text = {
            OutlinedTextField(
                value = unos,
                onValueChange = { unos = it.take(5) },
                label = { Text("Dinara za jedan sat") },
                singleLine = true,
                isError = cena == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ZLATNA_POD,
                    unfocusedTextColor = ZLATNA_POD,
                    focusedBorderColor = ZLATNA_POD,
                    focusedLabelColor = ZLATNA_POD,
                    unfocusedLabelColor = ZLATNA_POD,
                    cursorColor = ZLATNA_POD
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    cena?.let {
                        CekanjeSat.sacuvajCenuSata(context, it)
                        naZatvori()
                    }
                },
                enabled = cena != null
            ) {
                Text(text = "SAČUVAJ", fontSize = 18.sp, color = ZLATNA_POD)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_POD)
            }
        }
    )
}

/**
 * Ispravka i reset brojača „km u smeni“ sa glavnog ekrana. Radi samo dok se smena meri.
 */
@Composable
private fun KilometriDijalog(naZatvori: () -> Unit) {
    val context = LocalContext.current
    var unos by remember { mutableStateOf("") }
    var potvrdaReseta by remember { mutableStateOf(false) }
    val novaVrednost = unos.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it >= 0.0 && it <= 9999.9 }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_POD,
        titleContentColor = ZLATNA_POD,
        textContentColor = ZLATNA_POD,
        title = { Text(text = "Kilometri u smeni") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (!Merac.smenaAktivna) {
                    Text("Kilometri mogu da se menjaju samo dok se smena meri. Uđi u smenu i uključi lokaciju.")
                } else if (potvrdaReseta) {
                    Text("Da li sigurno hoćeš da vratiš kilometre smene na 0,0?")
                    Spacer(modifier = Modifier.height(12.dp))
                    DugmePodesavanja("DA, RESETUJ") {
                        Merac.postaviSmenu(context, 0.0)
                        naZatvori()
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    DugmePodesavanja("NE") { potvrdaReseta = false }
                } else {
                    Text("Trenutno: ${Merac.kilometri(Merac.smenaMetri)} km")
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = unos,
                        onValueChange = { unos = it.take(7) },
                        label = { Text("Nova vrednost (km)") },
                        singleLine = true,
                        isError = unos.isNotBlank() && novaVrednost == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ZLATNA_POD,
                            unfocusedTextColor = ZLATNA_POD,
                            focusedBorderColor = ZLATNA_POD,
                            focusedLabelColor = ZLATNA_POD,
                            unfocusedLabelColor = ZLATNA_POD,
                            cursorColor = ZLATNA_POD
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            novaVrednost?.let {
                                Merac.postaviSmenu(context, it * 1000.0)
                                naZatvori()
                            }
                        },
                        enabled = novaVrednost != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ZLATNA_POD,
                            contentColor = CRNA_POD
                        )
                    ) {
                        Text("SAČUVAJ", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    DugmePodesavanja("RESETUJ NA 0") { potvrdaReseta = true }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_POD)
            }
        }
    )
}

@Composable
private fun DugmePodesavanja(tekst: String, naKlik: () -> Unit) {
    Button(
        onClick = naKlik,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DUGME_POD,
            contentColor = ZLATNA_POD
        )
    ) {
        Text(text = tekst, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
