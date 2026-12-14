package rs.taksiglas.zajecar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val UP_ZLATNA = Color(0xFFFFC400)
private val UP_TEKST = Color(0xFFF3EFE4)
private val UP_POZADINA = Color(0xFF1A1A1A)

/** Jedan odeljak uputstva: naslov i kratko objašnjenje. */
private class OdeljakUputstva(val naslov: String, val tekst: String)

private val ODELJCI = listOf(
    OdeljakUputstva(
        "Nova vožnja",
        "Pritisni VOŽNJA i reci adresu, na primer „Durmitorska 62“. " +
            "Ako aplikacija nije sigurna da je dobro čula, pita „Da li je tačno?“. " +
            "Odgovori „da“ ili „ne“. Za selo reci „selo Vrbica 12“."
    ),
    OdeljakUputstva(
        "Cena",
        "Pritisni CENA i reci iznos, na primer „petsto“. " +
            "Cena se upisuje najstarijoj vožnji koja je još nema. " +
            "Kad vožnji sa adresom „selo ...“ upišeš cenu, aplikacija je zapamti " +
            "i sledeći put je upiše sama. " +
            "Kad prvi put upišeš cenu, aplikacija zapamti i gde si stao (završna adresa). " +
            "Ispravka cene završnu adresu ne menja."
    ),
    OdeljakUputstva(
        "Tri adrese (GPS)",
        "Svaka vožnja ima tri adrese, a ti govoriš samo adresu preuzimanja i cenu. " +
            "Kad kažeš adresu, telefon zapamti gde si bio (startna adresa). " +
            "Kad kažeš cenu, zapamti gde si stao (završna adresa). " +
            "Ništa novo ne moraš da govoriš i ne pritiskaš. " +
            "Prvi put dozvoli lokaciju: Tačna lokacija, Dok koristim aplikaciju. " +
            "Ako nema GPS-a ili interneta, vožnja se upiše kao i dosad, samo bez ove dve adrese, " +
            "pa ih možeš dopisati u Istoriji. " +
            "Telefon ponekad vrati samo ulicu bez broja, ili samo mesto bez adrese. " +
            "Za sela sa zapamćenom cenom završna adresa se ne upisuje sama."
    ),
    OdeljakUputstva(
        "Navigacija",
        "NAVIGACIJA otvara Google Maps do poslednje vožnje. " +
            "Bez interneta radi samo ako je u Google Maps preuzeta mapa Zaječara."
    ),
    OdeljakUputstva(
        "Poništavanje",
        "Pogrešio si? Reci „poništi“ ili pritisni dugme PONIŠTI. Aplikacija vraća poslednju " +
            "radnju (upis vožnje, cenu, kraj, ispravku adrese ili brisanje vožnje) i odmah " +
            "izgovori šta je vratila, na primer „Poništeno. Vožnja 4, cena 500 je uklonjena.“ " +
            "Svako novo „poništi“ vraća još jednu radnju unazad, do 5 radnji. " +
            "Ne pita „da li si siguran“. Završetak dana se ne poništava. " +
            "Posle zatvaranja aplikacije ili završetka dana spisak radnji je prazan. " +
            "Ako aplikacija baš čeka tvoj odgovor „da“ ili „ne“, „poništi“ samo odbacuje to pitanje. " +
            "Dugme PONIŠTI se pojavljuje samo kad ima šta da se poništi."
    ),
    OdeljakUputstva(
        "Upiši ručno",
        "Kad ne želiš glasom: upiši adresu i cenu, pa pritisni UPIŠI. " +
            "Cena nije obavezna, možeš je dodati kasnije. " +
            "Ručni unos ne beleži startnu i završnu adresu, njih možeš dopisati u Istoriji."
    ),
    OdeljakUputstva(
        "Cene sela",
        "Spisak zapamćenih cena sela. Dodirni selo da promeniš cenu ili ga obrišeš."
    ),
    OdeljakUputstva(
        "Popis",
        "Obrazac smene: pređeno, plin i benzin, pazar, dnevnica i ostalo. " +
            "Plin i benzin mogu kao zbir, na primer 2650+1000. " +
            "SAČUVAJ čuva popis, ŠTAMPAJ otvara štampu."
    ),
    OdeljakUputstva(
        "Istorija",
        "Svi dani koje si završio. Ispod adrese vožnje piše Start i Kraj. " +
            "Dodirni dan, pa vožnju da ispraviš ili obrišeš: možeš da ispraviš sve tri adrese, " +
            "a prazno polje startne ili završne adrese je briše (GPS tačka ostaje sačuvana). " +
            "PDF / ŠTAMPA pravi izveštaj za ovaj dan, celu nedelju ili ceo mesec, " +
            "sa Start i Kraj ispod adrese. " +
            "STATISTIKA ADRESA pokazuje koliko vožnji i koliko para je po adresi, " +
            "a možeš da spojiš adrese koje su isto mesto."
    ),
    OdeljakUputstva(
        "Zaključani dani (PIN)",
        "Kad završiš dan, u ISTORIJI se na kraju reda pojavi katanac i dan je zaključan, " +
            "da ga slučajno ne obrišeš ili ne promeniš. Dodirni dan ili katanac, upiši PIN " +
            "od 4 cifre i dan se otvara. Svaki dan se otključava posebno. Kad izađeš iz " +
            "istorije, svi dani se ponovo zaključavaju. Zeleni otvoreni katanac dodirom " +
            "zaključa dan odmah. Dan koji još traje nema katanac, zaključava se tek kad ga završiš."
    ),
    OdeljakUputstva(
        "Komande",
        "Pritisni KOMANDE, pa SLUŠAJ KOMANDU i reci komandu: ukupno za dan, broj vožnji, " +
            "ispravke, brisanje, poništavanje, navigaciju. Ispod dugmeta je spisak svih komandi " +
            "sa objašnjenjem."
    ),
    OdeljakUputstva(
        "Glas govora",
        "Biraš glas i brzinu kojim aplikacija govori. PROBAJ GLAS odmah pušta probu."
    ),
    OdeljakUputstva(
        "Stalno slušanje",
        "Kad uključiš prekidač, aplikacija sluša stalno, ali reaguje samo posle reči „Piši“. " +
            "Možeš na dva načina. Prvi: reci samo „Piši“. Čuješ kratak signal, pa u narednih " +
            "10 sekundi reci adresu, na primer „Durmitorska 62“, ili komandu. Reč „Piši“ se ne " +
            "upisuje, a adresa može i bez kućnog broja, kao posle dugmeta VOŽNJA. " +
            "Drugi: sve u jednoj rečenici, na primer „Piši, nova adresa Durmitorska tri“ " +
            "ili „Piši, cena šeststo“. " +
            "Sve što se priča bez reči „Piši“ aplikacija ignoriše. " +
            "Poništi, gotovo i ostale komande takođe idu posle „Piši“. " +
            "Reč „Piši“ ne treba kad odgovaraš sa „da“ ili „ne“ na pitanje aplikacije " +
            "i kad kažeš cenu posle dugmeta CENA. " +
            "Dugme VOŽNJA se tada ne prikazuje, a telefon češće pišti."
    ),
    OdeljakUputstva(
        "Završi dan",
        "ZAVRŠI DAN pokazuje broj vožnji i ukupno. Vožnje bez cene nisu u zbiru. " +
            "Dan se zatvara tek kad pritisneš DA, ZAVRŠI."
    ),
    OdeljakUputstva(
        "Rezervna kopija (važno)",
        "ISTORIJA → REZERVNA KOPIJA → SAČUVAJ I POŠALJI KOPIJU. " +
            "Kopija sadrži sve vožnje (sa sve tri adrese), popise smena i cene sela. " +
            "Pravi je redovno, a obavezno pre brisanja aplikacije. " +
            "VRATI IZ KOPIJE samo dodaje ono što fali, ništa ne briše i ne menja."
    ),
    OdeljakUputstva(
        "Ako piše greška",
        "„Greška 7: govor nije prepoznat“ znači da aplikacija nije razumela. " +
            "Reci ponovo, malo bliže telefonu. " +
            "„Greška 12: jezik nije podržan“: u podešavanjima telefona proveri " +
            "da je za prepoznavanje govora dostupan srpski jezik."
    )
)

/** Prozor sa uputstvom za rad sa aplikacijom. */
@Composable
fun UputstvoDijalog(naZatvori: () -> Unit) {
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = UP_POZADINA,
        titleContentColor = UP_ZLATNA,
        textContentColor = UP_TEKST,
        title = { Text(text = "Uputstvo") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for ((i, odeljak) in ODELJCI.withIndex()) {
                    if (i > 0) Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = odeljak.naslov,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = UP_ZLATNA
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = odeljak.tekst,
                        fontSize = 15.sp,
                        color = UP_TEKST
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = naZatvori) {
                Text(text = "ZATVORI", fontSize = 18.sp, color = UP_ZLATNA)
            }
        }
    )
}
