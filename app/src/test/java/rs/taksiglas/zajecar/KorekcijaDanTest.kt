package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KorekcijaDanTest {

    private fun k(tekst: String): Korekcija? = KorekcijaParser.razumi(tekst)

    @Test
    fun zavrsiDan() {
        assertEquals(Korekcija.ZavrsiDan, k("završi dan"))
    }

    @Test
    fun zatvoriDan() {
        assertEquals(Korekcija.ZavrsiDan, k("Zatvori dan"))
    }

    @Test
    fun zavrsiSmenu() {
        assertEquals(Korekcija.ZavrsiDan, k("završi smenu"))
    }

    @Test
    fun krajDana() {
        assertEquals(Korekcija.ZavrsiDan, k("kraj dana"))
    }

    @Test
    fun cirilica() {
        assertEquals(Korekcija.ZavrsiDan, k("заврши дан"))
    }

    @Test
    fun samoJednaRec_nijeKomanda() {
        assertNull(k("završi"))
        assertNull(k("dan"))
    }

    @Test
    fun saVisakomReci_nijeKomanda() {
        assertNull(k("završi dan hvala"))
        assertNull(k("kraj dana svima"))
    }

    @Test
    fun ostaleIspravkeRadeKaoPre() {
        assertEquals(Korekcija.PromeniCenu(500, null), k("promeni cenu na 500"))
        assertEquals(Korekcija.ObrisiVoznju(null), k("obriši poslednju vožnju"))
    }
}
