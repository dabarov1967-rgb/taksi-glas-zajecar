package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiKrajTest {

    private val MINUT = 60_000L
    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var skladiste: LazniSkladiste
    private lateinit var u: UpravljacVoznji

    private fun ms(dan: Int, sat: Int, minut: Int): Long {
        return ZonedDateTime.of(2026, 12, dan, sat, minut, 0, 0, ZONA).toInstant().toEpochMilli()
    }

    @Before
    fun priprema() {
        sada = ms(7, 22, 0)
        govor = LazniGovor()
        skladiste = LazniSkladiste()
        u = UpravljacVoznji(govor, skladiste, { sada }, ZONA)
    }

    private fun reci(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost))
    }

    /** Vožnja 1 počinje u 22:00, a cena je upisana u 22:20. */
    private fun jednaVoznjaSaCenom() {
        reci("nova adresa durmitorska šezdeset dva")
        sada += 20 * MINUT
        reci("cena 450")
    }

    @Test
    fun promeniKraj_izabraneVoznje() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje jedan na dvadeset dva i trideset")
        assertEquals(ms(7, 22, 30), u.voznje[0].vremeZavrsetka)
        assertEquals("Vožnja 1, kraj u 22:30.", govor.izgovoreno.last())
        assertEquals(ms(7, 22, 30), skladiste.ucitaj(u.oznakaSmene!!)[0].vremeZavrsetka)
    }

    @Test
    fun promeniKraj_cifrom() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 22:45")
        assertEquals(ms(7, 22, 45), u.voznje[0].vremeZavrsetka)
    }

    @Test
    fun promeniKraj_prekoPonoci() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 0:15")
        assertEquals(ms(8, 0, 15), u.voznje[0].vremeZavrsetka)
        assertEquals("Vožnja 1, kraj u 0:15.", govor.izgovoreno.last())
    }

    @Test
    fun promeniKraj_prekoPonoci_recima() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na nula i petnaest")
        assertEquals(ms(8, 0, 15), u.voznje[0].vremeZavrsetka)
    }

    @Test
    fun promeniKraj_bezBrojaVoznje_poslednjojSaCenom() {
        jednaVoznjaSaCenom()
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
        sada += 10 * MINUT
        reci("cena 300")
        reci("promeni kraj na 23 i 10")
        assertEquals(ms(7, 23, 10), u.voznje[1].vremeZavrsetka)
        assertEquals(ms(7, 22, 20), u.voznje[0].vremeZavrsetka)
        assertEquals("Vožnja 2, kraj u 23:10.", govor.izgovoreno.last())
    }

    @Test
    fun promeniKraj_cuvaCenuIAdresu() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 22:40")
        assertEquals(450, u.voznje[0].cena)
        assertEquals("Durmitorska 62", u.voznje[0].adresa)
    }

    @Test
    fun promeniKraj_bezIjedneCene() {
        reci("nova adresa durmitorska šezdeset dva")
        reci("promeni kraj na 22:40")
        assertEquals("Nema vožnje sa cenom.", govor.izgovoreno.last())
    }

    @Test
    fun promeniKraj_nepostojecaVoznja() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje devet na 22:40")
        assertEquals("Ne postoji vožnja 9.", govor.izgovoreno.last())
    }

    @Test
    fun promeniKraj_predugo_nijeMoguce() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 11:00")
        assertEquals(ms(7, 22, 20), u.voznje[0].vremeZavrsetka)
        assertEquals(
            "Vreme nije moguće. Vožnja ne može trajati duže od dvanaest sati.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun promeniKraj_nepouzdano_trazi_potvrdu_pa_da() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 22:30", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertEquals(ms(7, 22, 20), u.voznje[0].vremeZavrsetka)
        assertEquals(
            "Da li je kraj vožnje 1 u 22:30? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertFalse(u.cekaPotvrdu)
        assertEquals(ms(7, 22, 30), u.voznje[0].vremeZavrsetka)
    }

    @Test
    fun promeniKraj_nepouzdano_ne_odbacuje() {
        jednaVoznjaSaCenom()
        reci("promeni kraj vožnje 1 na 22:30", 0.5f)
        reci("ne")
        assertEquals(ms(7, 22, 20), u.voznje[0].vremeZavrsetka)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
    }

    @Test
    fun promeniKraj_greskaPriCuvanju() {
        jednaVoznjaSaCenom()
        skladiste.odbijUpis = true
        reci("promeni kraj vožnje 1 na 22:40")
        assertEquals(
            "Kraj vožnje 1 je promenjen, ali nije sačuvan. Proverite telefon.",
            govor.izgovoreno.last()
        )
    }
}
