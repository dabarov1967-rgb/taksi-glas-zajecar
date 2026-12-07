package rs.taksiglas.zajecar

import java.time.ZoneId

/** Izgovara tekst naglas. U aplikaciji je to Android govor, u testovima lažna verzija. */
interface Govor {
    fun reci(tekst: String)
}

/** Čuva vožnje i trenutnu smenu. */
interface Skladiste {
    fun ucitaj(oznakaSmene: String): List<Voznja>
    fun dodaj(oznakaSmene: String, voznja: Voznja): Boolean
    fun ucitajSmenu(): SmenaStanje?
    fun sacuvajSmenu(smena: SmenaStanje?)
}

class UpravljacVoznji(
    private val govor: Govor,
    private val skladiste: Skladiste,
    private val sat: () -> Long,
    private val zona: ZoneId = ZoneId.systemDefault(),
    private val naPromena: () -> Unit = {}
) {

    private sealed class Cekanje {
        data class PotvrdaAdrese(val adresa: String) : Cekanje()
        data class PotvrdaDuplikata(val adresa: String) : Cekanje()
    }

    private enum class Odgovor { DA, NE, NIJE_ODGOVOR }

    private var smena: SmenaStanje? = skladiste.ucitajSmenu()
    private var red: RedVoznji =
        RedVoznji(smena?.let { skladiste.ucitaj(it.oznaka) } ?: emptyList())
    private var cekanje: Cekanje? = null

    val voznje: List<Voznja> get() = red.sve()
    val oznakaSmene: String? get() = smena?.oznaka
    val cekaPotvrdu: Boolean get() = cekanje != null

    /** Poziva se kad prepoznavač govora vrati rezultat. */
    fun naRezultat(p: Prepoznato) {
        val cek = cekanje
        if (cek != null) {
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
                    if (KomandaParser.razumi(p.tekst) is Komanda.NovaAdresa) {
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
        when (val komanda = KomandaParser.razumi(p.tekst)) {
            is Komanda.NovaAdresa -> {
                if (nepouzdano(p)) {
                    cekanje = Cekanje.PotvrdaAdrese(komanda.adresa)
                    govor.reci("Da li je tačno: ${komanda.adresa}? Reci da ili ne.")
                } else {
                    dodajAdresu(komanda.adresa, false)
                }
            }
            is Komanda.Nepoznata -> {
                if (liciNaNovuAdresu(p.tekst)) {
                    govor.reci("Nije jasno. Ponovite adresu.")
                }
            }
        }
    }

    private fun potvrdi(cek: Cekanje) {
        when (cek) {
            is Cekanje.PotvrdaAdrese -> dodajAdresu(cek.adresa, false)
            is Cekanje.PotvrdaDuplikata -> dodajAdresu(cek.adresa, true)
        }
    }

    private fun dodajAdresu(adresa: String, ipak: Boolean) {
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
                if (sacuvano) {
                    govor.reci("Vožnja ${voznja.broj}, ${voznja.adresa}")
                } else {
                    govor.reci(
                        "Vožnja ${voznja.broj} je upisana, ali nije sačuvana. Proverite telefon."
                    )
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

    private fun nepouzdano(p: Prepoznato): Boolean {
        val pouzdanost = p.pouzdanost ?: return false
        return pouzdanost < PRAG_POUZDANOSTI
    }

    private fun liciNaNovuAdresu(tekst: String): Boolean {
        val prva = KomandaParser.pripremi(tekst)
            .split(" ")
            .firstOrNull { it.isNotEmpty() }
            ?: return false
        return TekstLatinica.bezDijakritika(prva).startsWith("nov")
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
        private val DA_ODGOVORI = setOf("da", "tacno", "u redu", "ok", "okej", "upisi", "dodaj")
        private val NE_ODGOVORI = setOf("ne", "netacno", "pogresno", "nemoj", "odbaci")
    }
}
