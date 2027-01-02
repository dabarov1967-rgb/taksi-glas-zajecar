package rs.taksiglas.zajecar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
        "1. Uđi u smenu: pritisni krug sa brojem 1 ili 2 (piše „smena“). Zelen krug znači da smena radi. Smena počne i sama kad upišeš prvu vožnju.\n2. Pritisni [VOZAČ START] (putnik je već u kolima) ili [DISPEČAR START] (ideš po putnika) i reci adresu.\n3. Voziš. Telefon sam meri kilometre cele smene i svake vožnje.\n4. Kad stigneš, pritisni [CENA] i reci koliko košta. Kad putnik plati, dodirni [NEPLAĆENO] i potvrdi.\n5. Kad završiš sve vožnje, uradi [POPIS], pa pritisni [ZAVRŠI DAN].\nSve ostalo u uputstvu je za posebne slučajeve."
    ),
    OdeljakUputstva(
        "Šta se vidi na početnom ekranu",
        "Krugovi [VOZAČ START] i [DISPEČAR START]. Na svakom je broj vožnji u smeni koje su počele na tom dugmetu.\nDva manja kruga smene 1 i 2: zelen radi, crven ne radi.\nZlatni boks sa ulicom u kojoj si (dodirni ga da čuješ ulicu) i dugme zvučnika (odeljak „Ulica na ekranu“).\nBrojevi „Vožnji u smeni“ i „km u smeni“.\nSpisak vožnji, svaka na svojoj kartici.\nDugmad [ZAVRŠI DAN], [NAVIGACIJA], [PONIŠTI] (vidi se samo kad ima šta da se poništi), [Upiši ručno], [Cene sela], [Popis], [Istorija] i [Podešavanje]."
    ),
    OdeljakUputstva(
        "Smena 1 i smena 2",
        "Krugovi 1 i 2 su dve smene. Zelen krug je smena koja radi, crven je ona koja ne radi.\nKad nijedna smena ne radi, pritisak na krug odmah ulazi u tu smenu. Ako druga smena radi, traži se PIN, pa se prelazi u izabranu.\nSvaka smena ima svoje vožnje, svoj popis i svoje kilometre. Kad se vratiš u smenu, nastavlja se tamo gde je stala.\nDok se vožnja meri ne može da se menja smena: aplikacija kaže „Prvo završi merenje vožnje.“\nSmena se zatvara samo kad pritisneš [ZAVRŠI DAN]."
    ),
    OdeljakUputstva(
        "Nova vožnja",
        "Pritisni [VOZAČ START] kad putnik uđe u kola na ulici, ili [DISPEČAR START] kad ideš po putnika koga je javio dispečar. Zatim reci adresu, na primer [Durmitorska 62].\nOba dugmeta mere kilometre od trenutka kad upišeš adresu. Razlika je samo u tome na kom krugu se vožnja broji.\nAko aplikacija nije sigurna da je dobro čula, pita „Da li je tačno?“. Reci [da] ili [ne].\nZa selo reci [selo Vrbica 12]."
    ),
    OdeljakUputstva(
        "Cena",
        "Pritisni [CENA] i reci iznos, na primer [petsto].\nCena se upisuje najstarijoj vožnji koja je još nema.\nKad vožnji [selo ...] upišeš cenu, aplikacija je zapamti i sledeći put je upiše sama.\nIsto važi za gradove: kad kao adresu upišeš samo grad, na primer [Niš], [Beograd] ili [Bor], cena se pamti. Ako aplikacija ne prepozna grad, reci [grad Kuršumlija]. Grad mora da se poklopi tačno.\nCena plaćene vožnje je zelena, a neplaćene crvena.\nCena koja je već upisana može da se ispravi: dodirni je na kartici vožnje, upiši PIN, pa novu cenu i pritisni [UPIŠI CENU]. Aplikacija izgovori promenu, a [PONIŠTI] vraća staru cenu."
    ),
    OdeljakUputstva(
        "Čekanje",
        "Pritisni [ČEKANJE] kad počneš da čekaš: sat kreće na vožnji koja je sada na redu. Pritisni ponovo kad kreneš, i minuti i iznos se dodaju toj vožnji.\nAko vožnja još nema cenu, čekanje se dodaje kad upišeš cenu. Kad naknadno ispravljaš cenu, upisuješ ukupan iznos.\nČekanje kraće od minuta se ne upisuje. Cena sata je u [Podešavanje], [CENA ČEKANJA]."
    ),
    OdeljakUputstva(
        "Kraj vožnje",
        "Uz svaku vožnju piše vreme početka i kraja. Kraj se obično upiše sam kad upišeš cenu.\nAko vožnja ima cenu a nema kraj (selo sa zapamćenom cenom), reci [gotovo] kad stigneš i upisuje se trenutno vreme.\nVreme kraja možeš da ispraviš glasom, na primer [promeni kraj vožnje 3 na 14:30]. Vožnja ne može da traje duže od 12 sati."
    ),
    OdeljakUputstva(
        "Upiši ručno",
        "Kad ne želiš glasom, pritisni [Upiši ručno]. Počni da kucaš adresu i ispod polja se pojave ulice.\nDodirni ulicu, dopiši broj kuće, pa pritisni [UPIŠI].\nAko ne izabereš ulicu sa spiska, upisaće se baš ono što si ukucao. Spisak ulica se zbog toga ne menja.\nCena nije obavezna, možeš je dodati kasnije.\nIzaberi ko je započeo vožnju: [VOZAČ] ili [DISPEČAR]. To određuje na kom krugu se vožnja broji.\nMerenje kilometara: [ODMAH] meri od unosa, a [BEZ MERENJA] ne meri kilometre te vožnje. Izbor [PO PUTNIKA] sada radi isto kao [ODMAH]."
    ),
    OdeljakUputstva(
        "Kartica vožnje",
        "Svaka vožnja u spisku ima svoju karticu: broj, adresa, cena, vreme od–do i ispod toga „Pređeno: 5,0 km“. Dok se vožnja još meri piše „(meri se)“.\nDodir na cenu vožnje koja je već ima otvara ispravku cene (traži PIN).\nNa dnu kartice je red od tri uokvirena dugmeta, jedno pored drugog:\n[NEPLAĆENO] i [PLAĆENO]: pogledaj odeljak „Plaćeno i neplaćeno“. Na vožnji koja je plaćena stoje oznaka [PLAĆENO] i dugme [ISPRAVI].\n[OBRIŠI]: briše celu vožnju. Traži PIN. Ako pogrešiš, pritisni [PONIŠTI].\n[UPIŠI CENU]: piše se samo ako vožnja još nema cenu. Ukucaš iznos i pritisneš [UPIŠI].\nIspod je dugme [DALJA VOŽNJA?]. Kad ga uključiš, piše [✓ DALJA VOŽNJA 25%] i dnevnica za tu vožnju se računa 25%. Dodirni ponovo da isključiš."
    ),
    OdeljakUputstva(
        "Gorivo i potrošnja",
        "Otvori [Podešavanje], pa [GORIVO]. Cenu plina upiši jednom, pamti se dok je ne promeniš.\n[1. Početna km]: upisuje se samo kad preuzmeš auto od kolege. Ako je prazna, računa se od tvoje prethodne završne kilometraže.\n[2. Km kad si sipao] i [Sipano (dinara)]: upiši pri svakom sipanju, uvek do vrha. Ako sipaš dva puta u smeni, upiši oba puta posebno.\n[3. Završna km]: upiši na kraju smene, pre štampanja izveštaja.\nSvako sipanje poredi se sa prethodnim, i kad je ono bilo u prošloj smeni. Potrošnja se vidi tek od drugog sipanja. Kad preuzmeš auto od kolege, merenje kreće od tvog sledećeg sipanja.\nU popisu i PDF-u smene piše potrošnja poslednjeg sipanja i prosek.\n[ŠTAMPAJ ISTORIJU] štampa sve unose. [PONIŠTI POSLEDNJI UNOS] traži PIN."
    ),
    OdeljakUputstva(
        "Vozač ili dispečar",
        "Ako je vožnja upisana na pogrešnog, pritisni dugme na dnu kartice: [PREBACI NA DISPEČARA] ili [PREBACI NA VOZAČA]. Traži PIN. Isto dugme je i u Istoriji. Brojevi na krugovima se odmah menjaju."
    ),
    OdeljakUputstva(
        "Tekući izveštaj",
        "[Podešavanje], pa [TEKUĆI IZVEŠTAJ] otvara štampu izveštaja dok smena još traje."
    ),
    OdeljakUputstva(
        "Kilometri (GPS)",
        "Telefon meri kilometre na dva načina odjednom. Lokacija (GPS) mora da bude uključena, a aplikaciji dozvoli Tačnu lokaciju.\nKilometri smene: broj „km u smeni“ na početnom ekranu. Teče non-stop od ulaska u smenu do [ZAVRŠI DAN], i između vožnji, kad voziš prazan.\nKilometri vožnje: mere se od prijave, čim upišeš adresu, do upisa cene. Upisani su na kartici vožnje u redu „Pređeno“. Dugme PUTNIK UŠAO više ne postoji i ne treba ti.\nZa selo sa zapamćenom cenom cena je već tu, pa merenje staje kad pritisneš [Završi merenje] ili kad upišeš sledeću adresu.\nMeri i kad je ekran ugašen. Dok meri, u traci telefona piše „Merenje kilometara je uključeno“.\nGPS koji radi celu smenu dosta troši bateriju, zato je najbolje da je telefon na punjaču.\nAko Android ugasi aplikaciju, samo je ponovo otvori: smena nastavlja od sačuvanih kilometara.\nKilometri su procena iz GPS-a i obično su malo manji od kilometar-sata u kolima. U popis kilometraže upisuješ sa kilometar-sata.\nAko je GPS isključen, piše poruka da se kilometri ne mere, a sve ostalo radi kao i pre."
    ),
    OdeljakUputstva(
        "Ulica na ekranu",
        "Zlatni boks pokazuje ulicu u kojoj se nalaziš, bez kućnog broja. Menja se kako se krećeš, a ako dugo nema GPS signala, boks se isprazni. Radi dok je aplikacija otvorena na glavnom ekranu.\nAplikacija ulicu i izgovara, ali ne na svakoj raskrsnici. Izgovara je tek kad se ista ulica očita dva puta zaredom i kad si skrenuo u nju. Dok voziš pravo, bočne ulice se ne čitaju. Ako put na kome voziš pravo promeni ime, nova ulica se čita posle oko 40 metara.\nDugme zvučnika desno od boksa gasi i pali samo čitanje ulica. Kad je ugašeno, zvučnik je precrtan. Ostali govor aplikacije ostaje isti. Izbor se pamti.\nDodirni sam boks i aplikacija odmah izgovara ulicu naglas, kad god hoćeš. To radi i kad je zvučnik ugašen. Ne radi dok govoriš adresu posle pritiska na [VOZAČ START] ili [DISPEČAR START]."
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
        "[NAVIGACIJA] otvara Google Maps do poslednje vožnje. Ako je adresa grad, vodi do tog grada.\nBez interneta radi samo ako je u Google Maps preuzeta mapa Zaječara."
    ),
    OdeljakUputstva(
        "Tri adrese (GPS)",
        "Svaka vožnja ima tri adrese, a ti govoriš samo adresu preuzimanja i cenu.\nKad kažeš adresu, telefon zapamti gde si bio (Start). Kad kažeš cenu, zapamti gde si stao (Kraj).\nAko nema GPS-a ili interneta, vožnja se upiše bez te dve adrese, pa ih možeš dopisati u Istoriji.\nRučni unos ne beleži Start i Kraj. Za sela sa zapamćenom cenom Kraj se ne upisuje sam."
    ),
    OdeljakUputstva(
        "Završi dan",
        "[ZAVRŠI DAN] traži PIN, pa pokazuje broj vožnji i ukupno. Vožnje bez cene i neplaćene nisu u zbiru, a crveno piše koliko vožnji nisi označio kao plaćene.\nDan se zatvara tek kad pritisneš [DA, ZAVRŠI]. Tada staje i merenje kilometara smene.\nNova smena počinje prvom vožnjom posle završenog dana ili pritiskom na krug smene. Smena se nikad ne zatvara sama, samo kad pritisneš [ZAVRŠI DAN]."
    ),
    OdeljakUputstva(
        "Slučajno završen dan",
        "Pritisni [VRATI PRETHODNU SMENU] i upiši PIN. Aplikacija pokaže koju smenu vraća. Ako je tačno, pritisni [DA, VRATI].\nAko si posle greške već upisao nove vožnje, one se dodaju na kraj vraćene smene: bilo je 10, nova vožnja postaje 11.\nKoristi samo posle greške, jer se smene spoje i nema dugmeta za razdvajanje."
    ),
    OdeljakUputstva(
        "Popis",
        "Obrazac smene. Upisuješ vozača, dispičarku, početnu i završnu kilometražu (sa kilometar-sata), plin i benzin (dinari i litri) i ostale troškove (ulje, pranje...). Plin, benzin i ostali troškovi mogu kao zbir, na primer 2650+1000.\nAplikacija računa pređeno (završna minus početna), pazar, dnevnicu i OSTALO. Ispod pređenog piše i koliko su izmerile same vožnje.\nDnevnica je 30% pazara, a za dalje vožnje 25%, ali ukupno nikad manje od 2.500 dinara. OSTALO je pazar minus dnevnica, plin, benzin i ostali troškovi.\n[% PO VOŽNJAMA] otvara spisak vožnji smene. Gore upišeš procenat za štiklirane vožnje. [ŠTIKLIRAJ SVE] štiklira sve osim daljih, a [DEŠTIKLIRAJ SVE] ih skida. Uz vožnju koja nije štiklirana možeš da upišeš drugi procenat; prazno polje znači 30%, a za dalju vožnju 25%.\n[SAČUVAJ] čuva popis, [ŠTAMPAJ] otvara štampu. [POŠALJI (VIBER)] pravi PDF popisa i otvara slanje na Viber, WhatsApp ili mejl; kopija ostaje u Preuzimanja, u folderu Kopije.\nSvaka smena ima svoj popis. Nova smena ima prazan popis, samo se imena prenose iz prethodnog.\nUradi popis pre [ZAVRŠI DAN] ili odmah posle, a ne sutradan.\nPazar je bez neplaćenih vožnji, a ispod njega crveno piše koliko je neplaćeno."
    ),
    OdeljakUputstva(
        "Istorija",
        "Svi dani koje si završio. Dodirni dan, pa vožnju da je ispraviš ili obrišeš.\n[PDF / ŠTAMPA] pravi izveštaj za ovaj dan, celu nedelju ili ceo mesec. Neplaćene vožnje su u njemu crvene. Ispod svake smene su podaci iz popisa.\nZa slanje na imejl pritisni [POŠALJI NA IMEJL], pa izaberi period. Imejl se podešava u [REZERVNA KOPIJA].\n[DUGOVI] pokazuje sve neplaćene vožnje. Upiši [KO DUGUJE], a kad plati pritisni [NAPLAĆENO].\n[STATISTIKA ADRESA] pokazuje koliko vožnji i para je po adresi, a možeš da spojiš adrese koje su isto mesto.\nDatum dana je trenutak kad je smena počela, a ne dan kad si je završio."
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
        "Spisak zapamćenih cena sela. Dodirni selo da promeniš cenu ili ga obrišeš.\nTu su i gradovi kojima si upisao cenu, na primer „Grad Nis“."
    ),
    OdeljakUputstva(
        "Podešavanje",
        "Pritisni [Podešavanje]. Tu su [GORIVO], [TEKUĆI IZVEŠTAJ], [GLAS GOVORA], [KOMANDE], [IZGLED EKRANA], [KILOMETRI U SMENI], [CENA ČEKANJA], [PODSETNICI ZA AUTO], [VRATI PRETHODNU SMENU] i [UPUTSTVO] (ovaj prozor). Na vrhu uputstva je dugme [POŠALJI PDF] za mejl, Viber ili WhatsApp.\n[IZGLED EKRANA] bira izgled glavnog ekrana: Taksi Sweet (slika taksija i grada, logo i sjajni krugovi) ili Klasičan (crno i zlatno, okrugli dugmići sa brojem vožnji). Izbor se odmah primenjuje i pamti.\n[KILOMETRI U SMENI] ručno ispravlja broj „km u smeni“: upiši novu vrednost u kilometrima i pritisni [SAČUVAJ], ili pritisni [RESETUJ NA 0] (pita za potvrdu). Radi samo dok se smena meri. Kilometri pojedinačnih vožnji se ne menjaju.\n[PODSETNICI ZA AUTO]: upiši datum registracije, tehničkog i atesta plina i kilometražu za mali servis. Aplikacija upozori 30 dana, odnosno 1.000 km, pre roka."
    ),
    OdeljakUputstva(
        "Komande",
        "Pritisni [Komande], pa [SLUŠAJ KOMANDU] i reci komandu: ukupno za dan, broj vožnji, ispravke, brisanje, poništavanje, kraj vožnje, navigaciju.\nIspod dugmeta je spisak svih komandi sa objašnjenjem."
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
        "Automatski: posle svake promene vožnji aplikacija sama pravi kopiju u Preuzimanja, u folderu Kopije. Ime je Sweet, datum i vreme, a za svaki datum ostaju dve najnovije.\nRučno: [ISTORIJA], pa [REZERVNA KOPIJA], pa [SAČUVAJ I POŠALJI KOPIJU]. Fajl se zove Sweet i datum poslednje smene, na primer „Sweet 23.12.2026“. To je isti datum kao na izveštaju, a ne dan slanja.\nKopija ima sve vožnje, popise smena, cene sela, oznake plaćeno i neplaćeno, ko duguje, rokove za auto i izmerene kilometre.\nKad završiš dan, kopija i PDF izveštaj idu na imejl ako su adresa i lozinka sačuvani.\nPravi je redovno, a obavezno pre brisanja aplikacije.\n[VRATI IZ KOPIJE] samo dodaje ono što fali, ništa ne briše i ne menja."
    ),
    OdeljakUputstva(
        "Gde se traži PIN",
        "[ZAVRŠI DAN], [PONIŠTI], [OBRIŠI] na kartici, prelazak u drugu smenu dok jedna radi, [VRATI PRETHODNU SMENU], otvaranje zaključanog dana, [ISPRAVI] na zelenoj vožnji, dodir na cenu vožnje (ispravka cene) [PROMENI DATUM SMENE], prebacivanje vožnje između vozača i dispečara i poništavanje unosa u [GORIVO]."
    ),
    OdeljakUputstva(
        "Ako piše greška",
        "„Greška 7: govor nije prepoznat“ znači da aplikacija nije razumela. Reci ponovo, malo bliže telefonu.\n„Greška 12: jezik nije podržan“: u podešavanjima telefona proveri da je za prepoznavanje govora dostupan srpski jezik.\n„Kilometri se ne mere“: uključi Lokaciju u telefonu i aplikaciji dozvoli Tačnu lokaciju, pa ponovo uđi u smenu."
    )
)

/** Prozor sa uputstvom za rad sa aplikacijom. */
@Composable
fun UputstvoDijalog(naZatvori: () -> Unit) {
    val kontekst = LocalContext.current
    var greska by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = UP_POZADINA,
        titleContentColor = UP_ZLATNA,
        textContentColor = UP_TEKST,
        title = { Text(text = "Uputstvo") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedButton(
                    onClick = {
                        greska = try {
                            UputstvoPdf.posalji(kontekst)
                            ""
                        } catch (e: Exception) {
                            "Ne mogu da pošaljem uputstvo: ${e.message}"
                        }
                    },
                    border = BorderStroke(2.dp, UP_ZLATNA),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "POŠALJI PDF", fontSize = 16.sp, maxLines = 1, color = UP_ZLATNA)
                }
                Text(text = "Na mejl, Viber ili WhatsApp.", fontSize = 13.sp, color = UP_TEKST)
                if (greska.isNotEmpty()) {
                    Text(text = greska, fontSize = 14.sp, color = UP_CRVENA)
                }
                Spacer(modifier = Modifier.height(14.dp))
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

/** Uputstvo kao uređen PDF (A4): zlatno zaglavlje, obojeni naslovi i crvene komande. */
private object UputstvoPdf {
    private const val SIRINA = 595
    private const val VISINA = 842
    private const val MARGINA = 40f
    private const val DNO = VISINA - 48f
    private const val SIRINA_TEKSTA = SIRINA - 2 * 40

    private val zlatna = android.graphics.Color.rgb(255, 196, 0)
    private val blaga = android.graphics.Color.rgb(255, 243, 205)
    private val tamna = android.graphics.Color.rgb(26, 26, 26)
    private val crvena = android.graphics.Color.rgb(200, 30, 30)
    private val siva = android.graphics.Color.rgb(120, 120, 120)

    fun posalji(context: Context) {
        val ime = "Uputstvo_Taksi_Sweet"
        val vrednosti = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "$ime.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/" + KopijaPodataka.FOLDER
            )
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, vrednosti)
            ?: throw IllegalStateException("PDF nije sačuvan.")
        val doc = PdfDocument()
        try {
            nacrtaj(doc)
            val izlaz = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("PDF nije sačuvan.")
            izlaz.use { doc.writeTo(it) }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        } finally {
            doc.close()
        }
        val saljem = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Uputstvo za Taksi Sweet")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(saljem, "Pošalji uputstvo"))
    }

    private fun pisac(velicina: Float, boja: Int, podebljan: Boolean): TextPaint {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        p.textSize = velicina
        p.typeface = Typeface.create(
            Typeface.SANS_SERIF,
            if (podebljan) Typeface.BOLD else Typeface.NORMAL
        )
        return p
    }

    private fun ispuna(boja: Int): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        return p
    }

    /** Komande u uglastim zagradama postaju crvene i podebljane, pod navodnicima. */
    private fun komande(tekst: String): SpannableStringBuilder {
        val rezultat = SpannableStringBuilder()
        var od = 0
        for (nadjeno in OZNAKA_KOMANDE.findAll(tekst)) {
            rezultat.append(tekst.substring(od, nadjeno.range.first))
            val pocetak = rezultat.length
            rezultat.append("„${nadjeno.groupValues[1]}“")
            rezultat.setSpan(
                ForegroundColorSpan(crvena), pocetak, rezultat.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            rezultat.setSpan(
                StyleSpan(Typeface.BOLD), pocetak, rezultat.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            od = nadjeno.range.last + 1
        }
        rezultat.append(tekst.substring(od))
        return rezultat
    }

    private fun slog(tekst: CharSequence, pisac: TextPaint, sirina: Int): StaticLayout =
        StaticLayout.Builder.obtain(tekst, 0, tekst.length, pisac, sirina)
            .setLineSpacing(2f, 1f)
            .build()

    private fun crtaj(platno: Canvas, slog: StaticLayout, x: Float, y: Float) {
        platno.save()
        platno.translate(x, y)
        slog.draw(platno)
        platno.restore()
    }

    private fun nacrtaj(doc: PdfDocument) {
        val obican = pisac(11f, tamna, false)
        val naslov = pisac(13f, tamna, true)
        val sitan = pisac(9f, siva, false)
        var broj = 0
        var strana: PdfDocument.Page? = null
        var y = 0f

        fun zavrsiStranu() {
            val s = strana ?: return
            s.canvas.drawText("Taksi Sweet · strana $broj", MARGINA, VISINA - 24f, sitan)
            doc.finishPage(s)
        }

        fun novaStrana(): Canvas {
            zavrsiStranu()
            broj++
            val s = doc.startPage(PdfDocument.PageInfo.Builder(SIRINA, VISINA, broj).create())
            strana = s
            y = MARGINA
            return s.canvas
        }

        var platno = novaStrana()
        platno.drawRect(MARGINA, y, SIRINA - MARGINA, y + 64f, ispuna(zlatna))
        platno.drawText("TAKSI SWEET", MARGINA + 16f, y + 32f, pisac(24f, tamna, true))
        platno.drawText("Uputstvo za rad sa aplikacijom", MARGINA + 16f, y + 52f, pisac(13f, tamna, false))
        y += 80f

        for (odeljak in ODELJCI) {
            val zaglavlje = slog(odeljak.naslov, naslov, SIRINA_TEKSTA - 24)
            val pasusi = odeljak.tekst.split("\n").map { slog(komande(it), obican, SIRINA_TEKSTA) }
            val visinaZaglavlja = zaglavlje.height + 10f
            // Naslov ne sme da ostane sam na dnu strane.
            if (y + visinaZaglavlja + 6f + pasusi.first().height > DNO) platno = novaStrana()
            platno.drawRect(MARGINA, y, SIRINA - MARGINA, y + visinaZaglavlja, ispuna(blaga))
            platno.drawRect(MARGINA, y, MARGINA + 5f, y + visinaZaglavlja, ispuna(zlatna))
            crtaj(platno, zaglavlje, MARGINA + 14f, y + 5f)
            y += visinaZaglavlja + 6f
            for (pasus in pasusi) {
                if (y + pasus.height > DNO) platno = novaStrana()
                crtaj(platno, pasus, MARGINA, y)
                y += pasus.height + 5f
            }
            y += 10f
        }
        zavrsiStranu()
    }
}
