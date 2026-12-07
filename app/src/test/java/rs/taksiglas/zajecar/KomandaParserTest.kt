package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KomandaParserTest {

    private fun adresa(tekst: String): String {
        val komanda = KomandaParser.razumi(tekst)
        assertTrue("Očekivana je NovaAdresa, a dobijeno: $komanda", komanda is Komanda.NovaAdresa)
        return (komanda as Komanda.NovaAdresa).adresa
    }

    @Test
    fun novaAdresa_brojRecima() {
        assertEquals("Kralja Petra 15", adresa("Nova adresa Kralja Petra petnaest"))
    }

    @Test
    fun novaAdresa_brojCifrom() {
        assertEquals("Kralja Petra 15", adresa("nova adresa kralja petra 15"))
    }

    @Test
    fun novaAdresa_dvocifreniBrojRecima() {
        assertEquals("Kralja Petra 25", adresa("nova adresa kralja petra dvadeset pet"))
    }

    @Test
    fun novaAdresa_slovoPosleBroja() {
        assertEquals(
            "Nikole Pašića 24A",
            adresa("nova adresa nikole pašića dvadeset četiri a")
        )
    }

    @Test
    fun novaAdresa_slovoPosleBrojaCifrom() {
        assertEquals("Kralja Petra 15A", adresa("nova adresa kralja petra 15 a"))
    }

    @Test
    fun novaAdresa_slovoSpojenoSaBrojem() {
        assertEquals("Kralja Petra 15A", adresa("nova adresa kralja petra 15a"))
    }

    @Test
    fun novaAdresa_bezBroja_bb() {
        assertEquals("Bulevar Oslobođenja BB", adresa("nova adresa bulevar oslobođenja bb"))
    }

    @Test
    fun novaAdresa_sezdeset() {
        assertEquals(
            "Bulevar Oslobođenja 60",
            adresa("nova adresa bulevar oslobođenja šezdeset")
        )
    }

    @Test
    fun novaAdresa_recBrojIspredBroja() {
        assertEquals("Kralja Petra 15", adresa("Nova adresa, Kralja Petra broj 15!"))
    }

    @Test
    fun novaAdresa_cirilica() {
        assertEquals("Kralja Petra 15", adresa("Нова адреса Краља Петра 15"))
    }

    @Test
    fun novaAdresa_velikaSlova() {
        assertEquals("Kralja Petra 15", adresa("NOVA ADRESA KRALJA PETRA 15"))
    }

    @Test
    fun novaAdresa_oblikNovuAdresu() {
        assertEquals("Kralja Petra 15", adresa("nova adresu kralja petra 15"))
    }

    @Test
    fun nepoznata_cena() {
        assertTrue(KomandaParser.razumi("cena 450 dinara") is Komanda.Nepoznata)
    }

    @Test
    fun nepoznata_samoNovaAdresa() {
        assertTrue(KomandaParser.razumi("nova adresa") is Komanda.Nepoznata)
    }

    @Test
    fun nepoznata_jednaRec() {
        assertTrue(KomandaParser.razumi("nova") is Komanda.Nepoznata)
    }

    @Test
    fun nepoznata_samoBroj() {
        assertTrue(KomandaParser.razumi("nova adresa petnaest") is Komanda.Nepoznata)
    }

    @Test
    fun nepoznata_praznoOdgovor() {
        assertTrue(KomandaParser.razumi("") is Komanda.Nepoznata)
    }
}
