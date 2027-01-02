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

    /** Briše vožnju i spušta brojeve kasnijih vožnji za jedan. */
    fun obrisiIPoravnaj(oznakaSmene: String, broj: Int): Boolean {
        if (!obrisi(oznakaSmene, broj)) return false
        var uspeh = true
        for (v in ucitaj(oznakaSmene).filter { it.broj > broj }.sortedBy { it.broj }) {
            if (!obrisi(oznakaSmene, v.broj)) {
                uspeh = false
                continue
            }
            if (!dodaj(oznakaSmene, v.copy(broj = v.broj - 1))) uspeh = false
        }
        return uspeh
    }
    fun ucitajSmenu(): SmenaStanje?
    fun sacuvajSmenu(smena: SmenaStanje?)

    /**
     * Dve smene (1 i 2) mogu da traju odvojeno, svaka sa svojim vožnjama.
     * ucitajSmenu i sacuvajSmenu uvek rade sa smenom koja trenutno radi (aktivnom).
     * Podrazumevano postoji samo smena 1, pa ovo ne treba da se menja u lažnim skladištima.
     */
    fun slotSmene(slot: Int): SmenaStanje? = if (slot == 1) ucitajSmenu() else null

    fun sacuvajSlot(slot: Int, smena: SmenaStanje?) {
        if (slot == 1) sacuvajSmenu(smena)
    }

    /** Broj smene koja trenutno radi (1 ili 2), ili null ako nijedna ne radi. */
    fun aktivniSlot(): Int? = if (ucitajSmenu() != null) 1 else null

    fun postaviAktivniSlot(slot: Int?) {}

    /** Zapamćene cene sela (ključ, cena). Podrazumevano ništa nije zapamćeno. */
    fun stalneCene(): Map<String, Int> = emptyMap()

    /** Pamti cenu za selo. Podrazumevano ne radi ništa. */
    fun zapamtiCenu(kljuc: String, cena: Int) {}

    /** Briše zapamćenu cenu sela (koristi se pri poništavanju). Podrazumevano ne radi ništa. */
    fun zaboraviCenu(kljuc: String) {}
}

class UpravljacVoznji(
    private val govor: Govor,
    private val skladiste: Skladiste,
    private val sat: () -> Long,
    private val zona: ZoneId = ZoneId.systemDefault(),
    private val naPromena: () -> Unit = {},
    private val otvoriNavigaciju: (String) -> Unit = {},
    private val lokacija: LokacijaIzvor = LokacijaPodrska.izvor,
    /** Poziva se kad je nova vožnja upisana i sačuvana (glasom, ručno ili dugmetom DODAJ). */
    private val naNovaVoznja: (Voznja) -> Unit = {},
    /** Pamti da li je vožnja plaćena. Kad nije zadat, o plaćanju se ne pita. */
    private val naPlaceno: ((Voznja, Boolean) -> Unit)? = null,
    /** Spisak ulica za proveru izgovorene adrese. Prazan spisak znači bez provere. */
    private val ulice: List<String> = emptyList()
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
        data class PotvrdaPlacanja(val broj: Int) : Cekanje()
    }

    private enum class Odgovor { DA, NE, NIJE_ODGOVOR }

    private var smena: SmenaStanje? = skladiste.ucitajSmenu()
    private var red: RedVoznji =
        RedVoznji(smena?.let { skladiste.ucitaj(it.oznaka) } ?: emptyList())
    private var cekanje: Cekanje? = null
    private var cekamCenu = false
    private var cenaTrazenaU = 0L

    /**
     * Jedna radnja koja se može poništiti: stanje vožnji pre nje, rečenica koju aplikacija
     * izgovara posle poništavanja i (kad je radnja zapamtila cenu sela) stara cena sela.
     */
    private class Radnja(
        val smena: String,
        var pre: List<Voznja>,
        val opis: String,
        val kljucSela: String? = null,
        val staraCenaSela: Int? = null
    )

    private val radnje = ArrayList<Radnja>()

    val voznje: List<Voznja> get() = red.sve()
    val oznakaSmene: String? get() = smena?.oznaka

    /** Koja smena (1 ili 2) trenutno radi, ili null ako nijedna. */
    fun aktivnaSmena(): Int? = if (smena != null) skladiste.aktivniSlot() else null

    /** Tačno ako smena sa tim brojem ima otvoren dan, makar trenutno ne radi. */
    fun smenaOtvorena(slot: Int): Boolean = skladiste.slotSmene(slot) != null

    /**
     * Prelazi u smenu 1 ili 2. Svaka smena ima svoje vožnje. Ako ta smena još nije počela,
     * počinje nova. Pitanje za PIN (kad druga smena već radi) rešava ekran.
     */
    fun udjiUSmenu(slot: Int) {
        if (slot != 1 && slot != 2) return
        if (smena != null && skladiste.aktivniSlot() == slot) {
            govor.reci("Smena $slot već radi.")
            return
        }
        cekanje = null
        cekamCenu = false
        radnje.clear()
        val postojeca = skladiste.slotSmene(slot)
        val ulazna = postojeca ?: novaSmenaZaSlot(slot)
        if (postojeca == null) skladiste.sacuvajSlot(slot, ulazna)
        skladiste.postaviAktivniSlot(slot)
        smena = ulazna
        red = RedVoznji(skladiste.ucitaj(ulazna.oznaka))
        govor.reci(
            if (postojeca == null) "Smena $slot počinje."
            else "Smena $slot. Vožnji ${red.sve().size}."
        )
        naPromena()
    }

    /** Nova smena ne sme da dobije oznaku smene koja je u drugom krugu još otvorena. */
    private fun novaSmenaZaSlot(slot: Int): SmenaStanje {
        val drugi = skladiste.slotSmene(if (slot == 1) 2 else 1)?.oznaka
        var vreme = sat()
        var nova = SmenaPravilo.zaNovuVoznju(null, vreme, zona)
        var pokusaja = 0
        while (nova.oznaka == drugi && pokusaja < 10) {
            vreme += 60_000L
            nova = SmenaPravilo.zaNovuVoznju(null, vreme, zona)
            pokusaja++
        }
        return nova
    }

    /** Kad počinje nova smena, njena oznaka se ne sme poklopiti sa otvorenom smenom u drugom krugu. */
    private fun jedinstvenaSmena(predlog: SmenaStanje, trenutna: SmenaStanje?): SmenaStanje {
        if (trenutna != null) return predlog
        val zauzete = listOfNotNull(skladiste.slotSmene(1), skladiste.slotSmene(2))
            .map { it.oznaka }
            .toSet()
        var nova = predlog
        var vreme = predlog.pocetakMs
        var pokusaja = 0
        while (nova.oznaka in zauzete && pokusaja < 10) {
            vreme += 60_000L
            nova = SmenaPravilo.zaNovuVoznju(null, vreme, zona)
            pokusaja++
        }
        return nova
    }

    /** Tačno kad postoji bar jedna radnja koja se može poništiti. */
    val mozePonistiti: Boolean get() = radnje.isNotEmpty()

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
            val ukupno = sve.sumOf { Dug.iznos(it) }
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
     * Vraća oznaku trenutne smene. Ako smena ne postoji (nikad nije počela ili je dan
     * završen), počinje novu, na primer kad se upiše početna kilometraža pre prve
     * vožnje. Prva vožnja posle toga ulazi u istu smenu. Smena traje dok se ne završi dan.
     */
    fun obezbediSmenu(): String {
        val sada = sat()
        val trenutna = smena
        val potrebna = jedinstvenaSmena(SmenaPravilo.zaNovuVoznju(trenutna, sada, zona), trenutna)
        if (trenutna == null || potrebna.oznaka != trenutna.oznaka) {
            smena = potrebna
            red = RedVoznji()
            radnje.clear()
            skladiste.sacuvajSmenu(potrebna)
            naPromena()
        }
        return potrebna.oznaka
    }

    /** Poziva se kad prepoznavač govora vrati rezultat. */
    fun naRezultat(p: Prepoznato) {
        if (jePonisti(p.tekst)) {
            ponisti()
            return
        }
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
                    if (cek is Cekanje.PotvrdaPlacanja) {
                        oznaciPlacanje(cek.broj, false)
                    } else {
                        govor.reci("U redu, odbačeno.")
                    }
                }
                Odgovor.NIJE_ODGOVOR -> {
                    val novaCena =
                        if (cek is Cekanje.PotvrdaCene) CenaParser.razumi(p.tekst, true) else null
                    if (cek is Cekanje.PotvrdaPlacanja) {
                        // Nije odgovor: pitanje se odbacuje, a izgovoreno se obrađuje kao komanda.
                        cekanje = null
                        obradiKomandu(p)
                    } else if (novaCena != null) {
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
        if (obradiPlacanje(p.tekst)) return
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
        val ukupno = sve.sumOf { Dug.iznos(it) }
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
        val pre = red.sve()
        val izmenjena = red.postaviKraj(voznja.broj, sada)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja ${voznja.broj}.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            // "Gotovo": upisuje i mesto gde je vožnja završena.
            zatraziGps(oznaka!!, izmenjena.broj, false)
            zapamtiRadnju(pre, "Vožnja ${izmenjena.broj}, kraj je uklonjen.")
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
        dodajAdresu(komanda.adresa, true, false)
        val nova = red.poslednja()
        if (iznos != null && nova != null) {
            postaviCenu(Cena(iznos, nova.broj))
        }
        naPromena()
        return null
    }

    /** Vožnja koja je sada na redu: najstarija koja još nema vreme završetka. */
    fun tekucaVoznja(): Voznja? = red.sve()
        .filter { !CekanjeSat.jeCekanje(it.adresa) && it.vremeZavrsetka == null }
        .minByOrNull { it.broj }

    /** Vožnja upisana u trenutku [vremeUnosa], ili null (na primer ako je obrisana). */
    fun voznjaPoUnosu(vremeUnosa: Long): Voznja? =
        red.sve().firstOrNull { it.vremeUnosa == vremeUnosa }

    /**
     * Upisuje završeno čekanje na vožnju broj [broj], ne kao posebnu stavku.
     * Vraća poruku o grešci ili null ako je upisano.
     */
    fun upisiCekanje(broj: Int, minuti: Int, iznos: Int): String? {
        // Pitanje o plaćanju ostaje i kad se posle cene doda čekanje.
        val pitaPlacanje = cekanje is Cekanje.PotvrdaPlacanja
        if (!pitaPlacanje) cekanje = null
        cekamCenu = false
        val oznaka = smena?.oznaka ?: return "Čekanje nije upisano."
        val pre = red.sve()
        val izmenjena = red.dodajCekanje(broj, minuti, iznos)
            ?: return "Čekanje nije upisano."
        if (!skladiste.azuriraj(oznaka, izmenjena)) {
            red = RedVoznji(pre)
            naPromena()
            return "Čekanje nije sačuvano. Proverite telefon."
        }
        zapamtiRadnju(pre, "Vožnja $broj, čekanje je uklonjeno.")
        val ukupno = izmenjena.cena?.let { " Ukupno $it dinara." } ?: ""
        val pitanje = if (pitaPlacanje) " Da li je vožnja plaćena?" else ""
        govor.reci("Vožnja $broj, čekanje $minuti minuta, $iznos dinara, upisano.$ukupno$pitanje")
        naPromena()
        return null
    }

    /**
     * Ručni unos cene za vožnju iz spiska koja još nema cenu (glasovna komanda radi i dalje).
     * Vraća poruku o grešci ili null ako je cena upisana.
     */
    fun upisiCenuVoznji(broj: Int, cenaTekst: String): String? {
        val voznja = red.voznja(broj) ?: return "Vožnja $broj ne postoji."
        if (voznja.cena != null) return "Vožnja $broj već ima cenu ${voznja.cena} dinara."
        val iznos = cenaTekst.trim().toIntOrNull()
        if (iznos == null || iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA) {
            return "Cena mora biti od ${CenaParser.MIN_CENA} do ${CenaParser.MAX_CENA} RSD."
        }
        cekanje = null
        postaviCenu(Cena(iznos, broj))
        // Cena poslednje vožnje kucana rukom: tu se vožnja i završava.
        val poslednja = red.sve()
            .filter { !CekanjeSat.jeCekanje(it.adresa) }
            .maxByOrNull { it.broj }
        val oznaka = smena?.oznaka
        if (poslednja?.broj == broj && oznaka != null) zatraziGps(oznaka, broj, false)
        naPromena()
        return null
    }

    /**
     * Ispravka cene vožnje iz spiska koja već ima cenu (dodir na cenu, posle PIN-a). Isti put kao
     * kad se cena menja glasom: cena se čuva, aplikacija izgovori promenu, a [poništi] je vraća.
     * Vraća poruku o grešci ili null ako je cena promenjena.
     */
    fun ispraviCenuVoznji(broj: Int, cenaTekst: String): String? {
        val voznja = red.voznja(broj) ?: return "Vožnja $broj ne postoji."
        val stara = voznja.cena ?: return "Vožnja $broj još nema cenu."
        val iznos = cenaTekst.trim().toIntOrNull()
        if (iznos == null || iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA) {
            return "Cena mora biti od ${CenaParser.MIN_CENA} do ${CenaParser.MAX_CENA} RSD."
        }
        if (iznos == stara) return null
        cekanje = null
        postaviCenu(Cena(iznos, broj))
        naPromena()
        return null
    }

    /** Upisuje cenu izmerenu preko GPS-a. Cenu koja je već upisana ne menja. */
    fun upisiIzmerenuCenu(oznaka: String, broj: Int, iznos: Int) {
        val voznja = red.voznja(broj)
        if (smena?.oznaka != oznaka || voznja == null) {
            govor.reci("Ne postoji vožnja $broj.")
        } else if (voznja.cena != null) {
            govor.reci("Vožnja $broj već ima cenu ${voznja.cena} dinara.")
        } else {
            postaviCenu(Cena(iznos, broj))
            zatraziGps(oznaka, broj, false)
        }
        naPromena()
    }

    private fun primiAdresu(prepoznata: String, p: Prepoznato) {
        val izbor = IzborUlice.izaberi(prepoznata, p.alternative, ulice)
        val adresa = izbor.adresa
        if (izbor.proveri || nepouzdano(p)) {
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
        val ukupno = sve.sumOf { Dug.iznos(it) }
        skladiste.sacuvajSmenu(null)
        smena = null
        red = RedVoznji()
        radnje.clear()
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
        val pre = red.sve()
        val staroKraj = voznja.vremeZavrsetka
        val izmenjena = red.postaviKraj(broj, kraj)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            val opis = if (staroKraj == null) {
                "Vožnja $broj, kraj je uklonjen."
            } else {
                val staro = Instant.ofEpochMilli(staroKraj).atZone(zona)
                "Vožnja $broj, kraj je vraćen na ${oblikVremena(staro.hour, staro.minute)}."
            }
            zapamtiRadnju(pre, opis)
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
        val pre = red.sve()
        val staraAdresa = red.voznja(broj)?.adresa ?: ""
        val izmenjena = red.promeniAdresu(broj, adresa)
        if (izmenjena == null) {
            govor.reci("Ne postoji vožnja $broj.")
            return
        }
        val oznaka = smena?.oznaka
        val sacuvano = oznaka != null && skladiste.azuriraj(oznaka, izmenjena)
        if (sacuvano) {
            zapamtiRadnju(pre, "Vožnja $broj, adresa je vraćena na $staraAdresa.")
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
        val obrisanoIzBaze = oznaka != null && skladiste.obrisiIPoravnaj(oznaka, broj)
        if (!obrisanoIzBaze) {
            govor.reci("Vožnja $broj nije obrisana. Proverite telefon.")
            return
        }
        val pre = red.sve()
        red.obrisiIPoravnaj(broj)
        zapamtiRadnju(pre, "Vožnja $broj, ${voznja.adresa} je vraćena.")
        govor.reci("Vožnja $broj, ${voznja.adresa} je obrisana.")
    }

    /** Brisanje vožnje dugmetom OBRIŠI. PIN se traži u aplikaciji pre ovog poziva. */
    fun obrisiIzSpiska(broj: Int) {
        cekanje = null
        obrisiVoznju(broj)
        naPromena()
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
        val pre = red.sve()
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
                        "Vožnja ${voznja.broj}, ${voznja.adresa}, ${cena.iznos} dinara" +
                            if (voznja.cekanjeIznos > 0) {
                                ", sa čekanjem ${voznja.cena} dinara"
                            } else {
                                ""
                            }
                    } else {
                        "Vožnja ${voznja.broj}, cena promenjena sa ${rezultat.prethodnaCena} " +
                            "na ${cena.iznos} dinara."
                    }
                    val kljucSela = StalneCene.kljuc(voznja.adresa)
                    val staraCenaSela =
                        if (kljucSela != null) skladiste.stalneCene()[kljucSela] else null
                    // Cena sela se pamti bez čekanja.
                    val bezCekanja = if (rezultat.prethodnaCena == null) {
                        cena.iznos
                    } else {
                        cena.iznos - voznja.cekanjeIznos
                    }
                    val dodatak =
                        if (bezCekanja > 0) zapamtiAkoSelo(voznja.adresa, bezCekanja) else null
                    val opis = if (rezultat.prethodnaCena == null) {
                        "Vožnja ${voznja.broj}, cena ${cena.iznos} je uklonjena."
                    } else {
                        "Vožnja ${voznja.broj}, cena je vraćena na ${rezultat.prethodnaCena}."
                    }
                    zapamtiRadnju(
                        pre,
                        opis,
                        if (dodatak != null) kljucSela else null,
                        staraCenaSela
                    )
                    if (rezultat.prethodnaCena == null && cena.brojVoznje == null && oznaka != null) {
                        zatraziGps(oznaka, voznja.broj, false)
                    }
                    // Posle prve cene najavi sledeću vožnju u nizu (najstariju bez cene).
                    val sledeca = if (rezultat.prethodnaCena == null) {
                        red.sve().filter { it.cena == null }.minByOrNull { it.broj }
                    } else {
                        null
                    }
                    val najava = sledeca?.let { "Sledeća vožnja ${it.broj}, ${it.adresa}." }
                    if (dodatak != null) {
                        govor.reci(
                            osnova.trimEnd('.') + ". " + dodatak +
                                (if (najava != null) " $najava" else "")
                        )
                    } else {
                        govor.reci(if (najava != null) osnova.trimEnd('.') + ". " + najava else osnova)
                    }
                    val poslednja = red.sve()
                        .filter { !CekanjeSat.jeCekanje(it.adresa) }.maxByOrNull { it.broj }
                    if (naPlaceno != null && rezultat.prethodnaCena == null &&
                        poslednja?.broj == voznja.broj
                    ) {
                        cekanje = Cekanje.PotvrdaPlacanja(voznja.broj)
                        govor.reci("Da li je vožnja plaćena? Reci da ili ne.")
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

    /** "Vožnja 27 plaćena" ili "vožnja 27 neplaćena". Vraća false ako to nije ta komanda. */
    private fun obradiPlacanje(tekst: String): Boolean {
        if (naPlaceno == null) return false
        var t = tekst.lowercase().replace("ž", "z").replace("ć", "c").replace("č", "c")
        listOf(
            "jedan", "dva", "tri", "cetiri", "pet", "sest", "sedam", "osam", "devet", "deset"
        ).forEachIndexed { i, rec -> t = t.replace(Regex("\\b$rec\\b"), "${i + 1}") }
        val nadjeno = Regex(
            "^\\s*(?:voznj[au]\\s*)?(?:broj\\s*)?(\\d{1,3})\\.?\\s*(?:je\\s+)?(ne\\s*)?plac[a-z]*[.!]?\\s*$"
        ).find(t) ?: return false
        oznaciPlacanje(nadjeno.groupValues[1].toInt(), nadjeno.groupValues[2].isEmpty())
        return true
    }

    private fun oznaciPlacanje(broj: Int, placeno: Boolean) {
        val voznja = red.voznja(broj)
        if (voznja == null) {
            govor.reci("Ne postoji vožnja $broj.")
        } else if (voznja.cena == null) {
            govor.reci("Vožnja $broj nema cenu.")
        } else {
            naPlaceno?.invoke(voznja, placeno)
            govor.reci("Vožnja $broj je ${if (placeno) "plaćena" else "neplaćena"}.")
        }
    }

    private fun potvrdi(cek: Cekanje) {
        when (cek) {
            is Cekanje.PotvrdaPlacanja -> oznaciPlacanje(cek.broj, true)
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

    private fun dodajAdresu(adresa: String, ipak: Boolean, gps: Boolean = true) {
        cekamCenu = false
        val sada = sat()
        val trenutna = smena
        val potrebna = jedinstvenaSmena(SmenaPravilo.zaNovuVoznju(trenutna, sada, zona), trenutna)
        if (trenutna == null || potrebna.oznaka != trenutna.oznaka) {
            smena = potrebna
            red = RedVoznji()
            radnje.clear()
            skladiste.sacuvajSmenu(potrebna)
        }

        val pre = red.sve()
        when (val rezultat = red.dodaj(adresa, sada, ipak)) {
            is DodavanjeRezultat.Dodata -> {
                val voznja = rezultat.voznja
                val sacuvano = skladiste.dodaj(potrebna.oznaka, voznja)
                if (!sacuvano) {
                    govor.reci(
                        "Vožnja ${voznja.broj} je upisana, ali nije sačuvana. Proverite telefon."
                    )
                } else {
                    zapamtiRadnju(pre, "Vožnja ${voznja.broj}, ${voznja.adresa} je uklonjena.")
                    naNovaVoznja(voznja)
                    if (gps) zatraziGps(potrebna.oznaka, voznja.broj, true)
                    val kljuc = StalneCene.kljuc(voznja.adresa)
                    val zapamcena =
                        if (kljuc != null) StalneCene.nadji(skladiste.stalneCene(), kljuc) else null
                    // Opomena za zaboravljenu cenu. Izgovara se PRE potvrde nove vožnje.
                    val prosla = pre.filter { !CekanjeSat.jeCekanje(it.adresa) }.maxByOrNull { it.broj }
                    if (prosla != null && prosla.cena == null) {
                        govor.reci("Pažnja, vožnja ${prosla.broj} nema cenu.")
                    }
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

    // ---- GPS adrese ----

    /**
     * Traži trenutnu lokaciju za tačno jednu vožnju (smena + broj) i ne čeka je.
     * Odgovor stiže kasnije na glavnoj niti i upisuje se samo u tu vožnju.
     */
    private fun zatraziGps(oznaka: String, broj: Int, start: Boolean) {
        try {
            lokacija.zatrazi { mesto -> primeniGps(oznaka, broj, start, mesto) }
        } catch (e: Exception) {
            // Greška sa lokacijom nikad ne sme da dira vožnju ni cenu.
        }
    }

    private fun primeniGps(oznaka: String, broj: Int, start: Boolean, mesto: MestoVozaca?) {
        if (mesto == null) return
        try {
            if (smena?.oznaka != oznaka) return
            val nova = if (start) {
                red.postaviStartGps(broj, mesto.adresa, mesto.lat, mesto.lon)
            } else {
                red.postaviKrajGps(broj, mesto.adresa, mesto.lat, mesto.lon)
            }
            val izmenjena = nova ?: return
            skladiste.azuriraj(oznaka, izmenjena)
            dopuniSnimke(oznaka, izmenjena, start)
            naPromena()
        } catch (e: Exception) {
            // Kasni GPS odgovor ne sme da obori aplikaciju.
        }
    }

    /**
     * Kasni GPS odgovor upisuje se i u snimke za poništavanje, da poništavanje kasnije
     * ne bi obrisalo adresu koja je stigla posle snimka. Završna adresa ide samo u snimke
     * u kojima vožnja već ima cenu, da poništena cena ne ostane sa završnom adresom.
     */
    private fun dopuniSnimke(oznaka: String, izmenjena: Voznja, start: Boolean) {
        for (radnja in radnje) {
            if (radnja.smena != oznaka) continue
            radnja.pre = radnja.pre.map { v ->
                if (v.broj != izmenjena.broj) {
                    v
                } else if (start && v.startnaAdresa == null && v.startLat == null) {
                    v.copy(
                        startnaAdresa = izmenjena.startnaAdresa,
                        startLat = izmenjena.startLat,
                        startLon = izmenjena.startLon
                    )
                } else if (!start && v.cena != null && v.zavrsnaAdresa == null && v.krajLat == null) {
                    v.copy(
                        zavrsnaAdresa = izmenjena.zavrsnaAdresa,
                        krajLat = izmenjena.krajLat,
                        krajLon = izmenjena.krajLon
                    )
                } else {
                    v
                }
            }
        }
    }

    // ---- poništavanje ----

    /** Pamti stanje pre radnje. Čuva se poslednjih MAX_RADNJI radnji. */
    private fun zapamtiRadnju(
        pre: List<Voznja>,
        opis: String,
        kljucSela: String? = null,
        staraCenaSela: Int? = null
    ) {
        val oznaka = smena?.oznaka ?: return
        radnje.add(Radnja(oznaka, pre, opis, kljucSela, staraCenaSela))
        while (radnje.size > MAX_RADNJI) radnje.removeAt(0)
    }

    /** Tačno za komandu poništi (jedna reč, eventualno uz još jednu). */
    private fun jePonisti(tekst: String): Boolean {
        val reci = KomandaParser.pripremi(tekst)
            .split(" ")
            .map { TekstLatinica.bezDijakritika(it).lowercase() }
            .filter { it.isNotEmpty() }
        return reci.isNotEmpty() && reci.size <= 2 && reci[0] == "ponisti"
    }

    /**
     * Poništava poslednju radnju (glasom ili dugmetom). Bez pitanja, samo izgovori šta je vratila.
     * Ako aplikacija upravo čeka odgovor (da/ne, nova adresa ili cena), poništava se samo to
     * pitanje, a radnje se ne diraju.
     */
    fun ponisti() {
        cekamCenu = false
        if (cekanje != null) {
            cekanje = null
            govor.reci("U redu, odbačeno.")
            naPromena()
            return
        }
        val radnja = radnje.lastOrNull()
        if (radnja == null || radnja.smena != smena?.oznaka) {
            radnje.clear()
            govor.reci("Nema šta da se poništi.")
            naPromena()
            return
        }
        val trenutno = red.sve()
        if (!uskladiBazu(radnja.smena, trenutno, radnja.pre)) {
            govor.reci("Poništavanje nije uspelo. Proverite telefon.")
            naPromena()
            return
        }
        radnje.removeAt(radnje.size - 1)
        red = RedVoznji(radnja.pre)
        val kljuc = radnja.kljucSela
        if (kljuc != null) {
            val stara = radnja.staraCenaSela
            if (stara != null) skladiste.zapamtiCenu(kljuc, stara) else skladiste.zaboraviCenu(kljuc)
        }
        govor.reci("Poništeno. " + radnja.opis)
        naPromena()
    }

    /** Dovodi bazu u stanje `cilj`: briše vožnje koje su viška, dodaje one koje fale i ispravlja izmenjene. */
    private fun uskladiBazu(oznaka: String, trenutno: List<Voznja>, cilj: List<Voznja>): Boolean {
        var uspeh = true
        for (v in trenutno) {
            if (cilj.none { it.broj == v.broj }) {
                if (!skladiste.obrisi(oznaka, v.broj)) uspeh = false
            }
        }
        for (c in cilj) {
            val sada = trenutno.firstOrNull { it.broj == c.broj }
            if (sada == null) {
                if (!skladiste.dodaj(oznaka, c)) uspeh = false
            } else if (sada != c) {
                if (!skladiste.azuriraj(oznaka, c)) uspeh = false
            }
        }
        return uspeh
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
        const val MAX_RADNJI: Int = 5
        private const val NEMOGUCE_VREME =
            "Vreme nije moguće. Vožnja ne može trajati duže od dvanaest sati."
        private val DA_ODGOVORI = setOf("da", "tacno", "u redu", "ok", "okej", "upisi", "dodaj")
        private val NE_ODGOVORI =
            setOf("ne", "netacno", "pogresno", "nemoj", "odbaci", "odustani")
    }
}
