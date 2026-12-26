package rs.taksiglas.zajecar

/** Pamćenje cena za sela: "Selo Vrbica" i svaka sledeća vožnja tamo dobija zapamćenu cenu. */
object StalneCene {

    /** Gradovi za koje se cena pamti kad se upiše samo ime grada (bez kvačica). */
    private val GRADOVI: Set<String> = setOf(
        "beograd", "aerodrom beograd", "nis", "aerodrom nis", "bor", "negotin", "knjazevac",
        "sokobanja", "soko banja", "paracin", "cuprija", "jagodina", "kladovo", "majdanpek",
        "kragujevac", "krusevac", "aleksinac", "boljevac", "pozarevac", "smederevo",
        "novi sad", "subotica", "leskovac", "vranje", "pirot", "svrljig", "kraljevo", "cacak",
        "uzice", "vrnjacka banja", "donji milanovac", "zagubica", "petrovac na mlavi"
    )

    /** Ime grada ako je adresa samo grad ("Niš") ili počinje rečju "grad". Inače null. */
    fun grad(adresa: String): String? {
        val reci = adresa.trim().split(" ").filter { it.isNotEmpty() }
            .map { TekstLatinica.bezDijakritika(TekstLatinica.izCirilice(it)).lowercase() }
        if (reci.isEmpty() || reci.any { rec -> rec.any { c -> c.isDigit() } }) return null
        if (reci[0] == "grad") {
            return if (reci.size > 1) reci.drop(1).joinToString(" ") else null
        }
        val ceo = reci.joinToString(" ")
        return if (ceo in GRADOVI) ceo else null
    }

    /**
     * Ključ za pamćenje cene: "Selo Vrbica 12" postaje "selo vrbica", a "Niš" ili "grad Niš"
     * postaje "grad nis". Za ostale adrese null.
     */
    fun kljuc(adresa: String): String? {
        val imeGrada = grad(adresa)
        if (imeGrada != null) return "grad " + imeGrada
        val reci = adresa.trim().split(" ").filter { it.isNotEmpty() }
        if (reci.size < 2) return null
        if (TekstLatinica.bezDijakritika(reci[0]) != "selo") return null

        val ostatak = reci.drop(1)
            .filter { rec -> rec.none { c -> c.isDigit() } }
            .map { rec -> TekstLatinica.bezDijakritika(rec).filter { c -> c.isLetter() } }
            .filter { it.isNotEmpty() }
        if (ostatak.isEmpty()) return null
        return "selo " + ostatak.joinToString(" ")
    }

    /** Broj izmena slova potrebnih da se jedan tekst pretvori u drugi. */
    fun razdaljina(a: String, b: String): Int {
        if (a == b) return 0
        var prethodni = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val trenutni = IntArray(b.length + 1)
            trenutni[0] = i
            for (j in 1..b.length) {
                val zamena = if (a[i - 1] == b[j - 1]) 0 else 1
                trenutni[j] = minOf(
                    trenutni[j - 1] + 1,
                    prethodni[j] + 1,
                    prethodni[j - 1] + zamena
                )
            }
            prethodni = trenutni
        }
        return prethodni[b.length]
    }

    /**
     * Traži zapamćenu cenu: tačan ključ, a ako ga nema, naziv koji se razlikuje za jedno slovo
     * (samo kad je naziv dug najmanje 5 slova, da se kratka imena ne mešaju).
     */
    fun nadji(zapamcene: Map<String, Int>, kljuc: String): Int? {
        val tacna = zapamcene[kljuc]
        if (tacna != null) return tacna
        // Gradovi moraju da se poklope tačno.
        if (kljuc.startsWith("grad ")) return null

        val naziv = kljuc.removePrefix("selo ")
        if (naziv.length < 5) return null

        var najbolja: Int? = null
        var najmanjaRazlika = 2
        for ((k, cena) in zapamcene.filterKeys { it.startsWith("selo ") }) {
            val razlika = razdaljina(naziv, k.removePrefix("selo "))
            if (razlika < najmanjaRazlika) {
                najmanjaRazlika = razlika
                najbolja = cena
            }
        }
        return najbolja
    }
}
