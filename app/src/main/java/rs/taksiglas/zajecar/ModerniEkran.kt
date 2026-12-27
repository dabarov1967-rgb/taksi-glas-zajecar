package rs.taksiglas.zajecar

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private class Boje(
    val pozadina: Color, val kartica: Color, val tekst: Color, val pazar: Color,
    val vozac: Color, val vozacTekst: Color, val dispecar: Color, val dispecarTekst: Color,
    val placeno: Color
)

private val NOCNE = Boje(
    Color(0xFF0E1230), Color(0xFF1C2250), Color(0xFFF4F6FF), Color(0xFF6A4BF0),
    Color(0xFF3DF5C0), Color(0xFF08231C), Color(0xFFFF8A5B), Color(0xFF2B0E03), Color(0xFF3DF5C0)
)
private val SVETLE = Boje(
    Color(0xFFF3F5F8), Color.White, Color(0xFF111418), Color(0xFF111418),
    Color(0xFFFFC400), Color(0xFF111418), Color(0xFF1D4ED8), Color.White, Color(0xFF15803D)
)

@Composable
private fun Taster(
    natpis: String, pozadina: Color, boja: Color, modifier: Modifier,
    velicina: Int = 16, naKlik: () -> Unit
) {
    Button(
        onClick = naKlik,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = pozadina, contentColor = boja)
    ) {
        Text(natpis, fontSize = velicina.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

/** Uspravno: Noćni i Svetli izgled. Položeno: dosadašnji auto raspored. */
@Composable
fun RasporedZaEkran(
    stil: IzgledEkrana,
    polozen: Boolean,

    voznje: List<Voznja>,
    ukupno: Int,
    kmSmene: String,
    porukaStanja: String,
    poruka: String,
    startDugmad: Boolean,
    imaDozvolu: Boolean,
    cekaCenu: Boolean,
    brojVozac: Int,
    brojDispecar: Int,
    porekloAktivne: String?,
    naDozvolu: () -> Unit,
    naVoznju: () -> Unit,
    naPoPutnika: () -> Unit,
    naCenu: () -> Unit,
    naCekanje: () -> Unit,
    naNavigaciju: () -> Unit,
    naUsao: () -> Unit,
    naKraj: () -> Unit,
    meni: List<AutoStavka>,
    smena: @Composable (Int) -> Unit,
    kartica: @Composable (Voznja) -> Unit
) {
    if (polozen) {
        AutoRaspored(
            voznje = voznje,
            ukupno = ukupno,
            kmSmene = kmSmene,
            porukaStanja = porukaStanja,
            poruka = poruka,
            startDugmad = startDugmad,
            imaDozvolu = imaDozvolu,
            cekaCenu = cekaCenu,
            brojVozac = brojVozac,
            brojDispecar = brojDispecar,
            porekloAktivne = porekloAktivne,
            naDozvolu = naDozvolu,
            naVoznju = naVoznju,
            naPoPutnika = naPoPutnika,
            naCenu = naCenu,
            naCekanje = naCekanje,
            naNavigaciju = naNavigaciju,
            naUsao = naUsao,
            naKraj = naKraj,
            meni = meni,
            smena = smena,
            kartica = kartica,
        )
        return
    }
    val svetli = stil == IzgledEkrana.SVETLI
    val b = if (svetli) SVETLE else NOCNE
    var meniOtvoren by remember { mutableStateOf(false) }
    var otvorena by remember { mutableStateOf<Long?>(null) }
    val kontekst = LocalContext.current
    var sada by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            sada = System.currentTimeMillis()
            delay(1000)
        }
    }
    val pocetak = CekanjeSat.pocetak(kontekst)
    val cekanje = if (pocetak > 0L) {
        "Stani ${CekanjeSat.vreme((sada - pocetak).coerceAtLeast(0L))}"
    } else {
        "Čekanje"
    }

    if (meniOtvoren) {
        AlertDialog(
            onDismissRequest = { meniOtvoren = false },
            containerColor = b.kartica,
            titleContentColor = b.tekst,
            title = { Text("Meni") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(meni + AutoStavka("NAVIGACIJA", naKlik = naNavigaciju)) { s ->
                        Taster(s.tekst, b.pazar, Color.White, Modifier.fillMaxWidth().height(52.dp)) {
                            meniOtvoren = false
                            s.naKlik()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { meniOtvoren = false }) { Text("ZATVORI", color = b.tekst) }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(b.pozadina)
            .statusBarsPadding().navigationBarsPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        UlicaBoks()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            smena(1)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Taksi Sweet", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = b.tekst)
                if (porukaStanja.isNotEmpty()) Text(porukaStanja, fontSize = 14.sp, color = b.tekst)
            }
            smena(2)
        }
        Column(
            modifier = Modifier.fillMaxWidth()
                .background(b.pazar, RoundedCornerShape(24.dp)).padding(16.dp)
        ) {
            Text("$ukupno RSD", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text("${voznje.size} vožnji · $kmSmene km", fontSize = 15.sp, color = Color.White)
        }
        if (!imaDozvolu) {
            Taster("DOZVOLI MIKROFON", b.vozac, b.vozacTekst, Modifier.fillMaxWidth().height(52.dp), naKlik = naDozvolu)
        }
        if (poruka.isNotEmpty()) Text(poruka, color = Color(0xFFD32F2F), fontSize = 14.sp, maxLines = 2)

        val vozac: @Composable (Modifier) -> Unit = { m ->
            val znak = if (porekloAktivne == "V") " ●" else ""
            Taster("VOZAČ START · $brojVozac$znak", b.vozac, b.vozacTekst, m, 20, naVoznju)
        }
        val dispecar: @Composable (Modifier) -> Unit = { m ->
            val znak = if (porekloAktivne == "D") " ●" else ""
            Taster("DISPEČAR START · $brojDispecar$znak", b.dispecar, b.dispecarTekst, m, 18, naPoPutnika)
        }
        if (!svetli && startDugmad) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                vozac(Modifier.weight(1f).height(92.dp))
                dispecar(Modifier.weight(1f).height(92.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(voznje.sortedByDescending { it.broj }) { v ->
                val placeno = Dug.jePlacenoNaknadno(v)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(b.kartica, RoundedCornerShape(18.dp))
                            .border(
                                if (placeno) 3.dp else 0.dp,
                                if (placeno) b.placeno else Color.Transparent,
                                RoundedCornerShape(18.dp)
                            )
                            .clickable { otvorena = if (otvorena == v.vremeUnosa) null else v.vremeUnosa }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${v.broj}. ${v.adresa}", fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            color = b.tekst, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            v.cena?.let { "$it RSD" } ?: "čeka cenu",
                            fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                            color = if (Dug.jeDug(v)) Color(0xFFE53935) else b.tekst
                        )
                    }
                    if (otvorena == v.vremeUnosa) kartica(v)
                }
            }
        }

        if (Merac.ceka) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Taster("PUTNIK UŠAO", b.vozac, b.vozacTekst, Modifier.weight(1f).height(52.dp), naKlik = naUsao)
                Taster("ODUSTANI", b.kartica, b.tekst, Modifier.weight(1f).height(52.dp), naKlik = naKraj)
            }
        } else if (Merac.aktivan) {
            Taster(
                "ZAVRŠI MERENJE (${Merac.kilometri(Merac.metri)} km)", b.kartica, b.tekst,
                Modifier.fillMaxWidth().height(52.dp), naKlik = naKraj
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = Modifier.weight(1f).height(56.dp)
            Taster("Cena", b.kartica, b.tekst, m, naKlik = naCenu)
            Taster(cekanje, b.kartica, b.tekst, m, naKlik = naCekanje)
            Taster("Meni", b.kartica, b.tekst, m) { meniOtvoren = true }
        }
        if (svetli && startDugmad) {
            vozac(Modifier.fillMaxWidth().height(84.dp))
            dispecar(Modifier.fillMaxWidth().height(60.dp))
        }
    }
}
