package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId

private val DUG_ZLATNA = Color(0xFFFFC400)
private val DUG_CRNA = Color(0xFF000000)
private val DUG_CRVENA = Color(0xFFFF4D4D)
private val DUG_ZELENA = Color(0xFF4CAF50)
private val DUG_DIJALOG = Color(0xFF1A1A1A)

/** Napomene uz dugove (ko duguje), po vremenu unosa vožnje. */
object NapomeneDuga {
    const val IME = "taksi_glas_dug_napomene"

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)

    fun ucitaj(context: Context, vremeUnosa: Long): String =
        postavke(context).getString(vremeUnosa.toString(), "") ?: ""

    fun sacuvaj(context: Context, vremeUnosa: Long, tekst: String) {
        val izmena = postavke(context).edit()
        if (tekst.isBlank()) {
            izmena.remove(vremeUnosa.toString())
        } else {
            izmena.putString(vremeUnosa.toString(), tekst.trim())
        }
        izmena.apply()
    }
}

/** Sve vožnje sa cenom iz svih dana, od najnovije; neplaćene se biraju pri prikazu. */
private fun sveVoznje(context: Context): List<Voznja> {
    val baza = VoznjaBaza(context)
    return try {
        baza.smene()
            .flatMap { baza.ucitaj(it.oznaka) }
            .filter { it.cena != null }
            .sortedByDescending { it.vremeUnosa }
    } finally {
        baza.close()
    }
}

private fun datumVreme(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return IzvozPdf.datumTekst(t.toLocalDate()) + " " +
        t.hour.toString().padStart(2, '0') + ":" + t.minute.toString().padStart(2, '0')
}

/** Spisak svih neplaćenih vožnji, sa napomenom ko duguje i dugmetom NAPLAĆENO. */
@Composable
fun DugoviEkran(naNazad: () -> Unit) {
    val context = LocalContext.current
    val voznje = remember {
        try {
            sveVoznje(context)
        } catch (e: Exception) {
            null
        }
    }
    // Dug.jeDug čita stanje koje Compose prati, pa naplaćena vožnja odmah nestaje sa spiska.
    val dugovi = (voznje ?: emptyList()).filter { Dug.jeDug(it) }
    var zaNaplatu by remember { mutableStateOf<Voznja?>(null) }
    var zaNapomenu by remember { mutableStateOf<Voznja?>(null) }
    // Menja se posle upisa napomene, da se spisak ponovo pročita.
    var izmena by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DUG_CRNA)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = naNazad,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DUG_ZLATNA,
                    contentColor = DUG_CRNA
                )
            ) {
                Text(text = "NAZAD", fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Dugovi", fontSize = 24.sp, color = DUG_ZLATNA)
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (voznje == null) {
            Text(text = "Ne mogu da pročitam vožnje.", fontSize = 18.sp, color = DUG_CRVENA)
        } else if (dugovi.isEmpty()) {
            Text(text = "Nema neplaćenih vožnji.", fontSize = 18.sp, color = DUG_ZLATNA)
        } else {
            Text(
                text = "Ukupno: ${IzvozPdf.iznos(dugovi.sumOf { Dug.dug(it) })}  (${dugovi.size})",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = DUG_CRVENA
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(dugovi) { v ->
                    val napomena = remember(v.vremeUnosa, izmena) {
                        NapomeneDuga.ucitaj(context, v.vremeUnosa)
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(text = v.adresa, fontSize = 18.sp, color = DUG_ZLATNA)
                        Text(
                            text = datumVreme(v.vremeUnosa) + "  ·  " + IzvozPdf.iznos(v.cena ?: 0),
                            fontSize = 16.sp,
                            color = DUG_CRVENA
                        )
                        if (napomena.isNotEmpty()) {
                            Text(text = "Duguje: $napomena", fontSize = 16.sp, color = DUG_ZLATNA)
                        }
                        Row {
                            TextButton(onClick = { zaNapomenu = v }) {
                                Text(text = "KO DUGUJE", fontSize = 15.sp, color = DUG_ZLATNA)
                            }
                            TextButton(onClick = { zaNaplatu = v }) {
                                Text(text = "NAPLAĆENO", fontSize = 15.sp, color = DUG_ZELENA)
                            }
                        }
                    }
                }
            }
        }
    }

    zaNaplatu?.let { v ->
        AlertDialog(
            onDismissRequest = { zaNaplatu = null },
            containerColor = DUG_DIJALOG,
            titleContentColor = DUG_ZLATNA,
            textContentColor = DUG_ZLATNA,
            title = { Text(text = "Putnik je platio?") },
            text = { Text(text = v.adresa + ", " + IzvozPdf.iznos(v.cena ?: 0)) },
            confirmButton = {
                TextButton(onClick = {
                    Dug.oznaciPlaceno(context, v)
                    zaNaplatu = null
                }) {
                    Text(text = "DA, PLAĆENO", fontSize = 18.sp, color = DUG_ZELENA)
                }
            },
            dismissButton = {
                TextButton(onClick = { zaNaplatu = null }) {
                    Text(text = "NE", fontSize = 18.sp, color = DUG_ZLATNA)
                }
            }
        )
    }

    zaNapomenu?.let { v ->
        var tekst by remember(v.vremeUnosa) {
            mutableStateOf(NapomeneDuga.ucitaj(context, v.vremeUnosa))
        }
        AlertDialog(
            onDismissRequest = { zaNapomenu = null },
            containerColor = DUG_DIJALOG,
            titleContentColor = DUG_ZLATNA,
            textContentColor = DUG_ZLATNA,
            title = { Text(text = "Ko duguje?") },
            text = {
                OutlinedTextField(
                    value = tekst,
                    onValueChange = { tekst = it.take(80) },
                    label = { Text("Ime ili napomena") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = DUG_ZLATNA,
                        unfocusedTextColor = DUG_ZLATNA,
                        focusedBorderColor = DUG_ZLATNA,
                        focusedLabelColor = DUG_ZLATNA,
                        unfocusedLabelColor = DUG_ZLATNA,
                        cursorColor = DUG_ZLATNA
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    NapomeneDuga.sacuvaj(context, v.vremeUnosa, tekst)
                    izmena++
                    zaNapomenu = null
                }) {
                    Text(text = "SAČUVAJ", fontSize = 18.sp, color = DUG_ZLATNA)
                }
            },
            dismissButton = {
                TextButton(onClick = { zaNapomenu = null }) {
                    Text(text = "OTKAŽI", fontSize = 18.sp, color = DUG_ZLATNA)
                }
            }
        )
    }
}
