package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedVoznjiKrajTest {

    private val MINUT = 60_000L

    private fun redSaDveVoznje(): RedVoznji {
        val red = RedVoznji()
        red.dodaj("Durmitorska 62", 0L)
        red.dodaj("Vardarska 3", 1 * MINUT)
        return red
    }

    @Test
    fun postaviKraj_upisujeVremeIvracaVoznju() {
        val red = redSaDveVoznje()
        val izmenjena = red.postaviKraj(2, 30 * MINUT)
        assertEquals(30 * MINUT, izmenjena?.vremeZavrsetka)
        assertEquals(30 * MINUT, red.voznja(2)?.vremeZavrsetka)
        assertNull(red.voznja(1)?.vremeZavrsetka)
    }

    @Test
    fun postaviKraj_cuvaCenuIAdresu() {
        val red = redSaDveVoznje()
        red.postaviCenu(450, 1, 10 * MINUT)
        red.postaviKraj(1, 20 * MINUT)
        assertEquals(450, red.voznja(1)?.cena)
        assertEquals("Durmitorska 62", red.voznja(1)?.adresa)
        assertEquals(20 * MINUT, red.voznja(1)?.vremeZavrsetka)
    }

    @Test
    fun postaviKraj_menjaPostojeciKraj() {
        val red = redSaDveVoznje()
        red.postaviCenu(450, 1, 10 * MINUT)
        red.postaviKraj(1, 25 * MINUT)
        assertEquals(25 * MINUT, red.voznja(1)?.vremeZavrsetka)
    }

    @Test
    fun postaviKraj_nepostojecaVoznja_jeNull() {
        assertNull(redSaDveVoznje().postaviKraj(9, 30 * MINUT))
    }
}
