package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiIspravkeTest {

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

    private fun dodajTriVoznje() {
        reci("nova adresa durmitorska šezdeset dva")
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
        sada += 5 * MINUT
        reci("nova adresa timočka dva")
    }

    // ---- promena cene ----

    @Test
    fun promeniCenu_poslednjojVoznjiSaCenom() {
        dodajTriVoznje()
        sada += 5 * MINUT
        reci("cena 450")
        sada += 5 * MINUT
        reci("cena 300")
        sada += 5 * MINUT
        reci("promeni cenu na 500")
        assertEquals(450, u.voznje[0].cena)
        assertEquals(500, u.voznje[1].cena)
        assertEquals(
            "Vožnja 2, cena promenjena sa 300 na 500 dinara.",
            govor.izgovoreno.last()
        )
        assertEquals(500, skladiste.ucitaj(u.oznakaSmene!!)[1].cena)
    }

    @Test
    fun promeniCenu_izabraneVoznje() {
        dodajTriVoznje()
        reci("cena 450")
        reci("promeni cenu vožnje jedan na 600")
        assertEquals(600, u.voznje[0].cena)
        assertEquals(
            "Vožnja 1, cena promenjena sa 450 na 600 dinara.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun promeniCenu_bezIjedneCene() {
        dodajTriVoznje()
        reci("promeni cenu na 500")
        assertEquals("Nema vožnje sa cenom.", govor.izgovoreno.last())
    }

    @Test
    fun promeniCenu_nezaokruzena_trazi_potvrdu() {
        dodajTriVoznje()
        reci("cena 450")
        reci("promeni cenu na 356")
        assertTrue(u.cekaPotvrdu)
        assertEquals(
            "Da li je cena 356 dinara za vožnju 1? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertEquals(356, u.voznje[0].cena)
    }

    // ---- brisanje ----

    @Test
    fun obrisiPoslednju_trazi_potvrdu_pa_da() {
        dodajTriVoznje()
        reci("obriši poslednju vožnju")
        assertTrue(u.cekaPotvrdu)
        assertEquals(3, u.voznje.size)
        assertEquals(
            "Da li da obrišem vožnju 3, Timočka 2? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertFalse(u.cekaPotvrdu)
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
        assertEquals("Vožnja 3, Timočka 2 je obrisana.", govor.izgovoreno.last())
        assertEquals(2, skladiste.ucitaj(u.oznakaSmene!!).size)
    }

    @Test
    fun obrisi_ne_nijeObrisano() {
        dodajTriVoznje()
        reci("obriši poslednju vožnju")
        reci("ne")
        assertEquals(3, u.voznje.size)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
    }

    @Test
    fun obrisiIzabranu() {
        dodajTriVoznje()
        reci("obriši vožnju dva")
        assertEquals(
            "Da li da obrišem vožnju 2, Vardarska 3? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        // Brojevi se poravnavaju: bivša vožnja 3 postaje 2.
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
        assertEquals("Timočka 2", u.voznje[1].adresa)
        assertEquals(listOf(1, 2), skladiste.ucitaj(u.oznakaSmene!!).map { it.broj })
    }

    @Test
    fun obrisi_praznRed() {
        reci("obriši poslednju vožnju")
        assertEquals("Nema vožnji za brisanje.", govor.izgovoreno.last())
    }

    @Test
    fun obrisi_nepostojecu() {
        dodajTriVoznje()
        reci("obriši vožnju devet")
        assertEquals("Ne postoji vožnja 9.", govor.izgovoreno.last())
        assertFalse(u.cekaPotvrdu)
    }

    @Test
    fun posleBrisanjaPoslednje_brojSeKoristiPonovo() {
        dodajTriVoznje()
        reci("obriši poslednju vožnju")
        reci("da")
        sada += 10 * MINUT
        reci("nova adresa nikole pašića pet")
        assertEquals(listOf(1, 2, 3), u.voznje.map { it.broj })
        assertEquals("Vožnja 3, Nikole Pašića 5", govor.izgovoreno.last())
        assertEquals(listOf(1, 2, 3), skladiste.ucitaj(u.oznakaSmene!!).map { it.broj })
    }

    @Test
    fun obrisi_greskaPriCuvanju_nijeObrisano() {
        dodajTriVoznje()
        reci("obriši poslednju vožnju")
        skladiste.odbijUpis = true
        reci("da")
        assertEquals(3, u.voznje.size)
        assertEquals("Vožnja 3 nije obrisana. Proverite telefon.", govor.izgovoreno.last())
    }

    // ---- ispravka adrese ----

    @Test
    fun ispraviPoslednjuAdresu() {
        dodajTriVoznje()
        reci("ispravi poslednju adresu")
        assertTrue(u.cekaPotvrdu)
        assertEquals("Vožnja 3, Timočka 2. Reci novu adresu.", govor.izgovoreno.last())
        reci("kozaračka deset")
        assertFalse(u.cekaPotvrdu)
        assertEquals("Kozaračka 10", u.voznje[2].adresa)
        assertEquals("Vožnja 3, nova adresa Kozaračka 10", govor.izgovoreno.last())
        assertEquals("Kozaračka 10", skladiste.ucitaj(u.oznakaSmene!!)[2].adresa)
    }

    @Test
    fun ispraviAdresuIzabraneVoznje() {
        dodajTriVoznje()
        reci("ispravi adresu vožnje dva")
        assertEquals("Vožnja 2, Vardarska 3. Reci novu adresu.", govor.izgovoreno.last())
        reci("nova adresa kozaračka deset")
        assertEquals("Kozaračka 10", u.voznje[1].adresa)
        assertEquals("Timočka 2", u.voznje[2].adresa)
    }

    @Test
    fun ispraviAdresu_nepouzdana_trazi_potvrdu() {
        dodajTriVoznje()
        reci("ispravi poslednju adresu")
        reci("kozaračka deset", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertEquals("Timočka 2", u.voznje[2].adresa)
        assertEquals(
            "Da li je tačno: Kozaračka 10? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertEquals("Kozaračka 10", u.voznje[2].adresa)
    }

    @Test
    fun ispraviAdresu_nejasno_traziPonavljanje() {
        dodajTriVoznje()
        reci("ispravi poslednju adresu")
        reci("lalala")
        assertTrue(u.cekaPotvrdu)
        assertEquals("Nije jasno. Ponovite adresu.", govor.izgovoreno.last())
    }

    @Test
    fun ispraviAdresu_odustani() {
        dodajTriVoznje()
        reci("ispravi poslednju adresu")
        reci("ne")
        assertFalse(u.cekaPotvrdu)
        assertEquals("Timočka 2", u.voznje[2].adresa)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
    }

    @Test
    fun ispraviAdresu_praznRed() {
        reci("ispravi poslednju adresu")
        assertEquals("Nema vožnji za ispravku.", govor.izgovoreno.last())
    }

    @Test
    fun ispraviAdresu_nepostojecaVoznja() {
        dodajTriVoznje()
        reci("ispravi adresu vožnje devet")
        assertEquals("Ne postoji vožnja 9.", govor.izgovoreno.last())
        assertFalse(u.cekaPotvrdu)
    }
}
