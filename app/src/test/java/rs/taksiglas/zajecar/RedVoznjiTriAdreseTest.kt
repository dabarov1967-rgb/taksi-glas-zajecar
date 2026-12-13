package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedVoznjiTriAdreseTest {

    private val MINUT = 60_000L

    private fun voznjaSaTriAdrese() = Voznja(
        broj = 1,
        adresa = "Durmitorska 3",
        cena = null,
        vremeUnosa = 0L,
        startnaAdresa = "Mostarska",
        startLat = 43.9,
        startLon = 22.2
    )

    @Test
    fun novaVoznja_nemaGpsPodatke() {
        val red = RedVoznji()
        red.dodaj("Durmitorska 3", 0L)
        val v = red.sve().single()
        assertNull(v.startnaAdresa)
        assertNull(v.zavrsnaAdresa)
        assertNull(v.startLat)
        assertNull(v.krajLon)
    }

    @Test
    fun upisCene_cuvaStartnuAdresuIKoordinate() {
        val red = RedVoznji(listOf(voznjaSaTriAdrese()))
        red.postaviCenu(600, null, 10 * MINUT)
        val v = red.voznja(1)!!
        assertEquals(600, v.cena)
        assertEquals("Mostarska", v.startnaAdresa)
        assertEquals("Durmitorska 3", v.adresa)
        assertEquals(43.9, v.startLat!!, 0.0)
        assertEquals(22.2, v.startLon!!, 0.0)
    }

    @Test
    fun ispravkaCene_nemenjaZavrsnuAdresu() {
        val sa = voznjaSaTriAdrese().copy(
            cena = 600,
            vremeZavrsetka = 10 * MINUT,
            zavrsnaAdresa = "Ljube Nešića 24",
            krajLat = 43.91,
            krajLon = 22.21
        )
        val red = RedVoznji(listOf(sa))
        red.postaviCenu(700, 1, 20 * MINUT)
        val v = red.voznja(1)!!
        assertEquals(700, v.cena)
        assertEquals("Ljube Nešića 24", v.zavrsnaAdresa)
        assertEquals(43.91, v.krajLat!!, 0.0)
        assertEquals(22.21, v.krajLon!!, 0.0)
    }

    @Test
    fun cenaBezKraja_cuvaTriAdrese() {
        val red = RedVoznji(listOf(voznjaSaTriAdrese()))
        val v = red.postaviCenuBezKraja(1, 500)!!
        assertEquals("Mostarska", v.startnaAdresa)
        assertNull(v.zavrsnaAdresa)
    }
}
