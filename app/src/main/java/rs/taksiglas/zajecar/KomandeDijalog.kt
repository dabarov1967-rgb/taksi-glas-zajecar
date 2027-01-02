package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZLATNA_KOM = Color(0xFFFFC400)
private val CRNA_KOM = Color(0xFF000000)
private val DIJALOG_KOM = Color(0xFF1A1A1A)

/** Jedna komanda: naslov, šta aplikacija radi i šta možeš da kažeš (primeri). */
private class OpisKomande(
    val naslov: String,
    val objasnjenje: String,
    val primeri: List<String>
)

/** Spisak svih komandi koje aplikacija stvarno razume, redom kojim se prikazuju. */
private val SPISAK_KOMANDI = listOf(
    OpisKomande(
        "Nova vožnja",
        "Upisuje novu vožnju sa adresom. Dovoljno je reći i samo adresu ako se završava " +
            "kućnim brojem. Posle dugmeta VOZAČ START ili BAZA START adresa može i bez broja. Ako nije sigurna da " +
            "je dobro čula, pita „Da li je tačno?“. Ako je ista adresa već upisana, pita da li " +
            "da je upiše ponovo. Za adresu koja počinje sa „selo“ upisuje zapamćenu cenu sela.",
        listOf("nova vožnja Durmitorska 62", "Durmitorska 62", "nova adresa selo Vrbica 12")
    ),
    OpisKomande(
        "Cena najstarije vožnje bez cene",
        "Upisuje cenu vožnji koja još nema cenu. Posle dugmeta CENA dovoljno je reći samo " +
            "iznos. Cena može od 50 do 20000 dinara. Ako iznos nije okrugao na 10, pita za " +
            "potvrdu.",
        listOf("cena petsto dinara", "cena 500", "cena pet stotina")
    ),
    OpisKomande(
        "Cena za određenu vožnju",
        "Upisuje cenu vožnji sa tim brojem.",
        listOf("vožnja 3 cena 450", "cena vožnje 3 je 450")
    ),
    OpisKomande(
        "Promena cene",
        "Menja već upisanu cenu. Bez broja vožnje menja cenu poslednje vožnje koja ima cenu. " +
            "Ako kažeš samo broj vožnje, aplikacija pita za novu cenu.",
        listOf(
            "promeni cenu na 450",
            "promeni cenu vožnja 3 na 450",
            "promeni cenu vožnja 3"
        )
    ),
    OpisKomande(
        "Kraj vožnje sada",
        "Upisuje trenutno vreme kao kraj poslednje vožnje koja ima cenu, a nema kraj.",
        listOf("gotovo")
    ),
    OpisKomande(
        "Promena kraja vožnje",
        "Upisuje vreme kraja vožnje. Bez broja vožnje menja poslednju vožnju sa cenom. " +
            "Vožnja ne može trajati duže od 12 sati.",
        listOf("promeni kraj vožnje 3 na 14:30", "promeni kraj na 14 30")
    ),
    OpisKomande(
        "Ispravka adrese",
        "Aplikacija izgovori staru adresu i traži novu. Kažeš novu adresu ili „ne“ da odustaneš.",
        listOf("ispravi poslednju adresu", "ispravi adresu vožnja 3")
    ),
    OpisKomande(
        "Brisanje vožnje",
        "Pita da li da obriše vožnju. Obriše tek kad kažeš „da“.",
        listOf("obriši poslednju vožnju", "obriši vožnju 3")
    ),
    OpisKomande(
        "Poništavanje",
        "Vraća poslednju radnju i odmah izgovori šta je vratila, bez pitanja. Pamti se " +
            "poslednjih 5 radnji (upis vožnje, cena, kraj, ispravka adrese i brisanje vožnje), " +
            "pa svako novo „poništi“ vraća još jednu unazad. Završetak dana se ne poništava. " +
            "Posle zatvaranja aplikacije ili završetka dana spisak radnji je prazan. Ako " +
            "aplikacija čeka odgovor „da“ ili „ne“, „poništi“ samo odbacuje to pitanje. " +
            "Isto radi i dugme PONIŠTI na glavnom ekranu, ali ono traži PIN.",
        listOf("poništi")
    ),
    OpisKomande(
        "Navigacija do adrese",
        "Otvara Google Maps i pokreće vožnju do adrese vožnje. Bez broja vodi do poslednje " +
            "vožnje. Bez interneta radi samo ako je u Google Maps preuzeta mapa Zaječara.",
        listOf("navigacija vožnja 3", "navigacija", "navigacija do poslednje vožnje")
    ),
    OpisKomande(
        "Ukupno za dan",
        "Izgovara broj vožnji i ukupnu cenu dana. Ništa ne menja i ne zatvara dan.",
        listOf("napravi total")
    ),
    OpisKomande(
        "Broj vožnji",
        "Izgovara koliko vožnji ima u ovom danu.",
        listOf("koliko imam vožnji")
    ),
    OpisKomande(
        "Završetak dana",
        "Pita da li da završi dan i izgovara ukupno. Dan se zatvara tek kad kažeš „da“.",
        listOf("završi dan", "završi smenu", "kraj dana")
    ),
    OpisKomande(
        "Vozač ili baza",
        "Prebacuje vožnju sa tim brojem. Traži PIN.",
        listOf("prebaci vožnju 3 na bazu", "prebaci poslednju na vozača")
    ),
    OpisKomande(
        "Gorivo",
        "Otvara prozor za gorivo.",
        listOf("gorivo", "otvori gorivo")
    ),
    OpisKomande(
        "Odgovor na pitanje aplikacije",
        "Kad aplikacija traži potvrdu, odgovori jednom rečju.",
        listOf(
            "da  (ili: tačno, u redu, ok, upiši, dodaj)",
            "ne  (ili: netačno, pogrešno, nemoj, odbaci, odustani)"
        )
    )
)

/**
 * Prozor sa glasovnim komandama: dugme za slušanje jedne komande
 * i spisak svih komandi koje aplikacija razume.
 */
@Composable
fun KomandeDijalog(
    slusa: Boolean,
    poslednjeCuo: String,
    naSlusaj: () -> Unit,
    naZatvori: () -> Unit
) {
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = DIJALOG_KOM,
        titleContentColor = ZLATNA_KOM,
        textContentColor = ZLATNA_KOM,
        title = { Text(text = "Glasovne komande") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Button(
                    onClick = naSlusaj,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (slusa) ZLATNA_KOM else Color(0xFF0D47A1),
                        contentColor = if (slusa) CRNA_KOM else ZLATNA_KOM
                    )
                ) {
                    Text(
                        text = if (slusa) "SLUŠAM..." else "SLUŠAJ KOMANDU",
                        fontSize = 16.sp,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (poslednjeCuo.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = "Čuo sam:", fontSize = 14.sp, color = ZLATNA_KOM)
                    Text(text = poslednjeCuo, fontSize = 20.sp, color = ZLATNA_KOM)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Šta možeš da kažeš:", fontSize = 16.sp, color = ZLATNA_KOM)
                Text(
                    text = "Brojeve možeš reći rečima ili ciframa (tri, 3, petsto, 500).",
                    fontSize = 14.sp,
                    color = ZLATNA_KOM
                )
                Text(
                    text = "Auto Održavanje nema glasovne komande, radi se dugmadima.",
                    fontSize = 14.sp,
                    color = ZLATNA_KOM
                )
                for ((indeks, komanda) in SPISAK_KOMANDI.withIndex()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "${indeks + 1}. ${komanda.naslov}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZLATNA_KOM
                    )
                    Text(text = komanda.objasnjenje, fontSize = 15.sp, color = ZLATNA_KOM)
                    for (primer in komanda.primeri) {
                        Text(text = "„$primer“", fontSize = 17.sp, color = ZLATNA_KOM)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = ZLATNA_KOM)
            }
        }
    )
}
