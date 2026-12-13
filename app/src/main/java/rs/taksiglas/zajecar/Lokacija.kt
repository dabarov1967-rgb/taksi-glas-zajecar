package rs.taksiglas.zajecar

/**
 * Jedno očitano mesto: koordinate i, ako je obrnuto geokodiranje uspelo, naziv ulice
 * (sa kućnim brojem kad ga ima). Adresa je prazna kad se ne može pouzdano odrediti.
 */
data class MestoVozaca(
    val lat: Double,
    val lon: Double,
    val adresa: String?
)

/**
 * Izvor trenutne lokacije. zatrazi() ne sme da blokira. povratno se poziva tačno jednom,
 * na glavnoj niti: sa mestom, ili sa null kad lokacija nije dostupna.
 */
interface LokacijaIzvor {
    fun zatrazi(povratno: (MestoVozaca?) -> Unit)
}

/** Kad lokacija nije uključena: odmah javlja da je nema. */
object NemaLokacije : LokacijaIzvor {
    override fun zatrazi(povratno: (MestoVozaca?) -> Unit) {
        povratno(null)
    }
}

/** Mesto gde aplikacija na startu postavlja pravi izvor lokacije. U testovima ostaje NemaLokacije. */
object LokacijaPodrska {
    @Volatile
    var izvor: LokacijaIzvor = NemaLokacije
}
