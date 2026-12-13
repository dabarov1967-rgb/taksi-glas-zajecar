package rs.taksiglas.zajecar

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Lažni izvor lokacije: odgovori se daju ručno, pa se kasni GPS odgovor može tačno simulirati. */
class LaznaLokacija : LokacijaIzvor {
    val cekaju = ArrayList<(MestoVozaca?) -> Unit>()
    var brojZahteva = 0

    override fun zatrazi(povratno: (MestoVozaca?) -> Unit) {
        brojZahteva++
        cekaju.add(povratno)
    }

    /** Odgovara na zahtev sa datim rednim brojem (0 = najstariji koji još čeka). */
    fun odgovori(mesto: MestoVozaca?, redni: Int = 0) {
        val povratno = cekaju.removeAt(redni)
        povratno(mesto)
    }
}

class UpravljacVoznjiGpsTest {

    private val MINUT = 60_000L
    private val ZONA: ZoneId = ZoneId.of("UTC")

    private var sada = 0L
    private lateinit var govor: LazniGovor
    private lateinit var skladiste: LazniSkladiste
    private lateinit var lokacija: LaznaLokacija
    private lateinit var u: UpravljacVoznji

    private val mostarska = MestoVozaca(43.90, 22.25, "Mostarska")
    private val ljubeNesica = MestoVozaca(43.91, 22.26, "Ljube Nešića 24")

    @Before
    fun priprema() {
        sada = ZonedDateTime.of(2026, 12, 7, 22, 0, 0, 0, ZONA).toInstant().toEpochMilli()
        govor = LazniGovor()
        skladiste = LazniSkladiste()
        lokacija = LaznaLokacija()
        u = UpravljacVoznji(govor, skladiste, { sada }, ZONA, lokacija = lokacija)
    }

    private fun reci(tekst: String) {
        u.naRezultat(Prepoznato(tekst, emptyList(), 0.95f))
    }

    private fun upisana(broj: Int): Voznja =
        skladiste.ucitaj(u.oznakaSmene!!).first { it.broj == broj }

    @Test
    fun prvaVoznja_dobijaStartnuGpsAdresu_aIzgovorenaOstajePreuzimanje() {
        reci("nova adresa durmitorska tri")
        assertEquals(1, lokacija.brojZahteva)
        lokacija.odgovori(mostarska)

        val v = u.voznje[0]
        assertEquals("Mostarska", v.startnaAdresa)
        assertEquals("Durmitorska 3", v.adresa)
        assertEquals(43.90, v.startLat!!, 0.0)
        assertEquals(22.25, v.startLon!!, 0.0)
        assertEquals("Mostarska", upisana(1).startnaAdresa)
        assertEquals("Durmitorska 3", upisana(1).adresa)
    }

    @Test
    fun cena_pokrecePisanjeZavrsneAdrese_zaIstuVoznju() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        sada += 10 * MINUT
        reci("cena 600")
        assertEquals(1, lokacija.cekaju.size)
        lokacija.odgovori(ljubeNesica)

        val v = u.voznje[0]
        assertEquals(600, v.cena)
        assertEquals("Ljube Nešića 24", v.zavrsnaAdresa)
        assertEquals(43.91, v.krajLat!!, 0.0)
        assertEquals("Mostarska", v.startnaAdresa)
        val uBazi = upisana(1)
        assertEquals(600, uBazi.cena)
        assertEquals("Ljube Nešića 24", uBazi.zavrsnaAdresa)
    }

    @Test
    fun sledecaVoznja_dobijaNovuStartnuAdresu() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        reci("cena 600")
        lokacija.odgovori(ljubeNesica)
        sada += 5 * MINUT
        reci("nova adresa vardarska tri")
        lokacija.odgovori(MestoVozaca(43.92, 22.27, "Hajduk Veljkova"))

        assertEquals("Hajduk Veljkova", u.voznje[1].startnaAdresa)
        assertNull(u.voznje[1].zavrsnaAdresa)
        assertEquals("Mostarska", u.voznje[0].startnaAdresa)
        assertEquals("Ljube Nešića 24", u.voznje[0].zavrsnaAdresa)
    }

    @Test
    fun ispravkaCene_nemenjaZavrsnuAdresu_niNovZahtevZaGps() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        reci("cena 600")
        lokacija.odgovori(ljubeNesica)
        val zahteva = lokacija.brojZahteva

        reci("promeni cenu na 700")
        assertEquals(700, u.voznje[0].cena)
        assertEquals("Ljube Nešića 24", u.voznje[0].zavrsnaAdresa)
        assertEquals(zahteva, lokacija.brojZahteva)
    }

    @Test
    fun cenaSaIzgovorenimBrojemVoznje_netraziZavrsniGps() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        val zahteva = lokacija.brojZahteva
        reci("vožnja 1 cena 450")
        assertEquals(450, u.voznje[0].cena)
        assertEquals(zahteva, lokacija.brojZahteva)
        assertNull(u.voznje[0].zavrsnaAdresa)
    }

    @Test
    fun gpsNedostupan_ostaliPodaciSeCuvaju() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(null)
        reci("cena 600")
        lokacija.odgovori(null)

        val v = u.voznje[0]
        assertEquals("Durmitorska 3", v.adresa)
        assertEquals(600, v.cena)
        assertNull(v.startnaAdresa)
        assertNull(v.startLat)
        assertNull(v.zavrsnaAdresa)
        assertEquals(600, upisana(1).cena)
    }

    @Test
    fun lokacijaBezAdrese_cuvaSamoKoordinate() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(MestoVozaca(43.9, 22.2, null))
        val v = u.voznje[0]
        assertNull(v.startnaAdresa)
        assertEquals(43.9, v.startLat!!, 0.0)
        assertEquals("Durmitorska 3", v.adresa)
    }

    @Test
    fun kasniGps_netrebaDaPogodiPogresnuVoznju() {
        reci("nova adresa durmitorska tri")
        sada += MINUT
        reci("nova adresa vardarska tri")
        // Odgovor za drugu vožnju stiže pre odgovora za prvu.
        lokacija.odgovori(MestoVozaca(1.0, 2.0, "B ulica"), redni = 1)
        lokacija.odgovori(MestoVozaca(3.0, 4.0, "A ulica"), redni = 0)

        assertEquals("A ulica", u.voznje[0].startnaAdresa)
        assertEquals("B ulica", u.voznje[1].startnaAdresa)
    }

    @Test
    fun kasniGps_posleBrisanjaVoznje_neNastajeNista() {
        reci("nova adresa durmitorska tri")
        reci("poništi")
        assertTrue(u.voznje.isEmpty())
        lokacija.odgovori(mostarska)
        assertTrue(u.voznje.isEmpty())
        assertTrue(skladiste.ucitaj(u.oznakaSmene!!).isEmpty())
    }

    @Test
    fun ponistavanjeCene_uklanjaICenuIZavrsnuAdresu_aStartOstaje() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        reci("cena 600")
        lokacija.odgovori(ljubeNesica)
        reci("poništi")

        val v = u.voznje[0]
        assertNull(v.cena)
        assertNull(v.zavrsnaAdresa)
        assertNull(v.krajLat)
        assertEquals("Mostarska", v.startnaAdresa)
        assertEquals("Durmitorska 3", v.adresa)
        assertEquals("Mostarska", upisana(1).startnaAdresa)
        assertNull(upisana(1).zavrsnaAdresa)
    }

    @Test
    fun kasniZavrsniGps_posleDaJePonistenaCena_seIgnorise() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        reci("cena 600")
        reci("poništi")
        lokacija.odgovori(ljubeNesica)

        assertNull(u.voznje[0].cena)
        assertNull(u.voznje[0].zavrsnaAdresa)
    }

    @Test
    fun ponistavanjeKasnijeAkcije_neBrisePristiglaStartnaAdresa() {
        reci("nova adresa durmitorska tri")
        // Odmah posle adrese stiže cena, a GPS za start kasni.
        reci("cena 600")
        lokacija.odgovori(mostarska, redni = 0)
        lokacija.odgovori(ljubeNesica, redni = 0)
        reci("poništi")

        val v = u.voznje[0]
        assertNull(v.cena)
        assertEquals("Mostarska", v.startnaAdresa)
        assertEquals("Mostarska", upisana(1).startnaAdresa)
    }

    @Test
    fun ponistavanjeDodavanja_ukljanjaVoznjuSaSveTriAdrese() {
        reci("nova adresa durmitorska tri")
        lokacija.odgovori(mostarska)
        reci("poništi")
        assertTrue(u.voznje.isEmpty())
        assertTrue(skladiste.ucitaj(u.oznakaSmene!!).isEmpty())
    }

    @Test
    fun rucniUnos_netraziGps() {
        val greska = u.upisiRucno("durmitorska 3", "600")
        assertNull(greska)
        assertEquals(0, lokacija.brojZahteva)
        assertEquals(600, u.voznje[0].cena)
        assertNull(u.voznje[0].startnaAdresa)
    }

    @Test
    fun bezIzvoraLokacije_aplikacijaRadiKaoDoSada() {
        val obican = UpravljacVoznji(LazniGovor(), LazniSkladiste(), { sada }, ZONA)
        obican.naRezultat(Prepoznato("nova adresa durmitorska tri", emptyList(), 0.95f))
        obican.naRezultat(Prepoznato("cena 600", emptyList(), 0.95f))
        assertEquals(600, obican.voznje[0].cena)
        assertNull(obican.voznje[0].startnaAdresa)
    }
}
