package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelaZajecarTest {

    private fun adresa(tekst: String): String =
        (KomandaParser.kaoAdresu(tekst) as Komanda.NovaAdresa).adresa

    @Test
    fun tacnoImeSelaDobijaSeloIspred() {
        assertEquals("Selo Zvezdan", adresa("Zvezdan"))
        assertEquals("Selo Zvezdan 12", adresa("Zvezdan 12"))
        assertEquals("Selo Vrbica", adresa("vrbica"))
    }

    @Test
    fun selaSaViseReciPrepoznajeSe() {
        assertEquals("Selo Veliki Izvor 5", adresa("veliki izvor 5"))
        assertEquals("Selo Gornja Bela Reka", adresa("gornja bela reka"))
    }

    @Test
    fun ulicaKojaLiciNaSeloOstajeUlica() {
        assertEquals("Zvezdanska 3", adresa("Zvezdanska 3"))
        assertEquals("Vražogrnačka 7", adresa("Vražogrnačka 7"))
        assertEquals("Vrbička 2", adresa("Vrbička 2"))
    }

    @Test
    fun akoJeRecenoSeloNeDodajeSeDrugi() {
        assertEquals("Selo Zvezdan 12", adresa("selo Zvezdan 12"))
    }

    @Test
    fun akoJeRecenaUlicaOstajeUlica() {
        assertEquals("Zvezdan 4", adresa("ulica Zvezdan 4"))
    }

    @Test
    fun imeSelaSaDrugimRecimaNijeSelo() {
        assertEquals("Vrbica Nova 5", adresa("Vrbica Nova 5"))
    }

    @Test
    fun obicnaAdresaOstajeNepromenjena() {
        assertEquals("Durmitorska 62", adresa("Durmitorska 62"))
    }

    @Test
    fun cirilicaSeTakoPrepoznaje() {
        assertEquals("Selo Zvezdan 12", adresa("Звездан 12"))
    }

    // ---- spisak za ekran "Cene sela" ----

    @Test
    fun spisakImaSvaSelaGradaBezCene() {
        val stavke = SelaZajecar.stavke(emptyMap())
        assertEquals(41, stavke.size)
        val zvezdan = stavke.first { it.naziv == "Selo Zvezdan" }
        assertEquals("selo zvezdan", zvezdan.kljuc)
        assertEquals(null, zvezdan.cena)
    }

    @Test
    fun zapamcenaCenaSeVidiUzSelo() {
        val stavke = SelaZajecar.stavke(mapOf("selo zvezdan" to 800))
        assertEquals(41, stavke.size)
        assertEquals(800, stavke.first { it.naziv == "Selo Zvezdan" }.cena)
    }

    @Test
    fun seloVanSpiskaSaCenomOstajeUSpisku() {
        val stavke = SelaZajecar.stavke(mapOf("selo metovnica" to 1500))
        assertEquals(42, stavke.size)
        assertEquals(1500, stavke.first { it.naziv == "Selo Metovnica" }.cena)
    }

    @Test
    fun pretragaPoPrvimSlovima() {
        val stavke = SelaZajecar.stavke(emptyMap())
        assertEquals(listOf("Selo Zvezdan"), SelaZajecar.filtriraj(stavke, "zvez").map { it.naziv })
        assertEquals(listOf("Selo Zvezdan"), SelaZajecar.filtriraj(stavke, "selo zvez").map { it.naziv })
        assertEquals(
            listOf("Selo Veliki Izvor"),
            SelaZajecar.filtriraj(stavke, "veliki izvor").map { it.naziv }
        )
        assertEquals(
            setOf("Selo Veliki Izvor", "Selo Mali Izvor"),
            SelaZajecar.filtriraj(stavke, "izvor").map { it.naziv }.toSet()
        )
        assertEquals(listOf("Selo Zagrađe"), SelaZajecar.filtriraj(stavke, "zagr").map { it.naziv })
    }

    @Test
    fun praznaPretragaVracaSvaSela() {
        val stavke = SelaZajecar.stavke(emptyMap())
        assertEquals(41, SelaZajecar.filtriraj(stavke, "").size)
        assertEquals(41, SelaZajecar.filtriraj(stavke, "selo").size)
    }

    @Test
    fun pretragaBezPogotkaVracaPrazno() {
        val stavke = SelaZajecar.stavke(emptyMap())
        assertTrue(SelaZajecar.filtriraj(stavke, "xyz").isEmpty())
    }
}
