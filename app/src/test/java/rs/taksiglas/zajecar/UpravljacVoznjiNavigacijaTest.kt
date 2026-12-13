package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiNavigacijaTest {

    private val MINUT = 60_000L
    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var u: UpravljacVoznji
    private val otvorene = ArrayList<String>()

    @Before
    fun priprema() {
        sada = ZonedDateTime.of(2026, 12, 7, 22, 0, 0, 0, ZONA).toInstant().toEpochMilli()
        govor = LazniGovor()
        otvorene.clear()
        u = UpravljacVoznji(
            govor,
            LazniSkladiste(),
            { sada },
            ZONA,
            otvoriNavigaciju = { otvorene.add(it) }
        )
    }

    private fun reci(tekst: String) {
        u.naRezultat(Prepoznato(tekst, emptyList(), 0.95f))
    }

    private fun dodajDveVoznje() {
        reci("nova adresa durmitorska šezdeset dva")
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
    }

    @Test
    fun navigacijaVoznja_otvaraAdreseTeVoznje() {
        dodajDveVoznje()
        reci("navigacija vožnja jedan")
        assertEquals(listOf("Durmitorska 62"), otvorene)
        assertEquals("Navigacija do Durmitorska 62.", govor.izgovoreno.last())
    }

    @Test
    fun navigacijaBezBroja_jePoslednjaVoznja() {
        dodajDveVoznje()
        reci("navigacija")
        assertEquals(listOf("Vardarska 3"), otvorene)
    }

    @Test
    fun navigacija_nepostojecaVoznja() {
        dodajDveVoznje()
        reci("navigacija vožnja 9")
        assertTrue(otvorene.isEmpty())
        assertEquals("Ne postoji vožnja 9.", govor.izgovoreno.last())
    }

    @Test
    fun navigacija_bezVoznji() {
        reci("navigacija")
        assertTrue(otvorene.isEmpty())
        assertEquals("Nema vožnji.", govor.izgovoreno.last())
    }

    @Test
    fun navigacija_neDodajeNovuVoznju() {
        dodajDveVoznje()
        reci("navigacija vožnja 1")
        assertEquals(2, u.voznje.size)
    }
}
