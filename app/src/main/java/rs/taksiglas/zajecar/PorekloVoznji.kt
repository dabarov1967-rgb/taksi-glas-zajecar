package rs.taksiglas.zajecar

import android.content.Context

/**
 * Pamti kojim dugmetom je vožnja započeta: DISPEČAR START ili VOZAČ START.
 * Vožnja se prepoznaje po vremenu unosa. Brojevi na dugmićima računaju se samo iz vožnji
 * koje su trenutno u smeni, pa obrisana ili poništena vožnja nestaje i iz broja.
 * Vožnje bez zapisa (starije od ove izmene) ne ulaze ni u jedan broj.
 */
object PorekloVoznji {

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences("taksi_glas_poreklo", Context.MODE_PRIVATE)

    /** Upisuje poreklo vožnje samo prvi put; kasniji pozivi za istu vožnju ništa ne menjaju. */
    fun zabelezi(context: Context, vremeUnosa: Long, dispecar: Boolean) {
        val p = postavke(context)
        val kljuc = "p_$vremeUnosa"
        if (p.contains(kljuc)) return
        p.edit().putString(kljuc, if (dispecar) "D" else "V").apply()
    }

    /** "D" ako je vožnja počela dugmetom DISPEČAR START, "V" ako VOZAČ START, inače null. */
    fun poreklo(context: Context, vremeUnosa: Long): String? =
        postavke(context).getString("p_$vremeUnosa", null)

    /** Par (dispečar, vozač): koliko vožnji iz liste je počelo kojim dugmetom. */
    fun brojevi(context: Context, voznje: List<Voznja>): Pair<Int, Int> {
        val p = postavke(context)
        var dispecar = 0
        var vozac = 0
        for (v in voznje) {
            when (p.getString("p_${v.vremeUnosa}", null)) {
                "D" -> dispecar++
                "V" -> vozac++
            }
        }
        return Pair(dispecar, vozac)
    }
}
