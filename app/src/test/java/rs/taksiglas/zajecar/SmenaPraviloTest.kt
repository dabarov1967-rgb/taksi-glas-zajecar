package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SmenaPraviloTest {

    private val ZONA: ZoneId = ZoneId.of("UTC")
    private val SAT = 60L * 60L * 1000L

    private fun ms(godina: Int, mesec: Int, dan: Int, sat: Int, minut: Int): Long {
        return ZonedDateTime.of(godina, mesec, dan, sat, minut, 0, 0, ZONA)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun bezPostojeceSmene_pocinjeNova() {
        val sada = ms(2026, 12, 7, 22, 0)
        val smena = SmenaPravilo.zaNovuVoznju(null, sada, ZONA)
        assertEquals("2026-12-07 22:00", smena.oznaka)
        assertEquals(sada, smena.pocetakMs)
    }

    @Test
    fun vozniaPosleponoci_ostajeUIstojSmeni() {
        val pocetak = ms(2026, 12, 7, 22, 0)
        val prva = SmenaPravilo.zaNovuVoznju(null, pocetak, ZONA)
        val posleponoci = ms(2026, 12, 8, 2, 30)
        val druga = SmenaPravilo.zaNovuVoznju(prva, posleponoci, ZONA)
        assertEquals("2026-12-07 22:00", druga.oznaka)
        assertEquals(pocetak, druga.pocetakMs)
    }

    @Test
    fun tacnoDvanaestSati_josUvekIstaSmena() {
        val pocetak = ms(2026, 12, 7, 6, 0)
        val prva = SmenaPravilo.zaNovuVoznju(null, pocetak, ZONA)
        val druga = SmenaPravilo.zaNovuVoznju(prva, pocetak + 12 * SAT, ZONA)
        assertEquals(prva.oznaka, druga.oznaka)
    }

    @Test
    fun viseOdDvanaestSati_pocinjeNovaSmena() {
        val pocetak = ms(2026, 12, 7, 6, 0)
        val prva = SmenaPravilo.zaNovuVoznju(null, pocetak, ZONA)
        val kasnije = pocetak + 12 * SAT + 60_000L
        val druga = SmenaPravilo.zaNovuVoznju(prva, kasnije, ZONA)
        assertNotEquals(prva.oznaka, druga.oznaka)
        assertEquals("2026-12-07 18:01", druga.oznaka)
        assertEquals(kasnije, druga.pocetakMs)
    }

    @Test
    fun dveSmeneIstogDatuma_imajuRazliciteOznake() {
        val prva = SmenaPravilo.zaNovuVoznju(null, ms(2026, 12, 7, 0, 30), ZONA)
        val druga = SmenaPravilo.zaNovuVoznju(prva, ms(2026, 12, 7, 20, 0), ZONA)
        assertEquals("2026-12-07 00:30", prva.oznaka)
        assertEquals("2026-12-07 20:00", druga.oznaka)
    }

    @Test
    fun satPrePocetka_ostajeUIstojSmeni() {
        val pocetak = ms(2026, 12, 7, 22, 0)
        val prva = SmenaPravilo.zaNovuVoznju(null, pocetak, ZONA)
        val druga = SmenaPravilo.zaNovuVoznju(prva, pocetak - SAT, ZONA)
        assertEquals(prva.oznaka, druga.oznaka)
    }
}
