package rs.taksiglas.zajecar

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit

private val AUTO_ZLATNA = Color(0xFFFFC400)
private val AUTO_CRVENA = Color(0xFFFF4D4D)
private val AUTO_DIJALOG = Color(0xFF1A1A1A)

/**
 * Jedan rok: po datumu (dd.MM.gggg) ili po kilometraži sa kilometar-sata. Ako je [mesecaPosle]
 * veće od nule, upisani datum je poslednji pregled, a rok je taj datum plus toliko meseci.
 */
class RokAuta(val kljuc: String, val naziv: String, val poKm: Boolean, val mesecaPosle: Int = 0)

/**
 * Podsetnici za auto. Upozorava 30 dana, odnosno 1.000 km, pre roka, a obaveštenja stižu
 * 10, 5 i 1 dan pre roka (PodsetniciAlarm).
 */
object PodsetniciAuta {
    const val IME = "taksi_glas_podsetnici"
    private const val DANA_UNAPRED = 30L
    private const val KM_UNAPRED = 1000

    val ROKOVI = listOf(
        RokAuta("registracija", "Registracija", false),
        RokAuta("tehnicki", "Tehnički pregled", false),
        RokAuta("tehnicki_taksi", "Tehnički pregled taksi (na 6 meseci)", false, 6),
        RokAuta("atest_plina", "Atest plina", false),
        RokAuta("servis", "Mali servis", true)
    )

    private val FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d.M.uuuu").withResolverStyle(ResolverStyle.STRICT)

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)

    fun ucitaj(context: Context, kljuc: String): String =
        postavke(context).getString(kljuc, "") ?: ""

    fun sacuvaj(context: Context, kljuc: String, vrednost: String) {
        postavke(context).edit().putString(kljuc, vrednost.trim()).apply()
    }

    private fun datum(tekst: String): LocalDate? = try {
        LocalDate.parse(tekst.trim().removeSuffix("."), FORMAT)
    } catch (e: Exception) {
        null
    }

    /** Datum roka iz upisane vrednosti; za rokove "na X meseci" upisani datum je poslednji pregled. */
    fun datumRoka(rok: RokAuta, vrednost: String): LocalDate? {
        val upisan = datum(vrednost) ?: return null
        return if (rok.mesecaPosle > 0) upisan.plusMonths(rok.mesecaPosle.toLong()) else upisan
    }

    /** Datum roka sa upisanom vrednošću, ili null ako rok nije datumski ili nije upisan. */
    fun datumRoka(context: Context, kljuc: String): LocalDate? {
        val rok = ROKOVI.firstOrNull { it.kljuc == kljuc } ?: return null
        if (rok.poKm) return null
        return datumRoka(rok, ucitaj(context, kljuc))
    }

    /** Prazno polje je ispravno (rok se ne prati). */
    fun ispravno(rok: RokAuta, tekst: String): Boolean {
        val t = tekst.trim()
        if (t.isEmpty()) return true
        return if (rok.poKm) t.toIntOrNull() != null else datum(t) != null
    }

    /** Rokovi koji su prošli ili se približavaju. */
    fun upozorenja(context: Context): List<String> {
        val danas = LocalDate.now()
        val trenutnoKm = PopisSkladiste(context).poslednjaKm()
        val rezultat = ArrayList<String>()
        for (rok in ROKOVI) {
            val vrednost = ucitaj(context, rok.kljuc)
            if (rok.poKm) {
                val cilj = vrednost.toIntOrNull() ?: continue
                val km = trenutnoKm ?: continue
                val ostalo = cilj - km
                if (ostalo <= 0) {
                    rezultat.add("${rok.naziv}: rok je prošao (na $cilj km).")
                } else if (ostalo <= KM_UNAPRED) {
                    rezultat.add("${rok.naziv}: još $ostalo km.")
                }
            } else {
                val dan = datumRoka(rok, vrednost) ?: continue
                val dana = ChronoUnit.DAYS.between(danas, dan)
                if (dana < 0) {
                    rezultat.add("${rok.naziv}: istekao ${IzvozPdf.datumTekst(dan)}")
                } else if (dana <= DANA_UNAPRED) {
                    rezultat.add("${rok.naziv}: ${IzvozPdf.datumTekst(dan)} (još $dana dana)")
                }
            }
        }
        return rezultat
    }

    /** Upozorenje se prikazuje jednom po pokretanju aplikacije. */
    var prikazano = false
}

/** Prozor sa upozorenjem na glavnom ekranu, ako se neki rok približio. */
@Composable
fun PodsetnikUpozorenje() {
    val context = LocalContext.current
    // Alarmi 10, 5 i 1 dan pre roka se obnavljaju pri svakom otvaranju glavnog ekrana.
    LaunchedEffect(Unit) {
        try {
            PodsetniciAlarm.zakazi(context)
        } catch (e: Exception) {
            // Alarmi nisu zakazani; prozor upozorenja i dalje radi.
        }
    }
    var redovi by remember {
        mutableStateOf(
            if (PodsetniciAuta.prikazano) {
                emptyList()
            } else {
                try {
                    PodsetniciAuta.upozorenja(context)
                } catch (e: Exception) {
                    emptyList()
                }
            }
        )
    }
    if (redovi.isEmpty()) return
    val zatvori = {
        PodsetniciAuta.prikazano = true
        redovi = emptyList()
    }
    AlertDialog(
        onDismissRequest = zatvori,
        containerColor = AUTO_DIJALOG,
        titleContentColor = AUTO_CRVENA,
        textContentColor = AUTO_ZLATNA,
        title = { Text(text = "Podsetnik za auto") },
        text = { Text(text = redovi.joinToString("\n"), fontSize = 18.sp) },
        confirmButton = {
            TextButton(onClick = zatvori) {
                Text(text = "U REDU", fontSize = 18.sp, color = AUTO_ZLATNA)
            }
        }
    )
}

/** Upis rokova, iz prozora Podešavanje. */
@Composable
fun PodsetniciDijalog(naZatvori: () -> Unit) {
    val context = LocalContext.current
    var unosi by remember {
        mutableStateOf(
            PodsetniciAuta.ROKOVI.flatMap { r -> listOf("", "_datum", "_firma", "_majstor").map { r.kljuc + it } }
                .associateWith { PodsetniciAuta.ucitaj(context, it) }
        )
    }
    var greska by remember { mutableStateOf("") }
    var otvoren by remember { mutableStateOf("") }
    // Obaveštenja (Android 13+) traže dozvolu; pita se jednom, posle čuvanja rokova.
    val traziDozvolu = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { naZatvori() }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = AUTO_DIJALOG,
        titleContentColor = AUTO_ZLATNA,
        textContentColor = AUTO_ZLATNA,
        title = { Text(text = "Auto Održavanje") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for (rok in PodsetniciAuta.ROKOVI) {
                    OutlinedButton(
                        onClick = { otvoren = if (otvoren == rok.kljuc) "" else rok.kljuc },
                        border = BorderStroke(1.dp, AUTO_ZLATNA),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = rok.naziv + (unosi[rok.kljuc]?.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: "") + if (otvoren == rok.kljuc) "  ▲" else "  ▼",
                            color = AUTO_ZLATNA, fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    if (otvoren == rok.kljuc) {
                    OutlinedTextField(
                        value = unosi[rok.kljuc] ?: "",
                        onValueChange = { unosi = unosi + (rok.kljuc to it.take(11)) },
                        label = {
                            Text(
                                when {
                                    rok.poKm -> "${rok.naziv} (na km)"
                                    rok.mesecaPosle > 0 -> "${rok.naziv}: datum poslednjeg pregleda"
                                    else -> "${rok.naziv} (datum)"
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AUTO_ZLATNA,
                            unfocusedTextColor = AUTO_ZLATNA,
                            focusedBorderColor = AUTO_ZLATNA,
                            focusedLabelColor = AUTO_ZLATNA,
                            unfocusedLabelColor = AUTO_ZLATNA,
                            cursorColor = AUTO_ZLATNA
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (rok.mesecaPosle > 0) {
                        val sledeci = PodsetniciAuta.datumRoka(rok, unosi[rok.kljuc] ?: "")
                        if (sledeci != null) {
                            val dana = ChronoUnit.DAYS.between(LocalDate.now(), sledeci)
                            Text(
                                text = "Sledeći pregled: ${IzvozPdf.datumTekst(sledeci)}" +
                                    (if (dana < 0) " (rok je prošao)" else " (za $dana dana)"),
                                fontSize = 14.sp
                            )
                        }
                    }
                    // Gde, kada i ko je radio.
                    val dodatna = listOfNotNull(
                        if (rok.mesecaPosle > 0) null else "_datum" to "Datum kad je rađeno",
                        "_firma" to "Firma / radionica",
                        "_majstor" to "Majstor / radnik"
                    )
                    for ((nastavak, natpis) in dodatna) {
                        val kljuc = rok.kljuc + nastavak
                        OutlinedTextField(
                            value = unosi[kljuc] ?: "",
                            onValueChange = { unosi = unosi + (kljuc to it.take(40)) },
                            label = { Text(natpis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (nastavak == "_datum") KeyboardType.Phone else KeyboardType.Text
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AUTO_ZLATNA,
                                unfocusedTextColor = AUTO_ZLATNA,
                                focusedBorderColor = AUTO_ZLATNA,
                                focusedLabelColor = AUTO_ZLATNA,
                                unfocusedLabelColor = AUTO_ZLATNA,
                                cursorColor = AUTO_ZLATNA
                            ),
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    }
                }
                Text(
                    text = "Datum: 15.3.2027. Prazno polje se ne prati. Kilometraža se uzima iz popisa. " +
                        "Obaveštenja stižu 10, 5 i 1 dan pre roka, u 9 ujutru. Za tehnički pregled taksija " +
                        "upiši datum poslednjeg pregleda, a sledeći se računa za 6 meseci.",
                    fontSize = 12.sp
                )
                if (greska.isNotEmpty()) {
                    Text(text = greska, fontSize = 16.sp, color = AUTO_CRVENA)
                }
                OutlinedButton(
                    onClick = { otvoren = if (otvoren == "ostalo") "" else "ostalo" },
                    border = BorderStroke(1.dp, AUTO_ZLATNA),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "OSTALO" + if (otvoren == "ostalo") "  ▲" else "  ▼",
                        color = AUTO_ZLATNA, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                }
                if (otvoren == "ostalo") OstaloOdeljak()
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val losi = PodsetniciAuta.ROKOVI.firstOrNull {
                    !PodsetniciAuta.ispravno(it, unosi[it.kljuc] ?: "")
                }
                if (losi != null) {
                    greska = "Proveri polje: ${losi.naziv}."
                } else {
                    for ((kljuc, vrednost) in unosi) {
                        PodsetniciAuta.sacuvaj(context, kljuc, vrednost)
                    }
                    try {
                        PodsetniciAlarm.zakazi(context)
                    } catch (e: Exception) {
                        // Alarmi nisu zakazani; rokovi su ipak sačuvani.
                    }
                    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        traziDozvolu.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        naZatvori()
                    }
                }
            }) {
                Text(text = "SAČUVAJ", fontSize = 18.sp, color = AUTO_ZLATNA)
            }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = AUTO_ZLATNA)
            }
        }
    )
}
