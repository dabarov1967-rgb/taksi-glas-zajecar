package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TriAdreseIzmenaTest {

    private val ZONA: ZoneId = ZoneId.of("UTC")

    private fun ms(sat: Int, minut: Int): Long =
        ZonedDateTime.of(2026, 12, 7, sat, minut, 0, 0, ZONA).toInstant().toEpochMilli()

    private val saTriAdrese = Voznja(
        broj = 1,
        adresa = "Durmitorska 3",
        cena = 600,
        vremeUnosa = ms(22, 10),
        vremeZavrsetka = ms(22, 40),
        startnaAdresa = "Mostarska",
        zavrsnaAdresa = "Ljube Nešića 24",
        startLat = 43.90,
        startLon = 22.25,
        krajLat = 43.91,
        krajLon = 22.26
    )

    private fun uspeh(rezultat: IzmenaRezultat): Voznja {
        assertTrue("Očekivan je uspeh, a dobijeno: $rezultat", rezultat is IzmenaRezultat.Uspesno)
        return (rezultat as IzmenaRezultat.Uspesno).voznja
    }

    @Test
    fun ispravkaCeneIVremena_nePipaTriAdreseIKoordinate() {
        val nova = uspeh(
            IzmenaVoznje.primeni(saTriAdrese, UnosIzmene("Durmitorska 3", "22:10", "22:40", "700"), ZONA)
        )
        assertEquals(700, nova.cena)
        assertEquals("Mostarska", nova.startnaAdresa)
        assertEquals("Ljube Nešića 24", nova.zavrsnaAdresa)
        assertEquals(43.90, nova.startLat!!, 0.0)
        assertEquals(22.26, nova.krajLon!!, 0.0)
    }

    @Test
    fun ruchnaIspravkaTriAdrese_cuvaKoordinate() {
        val nova = uspeh(
            IzmenaVoznje.primeni(
                saTriAdrese,
                UnosIzmene("Durmitorska 5", "22:10", "22:40", "600", "  Hajduk   Veljkova ", "Avnoj 7"),
                ZONA
            )
        )
        assertEquals("Durmitorska 5", nova.adresa)
        assertEquals("Hajduk Veljkova", nova.startnaAdresa)
        assertEquals("Avnoj 7", nova.zavrsnaAdresa)
        assertEquals(43.90, nova.startLat!!, 0.0)
        assertEquals(43.91, nova.krajLat!!, 0.0)
    }

    @Test
    fun prazanTekst_brisaAdresu_alIKoordinateOstaju() {
        val nova = uspeh(
            IzmenaVoznje.primeni(
                saTriAdrese,
                UnosIzmene("Durmitorska 3", "22:10", "22:40", "600", "", ""),
                ZONA
            )
        )
        assertNull(nova.startnaAdresa)
        assertNull(nova.zavrsnaAdresa)
        assertEquals(43.90, nova.startLat!!, 0.0)
        assertEquals(22.26, nova.krajLon!!, 0.0)
    }

    @Test
    fun staraVoznjaBezAdresa_ostajePrazna_akoSePoljaNeDiraju() {
        val stara = Voznja(1, "Avnoj 7", 450, ms(22, 10), ms(22, 40))
        val nova = uspeh(
            IzmenaVoznje.primeni(stara, UnosIzmene("Avnoj 7", "22:10", "22:40", "450", "", ""), ZONA)
        )
        assertNull(nova.startnaAdresa)
        assertNull(nova.zavrsnaAdresa)
        assertNull(nova.startLat)
    }

    @Test
    fun staraVoznja_mozeDaDobijeAdreseRucno() {
        val stara = Voznja(1, "Avnoj 7", 450, ms(22, 10), ms(22, 40))
        val nova = uspeh(
            IzmenaVoznje.primeni(
                stara,
                UnosIzmene("Avnoj 7", "22:10", "22:40", "450", "Mostarska", "Vardarska 3"),
                ZONA
            )
        )
        assertEquals("Mostarska", nova.startnaAdresa)
        assertEquals("Vardarska 3", nova.zavrsnaAdresa)
        assertNull(nova.startLat)
    }

    @Test
    fun prikaz_cetiriSlucaja() {
        assertNull(PrikazAdresa.red(Voznja(1, "Avnoj 7", 450, 0L)))
        assertEquals("Start: Mostarska  →  Kraj: Ljube Nešića 24", PrikazAdresa.red(saTriAdrese))
        val samoStart = saTriAdrese.copy(zavrsnaAdresa = null, krajLat = null, krajLon = null)
        assertEquals("Start: Mostarska  →  Kraj: —", PrikazAdresa.red(samoStart))
        val bezAdrese = saTriAdrese.copy(startnaAdresa = null, zavrsnaAdresa = null)
        assertEquals(
            "Start: lokacija bez adrese  →  Kraj: lokacija bez adrese",
            PrikazAdresa.red(bezAdrese)
        )
    }

    @Test
    fun prikaz_koordinate() {
        assertEquals("GPS: 43.90412, 22.26405", PrikazAdresa.koordinate(43.904123, 22.264049))
        assertNull(PrikazAdresa.koordinate(null, 22.0))
        assertEquals("lokacija bez adrese", PrikazAdresa.zaPolje(43.9))
        assertEquals("—", PrikazAdresa.zaPolje(null))
    }
}
