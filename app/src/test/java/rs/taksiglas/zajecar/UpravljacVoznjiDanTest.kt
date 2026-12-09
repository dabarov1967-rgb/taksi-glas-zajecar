package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpravljacVoznjiDanTest {

    private val MINUT = 60_000L
    private val SAT = 60L * MINUT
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

    /** Dve vožnje, prvoj je upisana cena 450, a druga je bez cene. */
    private fun dveVoznjeJednaSaCenom() {
        reci("nova adresa durmitorska šezdeset dva")
        sada += 5 * MINUT
        reci("cena 450")
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
    }

    @Test
    fun zavrsiDan_pita_sa_zbirom_iUpozorenjem() {
        dveVoznjeJednaSaCenom()
        reci("završi dan")
        assertTrue(u.cekaPotvrdu)
        assertEquals(2, u.voznje.size)
        assertEquals(
            "Da li da završim dan? Vožnji 2, ukupno 450 dinara. Bez cene: 1. Reci da ili ne.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun zavrsiDan_svePlacene_bezUpozorenja() {
        reci("nova adresa durmitorska šezdeset dva")
        reci("cena 450")
        reci("završi dan")
        assertEquals(
            "Da li da završim dan? Vožnji 1, ukupno 450 dinara. Reci da ili ne.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun zavrsiDan_da_zatvaraDan() {
        dveVoznjeJednaSaCenom()
        val staraOznaka = u.oznakaSmene!!
        reci("završi dan")
        reci("da")
        assertFalse(u.cekaPotvrdu)
        assertEquals(0, u.voznje.size)
        assertNull(u.oznakaSmene)
        assertNull(skladiste.trenutnaSmena)
        assertEquals("Dan je završen. Vožnji 2, ukupno 450 dinara.", govor.izgovoreno.last())
        assertEquals(2, skladiste.ucitaj(staraOznaka).size)
    }

    @Test
    fun zavrsiDan_ne_nistaSeNeMenja() {
        dveVoznjeJednaSaCenom()
        reci("završi dan")
        reci("ne")
        assertEquals(2, u.voznje.size)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
        assertTrue(u.oznakaSmene != null)
    }

    @Test
    fun zavrsiDan_praznDan() {
        reci("završi dan")
        assertFalse(u.cekaPotvrdu)
        assertEquals("Nema vožnji u ovom danu.", govor.izgovoreno.last())
    }

    @Test
    fun noviDan_pocinjeOdJedan_astariOstaje() {
        dveVoznjeJednaSaCenom()
        val staraOznaka = u.oznakaSmene!!
        reci("zatvori dan")
        reci("da")
        sada += 1 * SAT
        reci("nova adresa kozaračka deset")
        assertEquals(listOf(1), u.voznje.map { it.broj })
        assertEquals("Vožnja 1, Kozaračka 10", govor.izgovoreno.last())
        assertTrue(u.oznakaSmene != staraOznaka)
        assertEquals(2, skladiste.ucitaj(staraOznaka).size)
        assertEquals(1, skladiste.ucitaj(u.oznakaSmene!!).size)
    }

    @Test
    fun posleZatvaranja_novoPokretanje_pocinjePrazno() {
        dveVoznjeJednaSaCenom()
        reci("završi dan")
        reci("da")
        val novi = UpravljacVoznji(govor, skladiste, { sada }, ZONA)
        assertEquals(0, novi.voznje.size)
        assertNull(novi.oznakaSmene)
    }

    @Test
    fun dugme_pocniZavrsetakDana_radiKaoGlas() {
        dveVoznjeJednaSaCenom()
        u.pocniZavrsetakDana()
        assertTrue(u.cekaPotvrdu)
        reci("da")
        assertEquals(0, u.voznje.size)
    }

    @Test
    fun nejasanOdgovor_trazi_daIliNe() {
        dveVoznjeJednaSaCenom()
        reci("završi dan")
        reci("lalala")
        assertTrue(u.cekaPotvrdu)
        assertEquals("Reci da ili ne.", govor.izgovoreno.last())
    }
}
