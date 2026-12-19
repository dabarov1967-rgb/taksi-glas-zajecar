package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LazniGovor : Govor {
    val izgovoreno = mutableListOf<String>()
    override fun reci(tekst: String) {
        izgovoreno.add(tekst)
    }
}

open class LazniSkladiste : Skladiste {
    val voznje = mutableMapOf<String, MutableList<Voznja>>()
    var trenutnaSmena: SmenaStanje? = null
    var odbijUpis = false

    override fun ucitaj(oznakaSmene: String): List<Voznja> {
        return voznje[oznakaSmene]?.toList() ?: emptyList()
    }

    override fun dodaj(oznakaSmene: String, voznja: Voznja): Boolean {
        if (odbijUpis) return false
        voznje.getOrPut(oznakaSmene) { mutableListOf() }.add(voznja)
        return true
    }

    override fun azuriraj(oznakaSmene: String, voznja: Voznja): Boolean {
        if (odbijUpis) return false
        val lista = voznje[oznakaSmene] ?: return false
        val indeks = lista.indexOfFirst { it.broj == voznja.broj }
        if (indeks < 0) return false
        lista[indeks] = voznja
        return true
    }

    override fun obrisi(oznakaSmene: String, broj: Int): Boolean {
        if (odbijUpis) return false
        val lista = voznje[oznakaSmene] ?: return false
        return lista.removeAll { it.broj == broj }
    }

    override fun ucitajSmenu(): SmenaStanje? = trenutnaSmena

    override fun sacuvajSmenu(smena: SmenaStanje?) {
        trenutnaSmena = smena
    }
}

/** Skladište sa dve smene (1 i 2), kao u aplikaciji. */
class LazniSkladisteSaDveSmene : LazniSkladiste() {
    private val smene = arrayOfNulls<SmenaStanje>(3)
    private var aktivna: Int? = null

    override fun ucitajSmenu(): SmenaStanje? = aktivna?.let { smene[it] }

    override fun sacuvajSmenu(smena: SmenaStanje?) {
        if (smena == null) {
            aktivna?.let { smene[it] = null }
            aktivna = null
            return
        }
        val slot = aktivna ?: (if (smene[1] == null) 1 else 2)
        smene[slot] = smena
        aktivna = slot
    }

    override fun slotSmene(slot: Int): SmenaStanje? = smene[slot]

    override fun sacuvajSlot(slot: Int, smena: SmenaStanje?) {
        smene[slot] = smena
    }

    override fun aktivniSlot(): Int? = aktivna

    override fun postaviAktivniSlot(slot: Int?) {
        aktivna = slot
    }
}

class UpravljacVoznjiTest {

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
        u = napravi()
    }

    private fun napravi(): UpravljacVoznji {
        return UpravljacVoznji(govor, skladiste, { sada }, ZONA)
    }

    private fun reci(tekst: String, pouzdanost: Float? = 0.95f) {
        u.naRezultat(Prepoznato(tekst, emptyList(), pouzdanost))
    }

    @Test
    fun novaAdresa_upisujeVoznjuIGovori() {
        reci("nova adresa kralja petra petnaest")
        assertEquals(1, u.voznje.size)
        assertEquals("Kralja Petra 15", u.voznje[0].adresa)
        assertEquals("Vožnja 1, Kralja Petra 15", govor.izgovoreno.last())
        assertEquals(1, skladiste.ucitaj(u.oznakaSmene!!).size)
    }

    @Test
    fun dveAdrese_dobijajuBrojeve1i2() {
        reci("nova adresa kralja petra petnaest")
        sada += 10 * MINUT
        reci("nova adresa nikole pašića dvadeset četiri a")
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
        assertEquals("Vožnja 2, Nikole Pašića 24A", govor.izgovoreno.last())
    }

    @Test
    fun nepouzdanoPrepoznavanje_trazi_potvrdu_pa_da() {
        reci("nova adresa kralja petra petnaest", 0.5f)
        assertTrue(u.cekaPotvrdu)
        assertEquals(0, u.voznje.size)
        assertEquals(
            "Da li je tačno: Kralja Petra 15? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertFalse(u.cekaPotvrdu)
        assertEquals(1, u.voznje.size)
        assertEquals("Vožnja 1, Kralja Petra 15", govor.izgovoreno.last())
    }

    @Test
    fun nepouzdanoPrepoznavanje_ne_odbacuje() {
        reci("nova adresa kralja petra petnaest", 0.5f)
        reci("ne")
        assertFalse(u.cekaPotvrdu)
        assertEquals(0, u.voznje.size)
        assertEquals("U redu, odbačeno.", govor.izgovoreno.last())
    }

    @Test
    fun duplikat_pita_pa_da_dodaje() {
        reci("nova adresa kralja petra petnaest")
        sada += 1 * MINUT
        reci("nova adresa kralja petra petnaest")
        assertTrue(u.cekaPotvrdu)
        assertEquals(1, u.voznje.size)
        assertEquals(
            "Adresa je već upisana kao vožnja 1. Da li da je upišem ponovo? Reci da ili ne.",
            govor.izgovoreno.last()
        )
        reci("da")
        assertEquals(2, u.voznje.size)
        assertEquals("Vožnja 2, Kralja Petra 15", govor.izgovoreno.last())
    }

    @Test
    fun duplikat_ne_nijeDodat() {
        reci("nova adresa kralja petra petnaest")
        sada += 1 * MINUT
        reci("nova adresa kralja petra petnaest")
        reci("ne")
        assertEquals(1, u.voznje.size)
        assertFalse(u.cekaPotvrdu)
    }

    @Test
    fun cekanje_tudjiGovor_trazi_daIliNe() {
        reci("nova adresa kralja petra petnaest", 0.5f)
        reci("lalala")
        assertTrue(u.cekaPotvrdu)
        assertEquals("Reci da ili ne.", govor.izgovoreno.last())
    }

    @Test
    fun cekanje_novaAdresa_zamenjujeStaru() {
        reci("nova adresa kralja petra petnaest", 0.5f)
        reci("nova adresa nikole pasica pet")
        assertFalse(u.cekaPotvrdu)
        assertEquals(1, u.voznje.size)
        assertEquals("Nikole Pasica 5", u.voznje[0].adresa)
    }

    @Test
    fun obicanGovor_seIgnorise() {
        reci("dobar dan svima")
        assertEquals(0, u.voznje.size)
        assertTrue(govor.izgovoreno.isEmpty())
    }

    @Test
    fun samoNovaAdresa_trazi_ponavljanje() {
        reci("nova adresa")
        assertEquals(0, u.voznje.size)
        assertEquals("Nije jasno. Ponovite adresu.", govor.izgovoreno.last())
    }

    @Test
    fun smena_prelaziPreko_ponoci() {
        reci("nova adresa kralja petra petnaest")
        sada += 4 * SAT
        reci("nova adresa nikole pasica pet")
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
        assertEquals("2026-12-07 22:00", skladiste.trenutnaSmena!!.oznaka)
        assertEquals(2, skladiste.ucitaj("2026-12-07 22:00").size)
    }

    @Test
    fun smena_posle_trinaest_sati_ostaje_ista_dok_se_ne_zavrsi_dan() {
        reci("nova adresa kralja petra petnaest")
        sada += 13 * SAT
        reci("nova adresa nikole pasica pet")
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
        assertEquals("2026-12-07 22:00", skladiste.trenutnaSmena!!.oznaka)
        assertEquals(2, skladiste.ucitaj("2026-12-07 22:00").size)
    }

    @Test
    fun pokretanje_ucitavaPostojeceVoznje_inastavljaBrojanje() {
        val smena = SmenaStanje("2026-12-07 22:00", sada)
        skladiste.trenutnaSmena = smena
        skladiste.dodaj(smena.oznaka, Voznja(1, "Kralja Petra 15", 450, sada, null))
        u = napravi()
        assertEquals(1, u.voznje.size)
        sada += 10 * MINUT
        reci("nova adresa nikole pasica pet")
        assertEquals(listOf(1, 2), u.voznje.map { it.broj })
    }

    @Test
    fun greskaPriCuvanju_seGlasnoPrijavljuje() {
        skladiste.odbijUpis = true
        reci("nova adresa kralja petra petnaest")
        assertEquals(
            "Vožnja 1 je upisana, ali nije sačuvana. Proverite telefon.",
            govor.izgovoreno.last()
        )
    }

    private fun saDveSmene(): LazniSkladisteSaDveSmene {
        val dve = LazniSkladisteSaDveSmene()
        skladiste = dve
        u = napravi()
        return dve
    }

    @Test
    fun dveSmene_imajuSvojeVoznje() {
        val dve = saDveSmene()
        u.udjiUSmenu(1)
        reci("nova adresa kralja petra petnaest")
        sada += 10 * MINUT
        u.udjiUSmenu(2)
        assertEquals(2, u.aktivnaSmena())
        assertEquals(0, u.voznje.size)
        reci("nova adresa nikole pašića dvadeset četiri a")
        assertEquals(1, u.voznje.size)
        assertEquals("Nikole Pašića 24A", u.voznje[0].adresa)
        assertTrue(dve.slotSmene(1)!!.oznaka != dve.slotSmene(2)!!.oznaka)
        u.udjiUSmenu(1)
        assertEquals(1, u.aktivnaSmena())
        assertEquals(1, u.voznje.size)
        assertEquals("Kralja Petra 15", u.voznje[0].adresa)
    }

    @Test
    fun zavrsiDan_zatvaraSamoSmenuKojaRadi() {
        val dve = saDveSmene()
        u.udjiUSmenu(1)
        reci("nova adresa kralja petra petnaest")
        sada += 10 * MINUT
        u.udjiUSmenu(2)
        reci("nova adresa nikole pašića dvadeset četiri a")
        u.zavrsiDanDugmetom()
        assertTrue(u.aktivnaSmena() == null)
        assertTrue(dve.slotSmene(2) == null)
        assertTrue(u.smenaOtvorena(1))
        assertFalse(u.smenaOtvorena(2))
        assertEquals(1, dve.ucitaj(dve.slotSmene(1)!!.oznaka).size)
    }

    @Test
    fun dveSmeneUIstomMinutu_dobijajuRazliciteOznake() {
        val dve = saDveSmene()
        u.udjiUSmenu(1)
        u.udjiUSmenu(2)
        assertTrue(dve.slotSmene(1)!!.oznaka != dve.slotSmene(2)!!.oznaka)
    }
}
