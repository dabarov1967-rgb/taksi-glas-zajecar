package rs.taksiglas.zajecar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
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

private val ZLATNA_POPIS = Color(0xFFFFC400)
private val CRNA_POPIS = Color(0xFF000000)
private val CRVENA_POPIS = Color(0xFFEF5350)
private val DIJALOG_POPIS = Color(0xFF1A1A1A)
private val VISE_RAZMAKA_POPIS = Regex("\\s+")

private class ProveraPopisa(val podaci: PopisPodaci?, val greska: String?)

/** Kilometraža: prazno polje ili samo cifre (najviše 7). */
private fun popisKmIspravan(tekst: String): Boolean {
    return tekst.isEmpty() || (tekst.length <= 7 && tekst.all { c -> c.isDigit() })
}

private fun popisKmVrednost(tekst: String): Int? {
    return if (tekst.isEmpty()) null else tekst.toIntOrNull()
}

/** Procenti upisani uz neštiklirane vožnje; prazna i neispravna polja se preskaču. */
private fun sopstveniProcenti(tekstovi: Map<Long, String>, stiklirane: Set<Long>): Map<Long, Int> {
    val rezultat = HashMap<Long, Int>()
    for ((vreme, tekst) in tekstovi) {
        if (vreme in stiklirane) continue
        val n = tekst.trim().toIntOrNull() ?: continue
        if (n in 0..100) rezultat[vreme] = n
    }
    return rezultat
}

/** Prazno polje znači predloženih 30%. Null ako nije broj od 0 do 100. */
private fun procenatVrednost(tekst: String): Int? {
    val t = tekst.trim()
    if (t.isEmpty()) return PopisPravilo.PROCENAT_POSEBNI
    return t.toIntOrNull()?.takeIf { it in 0..100 }
}

private fun proveriPopis(
    vozac: String,
    dispicarka: String,
    pocetna: String,
    zavrsna: String,
    plin: String,
    benzin: String,
    ostali: String,
    plinL: String,
    benzinL: String,
    posebne: Set<Long>,
    procenat: String,
    procentiTekst: Map<Long, String>
): ProveraPopisa {
    val p = pocetna.trim()
    val z = zavrsna.trim()
    if (!popisKmIspravan(p)) {
        return ProveraPopisa(null, "Početna kilometraža mora biti broj, npr. 437667.")
    }
    if (!popisKmIspravan(z)) {
        return ProveraPopisa(null, "Završna kilometraža mora biti broj, npr. 437886.")
    }
    val pocetnaKm = popisKmVrednost(p)
    val zavrsnaKm = popisKmVrednost(z)
    if (pocetnaKm != null && zavrsnaKm != null && zavrsnaKm < pocetnaKm) {
        return ProveraPopisa(null, "Završna kilometraža ne može biti manja od početne.")
    }
    val plinIznos = PopisPravilo.saberi(plin)
        ?: return ProveraPopisa(null, "Plin: upiši iznos, npr. 2650 ili 2650+1000.")
    val benzinIznos = PopisPravilo.saberi(benzin)
        ?: return ProveraPopisa(null, "Benzin: upiši iznos, npr. 500 ili 500+300.")
    val ostaliIznos = PopisPravilo.saberi(ostali)
        ?: return ProveraPopisa(null, "Ostali troškovi: upiši iznos, npr. 800 ili 500+300.")
    val plinLitara = PopisPravilo.saberiLitre(plinL)
        ?: return ProveraPopisa(null, "Plin litri: upiši broj, npr. 30,5.")
    val benzinLitara = PopisPravilo.saberiLitre(benzinL)
        ?: return ProveraPopisa(null, "Benzin litri: upiši broj, npr. 10,5.")
    val posebanProcenat = procenatVrednost(procenat)
        ?: return ProveraPopisa(null, "Procenat: upiši broj od 0 do 100, npr. 25.")
    val loseUpisan = procentiTekst.any { (vreme, tekst) ->
        vreme !in posebne && tekst.isNotBlank() && tekst.trim().toIntOrNull()?.takeIf { it in 0..100 } == null
    }
    if (loseUpisan) {
        return ProveraPopisa(null, "Procenat uz vožnju mora biti broj od 0 do 100.")
    }
    return ProveraPopisa(
        PopisPodaci(
            vozac = vozac.trim().replace(VISE_RAZMAKA_POPIS, " "),
            dispicarka = dispicarka.trim().replace(VISE_RAZMAKA_POPIS, " "),
            pocetnaKm = pocetnaKm,
            zavrsnaKm = zavrsnaKm,
            plin = plinIznos,
            benzin = benzinIznos,
            ostaliTroskovi = ostaliIznos,
            plinLitara = plinLitara,
            benzinLitara = benzinLitara,
            posebneVoznje = posebne,
            posebanProcenat = posebanProcenat,
            procentiVoznji = sopstveniProcenti(procentiTekst, posebne)
        ),
        null
    )
}

@Composable
private fun poljeBojePopis() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_POPIS,
    unfocusedTextColor = ZLATNA_POPIS,
    focusedBorderColor = ZLATNA_POPIS,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_POPIS,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_POPIS
)

/**
 * Prozor za popis smene. pazar je zbir cena vožnji smene.
 * naSacuvaj i naStampaj vraćaju poruku o grešci ili null ako je uspelo.
 */
@Composable
fun PopisDijalog(
    podaci: PopisPodaci,
    pazar: Int,
    neplaceno: Int = 0,
    smena: Int? = null,
    kmVoznje: Double = 0.0,
    voznje: List<Voznja> = emptyList(),
    naSacuvaj: (PopisPodaci) -> String?,
    naStampaj: (PopisPodaci) -> String?,
    naPosalji: (PopisPodaci) -> String?,
    naZatvori: () -> Unit
) {
    var vozac by remember { mutableStateOf(podaci.vozac) }
    var dispicarka by remember { mutableStateOf(podaci.dispicarka) }
    // Nova smena počinje od završne kilometraže prošle smene.
    val kontekstKm = androidx.compose.ui.platform.LocalContext.current
    var pocetna by remember {
        mutableStateOf(
            (podaci.pocetnaKm ?: PopisSkladiste(kontekstKm).poslednjaKm())?.toString() ?: ""
        )
    }
    var zavrsna by remember { mutableStateOf(podaci.zavrsnaKm?.toString() ?: "") }
    var plin by remember { mutableStateOf(if (podaci.plin > 0) podaci.plin.toString() else "") }
    var benzin by remember {
        mutableStateOf(if (podaci.benzin > 0) podaci.benzin.toString() else "")
    }
    var ostali by remember {
        mutableStateOf(if (podaci.ostaliTroskovi > 0) podaci.ostaliTroskovi.toString() else "")
    }
    var plinL by remember {
        mutableStateOf(if (podaci.plinLitara > 0) PopisPravilo.litri(podaci.plinLitara) else "")
    }
    var benzinL by remember {
        mutableStateOf(if (podaci.benzinLitara > 0) PopisPravilo.litri(podaci.benzinLitara) else "")
    }
    var posebne by remember { mutableStateOf(podaci.posebneVoznje) }
    var procenatTekst by remember { mutableStateOf(podaci.posebanProcenat.toString()) }
    var procentiVoznji by remember {
        mutableStateOf(podaci.procentiVoznji.mapValues { it.value.toString() })
    }
    var spisakOtvoren by remember { mutableStateOf(false) }
    var greska by remember { mutableStateOf("") }

    val pregled = PopisPravilo.izracunaj(
        pazar,
        PopisPodaci(
            pocetnaKm = popisKmVrednost(pocetna.trim()),
            zavrsnaKm = popisKmVrednost(zavrsna.trim()),
            plin = PopisPravilo.saberi(plin) ?: 0,
            benzin = PopisPravilo.saberi(benzin) ?: 0,
            ostaliTroskovi = PopisPravilo.saberi(ostali) ?: 0,
            posebneVoznje = posebne,
            posebanProcenat = procenatVrednost(procenatTekst) ?: PopisPravilo.PROCENAT_POSEBNI
        ),
        PopisPravilo.posebanPazar(
            voznje,
            PopisPodaci(
                posebneVoznje = posebne,
                posebanProcenat = procenatVrednost(procenatTekst) ?: PopisPravilo.PROCENAT_POSEBNI,
                procentiVoznji = sopstveniProcenti(procentiVoznji, posebne)
            )
        )
    )
    val ostaliIznos = PopisPravilo.saberi(ostali) ?: 0
    val gorivo = (PopisPravilo.saberi(plin) ?: 0) + (PopisPravilo.saberi(benzin) ?: 0)
    val kontekstGoriva = androidx.compose.ui.platform.LocalContext.current
    val potrosnja = remember {
        GorivoObracun.ucitaj(kontekstGoriva)
        GorivoObracun.tekst(System.currentTimeMillis())
    }

    val izvrsi: ((PopisPodaci) -> String?) -> Unit = { akcija ->
        val provera = proveriPopis(
            vozac, dispicarka, pocetna, zavrsna, plin, benzin, ostali, plinL, benzinL,
            posebne, procenatTekst, procentiVoznji
        )
        val novi = provera.podaci
        if (novi == null) {
            greska = provera.greska ?: "Proveri unos."
        } else {
            val poruka = akcija(novi)
            if (poruka == null) naZatvori() else greska = poruka
        }
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_POPIS,
        titleContentColor = ZLATNA_POPIS,
        textContentColor = ZLATNA_POPIS,
        title = { Text(text = if (smena != null) "Popis · Smena $smena" else "Popis") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = vozac,
                    onValueChange = { vozac = it },
                    label = { Text("Vozač") },
                    singleLine = true,
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = dispicarka,
                    onValueChange = { dispicarka = it },
                    label = { Text("Dispičarka") },
                    singleLine = true,
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = pocetna,
                    onValueChange = { pocetna = it },
                    label = { Text("Početna kilometraža") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = zavrsna,
                    onValueChange = { zavrsna = it },
                    label = { Text("Završna kilometraža") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = plin,
                    onValueChange = { plin = it },
                    label = { Text("Plin (RSD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = plinL,
                    onValueChange = { plinL = it },
                    label = { Text("Plin (litara)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = benzin,
                    onValueChange = { benzin = it },
                    label = { Text("Benzin (RSD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = benzinL,
                    onValueChange = { benzinL = it },
                    label = { Text("Benzin (litara)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = ostali,
                    onValueChange = { ostali = it },
                    label = { Text("Ostalo (RSD)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = poljeBojePopis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Ostalo = ulje, pranje i sl. Plin, benzin i ostalo mogu kao zbir, npr. 2650+1000.",
                    fontSize = 12.sp,
                    color = ZLATNA_POPIS
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { spisakOtvoren = !spisakOtvoren },
                    border = BorderStroke(2.dp, ZLATNA_POPIS),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (spisakOtvoren) "ZATVORI SPISAK" else "% PO VOŽNJAMA",
                        fontSize = 16.sp,
                        maxLines = 1,
                        color = ZLATNA_POPIS
                    )
                }
                if (spisakOtvoren) {
                    // Neplaćene vožnje nisu u pazaru, pa ih nema na spisku.
                    val zaIzbor = voznje.filter { Dug.iznos(it) > 0 }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = procenatTekst,
                        onValueChange = { procenatTekst = it },
                        label = { Text("% za štiklirane", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = poljeBojePopis(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (zaIzbor.isEmpty()) {
                        Text(text = "Nema vožnji sa cenom.", fontSize = 14.sp, color = ZLATNA_POPIS)
                    } else {
                        // Dalje vožnje ostaju na 25%, pa ih "štikliraj sve" preskače.
                        val dalje = zaIzbor.filter { Dalja.je(it.vremeUnosa) }
                            .map { it.vremeUnosa }.toSet()
                        val obicne = zaIzbor.map { it.vremeUnosa }.toSet() - dalje
                        val sveStiklirane = obicne.isNotEmpty() && obicne.all { it in posebne }
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                posebne = if (sveStiklirane) {
                                    posebne - obicne - dalje
                                } else {
                                    posebne + obicne - dalje
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZLATNA_POPIS,
                                contentColor = CRNA_POPIS
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (sveStiklirane) "DEŠTIKLIRAJ SVE" else "ŠTIKLIRAJ SVE",
                                fontSize = 16.sp
                            )
                        }
                    }
                    for (v in zaIzbor) {
                        val oznacena = v.vremeUnosa in posebne
                        val promeni = {
                            posebne = if (oznacena) posebne - v.vremeUnosa else posebne + v.vremeUnosa
                        }
                        // Gore kvadratić i adresa preko cele širine, ispod cena i procenat.
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = oznacena,
                                onCheckedChange = { promeni() },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = ZLATNA_POPIS,
                                    uncheckedColor = ZLATNA_POPIS,
                                    checkmarkColor = CRNA_POPIS
                                )
                            )
                            Text(
                                text = "${v.broj}. ${v.adresa}" +
                                    (if (Dalja.je(v.vremeUnosa)) "  (dalja)" else ""),
                                fontSize = 15.sp,
                                color = ZLATNA_POPIS,
                                modifier = Modifier.weight(1f).clickable { promeni() }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = IzvozPdf.iznos(Dug.iznos(v)),
                                fontSize = 16.sp,
                                color = ZLATNA_POPIS,
                                modifier = Modifier.weight(1f)
                            )
                            if (oznacena) {
                                Text(
                                    text = "${procenatVrednost(procenatTekst) ?: PopisPravilo.PROCENAT_POSEBNI}%",
                                    fontSize = 18.sp,
                                    color = ZLATNA_POPIS
                                )
                            } else {
                                OutlinedTextField(
                                    value = procentiVoznji[v.vremeUnosa] ?: "",
                                    onValueChange = {
                                        procentiVoznji = procentiVoznji + (v.vremeUnosa to it)
                                    },
                                    placeholder = { Text("${PopisPravilo.osnovni(v)}") },
                                    suffix = { Text("%", color = ZLATNA_POPIS) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = poljeBojePopis(),
                                    modifier = Modifier.width(110.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Pazar: " + IzvozPdf.iznos(pregled.pazar),
                    fontSize = 16.sp,
                    color = ZLATNA_POPIS
                )
                if (neplaceno > 0) {
                    Text(
                        text = "NEPLAĆENO (nije u pazaru): " + IzvozPdf.iznos(neplaceno),
                        fontSize = 16.sp,
                        color = Color(0xFFFF4D4D),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
                Text(
                    text = "Pređeno: " + (pregled.predjeno?.let { "$it km" } ?: "—"),
                    fontSize = 16.sp,
                    color = ZLATNA_POPIS
                )
                if (kmVoznje > 0.0) {
                    Text(
                        text = "Po vožnjama (izmereno): " + Merac.kilometri(kmVoznje) + " km",
                        fontSize = 16.sp,
                        color = ZLATNA_POPIS
                    )
                }
                if (potrosnja.isNotEmpty()) {
                    Text(
                        text = "Potrošnja: $potrosnja",
                        fontSize = 16.sp,
                        color = ZLATNA_POPIS
                    )
                }
                Text(
                    text = "Dnevnica (${pregled.oznaka}): " + IzvozPdf.iznos(pregled.dnevnica),
                    fontSize = 16.sp,
                    color = ZLATNA_POPIS
                )
                Text(
                    text = "Plin + benzin: " + IzvozPdf.iznos(gorivo),
                    fontSize = 16.sp,
                    color = ZLATNA_POPIS
                )
                if (ostaliIznos > 0) {
                    Text(
                        text = "Ostali troškovi: " + IzvozPdf.iznos(ostaliIznos),
                        fontSize = 16.sp,
                        color = ZLATNA_POPIS
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "OSTALO: " + IzvozPdf.iznos(pregled.ostalo),
                    fontSize = 22.sp,
                    color = ZLATNA_POPIS
                )

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { izvrsi(naPosalji) },
                    border = BorderStroke(2.dp, ZLATNA_POPIS),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "POŠALJI (VIBER)",
                        fontSize = 16.sp,
                        maxLines = 1,
                        color = ZLATNA_POPIS
                    )
                }

                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = CRVENA_POPIS)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { izvrsi(naSacuvaj) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_POPIS,
                    contentColor = CRNA_POPIS
                )
            ) {
                Text(text = "SAČUVAJ", fontSize = 18.sp)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = naZatvori) {
                    Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_POPIS)
                }
                TextButton(onClick = { izvrsi(naStampaj) }) {
                    Text(text = "ŠTAMPAJ", fontSize = 16.sp, color = ZLATNA_POPIS)
                }
            }
        }
    )
}
