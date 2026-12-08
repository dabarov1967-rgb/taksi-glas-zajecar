package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiAdresaTest {

    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var skladiste: LazniSkladiste
    private lateinit var u: UpravljacVoznji

    @Before
    fun priprema() {
        sada = ZonedDateTime.of(2026, 12, 7, 22, 0, 0, 0, ZONA).toInstant().toEpochMilli()
        govor = LazniGovor()
        skladiste = LazniSkladiste()
        u = UpravljacVoznji(govor, skladiste, { sada }, ZONA)
    }

    private fun reci(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost))
    }

    @Test
    fun samaAdresa_upisujeVoznju() {
        reci("ulica Durmitorska šezdeset dva")
        assertEquals(1, u.voznje.size)
        assertEquals("Durmitorska 62", u.voznje[0].adresa)
        assertEquals("Vožnja 1, Durmitorska 62", govor.izgovoreno.last())
    }

    @Test
    fun samaAdresa_nepouzdana_trazi_potvrdu() {
        reci("ulica Durmitorska 62", 0.6f)
        assertEquals(0, u.voznje.size)
        assertTrue(u.cekaPotvrdu)
        reci("da")
        assertEquals(1, u.voznje.size)
    }

    @Test
    fun cena_bezVoznji_javljaDaNemaVoznje() {
        reci("cena četiristo pedeset dinara")
        assertEquals(0, u.voznje.size)
        assertEquals("Nema vožnje bez cene.", govor.izgovoreno.last())
    }

    @Test
    fun adresaBezBroja_seIgnorise() {
        reci("kralja petra")
        assertEquals(0, u.voznje.size)
        assertTrue(govor.izgovoreno.isEmpty())
    }
}
