package rs.taksiglas.zajecar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_CENE = Color(0xFFFFC400)
private val CRNA_CENE = Color(0xFF000000)
private val CRVENA_CENE = Color(0xFFEF5350)
private val LINIJA_CENE = Color(0xFF4E4000)
private val DIJALOG_CENE = Color(0xFF1A1A1A)

/** Ključ "selo vrbica" prikazuje kao "Selo Vrbica". */
private fun lepoIme(kljuc: String): String {
    return kljuc.split(" ")
        .filter { it.isNotEmpty() }
        .joinToString(" ") { rec -> rec.replaceFirstChar { c -> c.uppercaseChar() } }
}

/**
 * Zapamćene cene sela: spisak, izmena cene i brisanje.
 * naSacuvaj vraća poruku o grešci ili null ako je izmena uspela.
 * naDodaj ubacuje selo kao novu vožnju današnjeg dana (sledeći broj, sa zapamćenom cenom).
 * Vraća par: tačno ako je vožnja upisana i poruka za prikaz.
 * Dugme DODAJ stoji uz svako selo iz spiska, pa ga dobija i svako novo selo.
 */
@Composable
fun CeneEkran(
    cene: Map<String, Int>,
    naNazad: () -> Unit,
    naSacuvaj: (String, Int) -> String?,
    naObrisi: (String) -> Unit,
    naDodaj: (String) -> Pair<Boolean, String>
) {
    var izabrano by remember { mutableStateOf<String?>(null) }
    var poruka by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val spisak = cene.toList().sortedBy { it.first }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CRNA_CENE)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = naNazad,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_CENE,
                    contentColor = CRNA_CENE
                )
            ) {
                Text(text = "NAZAD", fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Cene sela", fontSize = 24.sp, color = ZLATNA_CENE)
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (spisak.isEmpty()) {
            Text(
                text = "Nema zapamćenih cena. Cena se pamti kad vožnji sa adresom " +
                    "koja počinje rečju \"selo\" upišeš cenu.",
                fontSize = 18.sp,
                color = ZLATNA_CENE
            )
        } else {
            Text(text = "Sela: ${spisak.size}", fontSize = 20.sp, color = ZLATNA_CENE)
            Text(
                text = "Dodirni selo da promeniš cenu ili ga obrišeš. " +
                    "DODAJ ubacuje selo u današnje vožnje.",
                fontSize = 14.sp,
                color = ZLATNA_CENE
            )
            val prikaz = poruka
            if (prikaz != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = prikaz.second,
                    fontSize = 18.sp,
                    color = if (prikaz.first) ZLATNA_CENE else CRVENA_CENE
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(spisak) { stavka ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { izabrano = stavka.first }
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lepoIme(stavka.first),
                            fontSize = 22.sp,
                            color = ZLATNA_CENE,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${stavka.second} RSD",
                            fontSize = 20.sp,
                            color = ZLATNA_CENE
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { poruka = naDodaj(lepoIme(stavka.first)) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZLATNA_CENE,
                                contentColor = CRNA_CENE
                            )
                        ) {
                            Text(text = "DODAJ", fontSize = 16.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LINIJA_CENE)
                    )
                }
            }
        }
    }

    val kljucIzabranog = izabrano
    val cenaIzabranog = kljucIzabranog?.let { cene[it] }
    if (kljucIzabranog != null && cenaIzabranog != null) {
        CenaDijalog(
            kljuc = kljucIzabranog,
            cena = cenaIzabranog,
            naSacuvaj = naSacuvaj,
            naObrisi = {
                naObrisi(it)
                izabrano = null
            },
            naZatvori = { izabrano = null }
        )
    }
}

@Composable
private fun poljeBojeCene() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_CENE,
    unfocusedTextColor = ZLATNA_CENE,
    focusedBorderColor = ZLATNA_CENE,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_CENE,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_CENE
)

@Composable
private fun CenaDijalog(
    kljuc: String,
    cena: Int,
    naSacuvaj: (String, Int) -> String?,
    naObrisi: (String) -> Unit,
    naZatvori: () -> Unit
) {
    var unos by remember(kljuc) { mutableStateOf(cena.toString()) }
    var greska by remember(kljuc) { mutableStateOf("") }
    var potvrdaBrisanja by remember(kljuc) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_CENE,
        titleContentColor = ZLATNA_CENE,
        textContentColor = ZLATNA_CENE,
        title = { Text(text = lepoIme(kljuc)) },
        text = {
            Column {
                OutlinedTextField(
                    value = unos,
                    onValueChange = { novo -> unos = novo.filter { c -> c.isDigit() } },
                    label = { Text("Cena (RSD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBojeCene(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = CRVENA_CENE)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val iznos = unos.trim().toIntOrNull()
                    if (iznos == null || iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA) {
                        greska = "Cena mora biti od ${CenaParser.MIN_CENA} do ${CenaParser.MAX_CENA} RSD."
                    } else {
                        val poruka = naSacuvaj(kljuc, iznos)
                        if (poruka == null) naZatvori() else greska = poruka
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_CENE,
                    contentColor = CRNA_CENE
                )
            ) {
                Text(text = "SAČUVAJ", fontSize = 18.sp)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = naZatvori) {
                    Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_CENE)
                }
                TextButton(onClick = { potvrdaBrisanja = true }) {
                    Text(text = "OBRIŠI", fontSize = 16.sp, color = CRVENA_CENE)
                }
            }
        }
    )

    if (potvrdaBrisanja) {
        AlertDialog(
            onDismissRequest = { potvrdaBrisanja = false },
            containerColor = DIJALOG_CENE,
            titleContentColor = ZLATNA_CENE,
            textContentColor = ZLATNA_CENE,
            title = { Text(text = "Obriši cenu za ${lepoIme(kljuc)}?") },
            text = { Text(text = "Zapamćena cena: $cena RSD") },
            confirmButton = {
                Button(
                    onClick = { naObrisi(kljuc) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CRVENA_CENE,
                        contentColor = CRNA_CENE
                    )
                ) {
                    Text(text = "DA, OBRIŠI", fontSize = 18.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { potvrdaBrisanja = false }) {
                    Text(text = "NE", fontSize = 16.sp, color = ZLATNA_CENE)
                }
            }
        )
    }
}
