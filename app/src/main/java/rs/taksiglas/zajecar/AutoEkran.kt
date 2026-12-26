package rs.taksiglas.zajecar

import android.app.Activity
import android.content.Context
import android.location.LocationManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private val AU_ZLATNA = Color(0xFFFFC400)
private val AU_BELA = Color(0xFFFFFFFF)
private val AU_PANEL = Color(0xFF121214)
private val AU_OKVIR = Color(0xFF34343A)
private val AU_ZELENA = Color(0xFF43A047)
private val AU_CRVENA = Color(0xFFB71C1C)
private val AU_PLAVA = Color(0xFF1E6BFF)
private val AU_SIVA = Color(0xFFA19E94)

/** Jedno dugme u donjem redu menija. */
class AutoStavka(val tekst: String, val boja: Color = AU_PANEL, val naKlik: () -> Unit)

/**
 * Položeni (auto) raspored preko celog ekrana. Samo prikazuje; sve radnje i podaci
 * dolaze iz glavnog ekrana, pa je poslovna logika ista kao u uspravnom rasporedu.
 */
@Composable
fun AutoRaspored(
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
    SakrijTrakeSistema()
    val kontekst = LocalContext.current
    val gpsUkljucen = (kontekst.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        .isProviderEnabled(LocationManager.GPS_PROVIDER)
    val trenutna = voznje.filterNot { CekanjeSat.jeCekanje(it.adresa) }.maxByOrNull { it.broj }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Veličine prate visinu ekrana: telefon položen je oko 390 dp, veliki ekran 600 dp i više.
        val k = (maxHeight.value / 480f).coerceIn(0.75f, 1.5f)
        val razmak = (8 * k).dp

        Column(
            modifier = Modifier.fillMaxSize().padding(razmak),
            verticalArrangement = Arrangement.spacedBy(razmak)
        ) {
            // Gornji red: smene, ulica i brojevi.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(razmak)
            ) {
                smena(1)
                smena(2)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    UlicaBoks()
                }
                Brojka(voznje.count { !CekanjeSat.jeCekanje(it.adresa) }.toString(), "vožnji", k)
                Brojka(ukupno.toString(), "RSD", k)
                Brojka(kmSmene, "km", k)
                Brojka(
                    if (gpsUkljucen) "●" else "✕",
                    if (gpsUkljucen) "GPS uključen" else "GPS isključen",
                    k,
                    if (gpsUkljucen) AU_ZELENA else Color(0xFFEF5350)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(razmak)
            ) {
                // Levo: trenutna vožnja i velika dugmad.
                Column(
                    modifier = Modifier.weight(1.2f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(razmak)
                ) {
                    TrenutnaVoznja(trenutna, porukaStanja, k)
                    if (!imaDozvolu) {
                        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            Veliko("DOZVOLI MIKROFON", AU_ZLATNA, Color.Black, k, naDozvolu)
                        }
                    } else if (startDugmad) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(razmak)
                        ) {
                            Veliko(
                                "VOZAČ START\n$brojVozac",
                                if (porekloAktivne == "V") AU_ZELENA else AU_ZLATNA,
                                Color.Black, k, naVoznju
                            )
                            Veliko(
                                "DISPEČAR START\n$brojDispecar",
                                if (porekloAktivne == "D") AU_ZELENA else AU_PLAVA,
                                AU_BELA, k, naPoPutnika
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(razmak)
                    ) {
                        if (imaDozvolu) {
                            Veliko(
                                if (cekaCenu) "RECI CENU" else "CENA",
                                if (cekaCenu) AU_ZLATNA else AU_PANEL,
                                if (cekaCenu) Color.Black else AU_BELA, k, naCenu
                            )
                        }
                        Veliko("ČEKANJE", AU_PANEL, AU_BELA, k, naCekanje)
                        if (voznje.isNotEmpty()) {
                            Veliko("NAVIGACIJA", Color(0xFF0E2A55), AU_BELA, k, naNavigaciju)
                        }
                    }
                }

                // Desno: merenje, poruka i spisak vožnji (najnovija gore).
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(razmak)
                ) {
                    if (Merac.aktivan || Merac.ceka) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            horizontalArrangement = Arrangement.spacedBy(razmak)
                        ) {
                            if (Merac.ceka) {
                                Veliko("PUTNIK UŠAO", AU_ZELENA, AU_BELA, k * 0.75f, naUsao)
                                Veliko("ODUSTANI", AU_PANEL, AU_BELA, k * 0.75f, naKraj)
                            } else {
                                Veliko(
                                    "ZAVRŠI MERENJE (${Merac.kilometri(Merac.metri)} km)",
                                    AU_PANEL, AU_BELA, k * 0.75f, naKraj
                                )
                            }
                        }
                    }
                    if (poruka.isNotEmpty()) {
                        Text(
                            text = poruka,
                            fontSize = (14 * k).sp,
                            color = AU_ZLATNA,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Jedna vožnja = jedan red. Dodir otvara celu karticu, novi dodir je zatvara.
                    var otvorena by remember { mutableStateOf<Long?>(null) }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(voznje.sortedByDescending { it.broj }) { v ->
                            val jeOtvorena = otvorena == v.vremeUnosa
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                RedSpiska(v, jeOtvorena) {
                                    otvorena = if (jeOtvorena) null else v.vremeUnosa
                                }
                                if (jeOtvorena) kartica(v)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height((56 * k).coerceAtLeast(48f).dp),
                horizontalArrangement = Arrangement.spacedBy(razmak)
            ) {
                for (stavka in meni) {
                    Veliko(stavka.tekst, stavka.boja, AU_BELA, 0.65f, stavka.naKlik)
                }
            }
        }
    }
}

@Composable
private fun TrenutnaVoznja(v: Voznja?, porukaStanja: String, k: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AU_PANEL, RoundedCornerShape(16.dp))
            .border(2.dp, AU_ZLATNA, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = (8 * k).dp)
    ) {
        val status = when {
            porukaStanja.isNotEmpty() -> porukaStanja
            v == null -> "Nema vožnji u smeni"
            Merac.unos == v.vremeUnosa && Merac.ceka -> "Idem po putnika"
            Merac.unos == v.vremeUnosa && Merac.aktivan -> "Vožnja u toku (meri se)"
            v.cena == null -> "Čeka cenu"
            else -> "Cena upisana"
        }
        Text(text = status, fontSize = (15 * k).sp, color = AU_ZLATNA, maxLines = 1)
        if (v != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${v.broj}. ${v.adresa}",
                    fontSize = (30 * k).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AU_BELA,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = v.cena?.let { "$it RSD" } ?: "bez cene",
                    fontSize = (24 * k).sp,
                    fontWeight = FontWeight.Bold,
                    color = AU_ZLATNA,
                    maxLines = 1
                )
            }
        }
    }
}

/** Kratak red u spisku: broj, adresa i cena. Neplaćena vožnja je crvena. */
@Composable
private fun RedSpiska(v: Voznja, otvorena: Boolean, naKlik: () -> Unit) {
    val dug = Dug.jeDug(v)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(AU_PANEL, RoundedCornerShape(12.dp))
            .border(1.dp, if (otvorena) AU_ZLATNA else AU_OKVIR, RoundedCornerShape(12.dp))
            .clickable(onClick = naKlik)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${v.broj}.",
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = AU_ZLATNA
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = v.adresa,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (dug) Color(0xFFFF4D4D) else AU_BELA,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = v.cena?.let { "$it RSD" } ?: "čeka",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (dug) Color(0xFFFF4D4D) else if (v.cena != null) AU_ZELENA else AU_SIVA,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = if (otvorena) "▲" else "▼", fontSize = 12.sp, color = AU_SIVA)
    }
}

@Composable
private fun Brojka(vrednost: String, opis: String, k: Float, boja: Color = AU_ZLATNA) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = vrednost,
            fontSize = (24 * k).sp,
            fontWeight = FontWeight.ExtraBold,
            color = boja,
            maxLines = 1
        )
        Text(text = opis, fontSize = (12 * k).sp, color = AU_BELA, maxLines = 1)
    }
}

@Composable
private fun RowScope.Veliko(
    tekst: String,
    pozadina: Color,
    slova: Color,
    k: Float,
    naKlik: () -> Unit
) {
    Button(
        onClick = naKlik,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AU_OKVIR),
        colors = ButtonDefaults.buttonColors(containerColor = pozadina, contentColor = slova),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
    ) {
        // Slova se smanjuju dok natpis ne stane, pa se reči ne lome i ne seku.
        var velicina by remember(tekst, k) { mutableStateOf(22f * k) }
        Text(
            text = tekst,
            fontSize = velicina.sp,
            lineHeight = (velicina * 1.2f).sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = tekst.count { it == '\n' } + 1,
            softWrap = false,
            onTextLayout = { r ->
                if (r.hasVisualOverflow && velicina > 8f) velicina *= 0.92f
            }
        )
    }
}

/** U položenom rasporedu sakriva statusnu i navigacionu traku; prevlačenje ih nakratko vraća. */
@Composable
private fun SakrijTrakeSistema() {
    val aktivnost = LocalContext.current as? Activity ?: return
    DisposableEffect(aktivnost) {
        val kontroler = WindowCompat.getInsetsController(aktivnost.window, aktivnost.window.decorView)
        kontroler.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        kontroler.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { kontroler.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
