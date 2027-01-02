package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** GPS adrese kod sela sa zapamćenom cenom: cena ostaje kao do sada, završni GPS se ne uzima sam. */
class UpravljacVoznjiGpsSelaTest {

    private val MINUT = 60_000L
    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var skladiste: LazniSkladisteSaCenama
    private lateinit var lokacija: LaznaLokacija
    private lateinit var u: UpravljacVoznji

    private val negde = MestoVozaca(43.90, 22.25, "Mostarska")

    @Before
    fun priprema() {
        sada = ZonedDateTime.of(2026, 12, 7, 22, 0, 0, 0, ZONA).toInstant().toEpochMilli()
        govor = LazniGovor()
        skladiste = LazniSkladisteSaCenama()
        lokacija = LaznaLokacija()
        u = UpravljacVoznji(govor, skladiste, { sada }, ZONA, lokacija = lokacija)
    }

    private fun reci(tekst: String) {
        u.naRezultat(Prepoznato(tekst, emptyList(), 0.95f))
    }

    /** Prvi put selo bez cene, pa cena: sistem zapamti cenu sela. */
    private fun nauciCenuSela() {
        reci("nova vožnja selo vrbica")
        lokacija.odgovori(negde)
        sada += 20 * MINUT
        reci("cena 800")
        lokacija.odgovori(MestoVozaca(43.95, 22.30, "Krajnja"))
        sada += 30 * MINUT
    }

    @Test
    fun prviPutSelo_cenaIdeKaoDoSada_aZavrsniGpsSeUzimaKaoKodObicneVoznje() {
        nauciCenuSela()
        val v = u.voznje[0]
        assertEquals(800, v.cena)
        assertEquals("Mostarska", v.startnaAdresa)
        assertEquals("Krajnja", v.zavrsnaAdresa)
        assertEquals(800, skladiste.cene["selo vrbica"])
    }

    @Test
    fun drugiPutSelo_cenaSeUpisujeOdmah_startGpsSeUzima_zavrsniNe() {
        nauciCenuSela()
        reci("nova vožnja selo vrbica")
        assertEquals(1, lokacija.cekaju.size)
        lokacija.odgovori(MestoVozaca(44.0, 22.0, "Hajduk Veljkova"))

        val druga = u.voznje[1]
        assertEquals(800, druga.cena)
        assertEquals("Selo Vrbica", druga.adresa)
        assertEquals("Hajduk Veljkova", druga.startnaAdresa)
        assertNull(druga.zavrsnaAdresa)
        assertNull(druga.krajLat)
        // Nijedan dodatni zahtev za završni GPS.
        assertEquals(0, lokacija.cekaju.size)
    }

    @Test
    fun gotovoPosleSela_upisujeKrajVremena_iZavrsnuAdresu() {
        nauciCenuSela()
        reci("nova vožnja selo vrbica")
        lokacija.odgovori(negde)
        val zahteva = lokacija.brojZahteva
        sada += 15 * MINUT
        reci("gotovo")

        assertEquals(sada, u.voznje[1].vremeZavrsetka)
        assertEquals(zahteva + 1, lokacija.brojZahteva)
        lokacija.odgovori(MestoVozaca(44.0, 22.0, "Krajnja"))
        assertEquals("Krajnja", u.voznje[1].zavrsnaAdresa)
    }

    @Test
    fun ponistavanjeSela_vracaCenuSelaIBrisePodatke_bezOstecenjaDrugeVoznje() {
        nauciCenuSela()
        reci("nova vožnja selo vrbica")
        lokacija.odgovori(negde)
        reci("poništi")

        assertEquals(1, u.voznje.size)
        assertEquals("Mostarska", u.voznje[0].startnaAdresa)
        assertEquals("Krajnja", u.voznje[0].zavrsnaAdresa)
        assertEquals(800, u.voznje[0].cena)
    }
}
