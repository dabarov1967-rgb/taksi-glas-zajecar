package rs.taksiglas.zajecar

import java.time.Instant
import java.time.ZoneId

/** Izgovara tekst naglas. U aplikaciji je to Android govor, u testovima lažna verzija. */
interface Govor {
    fun reci(tekst: String)
}

/** Čuva vožnje i trenutnu smenu. */
interface Skladiste {
    fun ucitaj(oznakaSmene: String): List<Voznja>
    fun dodaj(oznakaSmene: String, voznja: Voznja): Boolean
    fun azuriraj(oznakaSmene: String, voznja: Voznja): Boolean
    fun obrisi(oznakaSmene: String, broj: Int): Boolean
    fun ucitajSmenu(): SmenaStanje?
    fun sacuvajSmenu(smena: SmenaStanje?)

    /** Zapamćene cene sela (ključ, cena). Podrazumevano ništa nije zapamćeno. */
    fun stalneCene(): Map<String, Int> = emptyMap()

    /** Pamti cenu za selo. Podrazumevano ne radi ništa. */
    fun zapamtiCenu(kljuc: String, cena: Int) {}
}

class UpravljacVoznji(
    private val govor: Govor,
    private val skladiste: Skladiste,
    private val sat: () -> Long,
    private val zona: ZoneId = ZoneId.systemDefault(),
    private val naPromena: () -> Unit = {},
    private val otvoriNavigaciju: (String) -> Unit = {}
) {

    private sealed class Cekanje {
        data class PotvrdaAdrese(val adresa: String) : Cekanje()
        data class PotvrdaDuplikata(val adresa: String) : Cekanje()
        data class PotvrdaCene(val cena: Cena) : Cekanje()
        data class PotvrdaBrisanja(val broj: Int) : Cekanje()
        data class NovaAdresaZaIspravku(val broj: Int) : Cekanje()
        data class NovaCenaZaVoznju(val broj: Int) : Cekanje()
        data class PotvrdaIspravkeAdrese(val broj: Int, val adresa: String) : Cekanje()
        data class PotvrdaKraja(val broj: Int, val sat: Int, val minut: Int) : Cekanje()
        object PotvrdaZavrsetkaDana : Cekanje()
    }

    private enum class Odgovor { DA, NE, NIJE_ODGOVOR }

    private var smena: SmenaStanje? = skladiste.ucitajSmenu()
    private var red: RedVoznji =
        RedVoznji(smena?.let { skladiste.ucitaj(it.oznaka) } ?: emptyList())
    private var cekanje: Cekanje? = null
    private var cekamCenu = false
    private var cenaTrazenaU = 0L

    val voznje: List<Voznja> get() = red.sve()
    val oznakaSmene: String? get() = smena?.oznaka

    /** Tačno kad aplikacija čeka tvoj odgovor (da/ne ili nova adresa). */
    val cekaPotvrdu: Boolean get() = cekanje != null

    /** Tačno dok je pritisnuto dugme za cenu i nije isteklo 30 sekundi. */
    val cekaCenu: Boolean get() = cekamCenu && sat() - cenaTrazenaU <= TRAJANJE_CENE_MS

    /** Poziva se kad se pritisne dugme za cenu: sledeći izgovoreni iznos je cena. */
    fun pocniCenu() {
        cekanje = null
        if (red.sve().none { it.cena == null }) {
            cekamCenu = false
            govor.reci("Nema vožnje bez cene.")
        } else {
            cekamCenu = true
            cenaTrazenaU = sat()
        }
        naPromena()
    }

    /** Pita da li da završi dan (glasom ili dugmetom). Dan se zatvara tek posle "da". */
    fun pocniZavrsetakDana() {
        cekamCenu = false
        val sve = red.sve()
        if (sve.isEmpty()) {
            cekanje = null
            govor.reci("Nema vožnji u ovom danu.")
        } else {
            val ukupno = sve.sumOf { it.cena ?: 0 }
            val bezCene = sve.count { it.cena == null }
            val upozorenje = if (bezCene > 0) " Bez cene: $bezCene." else ""
            cekanje = Cekanje.PotvrdaZavrsetkaDana
            govor.reci(
                "Da li da završim dan? Vožnji ${sve.size}, ukupno $ukupno dinara.$upozorenje " +
                    "Reci da ili ne."
            )
        }
        naPromena()
    }

    /**
     * Zatvara dan odmah, bez glasovne potvrde. Poziva se kad je potvrda data dodirom
     * u prozoru sa presekom.
     */
    fun zavrsiDanDugmetom() {
        cekanje = null
        if (red.sve().isEmpty()) {
            govor.reci("Nema vožnji u ovom danu.")
        } else {
            zavrsiDan()
        }
        naPromena()
    }

    /**
     * Vraća oznaku trenutne smene. Ako smena ne postoji (ili je prošlo više od 12 sati
     * od njenog početka), počinje novu, na primer kad se upiše početna kilometraža
     * pre prve vožnje. Prva vožnja posle toga ulazi u istu smenu.
     */
    fun obezbediSmenu(): String {
        val sada = sat()
        val trenutna = smena
        val potrebna = SmenaPravilo.zaNovuVoznju(trenutna, sada, zona)
        if (trenutna == null || potrebna.oznaka != trenutna.oznaka) {
            smena = potrebna
            red = RedVoznji()
            skladiste.sacuvajSmenu(potrebna)
            naPromena()
        }
        return potrebna.oznaka
    }

    /** Poziva se kad prepoznavač govora vrati rezultat. */
    fun naRezultat(p: Prepoznato) {
        val cek = cekanje
        if (cek is Cekanje.NovaAdresaZaIspravku) {
            obradiIspravkuAdrese(cek, p)
        } else if (cek is Cekanje.NovaCenaZaVoznju) {
            obradiNovuCenu(cek, p)
        } else if (cek != null) {
            when (odgovor(p.tekst)) {
                Odgovor.DA -> {
                    cekanje = null
                    potvrdi(cek)
                }
                Odgovor.NE -> {
                    cekanje = null
                    govor.reci("U redu, odbačeno.")
                }
                Odgovor.NIJE_ODGOVOR -> {
                    val novaCena =
                        if (cek is Cekanje.PotvrdaCene) CenaParser.razumi(p.tekst, true) else null
                    if (novaCena != null) {
                        cekanje = null
                        obradiCenu(novaCena, p)
                    } else if (KomandaParser.razumi(p.tekst) is Komanda.NovaAdresa) {
                        cekanje = null
                        obradiKomandu(p)
                    } else {
                        govor.reci("Reci da ili ne.")
                    }
                }
            }
        } else {
            obradiKomandu(p)
        }
        naPromena()
    }

    private fun obradiKomandu(p: Prepoznato) {
        val korekcija = KorekcijaParser.razumi(p.tekst)
        if (korekcija != null) {
            obradiKorekciju(korekcija, p)
            return
        }

        val cenaAktivna = cekaCenu
        val cena = CenaParser.razumi(p.tekst, cenaAktivna)
        if (cena != null) {
            obradiCenu(cena, p)
            return
        }

        when (val komanda = KomandaParser.razumi(p.tekst)) {
            is Komanda.NovaAdresa -> primiAdresu(komanda.adresa, p)
            is Komanda.NapraviTotal -> izgovoriTotal()
            is Komanda.KolikoVoznji -> izgovoriBrojVoznji()
            is Komanda.Gotovo -> upisiKrajGotovo()
            is Komanda.Nepoznata -> {
                if (p.izDugmeta && !cenaAktivna) {
                    // Pritisnuto je dugme VOŽNJA: sve što nije komanda ili cena je adresa,
                    // pa i kad nema kućnog broja.
                    val kaoAdresa = KomandaParser.kaoAdresu(p.tekst)
                    if (kaoAdresa is Komanda.NovaAdresa) {
                        primiAdresu(kaoAdresa.adresa, p)
                    } else {
                        govor.reci("Nije jasno. Ponovite adresu.")
                    }
                } else if (liciNaNovuAdresu(p.tekst)) {
                    govor.reci("Nije jasno. Ponovite adresu.")
                } else if (liciNaCenu(p.tekst) || cenaAktivna) {
                    govor.reci("Nije jasno. Ponovite cenu.")
                }
            }
        }
    }

    /** "Napravi total": izgovara broj vožnji i zbir dana. Ništa ne menja i ne zatvara dan. */
    private fun izgovoriTotal() {
        val sve = red.sve()
        if (sve.isEmpty()) {
            govor.reci("Nema vožnji u ovom danu.")
            return
        }
        val ukupno = sve.sumOf { it.cena ?: 0 }
        val bezCene = sve.count { it.cena == null }
        val upozorenje = if (bezCene > 0) " Bez cene: $bezCene." else ""
        govor.reci("Vožnji ${sve.size}, ukupno $ukupno dinara.$upozorenje")
    }

    /** "Koliko imam vožnji": izgovara samo broj vožnji u ovom danu. */
    private fun izgovoriBrojVoznji() {
        val broj = red.sve().size
        if (broj == 0) {
            govor.reci("Nema vožnji u ovom danu.")
        } else {
            govor.reci("Vožnji $broj.")
        }
    }

    /**
     * "Gotovo": upisuje trenutno vreme kao kraj poslednje vožnje koja ima cenu
     * (unapred upisanu) a nema vreme završetka.
     */
    private fun upisiKrajGotovo() {
        val voznja = red.sve()
            .filter { it.cena != null && it.vremeZavrsetka == null }
            .maxByOrNull { it.broj }
        if (voznja == null) {
            govor.reci("Nema vožnje kojoj čeka kraj.")
            return
        }
        val sada = sat()
        val izmenjena = red.postaviKraj(voznja.broj, sada)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja ${voznja.broj}.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            val vreme = Instant.ofEpochMilli(sada).atZone(zona)
            govor.reci(
                "Vožnja ${izmenjena.broj}, kraj u ${oblikVremena(vreme.hour, vreme.minute)}."
            )
        } else {
            govor.reci(
                "Kraj vožnje ${izmenjena.broj} je upisan, ali nije sačuvan. Proverite telefon."
            )
        }
    }

    /**
     * Ručni unos (kad nema glasa ili interneta): dodaje vožnju sa adresom i, ako je upisana, cenom.
     * Vraća poruku o grešci ili null ako je vožnja upisana.
     */
    fun upisiRucno(adresaTekst: String, cenaTekst: String): String? {
        val komanda = KomandaParser.kaoAdresu(adresaTekst)
        if (komanda !is Komanda.NovaAdresa) return "Adresa nije jasna. Proverite unos."

        val ciste = cenaTekst.trim()
        val iznos: Int? = if (ciste.isEmpty()) null else ciste.toIntOrNull()
        if (ciste.isNotEmpty() &&
            (iznos == null || iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA)
        ) {
            return "Cena mora biti od ${CenaParser.MIN_CENA} do ${CenaParser.MAX_CENA} RSD."
        }

        cekanje = null
        dodajAdresu(komanda.adresa, true)
        val nova = red.poslednja()
        if (iznos != null && nova != null) {
            postaviCenu(Cena(iznos, nova.broj))
        }
        naPromena()
        return null
    }

    private fun primiAdresu(adresa: String, p: Prepoznato) {
        if (nepouzdano(p)) {
            cekanje = Cekanje.PotvrdaAdrese(adresa)
            govor.reci("Da li je tačno: $adresa? Reci da ili ne.")
        } else {
            dodajAdresu(adresa, false)
        }
    }

    private fun obradiKorekciju(korekcija: Korekcija, p: Prepoznato) {
        when (korekcija) {
            is Korekcija.ZavrsiDan -> pocniZavrsetakDana()
            is Korekcija.PromeniCenu -> {
                val broj = korekcija.brojVoznje ?: red.poslednjaSaCenom()?.broj
                if (broj == null) {
                    govor.reci("Nema vožnje sa cenom.")
                    return
                }
                obradiCenu(Cena(korekcija.iznos, broj), p)
            }
            is Korekcija.TraziCenuZaVoznju -> {
                val voznja = red.voznja(korekcija.brojVoznje)
                if (voznja == null) {
                    govor.reci("Ne postoji vožnja ${korekcija.brojVoznje}.")
                    return
                }
                cekanje = Cekanje.NovaCenaZaVoznju(voznja.broj)
                val trenutna = voznja.cena?.let { " Sada je $it dinara." } ?: ""
                govor.reci("Vožnja ${voznja.broj}.$trenutna Reci novu cenu.")
            }
            is Korekcija.PromeniKraj -> {
                val broj = korekcija.brojVoznje ?: red.poslednjaSaCenom()?.broj
                if (broj == null) {
                    govor.reci("Nema vožnje sa cenom.")
                    return
                }
                val voznja = red.voznja(broj)
                if (voznja == null) {
                    govor.reci("Ne postoji vožnja $broj.")
                    return
                }
                if (nepouzdano(p)) {
                    val kraj = VremeZavrsetka.izracunaj(
                        voznja.vremeUnosa, korekcija.sat, korekcija.minut, zona
                    )
                    if (kraj == null) {
                        govor.reci(NEMOGUCE_VREME)
                        return
                    }
                    cekanje = Cekanje.PotvrdaKraja(broj, korekcija.sat, korekcija.minut)
                    govor.reci(
                        "Da li je kraj vožnje $broj u ${oblikVremena(korekcija.sat, korekcija.minut)}? " +
                            "Reci da ili ne."
                    )
                } else {
                    primeniKraj(broj, korekcija.sat, korekcija.minut)
                }
            }
            is Korekcija.ObrisiVoznju -> {
                val broj = korekcija.brojVoznje ?: red.poslednja()?.broj
                if (broj == null) {
                    govor.reci("Nema vožnji za brisanje.")
                    return
                }
                val voznja = red.voznja(broj)
                if (voznja == null) {
                    govor.reci("Ne postoji vožnja $broj.")
                    return
                }
                cekanje = Cekanje.PotvrdaBrisanja(broj)
                govor.reci("Da li da obrišem vožnju $broj, ${voznja.adresa}? Reci da ili ne.")
            }
            is Korekcija.Navigacija -> {
                val broj = korekcija.brojVoznje ?: red.poslednja()?.broj
                if (broj == null) {
                    govor.reci("Nema vožnji.")
                    return
                }
                val voznja = red.voznja(broj)
                if (voznja == null) {
                    govor.reci("Ne postoji vožnja $broj.")
                    return
                }
                govor.reci("Navigacija do ${voznja.adresa}.")
                otvoriNavigaciju(voznja.adresa)
            }
            is Korekcija.IspraviAdresu -> {
                val broj = korekcija.brojVoznje ?: red.poslednja()?.broj
                if (broj == null) {
                    govor.reci("Nema vožnji za ispravku.")
                    return
                }
                val voznja = red.voznja(broj)
                if (voznja == null) {
                    govor.reci("Ne postoji vožnja $broj.")
                    return
                }
                cekanje = Cekanje.NovaAdresaZaIspravku(broj)
                govor.reci("Vožnja $broj, ${voznja.adresa}. Reci novu adresu.")
            }
        }
    }

    private fun zavrsiDan() {
        val sve = red.sve()
        val ukupno = sve.sumOf { it.cena ?: 0 }
        skladiste.sacuvajSmenu(null)
        smena = null
        red = RedVoznji()
        cekamCenu = false
        govor.reci("Dan je završen. Vožnji ${sve.size}, ukupno $ukupno dinara.")
    }

    private fun primeniKraj(broj: Int, sat: Int, minut: Int) {
        val voznja = red.voznja(broj)
        if (voznja == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val kraj = VremeZavrsetka.izracunaj(voznja.vremeUnosa, sat, minut, zona)
        if (kraj == null) {
            govor.reci(NEMOGUCE_VREME)
            return
        }
        val izmenjena = red.postaviKraj(broj, kraj)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            govor.reci("Vožnja $broj, kraj u ${oblikVremena(sat, minut)}.")
        } else {
            govor.reci("Kraj vožnje $broj je promenjen, ali nije sačuvan. Proverite telefon.")
        }
    }

    private fun oblikVremena(sat: Int, minut: Int): String {
        return sat.toString() + ":" + minut.toString().padStart(2, '0')
    }

    private fun obradiIspravkuAdrese(cek: Cekanje.NovaAdresaZaIspravku, p: Prepoznato) {
        if (odgovor(p.tekst) == Odgovor.NE) {
            cekanje = null
            govor.reci("U redu, odbačeno.")
            return
        }
        val komanda = KomandaParser.razumi(p.tekst)
        if (komanda is Komanda.NovaAdresa) {
            if (nepouzdano(p)) {
                cekanje = Cekanje.PotvrdaIspravkeAdrese(cek.broj, komanda.adresa)
                govor.reci("Da li je tačno: ${komanda.adresa}? Reci da ili ne.")
            } else {
                cekanje = null
                primeniIspravkuAdrese(cek.broj, komanda.adresa)
            }
        } else {
            govor.reci("Nije jasno. Ponovite adresu.")
        }
    }

    private fun obradiNovuCenu(cek: Cekanje.NovaCenaZaVoznju, p: Prepoznato) {
        if (odgovor(p.tekst) == Odgovor.NE) {
            cekanje = null
            govor.reci("U redu, odbačeno.")
            return
        }
        val cena = CenaParser.razumi(p.tekst, true)
        if (cena != null) {
            cekanje = null
            obradiCenu(Cena(cena.iznos, cena.brojVoznje ?: cek.broj), p)
        } else {
            govor.reci("Nije jasno. Ponovite cenu.")
        }
    }

    private fun primeniIspravkuAdrese(broj: Int, adresa: String) {
        val izmenjena = red.promeniAdresu(broj, adresa)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            govor.reci("Vožnja $broj, nova adresa ${izmenjena.adresa}")
        } else {
            govor.reci("Adresa vožnje $broj je promenjena, ali nije sačuvana. Proverite telefon.")
        }
    }

    private fun obrisiVoznju(broj: Int) {
        val voznja = red.voznja(broj)
        if (voznja == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val oznaka = smena?.oznaka
        val obrisanoIzBaze = oznaka != null && skladiste.obrisi(oznaka, broj)
        if (!obrisanoIzBaze) {
            govor.reci("Vožnja $broj nije obrisana. Proverite telefon.")
            return
        }
        red.obrisi(broj)
        govor.reci("Vožnja $broj, ${voznja.adresa} je obrisana.")
    }

    private fun obradiCenu(cena: Cena, p: Prepoznato) {
        val sumnjivo = nepouzdano(p) || cena.iznos % ZAOKRUZENO_NA != 0
        if (sumnjivo) {
            cekanje = Cekanje.PotvrdaCene(cena)
            val zaVoznju = cena.brojVoznje?.let { " za vožnju $it" } ?: ""
            govor.reci("Da li je cena ${cena.iznos} dinara$zaVoznju? Reci da ili ne.")
        } else {
            postaviCenu(cena)
        }
    }

    private fun postaviCenu(cena: Cena) {
        cekamCenu = false
        when (val rezultat = red.postaviCenu(cena.iznos, cena.brojVoznje, sat())) {
            is CenaRezultat.Postavljena -> {
                val voznja = rezultat.voznja
                val oznaka = smena?.oznaka
                val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, voznja)
                if (!sacuvano) {
                    govor.reci(
                        "Cena za vožnju ${voznja.broj} je upisana, ali nije sačuvana. Proverite telefon."
                    )
                } else {
                    val osnova = if (rezultat.prethodnaCena == null) {
                        "Vožnja ${voznja.broj}, ${voznja.adresa}, ${cena.iznos} dinara"
                    } else {
                        "Vožnja ${voznja.broj}, cena promenjena sa ${rezultat.prethodnaCena} " +
                            "na ${cena.iznos} dinara."
                    }
                    val dodatak = zapamtiAkoSelo(voznja.adresa, cena.iznos)
                    if (dodatak != null) {
                        govor.reci(osnova.trimEnd('.') + ". " + dodatak)
                    } else {
                        govor.reci(osnova)
                    }
                }
            }
            is CenaRezultat.NemaVoznjeBezCene -> govor.reci("Nema vožnje bez cene.")
            is CenaRezultat.NepostojecaVoznja -> govor.reci("Ne postoji vožnja ${rezultat.broj}.")
        }
    }

    /** Za adrese koje počinju sa "selo" pamti cenu. Vraća rečenicu za izgovor ili null. */
    private fun zapamtiAkoSelo(adresa: String, iznos: Int): String? {
        val kljuc = StalneCene.kljuc(adresa) ?: return null
        if (skladiste.stalneCene()[kljuc] == iznos) return null
        skladiste.zapamtiCenu(kljuc, iznos)
        return "Zapamćena cena za $adresa."
    }

    private fun potvrdi(cek: Cekanje) {
        when (cek) {
            is Cekanje.PotvrdaAdrese -> dodajAdresu(cek.adresa, false)
            is Cekanje.PotvrdaDuplikata -> dodajAdresu(cek.adresa, true)
            is Cekanje.PotvrdaCene -> postaviCenu(cek.cena)
            is Cekanje.PotvrdaBrisanja -> obrisiVoznju(cek.broj)
            is Cekanje.PotvrdaIspravkeAdrese -> primeniIspravkuAdrese(cek.broj, cek.adresa)
            is Cekanje.PotvrdaKraja -> primeniKraj(cek.broj, cek.sat, cek.minut)
            is Cekanje.PotvrdaZavrsetkaDana -> zavrsiDan()
            is Cekanje.NovaAdresaZaIspravku -> {}
            is Cekanje.NovaCenaZaVoznju -> {}
        }
    }

    private fun dodajAdresu(adresa: String, ipak: Boolean) {
        cekamCenu = false
        val sada = sat()
        val trenutna = smena
        val potrebna = SmenaPravilo.zaNovuVoznju(trenutna, sada, zona)
        if (trenutna == null || potrebna.oznaka != trenutna.oznaka) {
            smena = potrebna
            red = RedVoznji()
            skladiste.sacuvajSmenu(potrebna)
        }

        when (val rezultat = red.dodaj(adresa, sada, ipak)) {
            is DodavanjeRezultat.Dodata -> {
                val voznja = rezultat.voznja
                val sacuvano = skladiste.dodaj(potrebna.oznaka, voznja)
                if (!sacuvano) {
                    govor.reci(
                        "Vožnja ${voznja.broj} je upisana, ali nije sačuvana. Proverite telefon."
                    )
                } else {
                    val kljuc = StalneCene.kljuc(voznja.adresa)
                    val zapamcena =
                        if (kljuc != null) StalneCene.nadji(skladiste.stalneCene(), kljuc) else null
                    if (zapamcena == null) {
                        govor.reci("Vožnja ${voznja.broj}, ${voznja.adresa}")
                    } else {
                        upisiZapamcenuCenu(potrebna.oznaka, voznja, zapamcena)
                    }
                }
            }
            is DodavanjeRezultat.MoguciDuplikat -> {
                cekanje = Cekanje.PotvrdaDuplikata(adresa)
                govor.reci(
                    "Adresa je već upisana kao vožnja ${rezultat.postojeca.broj}. " +
                        "Da li da je upišem ponovo? Reci da ili ne."
                )
            }
        }
    }

    /** Odmah upisuje zapamćenu cenu sela; vreme završetka ostaje prazno dok vožnja ne završi. */
    private fun upisiZapamcenuCenu(oznaka: String, voznja: Voznja, iznos: Int) {
        val saCenom = red.postaviCenuBezKraja(voznja.broj, iznos)
        if (saCenom == null) {
            govor.reci("Vožnja ${voznja.broj}, ${voznja.adresa}")
            return
        }
        val sacuvano = skladiste.azuriraj(oznaka, saCenom)
        if (sacuvano) {
            govor.reci("Vožnja ${saCenom.broj}, ${saCenom.adresa}, cena $iznos dinara, upisano.")
        } else {
            govor.reci(
                "Vožnja ${saCenom.broj}, ${saCenom.adresa}, cena $iznos dinara, " +
                    "ali nije sačuvana. Proverite telefon."
            )
        }
    }

    private fun nepouzdano(p: Prepoznato): Boolean {
        val pouzdanost = p.pouzdanost ?: return false
        return pouzdanost < PRAG_POUZDANOSTI
    }

    private fun prvaRec(tekst: String): String? {
        val prva = KomandaParser.pripremi(tekst)
            .split(" ")
            .firstOrNull { it.isNotEmpty() }
            ?: return null
        return TekstLatinica.bezDijakritika(prva)
    }

    private fun liciNaNovuAdresu(tekst: String): Boolean {
        return prvaRec(tekst)?.startsWith("nov") ?: false
    }

    private fun liciNaCenu(tekst: String): Boolean {
        val prva = prvaRec(tekst)
        return prva == "cena" || prva == "cenu"
    }

    private fun odgovor(tekst: String): Odgovor {
        val celo = KomandaParser.pripremi(tekst)
            .split(" ")
            .map { TekstLatinica.bezDijakritika(it) }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return when (celo) {
            in DA_ODGOVORI -> Odgovor.DA
            in NE_ODGOVORI -> Odgovor.NE
            else -> Odgovor.NIJE_ODGOVOR
        }
    }

    companion object {
        const val PRAG_POUZDANOSTI: Float = 0.75f
        const val TRAJANJE_CENE_MS: Long = 30_000L
        const val ZAOKRUZENO_NA: Int = 10
        private const val NEMOGUCE_VREME =
            "Vreme nije moguće. Vožnja ne može trajati duže od dvanaest sati."
        private val DA_ODGOVORI = setOf("da", "tacno", "u redu", "ok", "okej", "upisi", "dodaj")
        private val NE_ODGOVORI =
            setOf("ne", "netacno", "pogresno", "nemoj", "odbaci", "odustani")
    }
}
