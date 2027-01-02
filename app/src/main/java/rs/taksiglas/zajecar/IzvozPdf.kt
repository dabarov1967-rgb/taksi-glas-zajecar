package rs.taksiglas.zajecar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Jedan dan u izveštaju: datum i vožnje tog dana. */
data class DanIzvoza(
    val datum: LocalDate,
    val voznje: List<Voznja>,
    /** Oznaka smene; svaka smena je poseban deo izveštaja, čak i kad je isti datum. */
    val oznaka: String = "",
    val smena: Int? = null
)

/** Pravi PDF izveštaj vožnji i šalje ga u Androidov prozor za štampu (ili Sačuvaj kao PDF). */
object IzvozPdf {

    private val DANI = arrayOf(
        "Ponedeljak", "Utorak", "Sreda", "Četvrtak", "Petak", "Subota", "Nedelja"
    )
    private val MESECI = arrayOf(
        "Januar", "Februar", "Mart", "April", "Maj", "Jun",
        "Jul", "Avgust", "Septembar", "Oktobar", "Novembar", "Decembar"
    )

    /** Datum u obliku 11.12.2026. */
    fun datumTekst(d: LocalDate): String {
        return d.dayOfMonth.toString().padStart(2, '0') + "." +
            d.monthValue.toString().padStart(2, '0') + "." + d.year + "."
    }

    /** Npr. "Petak, 11.12.2026." */
    fun naslovDana(d: LocalDate): String {
        return DANI[d.dayOfWeek.value - 1] + ", " + datumTekst(d)
    }

    /** Npr. "Nedelja: 07.12.2026. – 13.12.2026." */
    /** Naslov dana sa oznakom smene, npr. "Petak, 18.12.2026. · Smena 2". */
    fun naslovSmene(dan: DanIzvoza): String {
        val smena = dan.smena ?: return naslovDana(dan.datum)
        return naslovDana(dan.datum) + " · Smena " + smena
    }

    fun naslovNedelje(od: LocalDate, doDatuma: LocalDate): String {
        return "Nedelja: " + datumTekst(od) + " – " + datumTekst(doDatuma)
    }

    /** Npr. "Decembar 2026." */
    fun naslovMeseca(d: LocalDate): String {
        return MESECI[d.monthValue - 1] + " " + d.year + "."
    }

    /** Iznos sa tačkom za hiljade, npr. "1.200 RSD". Negativan iznos ima minus ispred. */
    fun iznos(n: Int): String {
        if (n < 0) return "-" + iznos(-n)
        val grupe = n.toString().reversed().chunked(3).joinToString(".")
        return grupe.reversed() + " RSD"
    }

    /**
     * Otvara prozor za štampu sa izveštajem. Mora da se pozove iz aktivnosti.
     * imeDokumenta: npr. "Izvestaj_voznji_2026-12-11" (bez razmaka).
     */
    fun stampaj(
        context: Context,
        imeDokumenta: String,
        naslovPerioda: String,
        dani: List<DanIzvoza>
    ) {
        val upravljac = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val atributi = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        val dodaci = dodaci(context, dani)
        upravljac.print(
            imeDokumenta,
            IzvozAdapter(
                imeDokumenta, naslovPerioda, dani, dodaci.poreklo, dodaci.km, dodaci.put, dodaci.popisi
            ),
            atributi
        )
    }

    /** Isti izveštaj kao za štampu (A4), ali kao bajtovi PDF fajla, za prilog uz imejl. */
    fun uBajtove(context: Context, naslovPerioda: String, dani: List<DanIzvoza>): ByteArray {
        val d = dodaci(context, dani)
        val sirina = 595
        val visina = 842
        // Prvi prolaz samo broji strane.
        val probni = PdfDocument()
        val brojStrana = Crtac(
            probni, sirina, visina, naslovPerioda, d.poreklo, d.km, d.put, d.popisi, 0
        ).nacrtaj(dani)
        probni.close()

        val pravi = PdfDocument()
        try {
            Crtac(
                pravi, sirina, visina, naslovPerioda, d.poreklo, d.km, d.put, d.popisi, brojStrana
            ).nacrtaj(dani)
            val izlaz = ByteArrayOutputStream()
            pravi.writeTo(izlaz)
            return izlaz.toByteArray()
        } finally {
            pravi.close()
        }
    }

    private class Dodaci(
        val poreklo: Map<Long, String>,
        val km: Map<Long, Float>,
        val put: Map<Long, Float>,
        val popisi: Map<String, PopisPodaci>
    )

    private fun dodaci(context: Context, dani: List<DanIzvoza>): Dodaci {
        // Ko je započeo vožnju: "V" (vozač) ili "D" (dispečar). Vožnje bez zapisa nemaju oznaku.
        val poreklo = HashMap<Long, String>()
        // Izmereni metri po vožnji (samo vožnje koje su merene).
        val km = HashMap<Long, Float>()
        val put = HashMap<Long, Float>()
        for (dan in dani) {
            for (v in dan.voznje) {
                PorekloVoznji.poreklo(context, v.vremeUnosa)?.let { poreklo[v.vremeUnosa] = it }
                Merac.metriVoznje(context, v.vremeUnosa)?.let { km[v.vremeUnosa] = it }
                // Podela kilometara važi samo za vožnje od baze.
                if (poreklo[v.vremeUnosa] == "D") {
                    Merac.metriDoPutnika(context, v.vremeUnosa)?.let { put[v.vremeUnosa] = it }
                }
            }
        }
        GorivoObracun.ucitaj(context)
        // Popis svake smene (imena, kilometraža, gorivo), samo ako je sačuvan.
        val skladistePopisa = PopisSkladiste(context)
        val popisi = HashMap<String, PopisPodaci>()
        for (dan in dani) {
            if (skladistePopisa.imaPopis(dan.oznaka)) {
                popisi[dan.oznaka] = skladistePopisa.ucitaj(dan.oznaka)
            }
        }
        return Dodaci(poreklo, km, put, popisi)
    }
}

private class IzvozAdapter(
    private val imeDokumenta: String,
    private val naslovPerioda: String,
    private val dani: List<DanIzvoza>,
    private val poreklo: Map<Long, String>,
    private val km: Map<Long, Float>,
    private val put: Map<Long, Float>,
    private val popisi: Map<String, PopisPodaci>
) : PrintDocumentAdapter() {

    private var dokument: PdfDocument? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        val cb = callback ?: return
        if (cancellationSignal?.isCanceled == true) {
            cb.onLayoutCancelled()
            return
        }
        try {
            dokument?.close()
            dokument = null

            val velicina = newAttributes?.mediaSize
            val sirina = if (velicina != null) velicina.widthMils * 72 / 1000 else 595
            val visina = if (velicina != null) velicina.heightMils * 72 / 1000 else 842

            val probni = PdfDocument()
            val brojStrana = Crtac(probni, sirina, visina, naslovPerioda, poreklo, km, put, popisi, 0).nacrtaj(dani)
            probni.close()

            val pravi = PdfDocument()
            Crtac(pravi, sirina, visina, naslovPerioda, poreklo, km, put, popisi, brojStrana).nacrtaj(dani)
            dokument = pravi

            val info = PrintDocumentInfo.Builder(imeDokumenta + ".pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(brojStrana)
                .build()
            cb.onLayoutFinished(info, true)
        } catch (e: Exception) {
            cb.onLayoutFailed("Ne mogu da napravim PDF.")
        }
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        val cb = callback ?: return
        val doc = dokument
        if (doc == null || destination == null) {
            cb.onWriteFailed("Nema dokumenta.")
            return
        }
        if (cancellationSignal?.isCanceled == true) {
            cb.onWriteCancelled()
            return
        }
        try {
            doc.writeTo(FileOutputStream(destination.fileDescriptor))
            cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            cb.onWriteFailed(e.message)
        }
    }

    override fun onFinish() {
        dokument?.close()
        dokument = null
        super.onFinish()
    }
}

/** Crta ceo izveštaj na stranice PDF dokumenta. Vraća broj stranica. */
private class Crtac(
    private val dokument: PdfDocument,
    private val sirina: Int,
    private val visina: Int,
    private val naslovPerioda: String,
    private val poreklo: Map<Long, String>,
    private val km: Map<Long, Float>,
    private val put: Map<Long, Float>,
    private val popisi: Map<String, PopisPodaci>,
    private val ukupnoStrana: Int
) {
    private val zona: ZoneId = ZoneId.systemDefault()

    private val margina = 36f
    private val sirinaSadrzaja = sirina - 2f * margina
    private val donjaGranica = visina - margina - 20f
    private val visinaReda = 20f
    private val visinaDana = 28f
    private val visinaZaglavljaTabele = 22f

    private val kolBr = 8f
    private val kolPocetak = 44f
    private val kolKraj = 104f
    private val kolKm = 164f
    private val kolAdresa = 206f
    private val sirinaCene = 90f

    private val zlatna = Color.rgb(255, 196, 0)
    private val tamna = Color.rgb(26, 26, 26)
    private val tekstBoja = Color.rgb(33, 33, 33)
    private val sivaTekst = Color.rgb(120, 120, 120)
    private val siva = Color.rgb(247, 247, 247)
    private val linija = Color.rgb(224, 224, 224)
    private val blaga = Color.rgb(255, 243, 205)
    private val bela = Color.rgb(255, 255, 255)

    private val bojaZlatna = ispuna(zlatna)
    private val bojaTamna = ispuna(tamna)
    private val bojaSiva = ispuna(siva)
    private val bojaLinija = ispuna(linija)
    private val bojaBlaga = ispuna(blaga)

    private val naslovVeliki = pisac(30f, tamna, true)
    private val podnaslov = pisac(15f, tamna, false)
    private val periodDesno = pisac(14f, tamna, true, Paint.Align.RIGHT)
    private val maliNaslov = pisac(11f, tamna, true)
    private val maliPeriodDesno = pisac(11f, tamna, true, Paint.Align.RIGHT)
    private val danNaslov = pisac(13f, tamna, true)
    private val zaglavljeTabele = pisac(10f, bela, true)
    private val zaglavljeTabeleDesno = pisac(10f, bela, true, Paint.Align.RIGHT)
    private val obican = pisac(11f, tekstBoja, false)
    private val obicanDesno = pisac(11f, tekstBoja, false, Paint.Align.RIGHT)
    private val podebljan = pisac(11f, tekstBoja, true)
    private val podebljanDesno = pisac(11f, tekstBoja, true, Paint.Align.RIGHT)
    private val crvena = Color.rgb(200, 30, 30)
    private val crvenaLevo = pisac(11f, crvena, true)
    private val crvenaDesno = pisac(11f, crvena, true, Paint.Align.RIGHT)
    private val crvenaSvetla = pisac(10f, Color.rgb(255, 110, 110), true)
    private val sitan = pisac(9f, sivaTekst, false)
    private val oznakaPoreklo = pisac(9f, Color.rgb(90, 90, 90), true)
    private val sitanDesno = pisac(9f, sivaTekst, false, Paint.Align.RIGHT)
    private val ukupnoLabela = pisac(12f, zlatna, true)
    private val ukupnoBelo = pisac(14f, bela, true)
    private val ukupnoIznos = pisac(22f, zlatna, true, Paint.Align.RIGHT)
    private val sitnoBelo = pisac(9f, bela, false)

    private val izradjeno: String

    private lateinit var strana: PdfDocument.Page
    private lateinit var platno: Canvas
    private var otvorena = false
    private var brojStrane = 0
    private var y = 0f

    init {
        val sada = System.currentTimeMillis()
        izradjeno = IzvozPdf.datumTekst(Instant.ofEpochMilli(sada).atZone(zona).toLocalDate()) +
            " " + vreme(sada)
    }

    /** Zbir izmerenih metara; null ako nijedna vožnja nije merena. */
    private fun metriZbir(voznje: List<Voznja>): Double? {
        val izmerene = voznje.mapNotNull { km[it.vremeUnosa] }
        return if (izmerene.isEmpty()) null else izmerene.sumOf { it.toDouble() }
    }

    private fun kmTekst(metri: Double): String =
        String.format(java.util.Locale.GERMANY, "%.1f", metri / 1000.0)

    private fun ispuna(boja: Int): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        p.style = Paint.Style.FILL
        return p
    }

    private fun pisac(
        velicina: Float,
        boja: Int,
        podebljano: Boolean,
        poravnanje: Paint.Align = Paint.Align.LEFT
    ): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        p.textSize = velicina
        p.textAlign = poravnanje
        p.typeface = Typeface.create(
            Typeface.SANS_SERIF,
            if (podebljano) Typeface.BOLD else Typeface.NORMAL
        )
        return p
    }

    private fun vreme(ms: Long): String {
        val t = Instant.ofEpochMilli(ms).atZone(zona)
        return t.hour.toString().padStart(2, '0') + ":" + t.minute.toString().padStart(2, '0')
    }

    private fun skrati(tekst: String, paint: Paint, najvise: Float): String {
        if (paint.measureText(tekst) <= najvise) return tekst
        val tackice = "…"
        val dozvoljeno = najvise - paint.measureText(tackice)
        if (dozvoljeno <= 0f) return ""
        val n = paint.breakText(tekst, true, dozvoljeno, null)
        return tekst.substring(0, n).trimEnd() + tackice
    }

    fun nacrtaj(dani: List<DanIzvoza>): Int {
        novaStrana()
        val sortirani = dani.filter { it.voznje.isNotEmpty() }
            .sortedWith(compareBy<DanIzvoza>({ it.datum }, { it.oznaka }))
        if (sortirani.isEmpty()) {
            platno.drawText("Nema vožnji u izabranom periodu.", margina, y + 20f, obican)
            y += 30f
        } else {
            for (dan in sortirani) {
                crtajDan(dan)
            }
            crtajUkupno(sortirani)
        }
        zavrsiStranu()
        return brojStrane
    }

    private fun novaStrana() {
        if (otvorena) zavrsiStranu()
        brojStrane++
        val info = PdfDocument.PageInfo.Builder(sirina, visina, brojStrane).create()
        strana = dokument.startPage(info)
        platno = strana.canvas
        otvorena = true
        y = if (brojStrane == 1) crtajVelikoZaglavlje() else crtajMaloZaglavlje()
    }

    private fun zavrsiStranu() {
        crtajPodnozje()
        dokument.finishPage(strana)
        otvorena = false
    }

    private fun crtajVelikoZaglavlje(): Float {
        val visinaTrake = 92f
        val punaSirina = sirina.toFloat()
        platno.drawRect(0f, 0f, punaSirina, visinaTrake, bojaZlatna)
        platno.drawRect(0f, visinaTrake, punaSirina, visinaTrake + 4f, bojaTamna)
        platno.drawText("TAKSI", margina, 48f, naslovVeliki)
        platno.drawText("Izveštaj vožnji", margina, 72f, podnaslov)
        platno.drawText(
            skrati(naslovPerioda, periodDesno, sirinaSadrzaja * 0.6f),
            sirina - margina,
            48f,
            periodDesno
        )
        return visinaTrake + 24f
    }

    private fun crtajMaloZaglavlje(): Float {
        platno.drawRect(0f, 0f, sirina.toFloat(), 30f, bojaZlatna)
        platno.drawText("TAKSI  ·  Izveštaj vožnji", margina, 20f, maliNaslov)
        platno.drawText(
            skrati(naslovPerioda, maliPeriodDesno, sirinaSadrzaja * 0.6f),
            sirina - margina,
            20f,
            maliPeriodDesno
        )
        return 30f + 18f
    }

    private fun crtajPodnozje() {
        val liniaY = visina - margina
        platno.drawRect(margina, liniaY, sirina - margina, liniaY + 1f, bojaLinija)
        platno.drawText("Izrađeno: $izradjeno", margina, liniaY + 14f, sitan)
        val tekstStrane =
            if (ukupnoStrana > 0) "Strana $brojStrane / $ukupnoStrana" else "Strana $brojStrane"
        platno.drawText(tekstStrane, sirina - margina, liniaY + 14f, sitanDesno)
    }

    private fun crtajDan(dan: DanIzvoza) {
        val voznje = dan.voznje.sortedWith(compareBy<Voznja>({ it.vremeUnosa }, { it.broj }))

        if (y + visinaDana + visinaZaglavljaTabele + 2 * visinaReda > donjaGranica) {
            novaStrana()
        }
        crtajZaglavljeDana(dan, voznje.size, false)

        var i = 0
        for (v in voznje) {
            if (y + visinaRedaZa(v) > donjaGranica) {
                novaStrana()
                crtajZaglavljeDana(dan, voznje.size, true)
            }
            crtajRed(v, i % 2 == 1)
            i++
        }

        if (y + 30f > donjaGranica) {
            novaStrana()
            crtajZaglavljeDana(dan, voznje.size, true)
        }
        crtajZbirDana(voznje)
        crtajPopisSmene(dan)
        y += 16f
    }

    private fun litriTekst(litara: Double): String =
        if (litara > 0) "  ·  " + PopisPravilo.litri(litara) + " l" else ""

    /** Podaci iz popisa smene: ko je radio, kilometraža sa kilometar-sata, gorivo i obračun. */
    private fun crtajPopisSmene(dan: DanIzvoza) {
        val potrosnjaDana = GorivoObracun.tekst(
            dan.voznje.maxOfOrNull { it.vremeUnosa } ?: System.currentTimeMillis()
        )
        val popis = popisi[dan.oznaka]
        if (popis == null) {
            if (y + 18f > donjaGranica) novaStrana()
            platno.drawText("Popis za ovu smenu nije sačuvan.", margina + kolPocetak, y + 10f, sitan)
            y += 18f
            if (y + 18f > donjaGranica) novaStrana()
            platno.drawText("Potrošnja plina: $potrosnjaDana", margina + kolPocetak, y + 10f, sitan)
            y += 18f
            return
        }
        val obracun = PopisPravilo.izracunaj(
            dan.voznje.sumOf { Dug.iznos(it) }, popis,
            PopisPravilo.posebanPazar(dan.voznje, popis)
        )
        val redovi = listOf(
            Pair("Vozač", popis.vozac.ifEmpty { "—" }),
            Pair("Dispičarka", popis.dispicarka.ifEmpty { "—" }),
            Pair("Početna kilometraža", popis.pocetnaKm?.toString() ?: "—"),
            Pair("Završna kilometraža", popis.zavrsnaKm?.toString() ?: "—"),
            Pair("Pređeno (kilometar-sat)", obracun.predjeno?.let { "$it km" } ?: "—"),
            Pair("Plin", IzvozPdf.iznos(popis.plin) + litriTekst(popis.plinLitara)),
            Pair("Benzin", IzvozPdf.iznos(popis.benzin) + litriTekst(popis.benzinLitara)),
            Pair("Potrošnja plina", potrosnjaDana),
            Pair("Ostali troškovi", IzvozPdf.iznos(popis.ostaliTroskovi)),
            Pair("Dnevnica (${obracun.oznaka})", IzvozPdf.iznos(obracun.dnevnica)),
            Pair("OSTALO", IzvozPdf.iznos(obracun.ostalo))
        )
        val visinaStavke = 16f
        // Ceo blok ostaje na istoj strani.
        if (y + 6f + visinaStavke * (redovi.size + 1) > donjaGranica) novaStrana()

        val desno = margina + sirinaSadrzaja
        y += 6f
        platno.drawRect(margina, y, desno, y + visinaStavke, bojaBlaga)
        platno.drawText(
            "POPIS  ·  " + IzvozPdf.naslovSmene(dan),
            margina + kolBr,
            y + 12f,
            podebljan
        )
        y += visinaStavke
        for ((oznaka, vrednost) in redovi) {
            val jako = oznaka == "OSTALO"
            platno.drawText(oznaka, margina + kolPocetak, y + 12f, if (jako) podebljan else obican)
            platno.drawText(
                skrati(vrednost, obicanDesno, sirinaSadrzaja * 0.55f),
                desno - 8f,
                y + 12f,
                if (jako) podebljanDesno else obicanDesno
            )
            platno.drawRect(margina, y + visinaStavke - 0.5f, desno, y + visinaStavke, bojaLinija)
            y += visinaStavke
        }
    }

    private fun crtajZaglavljeDana(dan: DanIzvoza, broj: Int, nastavak: Boolean) {
        val desno = margina + sirinaSadrzaja
        val naslov = IzvozPdf.naslovSmene(dan) + if (nastavak) "  (nastavak)" else ""
        platno.drawRect(margina, y, desno, y + visinaDana, bojaBlaga)
        platno.drawRect(margina, y, margina + 5f, y + visinaDana, bojaZlatna)
        platno.drawText(naslov, margina + 16f, y + 19f, danNaslov)
        platno.drawText("Vožnji: $broj", desno - 10f, y + 19f, obicanDesno)
        y += visinaDana

        platno.drawRect(margina, y, desno, y + visinaZaglavljaTabele, bojaTamna)
        platno.drawText("Br.", margina + kolBr, y + 15f, zaglavljeTabele)
        platno.drawText("Početak", margina + kolPocetak, y + 15f, zaglavljeTabele)
        platno.drawText("Kraj", margina + kolKraj, y + 15f, zaglavljeTabele)
        platno.drawText("Km", margina + kolKm, y + 15f, zaglavljeTabele)
        platno.drawText("Od / Do", margina + kolAdresa, y + 15f, zaglavljeTabele)
        platno.drawText("Cena", desno - 8f, y + 15f, zaglavljeTabeleDesno)
        y += visinaZaglavljaTabele
    }

    /** Vožnja sa startnom ili završnom GPS adresom ima još jedan, sitan red ispod adrese. */
    private fun visinaRedaZa(v: Voznja): Float {
        val osnovna = if (PrikazAdresa.red(v) != null) visinaReda + 14f else visinaReda
        return if (put[v.vremeUnosa] != null && km[v.vremeUnosa] != null) osnovna + 11f else osnovna
    }

    private fun crtajRed(v: Voznja, zebra: Boolean) {
        val desno = margina + sirinaSadrzaja
        val visinaRed = visinaRedaZa(v)
        if (zebra) platno.drawRect(margina, y, desno, y + visinaRed, bojaSiva)
        platno.drawRect(margina, y + visinaRed - 0.5f, desno, y + visinaRed, bojaLinija)

        val baza = y + 14f
        platno.drawText(v.broj.toString() + ".", margina + kolBr, baza, obican)
        platno.drawText(vreme(v.vremeUnosa), margina + kolPocetak, baza, obican)
        val kraj = v.vremeZavrsetka
        platno.drawText(if (kraj != null) vreme(kraj) else "—", margina + kolKraj, baza, obican)
        val izmereno = km[v.vremeUnosa]
        platno.drawText(
            if (izmereno != null) kmTekst(izmereno.toDouble()) else "—",
            margina + kolKm,
            baza,
            obican
        )
        val dug = Dug.jeDug(v)
        val najvise = sirinaSadrzaja - kolAdresa - sirinaCene - (if (dug) 70f else 0f)
        // Iza adrese stoji ko je započeo vožnju: vozač ili dispečar.
        val oznaka = when (poreklo[v.vremeUnosa]) {
            "V" -> "· vozač"
            "D" -> "· baza"
            else -> null
        }
        val sirinaOznake = if (oznaka != null) oznakaPoreklo.measureText(oznaka) + 6f else 0f
        val adresaPaint = if (dug) crvenaLevo else obican
        val gpsRed = PrikazAdresa.red(v)
        val polazak = if (gpsRed != null) "Od: ${v.adresa}" else v.adresa
        val adresaTekst = skrati(polazak, adresaPaint, najvise - sirinaOznake)
        platno.drawText(adresaTekst, margina + kolAdresa, baza, adresaPaint)
        if (oznaka != null) {
            platno.drawText(
                oznaka,
                margina + kolAdresa + adresaPaint.measureText(adresaTekst) + 6f,
                baza,
                oznakaPoreklo
            )
        }
        if (gpsRed != null) {
            platno.drawText(skrati(gpsRed, obican, najvise), margina + kolAdresa, baza + 14f, obican)
        }
        val doPutnika = put[v.vremeUnosa]
        if (doPutnika != null && izmereno != null) {
            val saPutnikom = (izmereno - doPutnika).coerceAtLeast(0f)
            platno.drawText(
                "Do putnika: ${kmTekst(doPutnika.toDouble())} km  ·  sa putnikom: " +
                    "${kmTekst(saPutnikom.toDouble())} km",
                margina + kolAdresa,
                baza + if (gpsRed != null) 26f else 12f,
                sitan
            )
        }
        val cena = v.cena
        val iznosTekst = if (cena != null) IzvozPdf.iznos(cena) else "—"
        platno.drawText(iznosTekst, desno - 8f, baza, if (dug) crvenaDesno else obicanDesno)
        if (dug) {
            platno.drawText(
                "NEPLAĆENO",
                desno - 8f - crvenaDesno.measureText(iznosTekst) - 6f,
                baza,
                crvenaDesno
            )
        }
        y += visinaRed
    }

    private fun crtajZbirDana(voznje: List<Voznja>) {
        val desno = margina + sirinaSadrzaja
        val zbir = voznje.sumOf { Dug.iznos(it) }
        val bezCene = voznje.count { it.cena == null }
        platno.drawRect(margina, y, desno, y + 2f, bojaZlatna)
        val oznaka = if (bezCene > 0) "ZBIR DANA  (bez cene: $bezCene)" else "ZBIR DANA"
        platno.drawText(oznaka, margina + kolPocetak, y + 19f, podebljan)
        platno.drawText(IzvozPdf.iznos(zbir), desno - 8f, y + 19f, podebljanDesno)
        metriZbir(voznje)?.let {
            platno.drawText("Km: " + kmTekst(it), desno - 110f, y + 19f, podebljanDesno)
        }
        y += 26f
        val neplaceno = voznje.sumOf { Dug.dug(it) }
        if (neplaceno > 0) {
            platno.drawText(
                "NEPLAĆENO (nije u zbiru): " + IzvozPdf.iznos(neplaceno),
                margina + kolPocetak,
                y + 10f,
                crvenaLevo
            )
            y += 18f
        }
    }

    private fun crtajUkupno(dani: List<DanIzvoza>) {
        val sve = dani.flatMap { it.voznje }
        val ukupno = sve.sumOf { Dug.iznos(it) }
        val bezCene = sve.count { it.cena == null }

        if (dani.size > 1) crtajPregledPoDanima(dani)

        val neplaceno = sve.sumOf { Dug.dug(it) }
        val popisiPerioda = dani.mapNotNull { popisi[it.oznaka] }
        val plin = popisiPerioda.sumOf { it.plin }
        val benzin = popisiPerioda.sumOf { it.benzin }
        val predjeno = popisiPerioda.sumOf {
            PopisPravilo.izracunaj(0, it).predjeno ?: 0
        }
        val imaPopis = popisiPerioda.isNotEmpty()
        val plinL = popisiPerioda.sumOf { it.plinLitara }
        val benzinL = popisiPerioda.sumOf { it.benzinLitara }
        // Poslednji obračun goriva do kraja izabranog perioda.
        val potrosnja = GorivoObracun.tekst(sve.maxOfOrNull { it.vremeUnosa } ?: System.currentTimeMillis())
        val imaPotrosnju = potrosnja != "—"
        val dodatnih = (if (bezCene > 0) 1 else 0) + (if (neplaceno > 0) 1 else 0) +
            (if (imaPopis) 1 else 0) + (if (imaPotrosnju) 1 else 0)
        val visinaKutije = 56f + 14f * dodatnih
        if (y + visinaKutije > donjaGranica) novaStrana()

        val desno = margina + sirinaSadrzaja
        platno.drawRoundRect(margina, y, desno, y + visinaKutije, 8f, 8f, bojaTamna)
        platno.drawText("UKUPNO", margina + 16f, y + 24f, ukupnoLabela)
        platno.drawText("Vožnji: ${sve.size}", margina + 16f, y + 44f, ukupnoBelo)
        metriZbir(sve)?.let {
            platno.drawText("Kilometri: " + kmTekst(it) + " km", margina + 170f, y + 44f, ukupnoBelo)
        }
        platno.drawText(IzvozPdf.iznos(ukupno), desno - 16f, y + 38f, ukupnoIznos)
        var linija = 0
        if (imaPopis) {
            platno.drawText(
                "Iz popisa: plin ${IzvozPdf.iznos(plin)}${litriTekst(plinL)}" +
                    " · benzin ${IzvozPdf.iznos(benzin)}${litriTekst(benzinL)}" +
                    " · pređeno $predjeno km",
                margina + 16f,
                y + 62f,
                sitnoBelo
            )
            linija++
        }
        if (imaPotrosnju) {
            platno.drawText(
                "Potrošnja plina: $potrosnja",
                margina + 16f,
                y + 62f + 14f * linija,
                sitnoBelo
            )
            linija++
        }
        if (bezCene > 0) {
            platno.drawText(
                "Vožnje bez cene (nisu u zbiru): $bezCene",
                margina + 16f,
                y + 62f + 14f * linija,
                sitnoBelo
            )
            linija++
        }
        if (neplaceno > 0) {
            platno.drawText(
                "NEPLAĆENO (nije u zbiru): " + IzvozPdf.iznos(neplaceno),
                margina + 16f,
                y + 62f + 14f * linija,
                crvenaSvetla
            )
        }
        y += visinaKutije
    }

    private fun crtajPregledPoDanima(dani: List<DanIzvoza>) {
        val desno = margina + sirinaSadrzaja

        fun zaglavljePregleda() {
            platno.drawRect(margina, y, desno, y + visinaZaglavljaTabele, bojaTamna)
            platno.drawText("PREGLED PO SMENAMA", margina + kolBr, y + 15f, zaglavljeTabele)
            platno.drawText("Vožnji", desno - 150f, y + 15f, zaglavljeTabeleDesno)
            platno.drawText("Km", desno - 95f, y + 15f, zaglavljeTabeleDesno)
            platno.drawText("Ukupno", desno - 8f, y + 15f, zaglavljeTabeleDesno)
            y += visinaZaglavljaTabele
        }

        if (y + visinaZaglavljaTabele + 2 * visinaReda > donjaGranica) novaStrana()
        zaglavljePregleda()

        var i = 0
        for (dan in dani) {
            if (y + visinaReda > donjaGranica) {
                novaStrana()
                zaglavljePregleda()
            }
            if (i % 2 == 1) platno.drawRect(margina, y, desno, y + visinaReda, bojaSiva)
            platno.drawRect(margina, y + visinaReda - 0.5f, desno, y + visinaReda, bojaLinija)
            platno.drawText(IzvozPdf.naslovSmene(dan), margina + kolBr, y + 14f, obican)
            platno.drawText(dan.voznje.size.toString(), desno - 150f, y + 14f, obicanDesno)
            platno.drawText(
                metriZbir(dan.voznje)?.let { kmTekst(it) } ?: "—",
                desno - 95f,
                y + 14f,
                obicanDesno
            )
            platno.drawText(
                IzvozPdf.iznos(dan.voznje.sumOf { Dug.iznos(it) }),
                desno - 8f,
                y + 14f,
                obicanDesno
            )
            y += visinaReda
            i++
        }
        y += 14f
    }
}
