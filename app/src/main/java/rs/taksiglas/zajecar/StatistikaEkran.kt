package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId

private val STAT_ZLATNA = Color(0xFFFFC400)
private val STAT_CRNA = Color(0xFF000000)
private val STAT_TAMNA = Color(0xFF4E4000)

/** Za koji period se gleda statistika. */
enum class PeriodStatistike(val naziv: String) {
    DAN("DAN"),
    NEDELJA("NEDELJA"),
    MESEC("MESEC"),
    KVARTAL("3 MESECA"),
    POLUGODISTE("6 MESECI"),
    GODINA("GODINA")
}

/** Šta se prikazuje: statistika po adresama ili obračun iz popisa. */
private enum class RezimStatistike { ADRESE, OBRACUN }

/** Vožnja i datum smene u kojoj je upisana. */
data class VoznjaSaDatumom(val datum: LocalDate, val voznja: Voznja)

/** Jedna adresa: koliko puta se vozilo i koliko je ukupno plaćeno. */
data class StavkaAdrese(val adresa: String, val broj: Int, val ukupno: Int)

/** Zbir za izabrani period: adrese poređane po izboru, ukupan broj vožnji i ukupan novac. */
data class ZbirAdresa(val stavke: List<StavkaAdrese>, val brojVoznji: Int, val ukupno: Int)

object StatistikaAdresa {

    private val MESECI_NAZIVI = arrayOf(
        "Januar", "Februar", "Mart", "April", "Maj", "Jun",
        "Jul", "Avgust", "Septembar", "Oktobar", "Novembar", "Decembar"
    )

    /** Ista adresa napisana malim ili velikim slovima, sa kvačicama ili bez, ima isti ključ. */
    fun kljuc(adresa: String): String {
        val latinica = TekstLatinica.izCirilice(adresa)
        return TekstLatinica.bezDijakritika(latinica).filter { it.isLetterOrDigit() }
    }

    /** Datum smene iz oznake poput 2026-12-07 22:00. Vraća null ako se ne može pročitati. */
    fun datumDana(oznaka: String): LocalDate? {
        return try {
            LocalDate.parse(oznaka.take(10))
        } catch (e: Exception) {
            null
        }
    }

    /** Ključ grupe: ista adresa, uzimajući u obzir adrese koje je vozač spojio. */
    fun kljucGrupe(adresa: String, aliasi: Map<String, String>): String {
        return AdreseAliasi.razresi(kljuc(adresa), aliasi)
    }

    fun izracunaj(
        voznje: List<Voznja>,
        poNovcu: Boolean,
        aliasi: Map<String, String>
    ): ZbirAdresa {
        val grupe = LinkedHashMap<String, MutableList<Voznja>>()
        for (v in voznje) {
            val k = kljucGrupe(v.adresa, aliasi)
            if (k.isEmpty()) continue
            grupe.getOrPut(k) { ArrayList() }.add(v)
        }

        val stavke = ArrayList<StavkaAdrese>()
        for (lista in grupe.values) {
            // Za prikaz se uzima način pisanja koji se najčešće koristio.
            val naziv = lista
                .groupingBy { it.adresa.trim() }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: lista.first().adresa
            stavke.add(StavkaAdrese(naziv, lista.size, lista.sumOf { Dug.iznos(it) }))
        }

        val poredjane = if (poNovcu) {
            stavke.sortedWith(
                compareByDescending<StavkaAdrese> { it.ukupno }
                    .thenByDescending { it.broj }
                    .thenBy { it.adresa }
            )
        } else {
            stavke.sortedWith(
                compareByDescending<StavkaAdrese> { it.broj }
                    .thenByDescending { it.ukupno }
                    .thenBy { it.adresa }
            )
        }
        return ZbirAdresa(
            stavke = poredjane,
            brojVoznji = stavke.sumOf { it.broj },
            ukupno = stavke.sumOf { it.ukupno }
        )
    }

    /** Prvi i poslednji dan perioda koji sadrži dan sidro. */
    fun raspon(period: PeriodStatistike, sidro: LocalDate): Pair<LocalDate, LocalDate> {
        return when (period) {
            PeriodStatistike.DAN -> Pair(sidro, sidro)
            PeriodStatistike.NEDELJA -> {
                val ponedeljak = sidro.minusDays((sidro.dayOfWeek.value - 1).toLong())
                Pair(ponedeljak, ponedeljak.plusDays(6))
            }
            PeriodStatistike.MESEC -> {
                val prvi = sidro.withDayOfMonth(1)
                Pair(prvi, prvi.plusMonths(1).minusDays(1))
            }
            PeriodStatistike.KVARTAL -> {
                val prviMesec = ((sidro.monthValue - 1) / 3) * 3 + 1
                val prvi = LocalDate.of(sidro.year, prviMesec, 1)
                Pair(prvi, prvi.plusMonths(3).minusDays(1))
            }
            PeriodStatistike.POLUGODISTE -> {
                val prviMesec = if (sidro.monthValue <= 6) 1 else 7
                val prvi = LocalDate.of(sidro.year, prviMesec, 1)
                Pair(prvi, prvi.plusMonths(6).minusDays(1))
            }
            PeriodStatistike.GODINA -> Pair(
                LocalDate.of(sidro.year, 1, 1),
                LocalDate.of(sidro.year, 12, 31)
            )
        }
    }

    /** Pomera sidro za jedan period unapred (smer 1) ili unazad (smer -1). */
    fun pomeri(period: PeriodStatistike, sidro: LocalDate, smer: Int): LocalDate {
        return when (period) {
            PeriodStatistike.DAN -> sidro.plusDays(smer.toLong())
            PeriodStatistike.NEDELJA -> sidro.plusWeeks(smer.toLong())
            PeriodStatistike.MESEC -> sidro.plusMonths(smer.toLong())
            PeriodStatistike.KVARTAL -> sidro.plusMonths(3L * smer)
            PeriodStatistike.POLUGODISTE -> sidro.plusMonths(6L * smer)
            PeriodStatistike.GODINA -> sidro.plusYears(smer.toLong())
        }
    }

    fun naslov(period: PeriodStatistike, sidro: LocalDate): String {
        val granice = raspon(period, sidro)
        val od = granice.first
        val kraj = granice.second
        return when (period) {
            PeriodStatistike.DAN -> IzvozPdf.naslovDana(sidro)
            PeriodStatistike.NEDELJA ->
                IzvozPdf.datumTekst(od) + " – " + IzvozPdf.datumTekst(kraj)
            PeriodStatistike.MESEC -> MESECI_NAZIVI[sidro.monthValue - 1] + " " + sidro.year + "."
            PeriodStatistike.KVARTAL ->
                ((od.monthValue - 1) / 3 + 1).toString() + ". tromesečje " + od.year + "."
            PeriodStatistike.POLUGODISTE ->
                (if (od.monthValue == 1) "1" else "2") + ". polugodište " + od.year + "."
            PeriodStatistike.GODINA -> od.year.toString() + ". godina"
        }
    }

    /** Sve vožnje sa jedne adrese, najnovije prvo. */
    fun voznjeAdrese(
        lista: List<VoznjaSaDatumom>,
        adresa: String,
        aliasi: Map<String, String>
    ): List<VoznjaSaDatumom> {
        val trazeni = kljucGrupe(adresa, aliasi)
        return lista
            .filter { kljucGrupe(it.voznja.adresa, aliasi) == trazeni }
            .sortedWith(
                compareByDescending<VoznjaSaDatumom> { it.datum }
                    .thenByDescending { it.voznja.vremeUnosa }
            )
    }

    fun najnovijiDatum(lista: List<VoznjaSaDatumom>): LocalDate {
        var najnoviji: LocalDate? = null
        for (x in lista) {
            val trenutni = najnoviji
            if (trenutni == null || x.datum.isAfter(trenutni)) najnoviji = x.datum
        }
        return najnoviji ?: LocalDate.now()
    }
}

/** Učitava sve vožnje svih sačuvanih dana, zajedno sa datumom smene. */
private fun ucitajSveVoznje(context: Context, dani: List<SmenaPregled>): List<VoznjaSaDatumom> {
    val rezultat = ArrayList<VoznjaSaDatumom>()
    val baza = VoznjaBaza(context)
    try {
        for (dan in dani) {
            val datum = StatistikaAdresa.datumDana(dan.oznaka) ?: continue
            for (v in baza.ucitaj(dan.oznaka)) {
                rezultat.add(VoznjaSaDatumom(datum, v))
            }
        }
    } catch (e: Exception) {
        // Ako čitanje ne uspe, prikazuje se ono što je već učitano.
    } finally {
        baza.close()
    }
    return rezultat
}

/**
 * Statistika: po adresama (koja se adresa najviše vozi, koliko vožnji i novca) ili obračun
 * iz popisa smena, za dan, nedelju, mesec, tri meseca, šest meseci ili godinu.
 */
@Composable
fun StatistikaEkran(
    dani: List<SmenaPregled>,
    naNazad: () -> Unit
) {
    val context = LocalContext.current
    val sve = remember(dani) { ucitajSveVoznje(context, dani) }

    var period by remember { mutableStateOf(PeriodStatistike.MESEC) }
    var sidro by remember(sve) { mutableStateOf(StatistikaAdresa.najnovijiDatum(sve)) }
    var poNovcu by remember { mutableStateOf(false) }
    var rezim by remember { mutableStateOf(RezimStatistike.ADRESE) }

    val obracun = remember(dani, period, sidro, rezim) {
        if (rezim == RezimStatistike.OBRACUN) {
            val granice = StatistikaAdresa.raspon(period, sidro)
            ObracunPerioda.izracunaj(context, dani, granice.first, granice.second)
        } else {
            null
        }
    }

    var aliasi by remember { mutableStateOf(AdreseAliasi.ucitaj(context)) }
    var izabranaAdresa by remember { mutableStateOf<StavkaAdrese?>(null) }
    var spajanjeIzvor by remember { mutableStateOf<StavkaAdrese?>(null) }
    var potvrdaSpajanja by remember { mutableStateOf<StavkaAdrese?>(null) }
    var poruka by remember { mutableStateOf("") }

    val voznjeUPeriodu = remember(sve, period, sidro) {
        val granice = StatistikaAdresa.raspon(period, sidro)
        val rezultat = ArrayList<VoznjaSaDatumom>()
        for (x in sve) {
            if (x.datum.isBefore(granice.first) || x.datum.isAfter(granice.second)) continue
            rezultat.add(x)
        }
        rezultat
    }

    val zbir = remember(voznjeUPeriodu, poNovcu, aliasi) {
        StatistikaAdresa.izracunaj(voznjeUPeriodu.map { it.voznja }, poNovcu, aliasi)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(STAT_CRNA)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = naNazad,
                colors = ButtonDefaults.buttonColors(
                    containerColor = STAT_ZLATNA,
                    contentColor = STAT_CRNA
                )
            ) {
                Text(text = "NAZAD", fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = if (rezim == RezimStatistike.ADRESE) "Statistika adresa" else "Obračun",
                fontSize = 24.sp,
                color = STAT_ZLATNA
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DugmeBiranja(
                tekst = "ADRESE",
                izabrano = rezim == RezimStatistike.ADRESE,
                modifier = Modifier.weight(1f),
                naKlik = { rezim = RezimStatistike.ADRESE }
            )
            DugmeBiranja(
                tekst = "OBRAČUN",
                izabrano = rezim == RezimStatistike.OBRACUN,
                modifier = Modifier.weight(1f),
                naKlik = { rezim = RezimStatistike.OBRACUN }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        val prvaTri = listOf(
            PeriodStatistike.DAN, PeriodStatistike.NEDELJA, PeriodStatistike.MESEC
        )
        val drugaTri = listOf(
            PeriodStatistike.KVARTAL, PeriodStatistike.POLUGODISTE, PeriodStatistike.GODINA
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (p in prvaTri) {
                DugmeBiranja(
                    tekst = p.naziv,
                    izabrano = p == period,
                    modifier = Modifier.weight(1f),
                    naKlik = { period = p }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (p in drugaTri) {
                DugmeBiranja(
                    tekst = p.naziv,
                    izabrano = p == period,
                    modifier = Modifier.weight(1f),
                    naKlik = { period = p }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { sidro = StatistikaAdresa.pomeri(period, sidro, -1) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = STAT_TAMNA,
                    contentColor = STAT_ZLATNA
                )
            ) {
                Text(text = "<", fontSize = 20.sp)
            }
            Text(
                text = StatistikaAdresa.naslov(period, sidro),
                fontSize = 18.sp,
                color = STAT_ZLATNA,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            Button(
                onClick = { sidro = StatistikaAdresa.pomeri(period, sidro, 1) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = STAT_TAMNA,
                    contentColor = STAT_ZLATNA
                )
            ) {
                Text(text = ">", fontSize = 20.sp)
            }
        }

        if (rezim == RezimStatistike.OBRACUN && obracun != null) {
            Spacer(modifier = Modifier.height(12.dp))
            ObracunTelo(
                zbir = obracun,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Vožnji: ${zbir.brojVoznji}   Ukupno: ${IzvozPdf.iznos(zbir.ukupno)}",
                fontSize = 18.sp,
                color = STAT_ZLATNA
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DugmeBiranja(
                    tekst = "PO BROJU",
                    izabrano = !poNovcu,
                    modifier = Modifier.weight(1f),
                    naKlik = { poNovcu = false }
                )
                DugmeBiranja(
                    tekst = "PO NOVCU",
                    izabrano = poNovcu,
                    modifier = Modifier.weight(1f),
                    naKlik = { poNovcu = true }
                )
            }

            if (zbir.stavke.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        poruka = ""
                        try {
                            StatistikaPdf.stampaj(
                                context,
                                "Statistika_adresa_" + sidro.toString(),
                                StatistikaAdresa.naslov(period, sidro),
                                poNovcu,
                                zbir
                            )
                        } catch (e: Exception) {
                            poruka = "Ne mogu da otvorim štampu: ${e.message}"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = STAT_ZLATNA,
                        contentColor = STAT_CRNA
                    )
                ) {
                    Text(text = "PDF / ŠTAMPA", fontSize = 16.sp)
                }
                if (poruka.isNotEmpty()) {
                    Text(text = poruka, fontSize = 14.sp, color = Color(0xFFEF5350))
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Dodirni adresu da vidiš sve njene vožnje.",
                fontSize = 14.sp,
                color = STAT_ZLATNA
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (zbir.stavke.isEmpty()) {
                Text(
                    text = "Nema vožnji u ovom periodu.",
                    fontSize = 18.sp,
                    color = STAT_ZLATNA
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    itemsIndexed(zbir.stavke) { indeks, stavka ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { izabranaAdresa = stavka }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "${indeks + 1}. ${stavka.adresa}",
                                fontSize = 22.sp,
                                color = STAT_ZLATNA
                            )
                            Text(
                                text = "Vožnji: ${stavka.broj}     ${IzvozPdf.iznos(stavka.ukupno)}",
                                fontSize = 18.sp,
                                color = STAT_ZLATNA
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(STAT_TAMNA)
                        )
                    }
                }
            }
        }
    }

    val odabrana = izabranaAdresa
    if (odabrana != null) {
        val zona = ZoneId.systemDefault()
        val voznjeAdrese = StatistikaAdresa.voznjeAdrese(voznjeUPeriodu, odabrana.adresa, aliasi)
        val nacini = voznjeAdrese.map { it.voznja.adresa.trim() }.distinct()
        val kljucOdabrane = StatistikaAdresa.kljucGrupe(odabrana.adresa, aliasi)
        AlertDialog(
            onDismissRequest = { izabranaAdresa = null },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = STAT_ZLATNA,
            textContentColor = STAT_ZLATNA,
            title = { Text(text = odabrana.adresa) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Vožnji: ${odabrana.broj}   Ukupno: ${IzvozPdf.iznos(odabrana.ukupno)}",
                        fontSize = 18.sp,
                        color = STAT_ZLATNA
                    )
                    if (nacini.size > 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Upisano kao: " + nacini.joinToString("; "),
                            fontSize = 14.sp,
                            color = STAT_ZLATNA
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            spajanjeIzvor = odabrana
                            izabranaAdresa = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = STAT_TAMNA,
                            contentColor = STAT_ZLATNA
                        )
                    ) {
                        Text(text = "SPOJI SA DRUGOM ADRESOM", fontSize = 14.sp, maxLines = 1)
                    }
                    if (AdreseAliasi.imaSpojenih(aliasi, kljucOdabrane)) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                val nova = AdreseAliasi.raspoji(aliasi, kljucOdabrane)
                                if (AdreseAliasi.sacuvaj(context, nova)) {
                                    aliasi = nova
                                    poruka = ""
                                } else {
                                    poruka = "Ne mogu da sačuvam izmenu. Proverite telefon."
                                }
                                izabranaAdresa = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = STAT_TAMNA,
                                contentColor = STAT_ZLATNA
                            )
                        ) {
                            Text(text = "RASPOJI SPOJENE ADRESE", fontSize = 14.sp, maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    for (x in voznjeAdrese) {
                        val vreme = IzmenaVoznje.formatVreme(x.voznja.vremeUnosa, zona)
                        val cena = (x.voznja.cena?.let { IzvozPdf.iznos(it) } ?: "cena: čeka") +
                            if (Dug.jeDug(x.voznja)) " (neplaćeno)" else ""
                        Text(
                            text = IzvozPdf.datumTekst(x.datum) + "  " + vreme + "  ·  " + cena,
                            fontSize = 16.sp,
                            color = STAT_ZLATNA,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { izabranaAdresa = null }) {
                    Text(text = "ZATVORI", fontSize = 16.sp, color = STAT_ZLATNA)
                }
            }
        )
    }

    val izvorSpajanja = spajanjeIzvor
    if (izvorSpajanja != null) {
        val kljucIzvora = StatistikaAdresa.kljucGrupe(izvorSpajanja.adresa, aliasi)
        AlertDialog(
            onDismissRequest = { spajanjeIzvor = null },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = STAT_ZLATNA,
            textContentColor = STAT_ZLATNA,
            title = { Text(text = "Koja adresa se spaja?") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Ostaje: ${izvorSpajanja.adresa}\nDodirni adresu koja treba da se spoji u nju.",
                        fontSize = 14.sp,
                        color = STAT_ZLATNA
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    for (s in zbir.stavke) {
                        if (StatistikaAdresa.kljucGrupe(s.adresa, aliasi) == kljucIzvora) continue
                        Text(
                            text = "${s.adresa}  ·  ${s.broj}",
                            fontSize = 18.sp,
                            color = STAT_ZLATNA,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { potvrdaSpajanja = s }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { spajanjeIzvor = null }) {
                    Text(text = "OTKAŽI", fontSize = 16.sp, color = STAT_ZLATNA)
                }
            }
        )
    }

    val sporedna = potvrdaSpajanja
    if (izvorSpajanja != null && sporedna != null) {
        AlertDialog(
            onDismissRequest = { potvrdaSpajanja = null },
            containerColor = Color(0xFF1A1A1A),
            titleContentColor = STAT_ZLATNA,
            textContentColor = STAT_ZLATNA,
            title = { Text(text = "Spojiti adrese?") },
            text = {
                Text(
                    text = "\"${sporedna.adresa}\" će se računati kao \"${izvorSpajanja.adresa}\". " +
                        "Važi za sve periode. Možeš da raspojiš kasnije.",
                    fontSize = 16.sp,
                    color = STAT_ZLATNA
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nova = AdreseAliasi.spoji(
                            aliasi,
                            StatistikaAdresa.kljuc(sporedna.adresa),
                            StatistikaAdresa.kljuc(izvorSpajanja.adresa)
                        )
                        if (AdreseAliasi.sacuvaj(context, nova)) {
                            aliasi = nova
                            poruka = ""
                        } else {
                            poruka = "Ne mogu da sačuvam izmenu. Proverite telefon."
                        }
                        potvrdaSpajanja = null
                        spajanjeIzvor = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = STAT_ZLATNA,
                        contentColor = STAT_CRNA
                    )
                ) {
                    Text(text = "DA, SPOJI", fontSize = 16.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { potvrdaSpajanja = null }) {
                    Text(text = "NE", fontSize = 16.sp, color = STAT_ZLATNA)
                }
            }
        )
    }
}

@Composable
private fun DugmeBiranja(
    tekst: String,
    izabrano: Boolean,
    modifier: Modifier,
    naKlik: () -> Unit
) {
    Button(
        onClick = naKlik,
        modifier = modifier.height(44.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (izabrano) STAT_ZLATNA else STAT_TAMNA,
            contentColor = if (izabrano) STAT_CRNA else STAT_ZLATNA
        )
    ) {
        Text(
            text = tekst,
            fontSize = 14.sp,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}
