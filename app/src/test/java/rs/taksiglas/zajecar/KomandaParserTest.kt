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

    private fun nepoznata(tekst: String) {
        val komanda = KomandaParser.razumi(tekst)
        assertTrue("Očekivana je Nepoznata, a dobijeno: $komanda", komanda is Komanda.Nepoznata)
    }

    @Test
    fun novaAdresa_brojRecima() {
        assertEquals("Kralja Petra 15", adresa("Nova adresa Kralja Petra petnaest"))
    }

    @Test
    fun novaAdresa_kucniBrojSaKosomCrtom() {
        assertEquals("Kralja Petra 56/3", adresa("nova adresa kralja petra 56/3"))
        assertEquals("Kralja Petra 25/2", adresa("kralja petra 25/2"))
    }

    @Test
    fun novaAdresa_izgovoreniKroz() {
        assertEquals("Kralja Petra 56/3", adresa("kralja petra pedeset šest kroz tri"))
        assertEquals("Kralja Petra 25/2", adresa("nova adresa kralja petra 25 kroz 2"))
        assertEquals("Kralja Petra 12/4", adresa("kralja petra dvanaest kosa crta četiri"))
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
    fun novaAdresa_saReciUlica() {
        assertEquals("Durmitorska 62", adresa("nova adresa ulica durmitorska 62"))
    }

    // ---- sama adresa, bez reči "nova adresa" ----

    @Test
    fun samaAdresa_brojRecima() {
        assertEquals("Kralja Petra 15", adresa("Kralja Petra petnaest"))
    }

    @Test
    fun samaAdresa_saReciUlica() {
        assertEquals("Durmitorska 62", adresa("ulica Durmitorska 62"))
    }

    @Test
    fun samaAdresa_slovoPosleBroja() {
        assertEquals("Nikole Pašića 24A", adresa("Nikole Pašića dvadeset četiri a"))
    }

    @Test
    fun samaAdresa_bb() {
        assertEquals("Bulevar Oslobođenja BB", adresa("bulevar oslobođenja bb"))
    }

    // ---- ovo ne sme da postane adresa ----

    @Test
    fun nepoznata_cena() {
        nepoznata("cena 450 dinara")
    }

    @Test
    fun nepoznata_cenaBezDinara() {
        nepoznata("cena 450")
    }

    @Test
    fun nepoznata_promeniCenu() {
        nepoznata("promeni cenu na petsto")
    }

    @Test
    fun nepoznata_samoIznos() {
        nepoznata("petsto dinara")
    }

    @Test
    fun nepoznata_samoBrojRecima() {
        nepoznata("četiristo pedeset")
    }

    @Test
    fun nepoznata_voznjaIBroj() {
        nepoznata("vožnja tri četiristo pedeset")
    }

    @Test
    fun nepoznata_obicanRazgovor() {
        nepoznata("dobar dan svima")
    }

    @Test
    fun nepoznata_ulicaBezBroja() {
        nepoznata("kralja petra")
    }

    @Test
    fun nepoznata_obrisi() {
        nepoznata("obriši poslednju vožnju")
    }

    @Test
    fun nepoznata_samoNovaAdresa() {
        nepoznata("nova adresa")
    }

    @Test
    fun nepoznata_jednaRec() {
        nepoznata("nova")
    }

    @Test
    fun nepoznata_samoBroj() {
        nepoznata("nova adresa petnaest")
    }

    @Test
    fun nepoznata_samoUlicaIBroj() {
        nepoznata("ulica 5")
    }

    @Test
    fun nepoznata_praznoOdgovor() {
        nepoznata("")
    }
}
