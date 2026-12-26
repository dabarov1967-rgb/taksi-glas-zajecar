package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PopisPraviloTest {

    @Test
    fun malPazar_uvekMinimalna() {
        assertEquals(2500, PopisPravilo.dnevnica(0))
        assertEquals(2500, PopisPravilo.dnevnica(4000))
        assertEquals(2500, PopisPravilo.dnevnica(7999))
        assertNull(PopisPravilo.procenat(7999))
    }

    @Test
    fun osamHiljada_nijeManjeOdMinimalne() {
        assertEquals(2500, PopisPravilo.dnevnica(8000))
        assertEquals(2500, PopisPravilo.dnevnica(8333))
        assertEquals(2500, PopisPravilo.dnevnica(8334))
        assertNull(PopisPravilo.procenat(8334))
    }

    @Test
    fun kadTridesetPostoPredjeMinimalnu_raste() {
        assertEquals(2520, PopisPravilo.dnevnica(8400))
        assertEquals(3000, PopisPravilo.dnevnica(10000))
        assertEquals(30, PopisPravilo.procenat(10000))
    }

    @Test
    fun dnevnicaNikadNeOpada_kadPazarRaste() {
        var prethodna = 0
        for (pazar in 0..20000 step 10) {
            val d = PopisPravilo.dnevnica(pazar)
            if (d < prethodna) throw AssertionError("pad kod pazara $pazar")
            if (d < 2500) throw AssertionError("ispod minimalne kod $pazar")
            prethodna = d
        }
    }

    @Test
    fun oznaka_procenatIliMinimalna() {
        assertEquals("minimalna", PopisPravilo.izracunaj(6000, PopisPodaci()).oznaka)
        assertEquals("30%", PopisPravilo.izracunaj(9000, PopisPodaci()).oznaka)
    }

    @Test
    fun ostalo_oduzimaDnevnicuIGorivo() {
        val o = PopisPravilo.izracunaj(6000, PopisPodaci(plin = 500, benzin = 300))
        assertEquals(2700, o.ostalo)
    }

    @Test
    fun stikliraneVoznje_posebanProcenat() {
        val o = PopisPravilo.izracunaj(20000, PopisPodaci(), mapOf(25 to 12000))
        assertEquals(5400, o.dnevnica)
        assertEquals("25% od 12.000 + 30% od 8.000", o.oznaka)
    }

    @Test
    fun stikliraneVoznje_minimalnaVaziZaZbir() {
        val o = PopisPravilo.izracunaj(9000, PopisPodaci(), mapOf(25 to 9000))
        assertEquals(2500, o.dnevnica)
        assertEquals("minimalna", o.oznaka)
    }
}
