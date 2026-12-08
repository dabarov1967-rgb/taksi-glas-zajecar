package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedVoznjiIzmeneTest {

    private val MINUT = 60_000L

    private fun redSaTriVoznje(): RedVoznji {
        val red = RedVoznji()
        red.dodaj("Durmitorska 62", 0L)
        red.dodaj("Vardarska 3", 1 * MINUT)
        red.dodaj("Timočka 2", 2 * MINUT)
        return red
    }

    // ---- poslednja ----

    @Test
    fun poslednja_jeSaNajvecimBrojem() {
        assertEquals(3, redSaTriVoznje().poslednja()?.broj)
    }

    @Test
    fun poslednja_uPraznomRedu_jeNull() {
        assertNull(RedVoznji().poslednja())
    }

    // ---- poslednja sa cenom ----

    @Test
    fun poslednjaSaCenom_jeOnaKojojJeCenaPoslednjaUpisana() {
        val red = redSaTriVoznje()
        red.postaviCenu(300, 2, 10 * MINUT)
        red.postaviCenu(500, 1, 20 * MINUT)
        assertEquals(1, red.poslednjaSaCenom()?.broj)
    }

    @Test
    fun poslednjaSaCenom_bezCena_jeNull() {
        assertNull(redSaTriVoznje().poslednjaSaCenom())
    }

    // ---- brisanje ----

    @Test
    fun obrisi_uklanjaIVraca() {
        val red = redSaTriVoznje()
        val obrisana = red.obrisi(3)
        assertEquals("Timočka 2", obrisana?.adresa)
        assertEquals(listOf(1, 2), red.sve().map { it.broj })
    }

    @Test
    fun obrisi_nepostojecu_vracaNull() {
        val red = redSaTriVoznje()
        assertNull(red.obrisi(9))
        assertEquals(3, red.sve().size)
    }

    @Test
    fun obrisiPoslednju_sledeciBrojSeVraca() {
        val red = redSaTriVoznje()
        red.obrisi(3)
        assertEquals(3, red.sledeciBroj())
    }

    @Test
    fun obrisiSredinu_sledeciBrojOstajeVeci() {
        val red = redSaTriVoznje()
        red.obrisi(2)
        assertEquals(4, red.sledeciBroj())
        assertEquals(listOf(1, 3), red.sve().map { it.broj })
    }

    // ---- ispravka adrese ----

    @Test
    fun promeniAdresu_menjaAdresuIcuvaCenu() {
        val red = redSaTriVoznje()
        red.postaviCenu(450, 1, 10 * MINUT)
        val izmenjena = red.promeniAdresu(1, "  Kozaračka 10 ")
        assertEquals("Kozaračka 10", izmenjena?.adresa)
        assertEquals(450, red.voznja(1)?.cena)
        assertEquals("Kozaračka 10", red.voznja(1)?.adresa)
    }

    @Test
    fun promeniAdresu_nepostojecaVoznja_vracaNull() {
        assertNull(redSaTriVoznje().promeniAdresu(9, "Kozaračka 10"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun promeniAdresu_prazna_bacaGresku() {
        redSaTriVoznje().promeniAdresu(1, "   ")
    }
}
