package rs.taksiglas.zajecar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StalneCeneTest {

    // ---- ključ ----

    @Test
    fun kljuc_selo() {
        assertEquals("selo vrbica", StalneCene.kljuc("Selo Vrbica"))
        assertEquals("selo grljan", StalneCene.kljuc("selo Grljan"))
    }

    @Test
    fun kljuc_ignorisePoslednjiBroj() {
        assertEquals("selo vrbica", StalneCene.kljuc("Selo Vrbica 12"))
        assertEquals("selo vrbica", StalneCene.kljuc("Selo Vrbica B7"))
    }

    @Test
    fun kljuc_viseReci() {
        assertEquals("selo gornja bela reka", StalneCene.kljuc("Selo Gornja Bela Reka"))
    }

    @Test
    fun kljuc_bezKvacica() {
        assertEquals("selo djurdjevo", StalneCene.kljuc("Selo Đurđevo"))
    }

    @Test
    fun kljuc_nijeSelo_jeNull() {
        assertNull(StalneCene.kljuc("Selo"))
        assertNull(StalneCene.kljuc("Vrbica"))
        assertNull(StalneCene.kljuc("Kozaračka 10"))
        assertNull(StalneCene.kljuc("Selo 12"))
        assertNull(StalneCene.kljuc(""))
    }

    // ---- razdaljina ----

    @Test
    fun razdaljina_osnovno() {
        assertEquals(0, StalneCene.razdaljina("vrbica", "vrbica"))
        assertEquals(1, StalneCene.razdaljina("vrbica", "vrbice"))
        assertEquals(1, StalneCene.razdaljina("vrbica", "vrbicaa"))
        assertEquals(1, StalneCene.razdaljina("grljan", "grkljan"))
        assertEquals(3, StalneCene.razdaljina("", "abc"))
        assertEquals(3, StalneCene.razdaljina("abc", ""))
    }

    // ---- traženje ----

    @Test
    fun nadji_tacanKljuc() {
        assertEquals(800, StalneCene.nadji(mapOf("selo vrbica" to 800), "selo vrbica"))
    }

    @Test
    fun nadji_jednaGreskaUSlovu() {
        assertEquals(800, StalneCene.nadji(mapOf("selo vrbica" to 800), "selo vrbice"))
        assertEquals(600, StalneCene.nadji(mapOf("selo grkljan" to 600), "selo grljan"))
    }

    @Test
    fun nadji_previseRazlicito_jeNull() {
        assertNull(StalneCene.nadji(mapOf("selo vrbica" to 800), "selo vrbovo"))
    }

    @Test
    fun nadji_kratkoIme_bezTolerancije() {
        assertNull(StalneCene.nadji(mapOf("selo brza" to 500), "selo brzo"))
        assertEquals(500, StalneCene.nadji(mapOf("selo brza" to 500), "selo brza"))
    }

    @Test
    fun nadji_praznoZapamceno_jeNull() {
        assertNull(StalneCene.nadji(emptyMap(), "selo vrbica"))
    }
}
