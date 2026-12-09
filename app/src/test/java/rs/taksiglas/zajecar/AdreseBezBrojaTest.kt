package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdreseSlovoIBrojTest {

    private fun adresa(tekst: String): String {
        val komanda = KomandaParser.razumi(tekst)
        assertTrue("Očekivana je NovaAdresa, a dobijeno: $komanda", komanda is Komanda.NovaAdresa)
        return (komanda as Komanda.NovaAdresa).adresa
    }

    private fun kaoAdresu(tekst: String): Komanda = KomandaParser.kaoAdresu(tekst)

    @Test
    fun slovoPaBroj_avnojB7() {
        assertEquals("Avnoj B7", adresa("Avnoj b7"))
    }

    @Test
    fun slovoPaBroj_recima() {
        assertEquals("Avnoj B7", adresa("avnoj b sedam"))
    }

    @Test
    fun slovoPaBroj_c3() {
        assertEquals("Avnoj C3", adresa("avnoj c3"))
        assertEquals("Avnoj C3", adresa("avnoj c tri"))
    }

    @Test
    fun slovoPaBroj_saCrticom() {
        assertEquals("Avnoj B7", adresa("avnoj b-7"))
    }

    @Test
    fun slovoPaBroj_cirilica() {
        assertEquals("Avnoj B7", adresa("Авној Б7"))
    }

    @Test
    fun slovoPaBroj_saPrefiksomNovaVoznja() {
        assertEquals("Avnoj B7", adresa("nova vožnja avnoj b7"))
    }

    @Test
    fun slovoPaBroj_saViskomReci() {
        val komanda = KomandaParser.kaoAdresu("avnoj b7 drugi ulaz")
        assertEquals(Komanda.NovaAdresa("Avnoj B7 Drugi Ulaz"), komanda)
    }

    @Test
    fun brojPaSlovo_josUvekRadi() {
        assertEquals("Avnoj 7B", adresa("avnoj 7b"))
        assertEquals("Avnoj 7B", adresa("avnoj sedam b"))
    }

    // ---- adresa bez broja, posle pritiska na dugme ----

    @Test
    fun kaoAdresu_samoUlica() {
        assertEquals(Komanda.NovaAdresa("Avnoj"), kaoAdresu("avnoj"))
        assertEquals(Komanda.NovaAdresa("Kozaračka"), kaoAdresu("Kozaračka"))
    }

    @Test
    fun kaoAdresu_viseReci() {
        assertEquals(Komanda.NovaAdresa("Nikole Pašića"), kaoAdresu("nikole pašića"))
    }

    @Test
    fun kaoAdresu_saReciUlica() {
        assertEquals(Komanda.NovaAdresa("Avnoj"), kaoAdresu("ulica avnoj"))
    }

    @Test
    fun kaoAdresu_nijeAdresa() {
        assertTrue(kaoAdresu("petsto") is Komanda.Nepoznata)
        assertTrue(kaoAdresu("cena 450") is Komanda.Nepoznata)
        assertTrue(kaoAdresu("nova vožnja") is Komanda.Nepoznata)
        assertTrue(kaoAdresu("nova") is Komanda.Nepoznata)
        assertTrue(kaoAdresu("") is Komanda.Nepoznata)
        assertTrue(kaoAdresu("da") is Komanda.Nepoznata)
    }

    @Test
    fun kaoAdresu_previseReci() {
        assertTrue(kaoAdresu("dobar dan kako ste svima danas hvala") is Komanda.Nepoznata)
    }

    @Test
    fun kaoAdresu_ulicaNovosadska_nijeKomanda() {
        assertEquals(Komanda.NovaAdresa("Novosadska"), kaoAdresu("novosadska"))
    }

    @Test
    fun obicnaAdresaBezBroja_bezDugmeta_josUvekNijeAdresa() {
        assertTrue(KomandaParser.razumi("avnoj") is Komanda.Nepoznata)
        assertTrue(KomandaParser.razumi("kralja petra") is Komanda.Nepoznata)
    }
}

class UpravljacAdreseBezBrojaTest {

    private val MINUT = 60_000L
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

    private fun reciDugme(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost, izDugmeta = true))
    }

    @Test
    fun dugme_samoUlica_upisujeVoznju() {
        reciDugme("avnoj")
        assertEquals(1, u.voznje.size)
        assertEquals("Avnoj", u.voznje[0].adresa)
        assertEquals("Vožnja 1, Avnoj", govor.izgovoreno.last())
    }

    @Test
    fun bezDugmeta_samoUlica_seIgnorise() {
        reci("avnoj")
        assertEquals(0, u.voznje.size)
        assertTrue(govor.izgovoreno.isEmpty())
    }

    @Test
    fun dugme_nepouzdano_trazi_potvrdu_pa_da() {
        reciDugme("avnoj", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertEquals(0, u.voznje.size)
        assertEquals("Da li je tačno: Avnoj? Reci da ili ne.", govor.izgovoreno.last())
        reci("da")
        assertEquals(1, u.voznje.size)
        assertEquals("Avnoj", u.voznje[0].adresa)
    }

    @Test
    fun dugme_samoBroj_nijeJasno() {
        reciDugme("petsto")
        assertEquals(0, u.voznje.size)
        assertEquals("Nije jasno. Ponovite adresu.", govor.izgovoreno.last())
    }

    @Test
    fun dugme_samoNovaVoznja_nijeJasno() {
        reciDugme("nova vožnja")
        assertEquals(0, u.voznje.size)
        assertEquals("Nije jasno. Ponovite adresu.", govor.izgovoreno.last())
    }

    @Test
    fun dugme_previseReci_nijeAdresa() {
        reciDugme("dobar dan kako ste svima danas hvala")
        assertEquals(0, u.voznje.size)
        assertEquals("Nije jasno. Ponovite adresu.", govor.izgovoreno.last())
    }

    @Test
    fun dugme_korekcijaImaPrednost() {
        reci("nova adresa kozaračka deset")
        reciDugme("obriši poslednju vožnju")
        assertTrue(u.cekaPotvrdu)
        assertEquals(
            "Da li da obrišem vožnju 1, Kozaračka 10? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        assertEquals(1, u.voznje.size)
    }

    @Test
    fun dugme_cenaImaPrednost() {
        reci("nova adresa kozaračka deset")
        sada += 5 * MINUT
        reciDugme("cena 450")
        assertEquals(450, u.voznje[0].cena)
        assertEquals(1, u.voznje.size)
    }

    @Test
    fun dugme_dokCekaCenu_nejasno_nijeAdresa() {
        reci("nova adresa kozaračka deset")
        u.pocniCenu()
        reciDugme("lalala")
        assertEquals(1, u.voznje.size)
        assertEquals("Nije jasno. Ponovite cenu.", govor.izgovoreno.last())
    }

    @Test
    fun dugme_adresaSaBrojem_radiKaoPre() {
        reciDugme("kralja petra petnaest")
        assertEquals("Kralja Petra 15", u.voznje[0].adresa)
    }

    @Test
    fun dugme_blokSaSlovom() {
        reciDugme("avnoj b7")
        assertEquals("Avnoj B7", u.voznje[0].adresa)
        assertEquals("Vožnja 1, Avnoj B7", govor.izgovoreno.last())
    }

    @Test
    fun stalnoSlusanje_blokSaSlovom_radiBezDugmeta() {
        reci("avnoj b7")
        assertEquals("Avnoj B7", u.voznje[0].adresa)
        assertEquals("Vožnja 1, Avnoj B7", govor.izgovoreno.last())
    }

    @Test
    fun stalnoSlusanje_novaVoznja_bezBroja() {
        reci("nova vožnja avnoj")
        assertEquals("Avnoj", u.voznje[0].adresa)
    }

    @Test
    fun ponovljenaAdresaBezBroja_jeMoguciDuplikat() {
        reciDugme("avnoj")
        sada += 1 * MINUT
        reciDugme("avnoj")
        assertTrue(u.cekaPotvrdu)
        assertFalse(u.voznje.size > 1)
    }
}
