package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CenaParserTest {

    @Test
    fun cena_recimaSaReciCena() {
        assertEquals(Cena(450, null), CenaParser.razumi("cena četiristo pedeset dinara", false))
    }

    @Test
    fun cena_cifromSaReciCena() {
        assertEquals(Cena(450, null), CenaParser.razumi("cena 450", false))
    }

    @Test
    fun cena_cirilica() {
        assertEquals(Cena(450, null), CenaParser.razumi("цена 450 динара", false))
    }

    @Test
    fun cena_velikaSlova() {
        assertEquals(Cena(450, null), CenaParser.razumi("CENA 450", false))
    }

    @Test
    fun cena_sa_je() {
        assertEquals(Cena(500, null), CenaParser.razumi("cena je petsto dinara", false))
    }

    @Test
    fun cena_sa_na() {
        assertEquals(Cena(500, null), CenaParser.razumi("cena na petsto", false))
    }

    @Test
    fun samIznos_bezDugmeta_nijeCena() {
        assertNull(CenaParser.razumi("450", false))
        assertNull(CenaParser.razumi("petsto dinara", false))
    }

    @Test
    fun samIznos_saDugmetom_jesteCena() {
        assertEquals(Cena(450, null), CenaParser.razumi("450", true))
        assertEquals(Cena(500, null), CenaParser.razumi("petsto dinara", true))
        assertEquals(Cena(450, null), CenaParser.razumi("četiristo pedeset", true))
    }

    @Test
    fun hiljadu_petsto() {
        assertEquals(Cena(1500, null), CenaParser.razumi("hiljadu petsto", true))
    }

    @Test
    fun tackaUBroju() {
        assertEquals(Cena(1500, null), CenaParser.razumi("1.500 dinara", true))
    }

    @Test
    fun dveHiljade() {
        assertEquals(Cena(2000, null), CenaParser.razumi("dve hiljade", true))
    }

    @Test
    fun voznjaIBroj_saReciCena() {
        assertEquals(
            Cena(450, 3),
            CenaParser.razumi("vožnja tri cena četiristo pedeset dinara", false)
        )
    }

    @Test
    fun voznjaIBroj_bezReciCena() {
        assertEquals(Cena(450, 3), CenaParser.razumi("vožnja tri četiristo pedeset", false))
        assertEquals(Cena(450, 3), CenaParser.razumi("vožnja 3, 450 dinara", false))
    }

    @Test
    fun voznjaIBroj_drugiOblik() {
        assertEquals(Cena(300, 2), CenaParser.razumi("vožnju 2 cena 300", false))
    }

    @Test
    fun dvaBrojaBezReciVoznja_nijeJasno() {
        assertNull(CenaParser.razumi("tri četiristo pedeset", true))
    }

    @Test
    fun adresa_nijeCena() {
        assertNull(CenaParser.razumi("nova adresa kralja petra 15", true))
        assertNull(CenaParser.razumi("kralja petra petnaest", true))
    }

    @Test
    fun izvanOpsega_nijeJasno() {
        assertNull(CenaParser.razumi("cena 5", false))
        assertNull(CenaParser.razumi("cena 30000", false))
    }

    @Test
    fun samoReciCena_nijeJasno() {
        assertNull(CenaParser.razumi("cena", false))
        assertNull(CenaParser.razumi("cena", true))
    }

    @Test
    fun obicanGovor_nijeCena() {
        assertNull(CenaParser.razumi("dobar dan", true))
        assertNull(CenaParser.razumi("", true))
    }

    @Test
    fun visakReci_nijeJasno() {
        assertNull(CenaParser.razumi("cena 450 dinara hvala", false))
    }
}
