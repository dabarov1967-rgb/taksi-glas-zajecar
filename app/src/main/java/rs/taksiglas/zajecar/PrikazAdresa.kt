package rs.taksiglas.zajecar

import java.util.Locale

/** Tekstovi za prikaz startne i završne (GPS) adrese u Istoriji i u PDF izveštaju. */
object PrikazAdresa {

    private const val BEZ_ADRESE = "lokacija bez adrese"
    private const val NEMA = "—"

    /** Startna adresa; "lokacija bez adrese" kad postoje samo koordinate; null kad nema ničega. */
    fun start(v: Voznja): String? = tekst(v.startnaAdresa, v.startLat)

    /** Završna adresa; "lokacija bez adrese" kad postoje samo koordinate; null kad nema ničega. */
    fun kraj(v: Voznja): String? = tekst(v.zavrsnaAdresa, v.krajLat)

    /**
     * Red ispod adrese preuzimanja: "Do: gde je vožnja završena". Kad ulica nije poznata,
     * pišu GPS koordinate. Vraća null dok vožnja nema završnu lokaciju.
     */
    fun red(v: Voznja): String? {
        val adresa = v.zavrsnaAdresa
        val mesto = if (!adresa.isNullOrBlank()) adresa else koordinate(v.krajLat, v.krajLon)
        return mesto?.let { "Do: $it" }
    }

    /** Koordinate za proveru, npr. "GPS: 43.90412, 22.26405", ili null kad ih nema. */
    fun koordinate(lat: Double?, lon: Double?): String? {
        if (lat == null || lon == null) return null
        return String.format(Locale.US, "GPS: %.5f, %.5f", lat, lon)
    }

    /** Šta piše u praznom polju za adresu: da li postoji lokacija bez adrese ili nema ničega. */
    fun zaPolje(lat: Double?): String = if (lat != null) BEZ_ADRESE else NEMA

    private fun tekst(adresa: String?, lat: Double?): String? {
        if (!adresa.isNullOrBlank()) return adresa
        if (lat != null) return BEZ_ADRESE
        return null
    }
}
