package rs.taksiglas.zajecar

import java.time.ZoneId
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_BOJA = Color(0xFFFFC400)
private val CRNA_BOJA = Color(0xFF000000)
private val CRVENA_BOJA = Color(0xFFEF5350)
private val LINIJA_BOJA = Color(0xFF4E4000)
private val DIJALOG_BOJA = Color(0xFF1A1A1A)

/** Za koji period se pravi PDF izveštaj, računato od izabranog dana. */
enum class PeriodIzvoza { DAN, NEDELJA, MESEC }

private enum class PodEkran { NISTA, STATISTIKA, KOPIJA, DUGOVI }

/**
 * Istorija: spisak dana, pa vožnje izabranog dana.
 * naSacuvaj vraća poruku o grešci ili null ako je izmena uspela.
 * naIzvoz se poziva kad se izabere period za PDF izveštaj; drugi podatak je tačno
 * kad PDF treba poslati na imejl umesto štampe.
 */
@Composable
fun IstorijaEkran(
    dani: List<SmenaPregled>,
    kmPoDanu: Map<String, Double> = emptyMap(),
    izabraniDan: String?,
    voznje: List<Voznja>,
    naNazad: () -> Unit,
    naDan: (String) -> Unit,
    naSacuvaj: (Voznja, UnosIzmene) -> String?,
    naObrisi: (Voznja) -> Unit,
    naIzvoz: (PeriodIzvoza, Boolean) -> Unit,
    stanjeDana: (String) -> StanjeKatanca,
    naOtkljucaj: (String) -> Unit,
    naZakljucaj: (String) -> Unit,
    naPromeniDatum: (String) -> String?
) {
    var podEkran by remember { mutableStateOf(PodEkran.NISTA) }

    if (podEkran == PodEkran.STATISTIKA) {
        BackHandler { podEkran = PodEkran.NISTA }
        StatistikaEkran(
            dani = dani,
            naNazad = { podEkran = PodEkran.NISTA }
        )
    } else if (podEkran == PodEkran.DUGOVI) {
        BackHandler { podEkran = PodEkran.NISTA }
        DugoviEkran(naNazad = { podEkran = PodEkran.NISTA })
    } else if (podEkran == PodEkran.KOPIJA) {
        BackHandler { podEkran = PodEkran.NISTA }
        KopijaEkran(naNazad = { podEkran = PodEkran.NISTA })
    } else {
        IstorijaSadrzaj(
            dani = dani,
            kmPoDanu = kmPoDanu,
            izabraniDan = izabraniDan,
            voznje = voznje,
            naNazad = naNazad,
            naDan = naDan,
            naSacuvaj = naSacuvaj,
            naObrisi = naObrisi,
            naIzvoz = naIzvoz,
            stanjeDana = stanjeDana,
            naOtkljucaj = naOtkljucaj,
            naZakljucaj = naZakljucaj,
            naPromeniDatum = naPromeniDatum,
            naStatistiku = { podEkran = PodEkran.STATISTIKA },
            naKopiju = { podEkran = PodEkran.KOPIJA },
            naDugove = { podEkran = PodEkran.DUGOVI }
        )
    }
}

@Composable
private fun IstorijaSadrzaj(
    dani: List<SmenaPregled>,
    kmPoDanu: Map<String, Double>,
    izabraniDan: String?,
    voznje: List<Voznja>,
    naNazad: () -> Unit,
    naDan: (String) -> Unit,
    naSacuvaj: (Voznja, UnosIzmene) -> String?,
    naObrisi: (Voznja) -> Unit,
    naIzvoz: (PeriodIzvoza, Boolean) -> Unit,
    stanjeDana: (String) -> StanjeKatanca,
    naOtkljucaj: (String) -> Unit,
    naZakljucaj: (String) -> Unit,
    naPromeniDatum: (String) -> String?,
    naStatistiku: () -> Unit,
    naKopiju: () -> Unit,
    naDugove: () -> Unit
) {
    val zona = ZoneId.systemDefault()
    var izabrana by remember { mutableStateOf<Voznja?>(null) }
    var izvozProzor by remember { mutableStateOf(false) }
    var pinZaDan by remember { mutableStateOf<String?>(null) }
    var datumProzor by remember { mutableStateOf(false) }

    // Dani su spakovani: godina -> mesec -> dani. Prošle godine se otvaraju PIN-om.
    var godina by remember { mutableStateOf<String?>(null) }
    var mesec by remember { mutableStateOf<String?>(null) }
    var pinZaGodinu by remember { mutableStateOf<String?>(null) }
    val ovaGodina = java.time.LocalDate.now().year.toString()
    val nazivi = listOf(
        "JANUAR", "FEBRUAR", "MART", "APRIL", "MAJ", "JUN",
        "JUL", "AVGUST", "SEPTEMBAR", "OKTOBAR", "NOVEMBAR", "DECEMBAR"
    )
    fun imeMeseca(m: String): String = nazivi.getOrElse((m.toIntOrNull() ?: 0) - 1) { m }
    val nazad: () -> Unit = {
        if (mesec != null) mesec = null else godina = null
    }
    if (izabraniDan == null && godina != null) BackHandler { nazad() }

    // Zaključan dan se otvara tek posle PIN-a, a ostali odmah.
    val klikDana: (String) -> Unit = { oznaka ->
        if (stanjeDana(oznaka) == StanjeKatanca.ZAKLJUCAN) pinZaDan = oznaka else naDan(oznaka)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CRNA_BOJA)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { if (izabraniDan == null && godina != null) nazad() else naNazad() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_BOJA,
                    contentColor = CRNA_BOJA
                )
            ) {
                Text(text = "NAZAD", fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = if (izabraniDan != null) IzmenaVoznje.lepaOznaka(izabraniDan)
                else listOfNotNull("Istorija", godina, mesec?.let { imeMeseca(it) }).joinToString(" "),
                fontSize = 24.sp,
                color = ZLATNA_BOJA
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (izabraniDan == null) {
            if (dani.isNotEmpty()) {
                Button(
                    onClick = naStatistiku,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZLATNA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "STATISTIKA ADRESA", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Button(
                onClick = naDugove,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_BOJA,
                    contentColor = CRNA_BOJA
                )
            ) {
                Text(text = "DUGOVI", fontSize = 18.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = naKopiju,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LINIJA_BOJA,
                    contentColor = ZLATNA_BOJA
                )
            ) {
                Text(text = "REZERVNA KOPIJA", fontSize = 18.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (dani.isEmpty()) {
                Text(text = "Još nema sačuvanih dana.", fontSize = 18.sp, color = ZLATNA_BOJA)
            } else if (godina == null || mesec == null) {
                // Oznaka smene počinje sa "gggg-mm". Prikazuje se samo ono što ima vožnje.
                val izabranaGodina = godina
                val dugmad = if (izabranaGodina == null) {
                    dani.map { it.oznaka.take(4) }.distinct().sortedDescending()
                } else {
                    dani.filter { it.oznaka.startsWith(izabranaGodina) }
                        .map { it.oznaka.substring(5, 7) }.distinct().sorted()
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(dugmad) { stavka ->
                        val zakljucana = izabranaGodina == null && stavka < ovaGodina
                        val pocetak = if (izabranaGodina == null) stavka else "$izabranaGodina-$stavka"
                        val unutra = dani.filter { it.oznaka.startsWith(pocetak) }
                        Button(
                            onClick = {
                                if (izabranaGodina != null) mesec = stavka
                                else if (zakljucana) pinZaGodinu = stavka
                                else godina = stavka
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (zakljucana) LINIJA_BOJA else ZLATNA_BOJA,
                                contentColor = if (zakljucana) ZLATNA_BOJA else CRNA_BOJA
                            )
                        ) {
                            val naslov = if (izabranaGodina == null) stavka else imeMeseca(stavka)
                            Text(
                                text = naslov + (if (zakljucana) "  🔒" else "") +
                                    "\n${unutra.sumOf { it.brojVoznji }} vožnji · ${unutra.sumOf { it.ukupno }} RSD",
                                fontSize = 20.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(dani.filter { it.oznaka.startsWith("$godina-$mesec") }) { dan ->
                        val stanje = stanjeDana(dan.oznaka)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { klikDana(dan.oznaka) }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = IzmenaVoznje.lepaOznaka(dan.oznaka),
                                    fontSize = 24.sp,
                                    color = ZLATNA_BOJA
                                )
                                Text(
                                    text = "Vožnji: ${dan.brojVoznji}     Ukupno: ${dan.ukupno} RSD",
                                    fontSize = 18.sp,
                                    color = ZLATNA_BOJA
                                )
                                val kmDana = kmPoDanu[dan.oznaka]
                                if (kmDana != null && kmDana > 0.0) {
                                    Text(
                                        text = "Pređeno: ${Merac.kilometri(kmDana)} km",
                                        fontSize = 18.sp,
                                        color = ZLATNA_BOJA
                                    )
                                }
                            }
                            // Katanac na kraju reda: zaključan dan se otključava PIN-om,
                            // otključan dan se zaključava dodirom, dan u toku nema zaključavanje.
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clickable {
                                        when (stanje) {
                                            StanjeKatanca.ZAKLJUCAN -> pinZaDan = dan.oznaka
                                            StanjeKatanca.OTKLJUCAN -> naZakljucaj(dan.oznaka)
                                            StanjeKatanca.U_TOKU -> {}
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Katanac(
                                    zakljucan = stanje == StanjeKatanca.ZAKLJUCAN,
                                    boja = when (stanje) {
                                        StanjeKatanca.ZAKLJUCAN -> ZLATNA_BOJA
                                        StanjeKatanca.OTKLJUCAN -> Color(0xFF43A047)
                                        StanjeKatanca.U_TOKU -> Color(0xFF7A6200)
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(LINIJA_BOJA)
                        )
                    }
                }
            }
        } else {
            val ukupno = voznje.sumOf { Dug.iznos(it) }
            Text(
                text = "Vožnji: ${voznje.size}     Ukupno: $ukupno RSD",
                fontSize = 20.sp,
                color = ZLATNA_BOJA
            )
            val kmDana = Merac.zbirMetara(androidx.compose.ui.platform.LocalContext.current, voznje)
            if (kmDana > 0.0) {
                Text(
                    text = "Pređeno: ${Merac.kilometri(kmDana)} km",
                    fontSize = 20.sp,
                    color = ZLATNA_BOJA
                )
            }
            val neplacenoDana = voznje.sumOf { Dug.dug(it) }
            if (neplacenoDana > 0) {
                Text(
                    text = "NEPLAĆENO (nije u zbiru): $neplacenoDana RSD",
                    fontSize = 18.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color(0xFFFF4D4D)
                )
            }
            Text(
                text = "Dodirni vožnju da je ispraviš ili obrišeš.",
                fontSize = 14.sp,
                color = ZLATNA_BOJA
            )
            if (voznje.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { izvozProzor = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZLATNA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "PDF / ŠTAMPA", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { datumProzor = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LINIJA_BOJA,
                        contentColor = ZLATNA_BOJA
                    )
                ) {
                    Text(text = "PROMENI DATUM SMENE", fontSize = 18.sp)
                }
                if (datumProzor && izabraniDan != null) {
                    PromenaDatumaDijalog(
                        predlog = PromenaDatuma.predlog(voznje, izabraniDan),
                        naPotvrdi = naPromeniDatum,
                        naZatvori = { datumProzor = false }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(voznje) { v ->
                    val pocetak = IzmenaVoznje.formatVreme(v.vremeUnosa, zona)
                    val kraj = v.vremeZavrsetka?.let { IzmenaVoznje.formatVreme(it, zona) } ?: "..."
                    val cena = (v.cena?.let { "$it RSD" } ?: "cena: čeka") +
                        Merac.tekst(androidx.compose.ui.platform.LocalContext.current, v.vremeUnosa)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { izabrana = v }
                            .padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = "${v.broj}. ${v.adresa}",
                            fontSize = 24.sp,
                            color = if (Dug.jeDug(v)) Color(0xFFFF4D4D) else ZLATNA_BOJA,
                            fontWeight = if (Dug.jeDug(v)) androidx.compose.ui.text.font.FontWeight.Bold else null
                        )
                        val gpsRed = PrikazAdresa.red(v)
                        if (gpsRed != null) {
                            Text(text = gpsRed, fontSize = 15.sp, color = ZLATNA_BOJA)
                        }
                        Text(
                            text = "$pocetak – $kraj  ·  $cena" +
                                if (Dug.jeDug(v)) "  NEPLAĆENO" else if (Dug.jePlacenoNaknadno(v)) "  PLAĆENO" else "",
                            fontSize = 18.sp,
                            color = if (Dug.jeDug(v)) Color(0xFFFF4D4D) else if (Dug.jePlacenoNaknadno(v)) Color(0xFF4CAF50) else ZLATNA_BOJA,
                            fontWeight = if (Dug.jeDug(v) || Dug.jePlacenoNaknadno(v)) androidx.compose.ui.text.font.FontWeight.Bold else null
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LINIJA_BOJA)
                    )
                }
            }
        }
    }

    val pinDan = pinZaDan
    if (pinDan != null) {
        PinDijalog(
            nazivDana = IzmenaVoznje.lepaOznaka(pinDan),
            naPotvrdi = {
                pinZaDan = null
                naOtkljucaj(pinDan)
                naDan(pinDan)
            },
            naZatvori = { pinZaDan = null }
        )
    }

    pinZaGodinu?.let { g ->
        PinDijalog(
            nazivDana = "Godina $g",
            naPotvrdi = {
                pinZaGodinu = null
                godina = g
            },
            naZatvori = { pinZaGodinu = null }
        )
    }

    val trenutna = izabrana
    if (trenutna != null) {
        IzmenaDijalog(
            voznja = trenutna,
            zona = zona,
            naSacuvaj = naSacuvaj,
            naObrisi = {
                naObrisi(it)
                izabrana = null
            },
            naZatvori = { izabrana = null }
        )
    }

    if (izvozProzor) {
        IzvozDijalog(
            naIzbor = { period, naImejl ->
                izvozProzor = false
                naIzvoz(period, naImejl)
            },
            naZatvori = { izvozProzor = false }
        )
    }
}

@Composable
private fun IzvozDijalog(
    naIzbor: (PeriodIzvoza, Boolean) -> Unit,
    naZatvori: () -> Unit
) {
    var naImejl by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_BOJA,
        titleContentColor = ZLATNA_BOJA,
        textContentColor = ZLATNA_BOJA,
        title = { Text(text = if (naImejl) "Pošalji PDF na imejl" else "PDF izveštaj") },
        text = {
            Column {
                Button(
                    onClick = { naIzbor(PeriodIzvoza.DAN, naImejl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZLATNA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "OVAJ DAN", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { naIzbor(PeriodIzvoza.NEDELJA, naImejl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZLATNA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "CELA NEDELJA", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { naIzbor(PeriodIzvoza.MESEC, naImejl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZLATNA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "CEO MESEC", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = { naImejl = !naImejl },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LINIJA_BOJA,
                        contentColor = ZLATNA_BOJA
                    )
                ) {
                    Text(
                        text = if (naImejl) "NAZAD NA ŠTAMPU" else "POŠALJI NA IMEJL",
                        fontSize = 18.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_BOJA)
            }
        }
    )
}

@Composable
private fun poljeBoje() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = ZLATNA_BOJA,
    unfocusedTextColor = ZLATNA_BOJA,
    focusedBorderColor = ZLATNA_BOJA,
    unfocusedBorderColor = Color(0xFF8A7000),
    focusedLabelColor = ZLATNA_BOJA,
    unfocusedLabelColor = Color(0xFFB39200),
    cursorColor = ZLATNA_BOJA
)

@Composable
private fun IzmenaDijalog(
    voznja: Voznja,
    zona: ZoneId,
    naSacuvaj: (Voznja, UnosIzmene) -> String?,
    naObrisi: (Voznja) -> Unit,
    naZatvori: () -> Unit
) {
    var adresa by remember(voznja) { mutableStateOf(voznja.adresa) }
    var startna by remember(voznja) { mutableStateOf(voznja.startnaAdresa ?: "") }
    var zavrsna by remember(voznja) { mutableStateOf(voznja.zavrsnaAdresa ?: "") }
    var pocetak by remember(voznja) {
        mutableStateOf(IzmenaVoznje.formatVreme(voznja.vremeUnosa, zona))
    }
    var kraj by remember(voznja) {
        mutableStateOf(voznja.vremeZavrsetka?.let { IzmenaVoznje.formatVreme(it, zona) } ?: "")
    }
    var cena by remember(voznja) { mutableStateOf(voznja.cena?.toString() ?: "") }
    var greska by remember(voznja) { mutableStateOf("") }
    var potvrdaBrisanja by remember(voznja) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_BOJA,
        titleContentColor = ZLATNA_BOJA,
        textContentColor = ZLATNA_BOJA,
        title = { Text(text = "Vožnja ${voznja.broj}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = adresa,
                    onValueChange = { adresa = it },
                    label = { Text("Adresa preuzimanja") },
                    singleLine = true,
                    colors = poljeBoje(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = startna,
                    onValueChange = { startna = it },
                    label = { Text("Startna adresa") },
                    placeholder = { Text(PrikazAdresa.zaPolje(voznja.startLat)) },
                    singleLine = true,
                    colors = poljeBoje(),
                    modifier = Modifier.fillMaxWidth()
                )
                PrikazAdresa.koordinate(voznja.startLat, voznja.startLon)?.let { koordinate ->
                    Text(text = koordinate, fontSize = 12.sp, color = ZLATNA_BOJA)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = zavrsna,
                    onValueChange = { zavrsna = it },
                    label = { Text("Završna adresa") },
                    placeholder = { Text(PrikazAdresa.zaPolje(voznja.krajLat)) },
                    singleLine = true,
                    colors = poljeBoje(),
                    modifier = Modifier.fillMaxWidth()
                )
                PrikazAdresa.koordinate(voznja.krajLat, voznja.krajLon)?.let { koordinate ->
                    Text(text = koordinate, fontSize = 12.sp, color = ZLATNA_BOJA)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pocetak,
                        onValueChange = { pocetak = it },
                        label = { Text("Početak") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = poljeBoje(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = kraj,
                        onValueChange = { kraj = it },
                        label = { Text("Kraj") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = poljeBoje(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cena,
                    onValueChange = { cena = it },
                    label = { Text("Cena (RSD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = poljeBoje(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                DugKontrole(voznja, true)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Vreme npr. 22:15 ili 2215. Prazno polje Kraj, Cena ili adresa ih briše.",
                    fontSize = 12.sp,
                    color = ZLATNA_BOJA
                )
                if (greska.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = greska, fontSize = 16.sp, color = CRVENA_BOJA, textAlign = TextAlign.Start)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val poruka = naSacuvaj(
                        voznja,
                        UnosIzmene(adresa, pocetak, kraj, cena, startna, zavrsna)
                    )
                    if (poruka == null) naZatvori() else greska = poruka
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZLATNA_BOJA,
                    contentColor = CRNA_BOJA
                )
            ) {
                Text(text = "SAČUVAJ", fontSize = 18.sp)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = naZatvori) {
                    Text(text = "OTKAŽI", fontSize = 16.sp, color = ZLATNA_BOJA)
                }
                TextButton(onClick = { potvrdaBrisanja = true }) {
                    Text(text = "OBRIŠI", fontSize = 16.sp, color = CRVENA_BOJA)
                }
            }
        }
    )

    if (potvrdaBrisanja) {
        AlertDialog(
            onDismissRequest = { potvrdaBrisanja = false },
            containerColor = DIJALOG_BOJA,
            titleContentColor = ZLATNA_BOJA,
            textContentColor = ZLATNA_BOJA,
            title = { Text(text = "Obriši vožnju ${voznja.broj}?") },
            text = { Text(text = voznja.adresa) },
            confirmButton = {
                Button(
                    onClick = { naObrisi(voznja) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CRVENA_BOJA,
                        contentColor = CRNA_BOJA
                    )
                ) {
                    Text(text = "DA, OBRIŠI", fontSize = 18.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { potvrdaBrisanja = false }) {
                    Text(text = "NE", fontSize = 16.sp, color = ZLATNA_BOJA)
                }
            }
        )
    }
}
