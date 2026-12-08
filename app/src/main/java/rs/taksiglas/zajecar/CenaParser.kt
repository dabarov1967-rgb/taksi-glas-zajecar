package rs.taksiglas.zajecar

/** Prepoznata cena. brojVoznje je popunjen samo ako je izgovoreno "vožnja N". */
data class Cena(val iznos: Int, val brojVoznje: Int?)

object CenaParser {

    const val MIN_CENA = 50
    const val MAX_CENA = 20000

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val RECI_VOZNJE = setOf("voznja", "voznju")
    private val RECI_CENE = setOf("cena", "cenu")
    private val RECI_VEZE = setOf("je", "na")
    private val RECI_VALUTE = setOf("dinara", "dinar", "din", "rsd")

    /**
     * Vraća cenu ili null ako tekst nije jasna cena.
     * cekamCenu = true kad je pritisnuto dugme za cenu; tada je dovoljan i sam iznos.
     */
    fun razumi(tekst: String, cekamCenu: Boolean): Cena? {
        val reci = KomandaParser.pripremi(tekst)
            .split(" ")
            .filter { it.isNotEmpty() }
            .map { TekstLatinica.bezDijakritika(it) }
        if (reci.isEmpty()) return null

        var i = 0
        var broj: Int? = null
        var imaReciCena = false

        if (i + 1 < reci.size && reci[i] in RECI_VOZNJE && SAMO_CIFRE.matches(reci[i + 1])) {
            broj = reci[i + 1].toIntOrNull() ?: return null
            i += 2
        }
        if (i < reci.size && reci[i] in RECI_CENE) {
            imaReciCena = true
            i++
        }
        while (i < reci.size && reci[i] in RECI_VEZE) i++

        if (i >= reci.size || !SAMO_CIFRE.matches(reci[i])) return null
        val iznos = reci[i].toIntOrNull() ?: return null
        i++
        if (i < reci.size && reci[i] in RECI_VALUTE) i++
        if (i != reci.size) return null

        if (!cekamCenu && !imaReciCena && broj == null) return null
        if (iznos < MIN_CENA || iznos > MAX_CENA) return null
        return Cena(iznos, broj)
    }
}
