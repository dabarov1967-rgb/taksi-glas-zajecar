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
     * Jedan red ispod adrese preuzimanja: "Start: X  →  Kraj: Y".
     * Vraća null za vožnje bez ijedne GPS adrese (npr. stare vožnje), pa se one prikazuju kao do sada.
     */
    fun red(v: Voznja): String? {
        val s = start(v)
        val k = kraj(v)
        if (s == null && k == null) return null
        return "Start: ${s ?: NEMA}  →  Kraj: ${k ?: NEMA}"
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
