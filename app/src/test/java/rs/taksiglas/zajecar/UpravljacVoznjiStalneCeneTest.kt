package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Lažno skladište koje pamti i cene sela. Sve ostalo prosleđuje običnom lažnom skladištu. */
class LazniSkladisteSaCenama(val osnova: LazniSkladiste = LazniSkladiste()) :
    Skladiste by osnova {

    val cene = mutableMapOf<String, Int>()

    override fun stalneCene(): Map<String, Int> = cene.toMap()

    override fun zapamtiCenu(kljuc: String, cena: Int) {
        cene[kljuc] = cena
    }
}

class UpravljacVoznjiStalneCeneTest {

    private val MINUT = 60_000L
    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var skladiste: LazniSkladisteSaCenama
    private lateinit var u: UpravljacVoznji

    @Before
    fun priprema() {
        sada = ZonedDateTime.of(2026, 12, 7, 22, 0, 0, 0, ZONA).toInstant().toEpochMilli()
        govor = LazniGovor()
        skladiste = LazniSkladisteSaCenama()
        u = UpravljacVoznji(govor, skladiste, { sada }, ZONA)
    }

    private fun reci(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost))
    }

    private fun reciDugme(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost, izDugmeta = true))
    }

    @Test
    fun prviPut_bezCene_pa_cenaSePamti() {
        reci("nova vožnja selo vrbica")
        assertEquals("Vožnja 1, Selo Vrbica", govor.izgovoreno.last())
        assertNull(u.voznje[0].cena)

        sada += 20 * MINUT
        reci("cena 800")
        assertEquals(800, u.voznje[0].cena)
        assertEquals(
            "Vožnja 1, Selo Vrbica, 800 dinara. Zapamćena cena za Selo Vrbica.",
            govor.izgovoreno.last()
        )
        assertEquals(800, skladiste.cene["selo vrbica"])
    }

    @Test
    fun drugiPut_cenaSeUpisujeOdmah() {
        reci("nova vožnja selo vrbica")
        sada += 20 * MINUT
        reci("cena 800")
        sada += 30 * MINUT
        reci("nova vožnja selo vrbica")

        assertEquals(2, u.voznje.size)
        assertEquals(800, u.voznje[1].cena)
        assertNull(u.voznje[1].vremeZavrsetka)
        assertEquals("Vožnja 2, Selo Vrbica, cena 800 dinara, upisano.", govor.izgovoreno.last())
        assertEquals(800, skladiste.osnova.ucitaj(u.oznakaSmene!!)[1].cena)
    }

    @Test
    fun saDugmetom_samoSelo() {
        skladiste.cene["selo vrbica"] = 800
        reciDugme("selo vrbica")
        assertEquals("Vožnja 1, Selo Vrbica, cena 800 dinara, upisano.", govor.izgovoreno.last())
        assertEquals(800, u.voznje[0].cena)
    }

    @Test
    fun promenaCene_menjaZapamcenu() {
        reci("nova vožnja selo vrbica")
        sada += 20 * MINUT
        reci("cena 800")
        sada += 30 * MINUT
        reci("nova vožnja selo vrbica")
        sada += 5 * MINUT
        reci("promeni cenu na 900")

        assertEquals(900, u.voznje[1].cena)
        assertEquals(
            "Vožnja 2, cena promenjena sa 800 na 900 dinara. Zapamćena cena za Selo Vrbica.",
            govor.izgovoreno.last()
        )
        assertEquals(900, skladiste.cene["selo vrbica"])
    }

    @Test
    fun blizakNaziv_dobijaZapamcenuCenu() {
        skladiste.cene["selo grljan"] = 600
        reci("nova vožnja selo grkljan")
        assertEquals(
            "Vožnja 1, Selo Grkljan, cena 600 dinara, upisano.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun obicnaAdresa_neDobijaCenu() {
        skladiste.cene["selo vrbica"] = 800
        reci("nova adresa kozaračka deset")
        assertEquals("Vožnja 1, Kozaračka 10", govor.izgovoreno.last())
        assertNull(u.voznje[0].cena)
        assertTrue(skladiste.cene.size == 1)
    }

    @Test
    fun obicnaAdresa_cenaSeNePamti() {
        reci("nova adresa kozaračka deset")
        sada += 20 * MINUT
        reci("cena 450")
        assertEquals("Vožnja 1, Kozaračka 10, 450 dinara", govor.izgovoreno.last())
        assertTrue(skladiste.cene.isEmpty())
    }

    @Test
    fun dugmeCena_preskaceVoznjuSaUnapredUpisanomCenom() {
        skladiste.cene["selo vrbica"] = 800
        reci("nova vožnja selo vrbica")
        sada += 5 * MINUT
        reci("nova adresa kozaračka deset")
        sada += 20 * MINUT
        u.pocniCenu()
        reci("petsto dinara")

        assertEquals(800, u.voznje[0].cena)
        assertEquals(500, u.voznje[1].cena)
        assertEquals("Vožnja 2, Kozaračka 10, 500 dinara", govor.izgovoreno.last())
    }

    @Test
    fun nepouzdano_trazi_potvrdu_pa_upisujeCenu() {
        skladiste.cene["selo vrbica"] = 800
        reci("nova vožnja selo vrbica", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertEquals(0, u.voznje.size)
        reci("da")
        assertFalse(u.cekaPotvrdu)
        assertEquals(800, u.voznje[0].cena)
        assertEquals("Vožnja 1, Selo Vrbica, cena 800 dinara, upisano.", govor.izgovoreno.last())
    }

    @Test
    fun greskaPriCuvanju_vozniaNijeSacuvana() {
        skladiste.cene["selo vrbica"] = 800
        skladiste.osnova.odbijUpis = true
        reci("nova vožnja selo vrbica")
        assertEquals(
            "Vožnja 1 je upisana, ali nije sačuvana. Proverite telefon.",
            govor.izgovoreno.last()
        )
    }

    @Test
    fun isteSeloUkratkomVremenu_jeMoguciDuplikat() {
        skladiste.cene["selo vrbica"] = 800
        reci("nova vožnja selo vrbica")
        sada += 1 * MINUT
        reci("nova vožnja selo vrbica")
        assertTrue(u.cekaPotvrdu)
        assertEquals(1, u.voznje.size)
    }
}
