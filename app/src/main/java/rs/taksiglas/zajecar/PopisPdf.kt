package rs.taksiglas.zajecar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Štampa obrasca popisa smene (otvara Androidov prozor za štampu ili Sačuvaj kao PDF). */
object PopisPdf {

    /**
     * Mora da se pozove iz aktivnosti.
     * imeDokumenta: npr. "Popis_2026-12-11" (bez razmaka).
     */
    fun stampaj(
        context: Context,
        imeDokumenta: String,
        datum: LocalDate,
        podaci: PopisPodaci,
        obracun: PopisObracun,
        smena: Int? = null,
        kmVoznje: Double = 0.0
    ) {
        GorivoObracun.ucitaj(context)
        val upravljac = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val atributi = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        upravljac.print(
            imeDokumenta,
            PopisAdapter(imeDokumenta, datum, podaci, obracun, smena, kmVoznje),
            atributi
        )
    }

    /**
     * Pravi PDF popisa (A4), čuva ga u Preuzimanja/Kopije i otvara prozor za slanje
     * (Viber, mejl...). Baca izuzetak ako upis ne uspe.
     */
    fun posalji(
        context: Context,
        imeDokumenta: String,
        datum: LocalDate,
        podaci: PopisPodaci,
        obracun: PopisObracun,
        smena: Int? = null,
        kmVoznje: Double = 0.0
    ) {
        GorivoObracun.ucitaj(context)
        val vrednosti = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "$imeDokumenta.pdf")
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
            PopisCrtez(doc, 595, 842, datum, podaci, obracun, smena, kmVoznje).nacrtaj()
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
            putExtra(Intent.EXTRA_SUBJECT, imeDokumenta)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(saljem, "Pošalji popis"))
    }
}

private class PopisAdapter(
    private val imeDokumenta: String,
    private val datum: LocalDate,
    private val podaci: PopisPodaci,
    private val obracun: PopisObracun,
    private val smena: Int?,
    private val kmVoznje: Double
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
            PopisCrtez(doc, sirina, visina, datum, podaci, obracun, smena, kmVoznje).nacrtaj()
            dokument = doc

            val info = PrintDocumentInfo.Builder(imeDokumenta + ".pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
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

/** Crta obrazac popisa na jednu stranu. */
private class PopisCrtez(
    private val dokument: PdfDocument,
    private val sirina: Int,
    private val visina: Int,
    private val datum: LocalDate,
    private val podaci: PopisPodaci,
    private val obracun: PopisObracun,
    private val smena: Int?,
    private val kmVoznje: Double
) {
    private val zlatna = Color.rgb(255, 196, 0)
    private val tamna = Color.rgb(26, 26, 26)
    private val sivaTekst = Color.rgb(120, 120, 120)
    private val linija = Color.rgb(200, 200, 200)
    private val blaga = Color.rgb(255, 243, 205)

    private val bojaZlatna = ispuna(zlatna)
    private val bojaBlaga = ispuna(blaga)
    private val bojaLinija = ispuna(linija)
    private val okvir: Paint = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.color = tamna
        it.style = Paint.Style.STROKE
        it.strokeWidth = 1.5f
    }

    private val naslovVeliki = pisac(24f, tamna, true)
    private val podnaslov = pisac(13f, tamna, false)
    private val oznakaPisac = pisac(9f, sivaTekst, false)
    private val vrednostObicna = pisac(15f, tamna, true)
    private val vrednostJaka = pisac(20f, tamna, true)
    private val sitan = pisac(9f, sivaTekst, false)
    private val crvenoJako = pisac(12f, Color.rgb(200, 30, 30), true)

    private fun ispuna(boja: Int): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        p.style = Paint.Style.FILL
        return p
    }

    private fun pisac(velicina: Float, boja: Int, podebljano: Boolean): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = boja
        p.textSize = velicina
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

    fun nacrtaj() {
        val info = PdfDocument.PageInfo.Builder(sirina, visina, 1).create()
        val strana = dokument.startPage(info)
        crtaj(strana.canvas)
        dokument.finishPage(strana)
    }

    private fun crtaj(platno: Canvas) {
        val sirinaKartice = minOf(sirina - 72f, 380f)
        val levo = (sirina - sirinaKartice) / 2f
        val desno = levo + sirinaKartice
        val gore = 48f
        val visinaNaslova = 64f
        val dostupno = visina - gore - visinaNaslova - 60f
        val visinaReda = minOf(40f, dostupno / 14.15f)
        val visinaOstalo = visinaReda * 1.15f

        var y = gore
        platno.drawRect(levo, y, desno, y + visinaNaslova, bojaZlatna)
        platno.drawText("TAKSI", levo + 16f, y + 30f, naslovVeliki)
        platno.drawText(if (smena != null) "Popis smene $smena" else "Popis smene", levo + 16f, y + 50f, podnaslov)
        y += visinaNaslova

        red(platno, levo, desno, y, visinaReda, "Datum", IzvozPdf.datumTekst(datum) + (if (smena != null) "  ·  Smena $smena" else ""), false)
        y += visinaReda

        podeljenRed(
            platno, levo, desno, y, visinaReda,
            "Vozač", podaci.vozac,
            "Dispičarka", podaci.dispicarka
        )
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Početna kilometraža", podaci.pocetnaKm?.toString() ?: "", false
        )
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Završna kilometraža", podaci.zavrsnaKm?.toString() ?: "", false
        )
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Pređeno kilometara",
            (obracun.predjeno?.toString() ?: "") +
                (if (kmVoznje > 0.0) "   (po vožnjama: " + Merac.kilometri(kmVoznje) + ")" else ""),
            false
        )
        y += visinaReda

        red(platno, levo, desno, y, visinaReda, "Plin",
            IzvozPdf.iznos(podaci.plin) + (if (podaci.plinLitara > 0)
                "  ·  " + PopisPravilo.litri(podaci.plinLitara) + " l" else ""),
            false)
        y += visinaReda

        red(platno, levo, desno, y, visinaReda, "Benzin",
            IzvozPdf.iznos(podaci.benzin) + (if (podaci.benzinLitara > 0)
                "  ·  " + PopisPravilo.litri(podaci.benzinLitara) + " l" else ""),
            false)
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Potrošnja plina",
            GorivoObracun.tekst(System.currentTimeMillis()),
            false
        )
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Ostali troškovi (ulje, pranje...)", IzvozPdf.iznos(podaci.ostaliTroskovi), false
        )
        y += visinaReda

        red(platno, levo, desno, y, visinaReda, "Pazar", IzvozPdf.iznos(obracun.pazar), false)
        y += visinaReda

        red(
            platno, levo, desno, y, visinaReda,
            "Dnevnica (${obracun.oznaka})", IzvozPdf.iznos(obracun.dnevnica), false
        )
        y += visinaReda

        red(
            platno, levo, desno, y, visinaOstalo,
            "Ostalo", IzvozPdf.iznos(obracun.ostalo), true
        )
        y += visinaOstalo

        red(platno, levo, desno, y, visinaReda, "D.P.K.", "", false)
        y += visinaReda

        red(platno, levo, desno, y, visinaReda, "Platio dispičarku", "", false)
        y += visinaReda

        platno.drawRect(levo, gore, desno, y, okvir)

        val sada = System.currentTimeMillis()
        val t = Instant.ofEpochMilli(sada).atZone(ZoneId.systemDefault())
        val izradjeno = IzvozPdf.datumTekst(t.toLocalDate()) + " " +
            t.hour.toString().padStart(2, '0') + ":" + t.minute.toString().padStart(2, '0')
        platno.drawText("Izrađeno: $izradjeno", levo, y + 20f, sitan)
        if (obracun.neplaceno > 0) {
            platno.drawText(
                "NEPLAĆENO (nije u pazaru): " + IzvozPdf.iznos(obracun.neplaceno),
                levo,
                y + 38f,
                crvenoJako
            )
        }
    }

    private fun red(
        platno: Canvas,
        levo: Float,
        desno: Float,
        y: Float,
        visinaReda: Float,
        oznaka: String,
        vrednost: String,
        jaka: Boolean
    ) {
        if (jaka) platno.drawRect(levo, y, desno, y + visinaReda, bojaBlaga)
        platno.drawText(oznaka, levo + 12f, y + 13f, oznakaPisac)
        val pisac = if (jaka) vrednostJaka else vrednostObicna
        platno.drawText(
            skrati(vrednost, pisac, desno - levo - 24f),
            levo + 12f,
            y + visinaReda - 9f,
            pisac
        )
        platno.drawRect(levo, y + visinaReda - 0.5f, desno, y + visinaReda + 0.5f, bojaLinija)
    }

    private fun podeljenRed(
        platno: Canvas,
        levo: Float,
        desno: Float,
        y: Float,
        visinaReda: Float,
        oznaka1: String,
        vrednost1: String,
        oznaka2: String,
        vrednost2: String
    ) {
        val sredina = (levo + desno) / 2f
        platno.drawText(oznaka1, levo + 12f, y + 13f, oznakaPisac)
        platno.drawText(
            skrati(vrednost1, vrednostObicna, sredina - levo - 24f),
            levo + 12f,
            y + visinaReda - 9f,
            vrednostObicna
        )
        platno.drawText(oznaka2, sredina + 12f, y + 13f, oznakaPisac)
        platno.drawText(
            skrati(vrednost2, vrednostObicna, desno - sredina - 24f),
            sredina + 12f,
            y + visinaReda - 9f,
            vrednostObicna
        )
        platno.drawRect(sredina - 0.5f, y, sredina + 0.5f, y + visinaReda, bojaLinija)
        platno.drawRect(levo, y + visinaReda - 0.5f, desno, y + visinaReda + 0.5f, bojaLinija)
    }
}
