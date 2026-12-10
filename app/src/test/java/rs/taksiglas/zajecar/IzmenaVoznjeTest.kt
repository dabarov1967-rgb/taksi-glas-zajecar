package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IzmenaVoznjeTest {

    private val ZONA: ZoneId = ZoneId.of("UTC")

    private fun ms(dan: Int, sat: Int, minut: Int, sekunda: Int = 0): Long {
        return ZonedDateTime.of(2026, 12, dan, sat, minut, sekunda, 0, ZONA)
            .toInstant()
            .toEpochMilli()
    }

    private fun uspeh(rezultat: IzmenaRezultat): Voznja {
        assertTrue("Očekivan je uspeh, a dobijeno: $rezultat", rezultat is IzmenaRezultat.Uspesno)
        return (rezultat as IzmenaRezultat.Uspesno).voznja
    }

    private fun greska(rezultat: IzmenaRezultat) {
        assertTrue("Očekivana je greška, a dobijeno: $rezultat", rezultat is IzmenaRezultat.Greska)
    }

    private val stara = Voznja(
        broj = 1,
        adresa = "Avnoj 7",
        cena = 450,
        vremeUnosa = ms(7, 22, 10, 30),
        vremeZavrsetka = ms(7, 22, 40, 15)
    )

    private fun unos(
        adresa: String = "Avnoj 7",
        pocetak: String = "22:10",
        kraj: String = "22:40",
        cena: String = "450"
    ) = UnosIzmene(adresa, pocetak, kraj, cena)

    // ---- vreme ----

    @Test
    fun vreme_razniOblici() {
        assertEquals(SatMinut(14, 30), IzmenaVoznje.parsirajVreme("14:30"))
        assertEquals(SatMinut(14, 30), IzmenaVoznje.parsirajVreme("14.30"))
        assertEquals(SatMinut(14, 30), IzmenaVoznje.parsirajVreme("14,30"))
        assertEquals(SatMinut(14, 30), IzmenaVoznje.parsirajVreme("1430"))
        assertEquals(SatMinut(9, 30), IzmenaVoznje.parsirajVreme("930"))
        assertEquals(SatMinut(9, 5), IzmenaVoznje.parsirajVreme("9:05"))
        assertEquals(SatMinut(9, 5), IzmenaVoznje.parsirajVreme("905"))
        assertEquals(SatMinut(14, 0), IzmenaVoznje.parsirajVreme("14"))
        assertEquals(SatMinut(9, 0), IzmenaVoznje.parsirajVreme("9"))
        assertEquals(SatMinut(14, 30), IzmenaVoznje.parsirajVreme(" 14 : 30 "))
    }

    @Test
    fun vreme_nevazece() {
        assertNull(IzmenaVoznje.parsirajVreme(""))
        assertNull(IzmenaVoznje.parsirajVreme("25:00"))
        assertNull(IzmenaVoznje.parsirajVreme("14:75"))
        assertNull(IzmenaVoznje.parsirajVreme("abc"))
        assertNull(IzmenaVoznje.parsirajVreme("12345"))
        assertNull(IzmenaVoznje.parsirajVreme("14:"))
        assertNull(IzmenaVoznje.parsirajVreme("1:2:3"))
    }

    @Test
    fun lepaOznaka_formatira() {
        assertEquals("07.12.2026. 22:00", IzmenaVoznje.lepaOznaka("2026-12-07 22:00"))
        assertEquals("nesto", IzmenaVoznje.lepaOznaka("nesto"))
    }

    @Test
    fun formatVreme_dvaZnakaZaMinut() {
        assertEquals("09:05", IzmenaVoznje.formatVreme(ms(7, 9, 5), ZONA))
    }

    // ---- bez izmene ----

    @Test
    fun bezIzmene_vracaIstuVoznju() {
        assertEquals(stara, uspeh(IzmenaVoznje.primeni(stara, unos(), ZONA)))
    }

    // ---- adresa ----

    @Test
    fun adresa_trimIRazmaci() {
        val nova = uspeh(IzmenaVoznje.primeni(stara, unos(adresa = "  Avnoj   B7 "), ZONA))
        assertEquals("Avnoj B7", nova.adresa)
    }

    @Test
    fun adresa_prazna_jeGreska() {
        greska(IzmenaVoznje.primeni(stara, unos(adresa = "   "), ZONA))
    }

    // ---- cena ----

    @Test
    fun cena_seMenja() {
        assertEquals(500, uspeh(IzmenaVoznje.primeni(stara, unos(cena = "500"), ZONA)).cena)
    }

    @Test
    fun cena_prazna_brisaCenu() {
        assertNull(uspeh(IzmenaVoznje.primeni(stara, unos(cena = ""), ZONA)).cena)
    }

    @Test
    fun cena_saTackom() {
        assertEquals(1500, uspeh(IzmenaVoznje.primeni(stara, unos(cena = "1.500"), ZONA)).cena)
    }

    @Test
    fun cena_nevazeca() {
        greska(IzmenaVoznje.primeni(stara, unos(cena = "5"), ZONA))
        greska(IzmenaVoznje.primeni(stara, unos(cena = "30000"), ZONA))
        greska(IzmenaVoznje.primeni(stara, unos(cena = "abc"), ZONA))
    }

    // ---- početak ----

    @Test
    fun pocetak_seMenjaUIstomDanu() {
        val nova = uspeh(IzmenaVoznje.primeni(stara, unos(pocetak = "22:05"), ZONA))
        assertEquals(ms(7, 22, 5), nova.vremeUnosa)
        assertEquals(ms(7, 22, 40), nova.vremeZavrsetka)
    }

    @Test
    fun pocetak_prekoPonoci_uzimaNajblize() {
        val voznja = Voznja(1, "Avnoj 7", null, ms(7, 23, 50), null)
        val nova = uspeh(IzmenaVoznje.primeni(voznja, unos(pocetak = "00:05", kraj = "", cena = ""), ZONA))
        assertEquals(ms(8, 0, 5), nova.vremeUnosa)
    }

    @Test
    fun pocetak_prazan_jeGreska() {
        greska(IzmenaVoznje.primeni(stara, unos(pocetak = ""), ZONA))
    }

    @Test
    fun pocetak_nevazeci_jeGreska() {
        greska(IzmenaVoznje.primeni(stara, unos(pocetak = "25:61"), ZONA))
    }

    // ---- kraj ----

    @Test
    fun kraj_nepromenjen_cuvaTacnoVreme() {
        val nova = uspeh(IzmenaVoznje.primeni(stara, unos(), ZONA))
        assertEquals(stara.vremeZavrsetka, nova.vremeZavrsetka)
    }

    @Test
    fun kraj_seMenja() {
        val nova = uspeh(IzmenaVoznje.primeni(stara, unos(kraj = "22:55"), ZONA))
        assertEquals(ms(7, 22, 55), nova.vremeZavrsetka)
    }

    @Test
    fun kraj_prekoPonoci() {
        val nova = uspeh(IzmenaVoznje.primeni(stara, unos(kraj = "00:30"), ZONA))
        assertEquals(ms(8, 0, 30), nova.vremeZavrsetka)
    }

    @Test
    fun kraj_prazan_brisaKraj() {
        assertNull(uspeh(IzmenaVoznje.primeni(stara, unos(kraj = ""), ZONA)).vremeZavrsetka)
    }

    @Test
    fun kraj_predugo_jeGreska() {
        val voznja = Voznja(1, "Avnoj 7", null, ms(7, 14, 0), null)
        greska(IzmenaVoznje.primeni(voznja, unos(pocetak = "14:00", kraj = "13:50", cena = ""), ZONA))
    }

    @Test
    fun kraj_nevazeci_jeGreska() {
        greska(IzmenaVoznje.primeni(stara, unos(kraj = "abc"), ZONA))
    }

    @Test
    fun pocetakPosleKraja_jeGreska() {
        greska(IzmenaVoznje.primeni(stara, unos(pocetak = "22:50"), ZONA))
    }

    @Test
    fun cenaIPocetakSeMenjajuZajedno() {
        val nova = uspeh(
            IzmenaVoznje.primeni(stara, unos(adresa = "Kozaračka 10", pocetak = "22:00", cena = "600"), ZONA)
        )
        assertEquals("Kozaračka 10", nova.adresa)
        assertEquals(600, nova.cena)
        assertEquals(ms(7, 22, 0), nova.vremeUnosa)
        assertEquals(ms(7, 22, 40), nova.vremeZavrsetka)
    }
}
