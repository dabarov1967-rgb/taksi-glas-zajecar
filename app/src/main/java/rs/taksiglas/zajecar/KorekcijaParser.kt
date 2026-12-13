package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KorekcijaParserTest {

    private fun k(tekst: String): Korekcija? = KorekcijaParser.razumi(tekst)

    // ---- promena cene ----

    @Test
    fun promeniCenu_cifrom() {
        assertEquals(Korekcija.PromeniCenu(500, null), k("promeni cenu na 500"))
    }

    @Test
    fun promeniCenu_recimaSaDinarima() {
        assertEquals(Korekcija.PromeniCenu(500, null), k("promeni cenu na petsto dinara"))
    }

    @Test
    fun promeniCenu_zaIzabranuVoznju() {
        assertEquals(
            Korekcija.PromeniCenu(450, 3),
            k("Promeni cenu vožnje tri na četiristo pedeset")
        )
    }

    @Test
    fun promeniCenu_zaIzabranuVoznju_bezNa() {
        assertEquals(Korekcija.PromeniCenu(500, 2), k("promeni cenu vožnje 2 petsto"))
    }

    @Test
    fun ispraviCenu() {
        assertEquals(Korekcija.PromeniCenu(300, null), k("ispravi cenu na 300"))
    }

    @Test
    fun promeniCenu_izvanOpsega_nijeJasno() {
        assertNull(k("promeni cenu na 5"))
        assertNull(k("promeni cenu na 30000"))
    }

    @Test
    fun promeniCenu_bezIznosa_nijeJasno() {
        assertNull(k("promeni cenu"))
        assertNull(k("promeni cenu na"))
    }

    // ---- brisanje ----

    @Test
    fun obrisiPoslednjuVoznju() {
        assertEquals(Korekcija.ObrisiVoznju(null), k("obriši poslednju vožnju"))
    }

    @Test
    fun obrisiPoslednjuVoznju_cirilica() {
        assertEquals(Korekcija.ObrisiVoznju(null), k("обриши последњу вожњу"))
    }

    @Test
    fun obrisiVoznjuSaBrojem() {
        assertEquals(Korekcija.ObrisiVoznju(3), k("obriši vožnju tri"))
        assertEquals(Korekcija.ObrisiVoznju(2), k("izbriši vožnju 2"))
    }

    @Test
    fun obrisi_nepotpuno_nijeJasno() {
        assertNull(k("obriši"))
        assertNull(k("obriši vožnju"))
        assertNull(k("obriši poslednju"))
        assertNull(k("obriši poslednju vožnju tri"))
    }

    // ---- ispravka adrese ----

    @Test
    fun ispraviPoslednjuAdresu() {
        assertEquals(Korekcija.IspraviAdresu(null), k("ispravi poslednju adresu"))
    }

    @Test
    fun ispraviAdresu_bezReciPoslednju() {
        assertEquals(Korekcija.IspraviAdresu(null), k("ispravi adresu"))
    }

    @Test
    fun ispraviAdresuIzabraneVoznje() {
        assertEquals(Korekcija.IspraviAdresu(2), k("promeni adresu vožnje dva"))
    }

    @Test
    fun ispraviAdresu_saVisakomReci_nijeJasno() {
        assertNull(k("ispravi poslednju adresu kralja petra 15"))
    }

    // ---- ovo nije ispravka ----

    @Test
    fun adresa_nijeIspravka() {
        assertNull(k("nova adresa kralja petra 15"))
        assertNull(k("kralja petra petnaest"))
    }

    @Test
    fun cena_nijeIspravka() {
        assertNull(k("cena 450"))
        assertNull(k("petsto dinara"))
    }

    @Test
    fun obicanGovor_nijeIspravka() {
        assertNull(k("dobar dan"))
        assertNull(k(""))
    }

    @Test
    fun promeniCenu_samoBrojVoznje_traziNovuCenu() {
        assertEquals(Korekcija.TraziCenuZaVoznju(3), k("promeni cenu vožnja tri"))
        assertEquals(Korekcija.TraziCenuZaVoznju(3), k("promeni cenu vožnje 3"))
    }

    @Test
    fun promeniCenu_saReciZa_brojIUVoznji() {
        assertEquals(Korekcija.PromeniCenu(450, 3), k("promeni cenu za vožnju 3 na 450"))
        assertEquals(Korekcija.PromeniCenu(450, 3), k("promeni cenu vožnje broj 3 na 450"))
        assertEquals(Korekcija.PromeniCenu(450, 3), k("promeni cenu u vožnji 3 na 450"))
        assertEquals(Korekcija.PromeniCenu(500, 3), k("promeni cenu vožnja tri na pet stotina"))
    }

    @Test
    fun promeniKraj_sipaZaIBroj() {
        assertEquals(Korekcija.PromeniKraj(3, 14, 30), k("promeni kraj za vožnju 3 na 14 30"))
        assertEquals(Korekcija.PromeniKraj(3, 14, 30), k("promeni kraj vožnje broj 3 na 14 30"))
    }

    @Test
    fun brisanje_saReciBroj() {
        assertEquals(Korekcija.ObrisiVoznju(3), k("obriši vožnju broj 3"))
    }

    @Test
    fun navigacija_saBrojemVoznje() {
        assertEquals(Korekcija.Navigacija(3), k("navigacija vožnja tri"))
        assertEquals(Korekcija.Navigacija(3), k("navigacija vožnja 3"))
        assertEquals(Korekcija.Navigacija(3), k("navigacija za vožnju 3"))
        assertEquals(Korekcija.Navigacija(3), k("navigacija do vožnje broj 3"))
        assertEquals(Korekcija.Navigacija(2), k("navigiraj vožnja dva"))
    }

    @Test
    fun navigacija_bezBroja_jePoslednja() {
        assertEquals(Korekcija.Navigacija(null), k("navigacija"))
        assertEquals(Korekcija.Navigacija(null), k("navigacija poslednja vožnja"))
        assertEquals(Korekcija.Navigacija(null), k("navigacija do poslednje vožnje"))
    }

    @Test
    fun navigacija_nejasno_null() {
        assertNull(k("navigacija vožnja"))
        assertNull(k("navigacija durmitorska 62"))
    }
}
