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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val UP_ZLATNA = Color(0xFFFFC400)
private val UP_TEKST = Color(0xFFF3EFE4)
private val UP_POZADINA = Color(0xFF1A1A1A)
private val UP_CRVENA = Color(0xFFFF5252)

/** Komanda je u tekstu uputstva napisana u uglastim zagradama: [CENA]. */
private val OZNAKA_KOMANDE = Regex("\\[([^\\]]+)]")

/** Svaku komandu prikazuje pod navodnicima i crvenim slovima. */
private fun obojiKomande(tekst: String): AnnotatedString = buildAnnotatedString {
    var od = 0
    for (nadjeno in OZNAKA_KOMANDE.findAll(tekst)) {
        append(tekst.substring(od, nadjeno.range.first))
        withStyle(SpanStyle(color = UP_CRVENA, fontWeight = FontWeight.Bold)) {
            append("„${nadjeno.groupValues[1]}“")
        }
        od = nadjeno.range.last + 1
    }
    append(tekst.substring(od))
}

/** Jedan odeljak uputstva: naslov i kratko objašnjenje. */
private class OdeljakUputstva(val naslov: String, val tekst: String)

private val ODELJCI = listOf(
    OdeljakUputstva(
        "Ukratko: jedan običan dan",
        "1. Pritisni [VOZAČ START] (putnik je već u kolima) ili [DISPEČAR START] (ideš po putnika) i reci adresu.\n2. Voziš. Telefon sam meri kilometre.\n3. Kad stigneš, pritisni [CENA] i reci koliko košta. Kad putnik plati, dodirni [NEPLAĆENO] i potvrdi.\n4. Kad završiš sve vožnje, uradi [POPIS], pa pritisni [ZAVRŠI DAN].\nSve ostalo u uputstvu je za posebne slučajeve."
    ),
    OdeljakUputstva(
        "Nova vožnja",
        "Pritisni [VOZAČ START] kad putnik uđe u kola na ulici, ili [DISPEČAR START] kad ideš po putnika koga je javio dispečar. Zatim reci adresu, na primer [Durmitorska 62].\nAko aplikacija nije sigurna da je dobro čula, pita „Da li je tačno?“. Reci [da] ili [ne].\nZa selo reci [selo Vrbica 12]."
    ),
    OdeljakUputstva(
        "Cena",
        "Pritisni [CENA] i reci iznos, na primer [petsto].\nCena se upisuje najstarijoj vožnji koja je još nema.\nKad vožnji [selo ...] upišeš cenu, aplikacija je zapamti i sledeći put je upiše sama.\nCena plaćene vožnje je zelena, a neplaćene crvena."
    ),
    OdeljakUputstva(
        "Upiši ručno",
        "Kad ne želiš glasom, pritisni [Upiši ručno]. Počni da kucaš adresu i ispod polja se pojave ulice.\nDodirni ulicu, dopiši broj kuće, pa pritisni [UPIŠI].\nAko ne izabereš ulicu sa spiska, upisaće se baš ono što si ukucao. Spisak ulica se zbog toga ne menja.\nCena nije obavezna, možeš je dodati kasnije."
    ),
    OdeljakUputstva(
        "Kartica vožnje",
        "Svaka vožnja u spisku ima svoju karticu. Na njoj su dugmad:\n[UPIŠI CENU]: piše se samo ako vožnja još nema cenu. Ukucaš iznos i pritisneš [UPIŠI].\n[NEPLAĆENO] i [PLAĆENO]: pogledaj odeljak „Plaćeno i neplaćeno“.\n[OBRIŠI]: briše celu vožnju. Traži PIN. Ako pogrešiš, pritisni [PONIŠTI]."
    ),
    OdeljakUputstva(
        "Kilometri (GPS)",
        "Čim upišeš adresu, telefon počinje da broji kilometre. Lokacija (GPS) mora da bude uključena, a aplikaciji dozvoli Tačnu lokaciju.\nNa ekranu se vidi koliko si kilometara prešao.\nDispečar start (ideš po putnika): kad uđe u auto, pritisni [PUTNIK UŠAO]. Kilometri kreću od nule.\nKad upišeš cenu, merenje staje i pored cene piše kilometri, na primer „500 RSD, 5,0 km“.\nZa selo sa zapamćenom cenom cena je već tu, pa merenje staje kad pritisneš [Završi merenje] ili kad upišeš sledeću adresu.\nMeri i kad je ekran ugašen. Ako je GPS isključen, piše poruka da se kilometri ne mere, a sve ostalo radi kao i pre."
    ),
    OdeljakUputstva(
        "Plaćeno i neplaćeno",
        "Svaka nova vožnja kreće kao [NEPLAĆENO] (crveno). Cena ostaje upisana, ali ne ulazi u zbir, popis i statistiku dok ne označiš da je plaćeno. U popisu i u PDF-u piše crveno koliko je neplaćeno.\nKad putnik plati, dodirni oznaku [NEPLAĆENO] (ili dugme [PLAĆENO]), pa [DA, PLAĆENO]. Tekst postaje zelen, a cena ulazi u zbir.\nAko cena još nije upisana, prvo upiši cenu.\nPogrešio si? Na zelenoj vožnji pritisni [ISPRAVI] (traži PIN) i izaberi [VRATI NA NEPLAĆENO] ili [SKINI OZNAKU].\nAko je vožnja iz starijeg dana, otvori taj dan u Istoriji, dodirni vožnju i tu su ista dugmad."
    ),
    OdeljakUputstva(
        "Poništi",
        "Pogrešio si? Reci [poništi] ili pritisni dugme [PONIŠTI] (dugme traži PIN).\nAplikacija vraća poslednju radnju i izgovori šta je vratila. Svako novo [poništi] vraća još jednu unazad, do 5 radnji.\nZavršetak dana se ne poništava. Dugme [PONIŠTI] se vidi samo kad ima šta da se poništi."
    ),
    OdeljakUputstva(
        "Navigacija",
        "[NAVIGACIJA] otvara Google Maps do poslednje vožnje.\nBez interneta radi samo ako je u Google Maps preuzeta mapa Zaječara."
    ),
    OdeljakUputstva(
        "Tri adrese (GPS)",
        "Svaka vožnja ima tri adrese, a ti govoriš samo adresu preuzimanja i cenu.\nKad kažeš adresu, telefon zapamti gde si bio (Start). Kad kažeš cenu, zapamti gde si stao (Kraj).\nAko nema GPS-a ili interneta, vožnja se upiše bez te dve adrese, pa ih možeš dopisati u Istoriji.\nRučni unos ne beleži Start i Kraj. Za sela sa zapamćenom cenom Kraj se ne upisuje sam."
    ),
    OdeljakUputstva(
        "Završi dan",
        "[ZAVRŠI DAN] traži PIN, pa pokazuje broj vožnji i ukupno. Vožnje bez cene i neplaćene nisu u zbiru, a crveno piše koliko vožnji nisi označio kao plaćene.\nDan se zatvara tek kad pritisneš [DA, ZAVRŠI].\nNova smena počinje prvom vožnjom posle završenog dana. Smena se nikad ne zatvara sama, samo kad pritisneš [ZAVRŠI DAN]."
    ),
    OdeljakUputstva(
        "Slučajno završen dan",
        "Pritisni [VRATI PRETHODNU SMENU] i upiši PIN. Aplikacija pokaže koju smenu vraća. Ako je tačno, pritisni [DA, VRATI].\nAko si posle greške već upisao nove vožnje, one se dodaju na kraj vraćene smene: bilo je 10, nova vožnja postaje 11.\nKoristi samo posle greške, jer se smene spoje i nema dugmeta za razdvajanje."
    ),
    OdeljakUputstva(
        "Popis",
        "Obrazac smene: pređeno, plin i benzin, ostali troškovi (ulje, pranje...), pazar, dnevnica i ostalo. Ostali troškovi se na kraju odbijaju od pazara, kao i gorivo, i pišu se na štampanom popisu. Plin, benzin i ostali troškovi mogu kao zbir, na primer 2650+1000.\n[SAČUVAJ] čuva popis, [ŠTAMPAJ] otvara štampu.\nSvaka smena ima svoj popis. Nova smena ima prazan popis, samo se imena prenose iz prethodnog.\nUradi popis pre [ZAVRŠI DAN] ili odmah posle, a ne sutradan.\nPazar je bez neplaćenih vožnji, a ispod njega crveno piše koliko je neplaćeno."
    ),
    OdeljakUputstva(
        "Istorija",
        "Svi dani koje si završio. Dodirni dan, pa vožnju da je ispraviš ili obrišeš.\n[PDF / ŠTAMPA] pravi izveštaj za ovaj dan, celu nedelju ili ceo mesec. Neplaćene vožnje su u njemu crvene.\n[STATISTIKA ADRESA] pokazuje koliko vožnji i para je po adresi, a možeš da spojiš adrese koje su isto mesto.\nDatum dana je trenutak kad je smena počela, a ne dan kad si je završio."
    ),
    OdeljakUputstva(
        "Promena datuma smene",
        "Otvori dan u Istoriji i pritisni [PROMENI DATUM SMENE]. Upiši PIN, pa novi datum i vreme, na primer 17.12.2026 06:44, i pritisni [PROMENI].\nVožnje, cene i popis tog dana prelaze na novi datum. Ne može za dan koji još traje."
    ),
    OdeljakUputstva(
        "Zaključani dani (PIN)",
        "Kad završiš dan, u ISTORIJI se pojavi katanac, da ga slučajno ne obrišeš ili ne promeniš.\nDodirni dan ili katanac, upiši PIN od 4 cifre i dan se otvara. Kad izađeš iz Istorije, svi dani se ponovo zaključavaju."
    ),
    OdeljakUputstva(
        "Cene sela",
        "Spisak zapamćenih cena sela. Dodirni selo da promeniš cenu ili ga obrišeš."
    ),
    OdeljakUputstva(
        "Komande",
        "Pritisni [Komande], pa [SLUŠAJ KOMANDU] i reci komandu: ukupno za dan, broj vožnji, ispravke, brisanje, poništavanje, navigaciju.\nIspod dugmeta je spisak svih komandi sa objašnjenjem."
    ),
    OdeljakUputstva(
        "Glas govora",
        "Biraš glas i brzinu kojim aplikacija govori. [PROBAJ GLAS] odmah pušta probu."
    ),
    OdeljakUputstva(
        "Stalno slušanje",
        "Kad uključiš prekidač, aplikacija sluša stalno, ali reaguje samo posle reči [Piši].\nPrvi način: reci samo [Piši]. Čuješ kratak signal, pa u narednih 10 sekundi reci adresu ili komandu.\nDrugi način: sve u jednoj rečenici, na primer [Piši, nova adresa Durmitorska tri] ili [Piši, cena šeststo].\nSve što se priča bez reči [Piši] aplikacija ignoriše.\nReč [Piši] ne treba kad odgovaraš sa [da] ili [ne] na pitanje aplikacije i kad kažeš cenu posle dugmeta [CENA].\nDugmad [VOZAČ START] i [DISPEČAR START] se tada ne prikazuju, a telefon češće pišti."
    ),
    OdeljakUputstva(
        "Rezervna kopija (važno)",
        "[ISTORIJA], pa [REZERVNA KOPIJA], pa [SAČUVAJ I POŠALJI KOPIJU].\nKopija ima sve vožnje, popise smena i cene sela. Oznake plaćeno i neplaćeno su u kopiji, a kilometri se ne čuvaju.\nPravi je redovno, a obavezno pre brisanja aplikacije.\n[VRATI IZ KOPIJE] samo dodaje ono što fali, ništa ne briše i ne menja."
    ),
    OdeljakUputstva(
        "Gde se traži PIN",
        "[ZAVRŠI DAN], [PONIŠTI], [OBRIŠI] na kartici, [VRATI PRETHODNU SMENU], otvaranje zaključanog dana, [ISPRAVI] na zelenoj vožnji i [PROMENI DATUM SMENE]."
    ),
    OdeljakUputstva(
        "Ako piše greška",
        "„Greška 7: govor nije prepoznat“ znači da aplikacija nije razumela. Reci ponovo, malo bliže telefonu.\n„Greška 12: jezik nije podržan“: u podešavanjima telefona proveri da je za prepoznavanje govora dostupan srpski jezik."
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
                        text = obojiKomande(odeljak.tekst),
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
