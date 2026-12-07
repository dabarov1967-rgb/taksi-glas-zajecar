package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedVoznjiTest {

    private val MINUT = 60L * 1000L

    private fun dodata(rezultat: DodavanjeRezultat): Voznja {
        assertTrue("Očekivana je Dodata, a dobijeno: $rezultat", rezultat is DodavanjeRezultat.Dodata)
        return (rezultat as DodavanjeRezultat.Dodata).voznja
    }

    @Test
    fun prvaVoznjaImaBroj1() {
        val red = RedVoznji()
        val v = dodata(red.dodaj("Kralja Petra 15", 0L))
        assertEquals(1, v.broj)
        assertEquals("Kralja Petra 15", v.adresa)
    }

    @Test
    fun novaVoznjaNemaCenu() {
        val red = RedVoznji()
        val v = dodata(red.dodaj("Kralja Petra 15", 0L))
        assertNull(v.cena)
    }

    @Test
    fun dveRazliciteAdreseDobijajuBrojeve1i2() {
        val red = RedVoznji()
        val prva = dodata(red.dodaj("Kralja Petra 15", 0L))
        val druga = dodata(red.dodaj("Nikole Pašića 24A", 1 * MINUT))
        assertEquals(1, prva.broj)
        assertEquals(2, druga.broj)
        assertEquals(2, red.sve().size)
    }

    @Test
    fun istaAdresaUZnakuTriMinuta_jeMoguciDuplikat() {
        val red = RedVoznji()
        dodata(red.dodaj("Kralja Petra 15", 0L))
        val rezultat = red.dodaj("Kralja Petra 15", 1 * MINUT)
        assertTrue(rezultat is DodavanjeRezultat.MoguciDuplikat)
        assertEquals(1, (rezultat as DodavanjeRezultat.MoguciDuplikat).postojeca.broj)
        assertEquals(1, red.sve().size)
    }

    @Test
    fun istaAdresaPosleViseOdTriMinuta_jeNovaVoznja() {
        val red = RedVoznji()
        dodata(red.dodaj("Kralja Petra 15", 0L))
        val druga = dodata(red.dodaj("Kralja Petra 15", 4 * MINUT))
        assertEquals(2, druga.broj)
    }

    @Test
    fun istaAdresaSaIpak_seDodaje() {
        val red = RedVoznji()
        dodata(red.dodaj("Kralja Petra 15", 0L))
        val druga = dodata(red.dodaj("Kralja Petra 15", 1 * MINUT, ipak = true))
        assertEquals(2, druga.broj)
        assertEquals(2, red.sve().size)
    }

    @Test
    fun drugiKucniBroj_nijeDuplikat() {
        val red = RedVoznji()
        dodata(red.dodaj("Kralja Petra 15", 0L))
        val druga = dodata(red.dodaj("Kralja Petra 17", 1 * MINUT))
        assertEquals(2, druga.broj)
    }

    @Test
    fun drugoPisanje_jeDuplikat() {
        val red = RedVoznji()
        dodata(red.dodaj("Kralja Petra 15", 0L))
        val rezultat = red.dodaj("kralja  petra 15", 1 * MINUT)
        assertTrue(rezultat is DodavanjeRezultat.MoguciDuplikat)
    }

    @Test
    fun bezKvacica_jeDuplikat() {
        val red = RedVoznji()
        dodata(red.dodaj("Nikole Pašića 24A", 0L))
        val rezultat = red.dodaj("Nikole Pasica 24a", 1 * MINUT)
        assertTrue(rezultat is DodavanjeRezultat.MoguciDuplikat)
    }

    @Test
    fun nastavljaNumeracijuOdPostojecih() {
        val postojece = listOf(
            Voznja(1, "A 1", 300, 0L),
            Voznja(2, "B 2", null, 1L),
            Voznja(3, "C 3", 500, 2L)
        )
        val red = RedVoznji(postojece)
        assertEquals(4, red.sledeciBroj())
        val nova = dodata(red.dodaj("D 4", 10 * MINUT))
        assertEquals(4, nova.broj)
    }

    @Test
    fun praznaRedPocinjeOdJedan() {
        assertEquals(1, RedVoznji().sledeciBroj())
    }

    @Test(expected = IllegalArgumentException::class)
    fun praznaAdresa_bacaGresku() {
        RedVoznji().dodaj("   ", 0L)
    }
}
