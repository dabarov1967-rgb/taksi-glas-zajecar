package rs.taksiglas.zajecar

data class Voznja(
    val broj: Int,
    val adresa: String,
    val cena: Int?,
    val vremeUnosa: Long,
    val vremeZavrsetka: Long? = null,
    /** GPS adresa mesta gde je vozač bio kad je primio adresu preuzimanja. Prazno za stare vožnje. */
    val startnaAdresa: String? = null,
    /** GPS adresa mesta gde je vozač bio kad je izgovorio cenu. Prazno za stare vožnje. */
    val zavrsnaAdresa: String? = null,
    val startLat: Double? = null,
    val startLon: Double? = null,
    val krajLat: Double? = null,
    val krajLon: Double? = null,
    /** Čekanje vezano za ovu vožnju. Kad vožnja ima cenu, iznos čekanja je već uračunat u nju. */
    val cekanjeMin: Int = 0,
    val cekanjeIznos: Int = 0
)

sealed class DodavanjeRezultat {
    data class Dodata(val voznja: Voznja) : DodavanjeRezultat()
    data class MoguciDuplikat(val postojeca: Voznja) : DodavanjeRezultat()
}

sealed class CenaRezultat {
    /** prethodnaCena je prazna kad je to prva cena vožnje, a popunjena kad se cena ispravlja. */
    data class Postavljena(val voznja: Voznja, val prethodnaCena: Int?) : CenaRezultat()
    object NemaVoznjeBezCene : CenaRezultat()
    data class NepostojecaVoznja(val broj: Int) : CenaRezultat()
}

class RedVoznji(pocetne: List<Voznja> = emptyList()) {

    private val lista: MutableList<Voznja> = pocetne.sortedBy { it.broj }.toMutableList()

    fun sve(): List<Voznja> = lista.toList()

    fun voznja(broj: Int): Voznja? = lista.firstOrNull { it.broj == broj }

    /** Vožnja sa najvećim brojem, to jest poslednja koja je dodata. */
    fun poslednja(): Voznja? = lista.maxByOrNull { it.broj }

    /** Vožnja kojoj je cena poslednja upisana (po vremenu završetka). */
    fun poslednjaSaCenom(): Voznja? =
        lista.filter { it.cena != null }.maxByOrNull { it.vremeZavrsetka ?: it.vremeUnosa }

    fun sledeciBroj(): Int = (lista.maxOfOrNull { it.broj } ?: 0) + 1

    /**
     * Dodaje novu vožnju sa sledećim brojem i bez cene.
     * Ako ista adresa postoji u poslednja 3 minuta, vraća MoguciDuplikat
     * i ništa ne upisuje, osim ako je ipak = true.
     */
    fun dodaj(adresa: String, vreme: Long, ipak: Boolean = false): DodavanjeRezultat {
        val cista = adresa.trim()
        require(cista.isNotEmpty()) { "Adresa ne sme biti prazna" }

        if (!ipak) {
            val duplikat = lista.lastOrNull { postojeca ->
                val razlika = vreme - postojeca.vremeUnosa
                istaAdresa(postojeca.adresa, cista) && razlika >= 0L && razlika <= PROZOR_DUPLIKATA_MS
            }
            if (duplikat != null) return DodavanjeRezultat.MoguciDuplikat(duplikat)
        }

        val nova = Voznja(
            broj = sledeciBroj(),
            adresa = cista,
            cena = null,
            vremeUnosa = vreme
        )
        lista.add(nova)
        return DodavanjeRezultat.Dodata(nova)
    }

    /**
     * Upisuje cenu.
     * Bez broja vožnje: najstarija vožnja koja još nema cenu.
     * Sa brojem vožnje: baš ta vožnja (ako već ima cenu, to je ispravka).
     * Vreme završetka se upisuje samo kad vožnja još nema vreme završetka.
     */
    fun postaviCenu(iznos: Int, broj: Int?, vreme: Long): CenaRezultat {
        require(iznos > 0) { "Cena mora biti veća od nule" }

        val indeks = if (broj == null) {
            lista.indexOfFirst { it.cena == null }
        } else {
            lista.indexOfFirst { it.broj == broj }
        }
        if (indeks < 0) {
            return if (broj == null) {
                CenaRezultat.NemaVoznjeBezCene
            } else {
                CenaRezultat.NepostojecaVoznja(broj)
            }
        }

        val stara = lista[indeks]
        val nova = stara.copy(
            // Prva cena: na nju se dodaje čekanje. Ispravka: upisani iznos je ukupna cena.
            cena = if (stara.cena == null) iznos + stara.cekanjeIznos else iznos,
            vremeZavrsetka = stara.vremeZavrsetka ?: vreme
        )
        lista[indeks] = nova
        return CenaRezultat.Postavljena(nova, stara.cena)
    }

    /** Upisuje unapred zapamćenu cenu a ne dira vreme završetka. Vraća null ako vožnja ne postoji. */
    fun postaviCenuBezKraja(broj: Int, iznos: Int): Voznja? {
        require(iznos > 0) { "Cena mora biti veća od nule" }
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val stara = lista[indeks]
        val nova = stara.copy(cena = if (stara.cena == null) iznos + stara.cekanjeIznos else iznos)
        lista[indeks] = nova
        return nova
    }

    /** Dodaje čekanje vožnji; ako već ima cenu, cena raste za iznos čekanja. */
    fun dodajCekanje(broj: Int, minuti: Int, iznos: Int): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val stara = lista[indeks]
        val nova = stara.copy(
            cena = stara.cena?.plus(iznos),
            cekanjeMin = stara.cekanjeMin + minuti,
            cekanjeIznos = stara.cekanjeIznos + iznos
        )
        lista[indeks] = nova
        return nova
    }

    /** Menja vreme završetka vožnje i vraća izmenjenu vožnju, ili null ako ne postoji. */
    fun postaviKraj(broj: Int, kraj: Long): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val nova = lista[indeks].copy(vremeZavrsetka = kraj)
        lista[indeks] = nova
        return nova
    }

    /**
     * Upisuje startnu GPS lokaciju, ali samo ako je vožnja još nema.
     * Vraća izmenjenu vožnju, ili null ako vožnja ne postoji ili već ima startnu lokaciju.
     */
    fun postaviStartGps(broj: Int, adresa: String?, lat: Double, lon: Double): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val stara = lista[indeks]
        if (stara.startnaAdresa != null || stara.startLat != null) return null
        val nova = stara.copy(startnaAdresa = adresa, startLat = lat, startLon = lon)
        lista[indeks] = nova
        return nova
    }

    /**
     * Upisuje završnu GPS lokaciju, ali samo ako vožnja ima cenu i još nema završnu lokaciju.
     * Vraća izmenjenu vožnju, ili null ako vožnja ne postoji, nema cenu ili već ima završnu lokaciju.
     */
    fun postaviKrajGps(broj: Int, adresa: String?, lat: Double, lon: Double): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val stara = lista[indeks]
        if (stara.cena == null) return null
        if (stara.zavrsnaAdresa != null || stara.krajLat != null) return null
        val nova = stara.copy(zavrsnaAdresa = adresa, krajLat = lat, krajLon = lon)
        lista[indeks] = nova
        return nova
    }

    /** Briše vožnju i vraća je, ili vraća null ako ne postoji. */
    fun obrisi(broj: Int): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        return lista.removeAt(indeks)
    }

    /**
     * Briše vožnju i spušta brojeve svih kasnijih za jedan, da nema rupe u nizu.
     * Vraća obrisanu vožnju, ili null ako ne postoji.
     */
    fun obrisiIPoravnaj(broj: Int): Voznja? {
        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val obrisana = lista.removeAt(indeks)
        for (i in lista.indices) {
            if (lista[i].broj > broj) lista[i] = lista[i].copy(broj = lista[i].broj - 1)
        }
        return obrisana
    }

    /** Menja adresu vožnje i vraća izmenjenu vožnju, ili null ako ne postoji. */
    fun promeniAdresu(broj: Int, adresa: String): Voznja? {
        val cista = adresa.trim()
        require(cista.isNotEmpty()) { "Adresa ne sme biti prazna" }

        val indeks = lista.indexOfFirst { it.broj == broj }
        if (indeks < 0) return null
        val nova = lista[indeks].copy(adresa = cista)
        lista[indeks] = nova
        return nova
    }

    private fun istaAdresa(a: String, b: String): Boolean {
        return kljucAdrese(a) == kljucAdrese(b)
    }

    private fun kljucAdrese(adresa: String): String {
        return TekstLatinica.bezDijakritika(adresa).filter { it.isLetterOrDigit() }
    }

    companion object {
        const val PROZOR_DUPLIKATA_MS: Long = 3L * 60L * 1000L
    }
}
