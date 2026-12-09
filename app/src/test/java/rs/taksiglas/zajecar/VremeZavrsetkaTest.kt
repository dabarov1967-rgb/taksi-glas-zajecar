package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VremeZavrsetkaTest {

    private val ZONA: ZoneId = ZoneId.of("UTC")

    private fun ms(dan: Int, sat: Int, minut: Int, sekunda: Int = 0): Long {
        return ZonedDateTime.of(2026, 12, dan, sat, minut, sekunda, 0, ZONA)
            .toInstant()
            .toEpochMilli()
    }

    // ---- reči u sat i minut ----

    @Test
    fun izReci_satIMinut() {
        assertEquals(SatMinut(14, 30), VremeZavrsetka.izReci(listOf("14", "30")))
    }

    @Test
    fun izReci_saRecju_i() {
        assertEquals(SatMinut(14, 30), VremeZavrsetka.izReci(listOf("14", "i", "30")))
    }

    @Test
    fun izReci_saRecimaSatiIMinuta() {
        assertEquals(
            SatMinut(14, 30),
            VremeZavrsetka.izReci(listOf("14", "sati", "30", "minuta"))
        )
    }

    @Test
    fun izReci_samoSat() {
        assertEquals(SatMinut(14, 0), VremeZavrsetka.izReci(listOf("14")))
        assertEquals(SatMinut(9, 0), VremeZavrsetka.izReci(listOf("9", "sati")))
    }

    @Test
    fun izReci_minutSaNulom() {
        assertEquals(SatMinut(9, 5), VremeZavrsetka.izReci(listOf("9", "05")))
    }

    @Test
    fun izReci_nevazece() {
        assertNull(VremeZavrsetka.izReci(listOf("25", "30")))
        assertNull(VremeZavrsetka.izReci(listOf("14", "75")))
        assertNull(VremeZavrsetka.izReci(listOf("14", "30", "hvala")))
        assertNull(VremeZavrsetka.izReci(listOf("abc")))
        assertNull(VremeZavrsetka.izReci(emptyList()))
    }

    // ---- izračunavanje vremena ----

    @Test
    fun izracunaj_istiDan() {
        val pocetak = ms(7, 14, 5, 40)
        assertEquals(ms(7, 14, 20), VremeZavrsetka.izracunaj(pocetak, 14, 20, ZONA))
    }

    @Test
    fun izracunaj_prekoPonoci() {
        val pocetak = ms(7, 22, 10)
        assertEquals(ms(8, 0, 30), VremeZavrsetka.izracunaj(pocetak, 0, 30, ZONA))
    }

    @Test
    fun izracunaj_istiMinutKaoPocetak_neVracaPrePocetka() {
        val pocetak = ms(7, 14, 5, 40)
        assertEquals(pocetak, VremeZavrsetka.izracunaj(pocetak, 14, 5, ZONA))
    }

    @Test
    fun izracunaj_pretrajnoDugo_jeNull() {
        val pocetak = ms(7, 14, 0)
        assertNull(VremeZavrsetka.izracunaj(pocetak, 13, 50, ZONA))
        assertNull(VremeZavrsetka.izracunaj(pocetak, 2, 30, ZONA))
    }

    @Test
    fun izracunaj_tacnoDvanaestSati_jeDozvoljeno() {
        val pocetak = ms(7, 14, 0)
        assertEquals(ms(8, 2, 0), VremeZavrsetka.izracunaj(pocetak, 2, 0, ZONA))
    }
}

class KorekcijaKrajTest {

    private fun k(tekst: String): Korekcija? = KorekcijaParser.razumi(tekst)

    @Test
    fun kraj_vozneIBrojRecima() {
        assertEquals(
            Korekcija.PromeniKraj(3, 14, 30),
            k("promeni kraj vožnje tri na četrnaest i trideset")
        )
    }

    @Test
    fun kraj_vozneIBrojCifrom() {
        assertEquals(Korekcija.PromeniKraj(3, 14, 30), k("promeni kraj vožnje 3 na 14:30"))
    }

    @Test
    fun kraj_bezBrojaVoznje() {
        assertEquals(Korekcija.PromeniKraj(null, 9, 5), k("ispravi kraj na 9:05"))
    }

    @Test
    fun kraj_poslednjeVoznje() {
        assertEquals(
            Korekcija.PromeniKraj(null, 22, 15),
            k("promeni kraj poslednje vožnje na dvadeset dva i petnaest")
        )
    }

    @Test
    fun kraj_vremeZavrsetka() {
        assertEquals(
            Korekcija.PromeniKraj(2, 14, 30),
            k("promeni vreme završetka vožnje dva na 14:30")
        )
    }

    @Test
    fun kraj_bezVremena_nijeJasno() {
        assertNull(k("promeni kraj vožnje tri"))
        assertNull(k("promeni kraj"))
    }

    @Test
    fun kraj_nevazeceVreme_nijeJasno() {
        assertNull(k("promeni kraj vožnje tri na 25:30"))
    }

    @Test
    fun cena_josUvekRadi() {
        assertEquals(Korekcija.PromeniCenu(500, null), k("promeni cenu na 500"))
    }
}
