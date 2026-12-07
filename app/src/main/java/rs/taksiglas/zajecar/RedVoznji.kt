package rs.taksiglas.zajecar

data class Voznja(
    val broj: Int,
    val adresa: String,
    val cena: Int?,
    val vremeUnosa: Long,
    val vremeZavrsetka: Long? = null
)

sealed class DodavanjeRezultat {
    data class Dodata(val voznja: Voznja) : DodavanjeRezultat()
    data class MoguciDuplikat(val postojeca: Voznja) : DodavanjeRezultat()
}

class RedVoznji(pocetne: List<Voznja> = emptyList()) {

    private val lista: MutableList<Voznja> = pocetne.sortedBy { it.broj }.toMutableList()

    fun sve(): List<Voznja> = lista.toList()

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
