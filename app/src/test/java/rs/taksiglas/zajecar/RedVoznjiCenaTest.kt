package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedVoznjiCenaTest {

    private val MINUT = 60_000L

    private fun redSaTriVoznje(): RedVoznji {
        val red = RedVoznji()
        red.dodaj("Durmitorska 62", 0L)
        red.dodaj("Vardarska 3", 1 * MINUT)
        red.dodaj("Timočka 2", 2 * MINUT)
        return red
    }

    private fun postavljena(rezultat: CenaRezultat): CenaRezultat.Postavljena {
        assertTrue("Očekivana je Postavljena, a dobijeno: $rezultat", rezultat is CenaRezultat.Postavljena)
        return rezultat as CenaRezultat.Postavljena
    }

    @Test
    fun bezBroja_cenaIdeNaNajstarijuBezCene() {
        val red = redSaTriVoznje()
        val r = postavljena(red.postaviCenu(450, null, 10 * MINUT))
        assertEquals(1, r.voznja.broj)
        assertEquals(450, r.voznja.cena)
        assertEquals(10 * MINUT, r.voznja.vremeZavrsetka)
        assertNull(r.prethodnaCena)
    }

    @Test
    fun bezBroja_drugaCenaIdeNaSledecu() {
        val red = redSaTriVoznje()
        red.postaviCenu(450, null, 10 * MINUT)
        val r = postavljena(red.postaviCenu(300, null, 20 * MINUT))
        assertEquals(2, r.voznja.broj)
        assertEquals(300, r.voznja.cena)
        assertEquals(20 * MINUT, r.voznja.vremeZavrsetka)
    }

    @Test
    fun bezBroja_preskaceVoznjeKojeVecImajuCenu() {
        val red = redSaTriVoznje()
        red.postaviCenu(500, 1, 10 * MINUT)
        val r = postavljena(red.postaviCenu(300, null, 11 * MINUT))
        assertEquals(2, r.voznja.broj)
    }

    @Test
    fun saBrojem_cenaIdeNaTuVoznju() {
        val red = redSaTriVoznje()
        val r = postavljena(red.postaviCenu(450, 3, 10 * MINUT))
        assertEquals(3, r.voznja.broj)
        assertEquals(450, red.voznja(3)?.cena)
        assertNull(red.voznja(1)?.cena)
        assertNull(red.voznja(2)?.cena)
    }

    @Test
    fun saBrojem_pa_bezBroja_idePrvaBezCene() {
        val red = redSaTriVoznje()
        red.postaviCenu(450, 1, 10 * MINUT)
        red.postaviCenu(500, 2, 11 * MINUT)
        val r = postavljena(red.postaviCenu(250, null, 12 * MINUT))
        assertEquals(3, r.voznja.broj)
    }

    @Test
    fun nemaVoznjeBezCene() {
        val red = RedVoznji()
        red.dodaj("Durmitorska 62", 0L)
        red.postaviCenu(450, null, 5 * MINUT)
        assertEquals(CenaRezultat.NemaVoznjeBezCene, red.postaviCenu(300, null, 6 * MINUT))
    }

    @Test
    fun prazanRed_nemaVoznjeBezCene() {
        assertEquals(CenaRezultat.NemaVoznjeBezCene, RedVoznji().postaviCenu(300, null, 0L))
    }

    @Test
    fun nepostojecaVoznja() {
        val red = redSaTriVoznje()
        assertEquals(CenaRezultat.NepostojecaVoznja(9), red.postaviCenu(300, 9, 10 * MINUT))
    }

    @Test
    fun ispravkaCene_vracaStaruCenu_ineMenjaVremeKraja() {
        val red = redSaTriVoznje()
        red.postaviCenu(450, 1, 10 * MINUT)
        val r = postavljena(red.postaviCenu(500, 1, 30 * MINUT))
        assertEquals(450, r.prethodnaCena)
        assertEquals(500, r.voznja.cena)
        assertEquals(10 * MINUT, r.voznja.vremeZavrsetka)
    }

    @Test
    fun postavljenaCena_vidiSeUSpisku() {
        val red = redSaTriVoznje()
        red.postaviCenu(450, null, 10 * MINUT)
        val prva = red.sve().first { it.broj == 1 }
        assertEquals(450, prva.cena)
        assertEquals(3, red.sve().size)
    }

    @Test
    fun postojecaVoznjaSaKrajem_ostajeSaKrajem() {
        val red = RedVoznji(listOf(Voznja(1, "A 1", null, 0L, 5 * MINUT)))
        val r = postavljena(red.postaviCenu(300, null, 50 * MINUT))
        assertEquals(5 * MINUT, r.voznja.vremeZavrsetka)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nulaDinara_bacaGresku() {
        RedVoznji().postaviCenu(0, null, 0L)
    }
}
