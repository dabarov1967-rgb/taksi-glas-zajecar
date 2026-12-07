package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizacijaTekstaTest {

    // ---- ćirilica u latinicu ----

    @Test
    fun cirilicaUlatinicu_obicnaAdresa() {
        assertEquals("Kralja Petra 15", TekstLatinica.izCirilice("Краља Петра 15"))
    }

    @Test
    fun cirilicaUlatinicu_posebnaSlova() {
        assertEquals("Njegoševa", TekstLatinica.izCirilice("Његошева"))
        assertEquals("Đorđe", TekstLatinica.izCirilice("Ђорђе"))
        assertEquals("Džon", TekstLatinica.izCirilice("Џон"))
    }

    @Test
    fun latinicaOstajeIsta() {
        assertEquals("Zaječar 19000", TekstLatinica.izCirilice("Zaječar 19000"))
    }

    // ---- čišćenje teksta ----

    @Test
    fun ocisti_uklanjaInterpunkcijuIRazmake() {
        assertEquals(
            "Nova adresa Kralja Petra 15",
            TekstLatinica.ocisti("  Nova   adresa,  Kralja Petra 15!  ")
        )
    }

    @Test
    fun ocisti_tackaUBrojuHiljada() {
        assertEquals("1500 dinara", TekstLatinica.ocisti("1.500 dinara"))
    }

    @Test
    fun ocisti_tackaPosleReci() {
        assertEquals("Cena 450 din", TekstLatinica.ocisti("Cena 450 din."))
    }

    // ---- poređenje bez kvačica ----

    @Test
    fun bezDijakritika_svaSlova() {
        assertEquals(
            "sumadijska djordje cacak cuprija zabari",
            TekstLatinica.bezDijakritika("Šumadijska Đorđe Čačak Ćuprija Žabari")
        )
    }

    // ---- brojevi rečima ----

    @Test
    fun brojevi_dvadesetCetiri() {
        assertEquals("24", BrojeviRecima.zameniBrojeveRecima("dvadeset četiri"))
    }

    @Test
    fun brojevi_cetiristoPedeset() {
        assertEquals("450", BrojeviRecima.zameniBrojeveRecima("četiristo pedeset"))
    }

    @Test
    fun brojevi_petsto() {
        assertEquals("500", BrojeviRecima.zameniBrojeveRecima("petsto"))
    }

    @Test
    fun brojevi_sto() {
        assertEquals("100", BrojeviRecima.zameniBrojeveRecima("sto"))
    }

    @Test
    fun brojevi_petnaest() {
        assertEquals("15", BrojeviRecima.zameniBrojeveRecima("petnaest"))
    }

    @Test
    fun brojevi_trista_sezdeset_pet() {
        assertEquals("365", BrojeviRecima.zameniBrojeveRecima("trista šezdeset pet"))
    }

    @Test
    fun brojevi_hiljadu_petsto() {
        assertEquals("1500", BrojeviRecima.zameniBrojeveRecima("hiljadu petsto"))
    }

    @Test
    fun brojevi_hiljadu_i_petsto() {
        assertEquals("1500", BrojeviRecima.zameniBrojeveRecima("hiljadu i petsto"))
    }

    @Test
    fun brojevi_dveHiljade() {
        assertEquals("2000", BrojeviRecima.zameniBrojeveRecima("dve hiljade"))
    }

    @Test
    fun brojevi_dveHiljadePetstoDvadeset() {
        assertEquals(
            "2520",
            BrojeviRecima.zameniBrojeveRecima("dve hiljade petsto dvadeset")
        )
    }

    @Test
    fun brojevi_desetHiljada() {
        assertEquals("10000", BrojeviRecima.zameniBrojeveRecima("deset hiljada"))
    }

    @Test
    fun brojevi_nula() {
        assertEquals("0", BrojeviRecima.zameniBrojeveRecima("nula"))
    }

    @Test
    fun brojevi_bezKvacica() {
        assertEquals("4", BrojeviRecima.zameniBrojeveRecima("cetiri"))
    }

    @Test
    fun brojevi_velikoSlovo() {
        assertEquals("60", BrojeviRecima.zameniBrojeveRecima("Šezdeset"))
    }

    @Test
    fun brojevi_dvaBrojaZaredNisuSpojena() {
        assertEquals("1 1", BrojeviRecima.zameniBrojeveRecima("jedan jedan"))
    }

    @Test
    fun brojevi_urecenici_adresa() {
        assertEquals(
            "Kralja Petra 15",
            BrojeviRecima.zameniBrojeveRecima("Kralja Petra petnaest")
        )
        assertEquals(
            "Bulevar oslobođenja 60",
            BrojeviRecima.zameniBrojeveRecima("Bulevar oslobođenja šezdeset")
        )
    }

    @Test
    fun brojevi_urecenici_cena() {
        assertEquals(
            "cena 450 dinara",
            BrojeviRecima.zameniBrojeveRecima("cena četristo pedeset dinara")
        )
    }

    @Test
    fun brojevi_tekstBezBrojeva() {
        assertEquals("nova adresa", BrojeviRecima.zameniBrojeveRecima("nova adresa"))
    }

    @Test
    fun brojevi_cifreOstajuIste() {
        assertEquals("cena 450 dinara", BrojeviRecima.zameniBrojeveRecima("cena 450 dinara"))
    }
}
