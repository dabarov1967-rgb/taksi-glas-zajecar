package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Neplaćene vožnje (putnik će platiti naknadno). Cena ostaje upisana, ali se ne ulazi u
 * pazar, popis ni statistiku. Vožnja se prepoznaje po vremenu unosa.
 */
object Dug {
    private const val IME = "taksi_glas_dug"
    private const val NEPLACENO = 1
    private const val PLACENO = 2

    private var stanja: Map<Long, Int> by mutableStateOf(emptyMap())

    fun ucitaj(context: Context) {
        val p = context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)
        val nova = HashMap<Long, Int>()
        for ((kljuc, vrednost) in p.all) {
            val ms = kljuc.toLongOrNull() ?: continue
            when (vrednost) {
                true -> nova[ms] = NEPLACENO
                is Int -> nova[ms] = vrednost
                else -> {}
            }
        }
        stanja = nova
    }

    fun jeDugMs(vremeUnosa: Long): Boolean = stanja[vremeUnosa] == NEPLACENO

    fun jeDug(v: Voznja): Boolean = v.cena != null && stanja[v.vremeUnosa] == NEPLACENO

    /** Vožnja nosi oznaku NEPLAĆENO, i pre nego što je upisana cena (nova vožnja uvek kreće tako). */
    fun jeNeplaceno(v: Voznja): Boolean = stanja[v.vremeUnosa] == NEPLACENO

    /** Dug koji je posle plaćen: cena je u zbiru, a oznaka je zelena. */
    fun jePlacenoNaknadno(v: Voznja): Boolean = v.cena != null && stanja[v.vremeUnosa] == PLACENO

    /** Iznos koji se računa u zbir: neplaćena vožnja daje 0. */
    fun iznos(v: Voznja): Int = if (jeDug(v)) 0 else (v.cena ?: 0)

    /** Iznos neplaćene vožnje; 0 za plaćenu. */
    fun dug(v: Voznja): Int = if (jeDug(v)) (v.cena ?: 0) else 0

    private fun upisi(context: Context, vremeUnosa: Long, stanje: Int?) {
        val p = context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)
        if (stanje == null) {
            p.edit().remove(vremeUnosa.toString()).apply()
            stanja = stanja - vremeUnosa
        } else {
            p.edit().putInt(vremeUnosa.toString(), stanje).apply()
            stanja = stanja + (vremeUnosa to stanje)
        }
    }

    /** true: označi kao neplaćeno. false: skini svaku oznaku. */
    fun postavi(context: Context, v: Voznja, neplaceno: Boolean) {
        upisi(context, v.vremeUnosa, if (neplaceno) NEPLACENO else null)
    }

    fun oznaciPlaceno(context: Context, v: Voznja) {
        upisi(context, v.vremeUnosa, PLACENO)
    }
}

private val CRVENA_DUG = Color(0xFFFF4D4D)
private val ZELENA_DUG = Color(0xFF4CAF50)
private val ZLATNA_POREKLO = Color(0xFFFFC400)

/** Uokvireno dugme iste visine i oblika kao OBRIŠI. Bez naPritisak je samo oznaka u okviru. */
@Composable
private fun OkvirDugme(tekst: String, boja: Color, modifier: Modifier, naPritisak: (() -> Unit)?) {
    val oblik = RoundedCornerShape(12.dp)
    if (naPritisak != null) {
        Button(
            onClick = naPritisak,
            modifier = modifier.height(36.dp),
            shape = oblik,
            border = BorderStroke(1.dp, boja),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF151518),
                contentColor = boja
            ),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
        ) {
            Text(text = tekst, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    } else {
        Box(
            modifier = modifier
                .height(36.dp)
                .clip(oblik)
                .border(1.dp, boja, oblik),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = tekst,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = boja,
                maxLines = 1
            )
        }
    }
}

/**
 * Oznaka i dugmad uz vožnju: NEPLAĆENO (crveno) -> PLAĆENO (zeleno).
 * Nova vožnja kreće kao NEPLAĆENO. Dodir na oznaku (ili na dugme PLAĆENO) pita "Putnik je platio?".
 * Ispravka zelene oznake traži PIN.
 * Za vožnju bez oznake prikazuje dugme NEPLAĆENO samo ako je pokaziDugme tačno.
 * Na dnu je prebacivanje vožnje između vozača i dispečara (PIN).
 */
@Composable
fun DugKontrole(v: Voznja, pokaziDugme: Boolean, naObrisi: (() -> Unit)? = null) {
    val kontekst = androidx.compose.ui.platform.LocalContext.current
    var faza by remember(v.vremeUnosa) { mutableStateOf(0) }
    val dug = Dug.jeNeplaceno(v)
    val placeno = Dug.jePlacenoNaknadno(v)
    val tekstPorekla = when (PorekloVoznji.poreklo(kontekst, v.vremeUnosa)) {
        "V" -> "VOZAČ · PREBACI NA DISPEČARA"
        "D" -> "DISPEČAR · PREBACI NA VOZAČA"
        else -> "OZNAČI KAO VOZAČA"
    }

    if (naObrisi != null) {
        // Tri uokvirena dugmeta u istom redu: oznaka, PLAĆENO / ISPRAVI, OBRIŠI.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Jedan dodir na PLAĆENO je dovoljan. Greška se ispravlja preko ISPRAVI (PIN).
            if (placeno) {
                OkvirDugme("PLAĆENO", ZELENA_DUG, Modifier.weight(1f), null)
                OkvirDugme("ISPRAVI (PIN)", ZELENA_DUG, Modifier.weight(1f)) { faza = 2 }
            } else if (dug && v.cena != null) {
                OkvirDugme("PLAĆENO", ZELENA_DUG, Modifier.weight(1f)) {
                    Dug.oznaciPlaceno(kontekst, v)
                }
                Spacer(modifier = Modifier.weight(1f))
            } else {
                Spacer(modifier = Modifier.weight(2f))
            }
            OkvirDugme("OBRIŠI", CRVENA_DUG, Modifier.weight(1f), naObrisi)
        }
        Spacer(modifier = Modifier.height(6.dp))
        OkvirDugme(tekstPorekla, ZLATNA_POREKLO, Modifier.fillMaxWidth()) { faza = 5 }
    } else Column {
        if (dug) {
            Text(
                text = "NEPLAĆENO",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = CRVENA_DUG,
                modifier = Modifier.clickable { faza = if (v.cena == null) 4 else 1 }
            )
            TextButton(onClick = { faza = if (v.cena == null) 4 else 1 }) {
                Text("PLAĆENO", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ZELENA_DUG)
            }
        } else if (placeno) {
            Text(
                text = "PLAĆENO",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = ZELENA_DUG
            )
            TextButton(onClick = { faza = 2 }) {
                Text("ISPRAVI (PIN)", fontSize = 13.sp, color = ZELENA_DUG)
            }
        } else if (pokaziDugme && v.cena != null) {
            TextButton(onClick = { Dug.postavi(kontekst, v, true) }) {
                Text("NEPLAĆENO", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CRVENA_DUG)
            }
        }
        TextButton(onClick = { faza = 5 }) {
            Text(tekstPorekla, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ZLATNA_POREKLO)
        }
    }

    if (faza == 1) {
        AlertDialog(
            onDismissRequest = { faza = 0 },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = ZELENA_DUG,
            textContentColor = Color(0xFFF3EFE4),
            title = { Text("Putnik je platio?") },
            text = { Text("${v.adresa}: ${v.cena} RSD", fontSize = 18.sp) },
            confirmButton = {
                TextButton(onClick = {
                    Dug.oznaciPlaceno(kontekst, v)
                    faza = 0
                }) { Text("DA, PLAĆENO", fontSize = 18.sp, color = ZELENA_DUG) }
            },
            dismissButton = {
                TextButton(onClick = { faza = 0 }) {
                    Text("NE", fontSize = 18.sp, color = Color(0xFFF3EFE4))
                }
            }
        )
    }
    if (faza == 4) {
        AlertDialog(
            onDismissRequest = { faza = 0 },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = ZELENA_DUG,
            textContentColor = Color(0xFFF3EFE4),
            title = { Text("Nema cene") },
            text = { Text("${v.adresa}: prvo upiši cenu vožnje.", fontSize = 18.sp) },
            confirmButton = {
                TextButton(onClick = { faza = 0 }) {
                    Text("U REDU", fontSize = 18.sp, color = ZELENA_DUG)
                }
            }
        )
    }
    if (faza == 2) {
        PinDijalog(
            nazivDana = "Ispravka oznake",
            naPotvrdi = { faza = 3 },
            naZatvori = { faza = 0 }
        )
    }
    if (faza == 3) {
        AlertDialog(
            onDismissRequest = { faza = 0 },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = ZELENA_DUG,
            textContentColor = Color(0xFFF3EFE4),
            title = { Text("Šta da ispravim?") },
            text = { Text("${v.adresa}: ${v.cena} RSD", fontSize = 18.sp) },
            confirmButton = {
                TextButton(onClick = {
                    Dug.postavi(kontekst, v, true)
                    faza = 0
                }) { Text("VRATI NA NEPLAĆENO", fontSize = 16.sp, color = CRVENA_DUG) }
            },
            dismissButton = {
                TextButton(onClick = {
                    Dug.postavi(kontekst, v, false)
                    faza = 0
                }) { Text("SKINI OZNAKU", fontSize = 16.sp, color = Color(0xFFF3EFE4)) }
            }
        )
    }
    if (faza == 5) {
        PinDijalog(
            nazivDana = "Prebacivanje vožnje",
            naPotvrdi = {
                PorekloVoznji.prebaci(kontekst, v.vremeUnosa)
                faza = 0
            },
            naZatvori = { faza = 0 }
        )
    }
}
