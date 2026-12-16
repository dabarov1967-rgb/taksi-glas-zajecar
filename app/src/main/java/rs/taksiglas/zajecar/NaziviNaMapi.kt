package rs.taksiglas.zajecar

/**
 * Ulice koje Google Maps zove drugačije nego naš spisak.
 * Samo za navigaciju: u listi vožnji ostaje ime iz spiska.
 *
 * Dodavanje nove ulice: nova linija  "ime iz spiska" to "ime kako ga piše Google Maps",
 * pazi na zarez na kraju svake linije osim poslednje.
 */
object NaziviNaMapi {

    private val RAZLIKE: List<Pair<String, String>> = listOf(
        "27. marta" to "27. mart",
        "7. septembra" to "7. septembar"
    ).map { (izSpiska, naMapi) -> UliceZajecar.normalizuj(izSpiska) to naMapi }

    /** Ako Google Maps zna ulicu pod drugim imenom, menja ime ulice; kućni broj ostaje. */
    fun zaNavigaciju(adresa: String): String {
        val n = UliceZajecar.normalizuj(adresa)
        for ((izSpiska, naMapi) in RAZLIKE) {
            if (n == izSpiska) return naMapi
            if (n.startsWith("$izSpiska ")) return naMapi + n.substring(izSpiska.length)
        }
        return adresa
    }

    /** Obrnuto: ako je adresa zapisana kao na Google Maps-u, vraća ime iz našeg spiska. */
    fun izSpiska(adresa: String): String {
        val n = UliceZajecar.normalizuj(adresa)
        for ((izSpiska, naMapi) in RAZLIKE) {
            val m = UliceZajecar.normalizuj(naMapi)
            if (n == m) return izSpiska
            if (n.startsWith("$m ")) return izSpiska + n.substring(m.length)
        }
        return adresa
    }
}
