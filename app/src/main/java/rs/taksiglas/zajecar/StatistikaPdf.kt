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
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId

/** PDF sa statistikom po adresama za izabrani period (otvara prozor za štampu / Sačuvaj kao PDF). */
object StatistikaPdf {

    /**
     * Mora da se pozove iz aktivnosti.
     * imeDokumenta: npr. "Statistika_adresa_2026-12-11" (bez razmaka).
     */
    fun stampaj(
        context: Context,
        imeDokumenta: String,
        period: String,
        poNovcu: Boolean,
        zbir: ZbirAdresa
    ) {
        val upravljac = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val atributi = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        upravljac.print(
            imeDokumenta,
            StatistikaAdapter(imeDokumenta, period, poNovcu, zbir),
            atributi
        )
    }
}

private class StatistikaAdapter(
    private val imeDokumenta: String,
    private val period: String,
    private val poNovcu: Boolean,
    private val zbir: ZbirAdresa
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

            val doc = PdfDocument()
            val brojStrana = StatistikaCrtez(doc, sirina, visina, period, poNovcu, zbir).nacrtaj()
            dokument = doc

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

/** Crta statistiku adresa na jednu ili više A4 strana. */
private class StatistikaCrtez(
    private val dokument: PdfDocument,
    private val sirina: Int,
    private val visina: Int,
    private val period: String,
    private val poNovcu: Boolean,
    private val zbir: ZbirAdresa
) {
    private val zona: ZoneId = ZoneId.systemDefault()

    private val margina = 36f
    private val sirinaSadrzaja = sirina - 2f * margina
    private val donjaGranica = visina - margina - 20f
    private val visinaReda = 22f
    private val visinaZaglavljaTabele = 22f

    // Prva strana: velika traka, zbir, pa tabela. Ostale strane: mala traka, pa tabela.
    private val tabelaVrhPrva = 166f
    private val tabelaVrhOstale = 48f

    private val kolBroj = 8f
    private val kolAdresa = 40f
    private val sirinaBrojaVoznji = 60f
    private val sirinaIznosa = 100f

    private val zlatna = Color.rgb(255, 196, 0)
    private val tamna = Color.rgb(26, 26, 26)
    private val tekstBoja = Color.rgb(33, 33, 33)
    private val sivaTekst = Color.rgb(120, 120, 120)
    private val siva = Color.rgb(247, 247, 247)
    private val linija = Color.rgb(224, 224, 224)
    private val bela = Color.rgb(255, 255, 255)

    private val bojaZlatna = ispuna(zlatna)
    private val bojaTamna = ispuna(tamna)
    private val bojaSiva = ispuna(siva)
    private val bojaLinija = ispuna(linija)

    private val naslovVeliki = pisac(30f, tamna, true)
    private val podnaslov = pisac(15f, tamna, false)
    private val periodDesno = pisac(14f, tamna, true, Paint.Align.RIGHT)
    private val maliNaslov = pisac(11f, tamna, true)
    private val maliPeriodDesno = pisac(11f, tamna, true, Paint.Align.RIGHT)
    private val zbirTekst = pisac(14f, tamna, true)
    private val zaglavljeTabele = pisac(10f, bela, true)
    private val zaglavljeTabeleDesno = pisac(10f, bela, true, Paint.Align.RIGHT)
    private val obican = pisac(11f, tekstBoja, false)
    private val obicanDesno = pisac(11f, tekstBoja, false, Paint.Align.RIGHT)
    private val sitan = pisac(9f, sivaTekst, false)
    private val sitanDesno = pisac(9f, sivaTekst, false, Paint.Align.RIGHT)
    private val sitanSiv = pisac(11f, sivaTekst, false)

    private val izradjeno: String

    private lateinit var platno: Canvas
    private var brojStrane = 0
    private var ukupnoStrana = 0

    init {
        val sada = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zona)
        izradjeno = IzvozPdf.datumTekst(sada.toLocalDate()) + " " +
            sada.hour.toString().padStart(2, '0') + ":" +
            sada.minute.toString().padStart(2, '0')
    }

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

    private fun skrati(tekst: String, paint: Paint, najvise: Float): String {
        if (paint.measureText(tekst) <= najvise) return tekst
        val tackice = "…"
        val dozvoljeno = najvise - paint.measureText(tackice)
        if (dozvoljeno <= 0f) return ""
        val n = paint.breakText(tekst, true, dozvoljeno, null)
        return tekst.substring(0, n).trimEnd() + tackice
    }

    private fun kapacitet(vrhTabele: Float): Int {
        val mesto = donjaGranica - (vrhTabele + visinaZaglavljaTabele)
        val redova = (mesto / visinaReda).toInt()
        return if (redova < 1) 1 else redova
    }

    /** Crta sve strane i vraća njihov broj. */
    fun nacrtaj(): Int {
        val stavke = zbir.stavke
        val kapPrva = kapacitet(tabelaVrhPrva)
        val kapOstale = kapacitet(tabelaVrhOstale)

        ukupnoStrana = 1
        if (stavke.size > kapPrva) {
            val ostalo = stavke.size - kapPrva
            ukupnoStrana += (ostalo + kapOstale - 1) / kapOstale
        }

        var sledeci = 0
        for (strana in 1..ukupnoStrana) {
            brojStrane = strana
            val info = PdfDocument.PageInfo.Builder(sirina, visina, strana).create()
            val stranica = dokument.startPage(info)
            platno = stranica.canvas

            val vrhTabele: Float
            if (strana == 1) {
                crtajVelikoZaglavlje()
                vrhTabele = tabelaVrhPrva
            } else {
                crtajMaloZaglavlje()
                vrhTabele = tabelaVrhOstale
            }

            if (stavke.isEmpty()) {
                platno.drawText(
                    "Nema vožnji u izabranom periodu.",
                    margina,
                    vrhTabele + 16f,
                    obican
                )
            } else {
                crtajZaglavljeTabele(vrhTabele)
                val kapacitetStrane = if (strana == 1) kapPrva else kapOstale
                val kraj = minOf(stavke.size, sledeci + kapacitetStrane)
                var y = vrhTabele + visinaZaglavljaTabele
                var i = sledeci
                while (i < kraj) {
                    crtajRed(y, i, stavke[i], i % 2 == 1)
                    y += visinaReda
                    i++
                }
                sledeci = kraj
            }

            crtajPodnozje()
            dokument.finishPage(stranica)
        }
        return ukupnoStrana
    }

    private fun crtajVelikoZaglavlje() {
        val visinaTrake = 92f
        val punaSirina = sirina.toFloat()
        platno.drawRect(0f, 0f, punaSirina, visinaTrake, bojaZlatna)
        platno.drawRect(0f, visinaTrake, punaSirina, visinaTrake + 4f, bojaTamna)
        platno.drawText("TAKSI SWEET", margina, 48f, naslovVeliki)
        platno.drawText("Statistika adresa", margina, 72f, podnaslov)
        platno.drawText(
            skrati(period, periodDesno, sirinaSadrzaja * 0.6f),
            sirina - margina,
            48f,
            periodDesno
        )

        platno.drawText(
            "Vožnji: ${zbir.brojVoznji}      Ukupno: ${IzvozPdf.iznos(zbir.ukupno)}",
            margina,
            visinaTrake + 40f,
            zbirTekst
        )
        val redosled = if (poNovcu) "ukupnom novcu" else "broju vožnji"
        platno.drawText(
            "Adresa: ${zbir.stavke.size}      Poređano po $redosled",
            margina,
            visinaTrake + 60f,
            sitanSiv
        )
    }

    private fun crtajMaloZaglavlje() {
        platno.drawRect(0f, 0f, sirina.toFloat(), 30f, bojaZlatna)
        platno.drawText("TAKSI SWEET  ·  Statistika adresa", margina, 20f, maliNaslov)
        platno.drawText(
            skrati(period, maliPeriodDesno, sirinaSadrzaja * 0.5f),
            sirina - margina,
            20f,
            maliPeriodDesno
        )
    }

    private fun crtajZaglavljeTabele(y: Float) {
        val desno = margina + sirinaSadrzaja
        platno.drawRect(margina, y, desno, y + visinaZaglavljaTabele, bojaTamna)
        platno.drawText("Br.", margina + kolBroj, y + 15f, zaglavljeTabele)
        platno.drawText("Adresa", margina + kolAdresa, y + 15f, zaglavljeTabele)
        platno.drawText("Vožnji", desno - sirinaIznosa - 8f, y + 15f, zaglavljeTabeleDesno)
        platno.drawText("Ukupno", desno - 8f, y + 15f, zaglavljeTabeleDesno)
    }

    private fun crtajRed(y: Float, indeks: Int, stavka: StavkaAdrese, zebra: Boolean) {
        val desno = margina + sirinaSadrzaja
        if (zebra) platno.drawRect(margina, y, desno, y + visinaReda, bojaSiva)
        platno.drawRect(margina, y + visinaReda - 0.5f, desno, y + visinaReda, bojaLinija)

        val baza = y + 15f
        platno.drawText((indeks + 1).toString() + ".", margina + kolBroj, baza, obican)
        val najvise = sirinaSadrzaja - kolAdresa - sirinaIznosa - sirinaBrojaVoznji - 8f
        platno.drawText(skrati(stavka.adresa, obican, najvise), margina + kolAdresa, baza, obican)
        platno.drawText(stavka.broj.toString(), desno - sirinaIznosa - 8f, baza, obicanDesno)
        platno.drawText(IzvozPdf.iznos(stavka.ukupno), desno - 8f, baza, obicanDesno)
    }

    private fun crtajPodnozje() {
        val liniaY = visina - margina
        platno.drawRect(margina, liniaY, sirina - margina, liniaY + 1f, bojaLinija)
        platno.drawText("Izrađeno: $izradjeno", margina, liniaY + 14f, sitan)
        platno.drawText(
            "Strana $brojStrane / $ukupnoStrana",
            sirina - margina,
            liniaY + 14f,
            sitanDesno
        )
    }
}
