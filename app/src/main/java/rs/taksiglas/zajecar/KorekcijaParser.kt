package rs.taksiglas.zajecar

sealed class Korekcija {
    /** brojVoznje je prazan kad se menja cena poslednje vožnje kojoj je upisana cena. */
    data class PromeniCenu(val iznos: Int, val brojVoznje: Int?) : Korekcija()

    /** Rečeno je "promeni cenu vožnja 3" bez iznosa: aplikacija traži novu cenu. */
    data class TraziCenuZaVoznju(val brojVoznje: Int) : Korekcija()

    /** Otvara navigaciju do adrese vožnje. brojVoznje je prazan za poslednju vožnju. */
    data class Navigacija(val brojVoznje: Int?) : Korekcija()

    /** brojVoznje je prazan kad se briše poslednja vožnja. */
    data class ObrisiVoznju(val brojVoznje: Int?) : Korekcija()

    /** brojVoznje je prazan kad se ispravlja adresa poslednje vožnje. */
    data class IspraviAdresu(val brojVoznje: Int?) : Korekcija()

    /** brojVoznje je prazan kad se menja kraj vožnje kojoj je cena poslednja upisana. */
    data class PromeniKraj(val brojVoznje: Int?, val sat: Int, val minut: Int) : Korekcija()

    /** Zatvara trenutni dan i počinje novi. */
    object ZavrsiDan : Korekcija()
}

object KorekcijaParser {

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val GLAGOLI_IZMENE = setOf("promeni", "ispravi", "izmeni")
    private val GLAGOLI_BRISANJA = setOf("obrisi", "izbrisi")
    private val GLAGOLI_ZAVRSETKA = setOf("zavrsi", "zatvori")
    private val RECI_CENE = setOf("cenu", "cena")
    private val RECI_VOZNJE = setOf("voznja", "voznje", "voznju", "voznji")
    private val PREDLOZI_ISPRED_VOZNJE = setOf("za", "u", "kod")
    private val GLAGOLI_NAVIGACIJE = setOf("navigacija", "navigaciju", "navigiraj")
    private val RECI_POSLEDNJA = setOf("poslednju", "poslednja", "poslednje", "zadnju", "zadnja", "zadnje")
    private val RECI_VALUTE = setOf("dinara", "dinar", "din", "rsd")

    /** Vraća ispravku ili null ako tekst nije jasna ispravka. */
    fun razumi(tekst: String): Korekcija? {
        val reci = KomandaParser.pripremi(tekst)
            .split(" ")
            .filter { it.isNotEmpty() }
            .map { TekstLatinica.bezDijakritika(it) }
        if (reci.isNotEmpty() && reci[0] in GLAGOLI_NAVIGACIJE) return navigacija(reci.drop(1))
        if (reci.size < 2) return null

        val glagol = reci[0]
        val druga = reci[1]
        return when {
            glagol in GLAGOLI_IZMENE && druga in RECI_CENE -> promeniCenu(reci.drop(2))
            glagol in GLAGOLI_IZMENE &&
                (druga == "adresu" || (druga == "poslednju" && reci.getOrNull(2) == "adresu")) ->
                ispraviAdresu(reci.drop(1))
            glagol in GLAGOLI_IZMENE && (druga == "kraj" || druga == "zavrsetak") ->
                promeniKraj(reci.drop(2))
            glagol in GLAGOLI_IZMENE && druga == "vreme" && reci.getOrNull(2) == "zavrsetka" ->
                promeniKraj(reci.drop(3))
            glagol in GLAGOLI_ZAVRSETKA && (druga == "dan" || druga == "smenu") && reci.size == 2 ->
                Korekcija.ZavrsiDan
            glagol == "kraj" && druga == "dana" && reci.size == 2 -> Korekcija.ZavrsiDan
            glagol in GLAGOLI_BRISANJA -> obrisiVoznju(reci.drop(1))
            else -> null
        }
    }

    /** "navigacija", "navigacija vožnja 3", "navigacija do poslednje vožnje". */
    private fun navigacija(reci: List<String>): Korekcija? {
        var i = 0
        if (reci.getOrNull(i) == "do") i++
        if (i >= reci.size) return Korekcija.Navigacija(null)

        if (reci[i] in RECI_POSLEDNJA) {
            i++
            if (i < reci.size && reci[i] in RECI_VOZNJE) i++
            return if (i == reci.size) Korekcija.Navigacija(null) else null
        }

        val voznja = citajVoznju(reci, i)
        if (voznja != null) {
            return if (voznja.second == reci.size) Korekcija.Navigacija(voznja.first) else null
        }

        if (i + 1 == reci.size && SAMO_CIFRE.matches(reci[i])) {
            val broj = reci[i].toIntOrNull() ?: return null
            return Korekcija.Navigacija(broj)
        }
        return null
    }

    private fun jeVoznja(rec: String?): Boolean = rec != null && rec in RECI_VOZNJE

    /**
     * Čita "vožnja 3", "vožnju broj 3" ili "za vožnju 3" od mesta i.
     * Vraća broj vožnje i mesto posle nje, ili null ako tu nema vožnje sa brojem.
     */
    private fun citajVoznju(reci: List<String>, od: Int): Pair<Int, Int>? {
        var i = od
        if (reci.getOrNull(i) in PREDLOZI_ISPRED_VOZNJE) i++
        if (i >= reci.size || reci[i] !in RECI_VOZNJE) return null
        i++
        if (reci.getOrNull(i) == "broj") i++
        if (i >= reci.size || !SAMO_CIFRE.matches(reci[i])) return null
        val broj = reci[i].toIntOrNull() ?: return null
        return Pair(broj, i + 1)
    }

    private fun promeniCenu(reci: List<String>): Korekcija? {
        var i = 0
        var broj: Int? = null

        val voznja = citajVoznju(reci, i)
        if (voznja != null) {
            broj = voznja.first
            i = voznja.second
        }
        if (i < reci.size && reci[i] == "na") i++

        // "promeni cenu vožnja 3" bez iznosa: aplikacija pita za novu cenu.
        if (i >= reci.size && broj != null) return Korekcija.TraziCenuZaVoznju(broj)

        if (i >= reci.size || !SAMO_CIFRE.matches(reci[i])) return null
        val iznos = reci[i].toIntOrNull() ?: return null
        i++
        if (i < reci.size && reci[i] in RECI_VALUTE) i++
        if (i != reci.size) return null

        if (iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA) return null
        return Korekcija.PromeniCenu(iznos, broj)
    }

    private fun promeniKraj(reci: List<String>): Korekcija? {
        var i = 0
        var broj: Int? = null

        if (reci.getOrNull(i) == "poslednje") {
            i++
            if (jeVoznja(reci.getOrNull(i))) i++
        } else {
            val voznja = citajVoznju(reci, i)
            if (voznja != null) {
                broj = voznja.first
                i = voznja.second
            }
        }
        if (reci.getOrNull(i) == "na") i++

        val vreme = VremeZavrsetka.izReci(reci.drop(i)) ?: return null
        return Korekcija.PromeniKraj(broj, vreme.sat, vreme.minut)
    }

    private fun ispraviAdresu(reci: List<String>): Korekcija? {
        var i = 0
        if (reci.getOrNull(i) == "poslednju") i++
        if (reci.getOrNull(i) != "adresu") return null
        i++

        var broj: Int? = null
        val voznja = citajVoznju(reci, i)
        if (voznja != null) {
            broj = voznja.first
            i = voznja.second
        }
        if (i != reci.size) return null
        return Korekcija.IspraviAdresu(broj)
    }

    private fun obrisiVoznju(reci: List<String>): Korekcija? {
        var i = 0
        var poslednju = false
        if (reci.getOrNull(i) == "poslednju") {
            poslednju = true
            i++
        }

        val rec = reci.getOrNull(i)
        if (rec == null || rec !in RECI_VOZNJE) return null
        i++

        if (reci.getOrNull(i) == "broj") i++
        var broj: Int? = null
        if (i < reci.size && SAMO_CIFRE.matches(reci[i])) {
            broj = reci[i].toIntOrNull() ?: return null
            i++
        }
        if (i != reci.size) return null

        if (!poslednju && broj == null) return null
        if (poslednju && broj != null) return null
        return Korekcija.ObrisiVoznju(broj)
    }
}
