package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiCenaTest {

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

    private fun dodajDveVoznje() {
        reci("nova adresa durmitorska šezdeset dva")
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
    }

    @Test
    fun cenaGlasom_idePrvuBezCene() {
        dodajDveVoznje()
        sada += 20 * MINUT
        reci("cena četiristo pedeset dinara")
        assertEquals(450, u.voznje[0].cena)
        assertNull(u.voznje[1].cena)
        assertEquals(sada, u.voznje[0].vremeZavrsetka)
        assertEquals(
            "Vožnja 1, Durmitorska 62, 450 dinara. Sledeća vožnja 2, Vardarska 3.",
            govor.izgovoreno.last()
        )
        assertEquals(450, skladiste.ucitaj(u.oznakaSmene!!)[0].cena)
    }

    @Test
    fun drugaCena_ideNaDruguVoznju() {
        dodajDveVoznje()
        reci("cena 450")
        reci("cena 300")
        assertEquals(300, u.voznje[1].cena)
        // Nema više vožnji bez cene, pa nema najave.
        assertEquals("Vožnja 2, Vardarska 3, 300 dinara", govor.izgovoreno.last())
    }

    @Test
    fun dugme_pa_samIznos() {
        dodajDveVoznje()
        u.pocniCenu()
        assertTrue(u.cekaCenu)
        reci("petsto dinara")
        assertEquals(500, u.voznje[0].cena)
        assertFalse(u.cekaCenu)
    }

    @Test
    fun samIznos_bezDugmeta_seIgnorise() {
        dodajDveVoznje()
        val broj = govor.izgovoreno.size
        reci("petsto dinara")
        assertNull(u.voznje[0].cena)
        assertEquals(broj, govor.izgovoreno.size)
    }

    @Test
    fun dugme_isteknePosleTridesetSekundi() {
        dodajDveVoznje()
        u.pocniCenu()
        sada += 31_000L
        assertFalse(u.cekaCenu)
        val broj = govor.izgovoreno.size
        reci("petsto dinara")
        assertNull(u.voznje[0].cena)
        assertEquals(broj, govor.izgovoreno.size)
    }

    @Test
    fun dugme_bezVoznjeBezCene_javlja() {
        u.pocniCenu()
        assertFalse(u.cekaCenu)
        assertEquals("Nema vožnje bez cene.", govor.izgovoreno.last())
    }

    @Test
    fun cenaZaIzabranuVoznju() {
        dodajDveVoznje()
        reci("vožnja dva cena 300")
        assertNull(u.voznje[0].cena)
        assertEquals(300, u.voznje[1].cena)
        assertEquals(
            "Vožnja 2, Vardarska 3, 300 dinara. Sledeća vožnja 1, Durmitorska 62.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun nepouzdanaCena_trazi_potvrdu_pa_da() {
        dodajDveVoznje()
        reci("cena 450", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertNull(u.voznje[0].cena)
        assertEquals("Da li je cena 450 dinara? Reci da ili ne.", govor.izgovoreno.last())
        reci("da")
        assertEquals(450, u.voznje[0].cena)
        assertFalse(u.cekaPotvrdu)
    }

    @Test
    fun nepouzdanaCena_ne_odbacuje() {
        dodajDveVoznje()
        reci("cena 450", 0.5f)
        reci("ne")
        assertNull(u.voznje[0].cena)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
    }

    @Test
    fun necijenaNaDesetice_trazi_potvrdu() {
        dodajDveVoznje()
        reci("cena 356")
        assertTrue(u.cekaPotvrdu)
        assertEquals("Da li je cena 356 dinara? Reci da ili ne.", govor.izgovoreno.last())
    }

    @Test
    fun potvrda_novaCena_zamenjujeStaru() {
        dodajDveVoznje()
        reci("cena 356")
        reci("cena trista pedeset")
        assertFalse(u.cekaPotvrdu)
        assertEquals(350, u.voznje[0].cena)
    }

    @Test
    fun ispravkaCene_govoriStaruINovu_ineMenjaKraj() {
        dodajDveVoznje()
        sada += 10 * MINUT
        reci("vožnja 1 cena 450")
        val kraj = u.voznje[0].vremeZavrsetka
        sada += 10 * MINUT
        reci("vožnja 1 cena 500")
        assertEquals(500, u.voznje[0].cena)
        assertEquals(kraj, u.voznje[0].vremeZavrsetka)
        assertEquals(
            "Vožnja 1, cena promenjena sa 450 na 500 dinara.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun nemaVoznjeBezCene_cenaGlasom() {
        dodajDveVoznje()
        reci("cena 450")
        reci("cena 300")
        reci("cena 250")
        assertEquals("Nema vožnje bez cene.", govor.izgovoreno.last())
    }

    @Test
    fun nepostojecaVoznja() {
        dodajDveVoznje()
        reci("vožnja devet cena 300")
        assertEquals("Ne postoji vožnja 9.", govor.izgovoreno.last())
    }

    @Test
    fun novaAdresa_prekidaCekanjeCene() {
        dodajDveVoznje()
        u.pocniCenu()
        reci("nova adresa nikole pašića pet")
        assertFalse(u.cekaCenu)
        assertEquals(3, u.voznje.size)
    }

    @Test
    fun nejasnaCena_traziPonavljanje() {
        dodajDveVoznje()
        reci("cena 5")
        assertEquals("Nije jasno. Ponovite cenu.", govor.izgovoreno.last())
        assertNull(u.voznje[0].cena)
    }

    @Test
    fun nejasnoDokCekaCenu_traziPonavljanje() {
        dodajDveVoznje()
        u.pocniCenu()
        reci("lalala")
        assertEquals("Nije jasno. Ponovite cenu.", govor.izgovoreno.last())
        assertTrue(u.cekaCenu)
    }

    @Test
    fun greskaPriCuvanjuCene_seGlasnoPrijavljuje() {
        dodajDveVoznje()
        skladiste.odbijUpis = true
        reci("cena 450")
        assertEquals(
            "Cena za vožnju 1 je upisana, ali nije sačuvana. Proverite telefon.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun cenaOstajeSacuvana_poNovomPokretanju() {
        dodajDveVoznje()
        reci("cena 450")
        val novi = UpravljacVoznji(govor, skladiste, { sada }, ZONA)
        assertEquals(450, novi.voznje[0].cena)
        assertTrue(novi.voznje[0].vremeZavrsetka != null)
    }
}
