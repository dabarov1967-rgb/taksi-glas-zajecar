package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Pamti kojim dugmetom je vožnja započeta: DISPEČAR START ili VOZAČ START.
 * Vožnja se prepoznaje po vremenu unosa. Brojevi na dugmićima računaju se samo iz vožnji
 * koje su trenutno u smeni, pa obrisana ili poništena vožnja nestaje i iz broja.
 * Vožnje bez zapisa (starije od ove izmene) ne ulaze ni u jedan broj.
 */
object PorekloVoznji {

    /** Povećava se pri svakom prebacivanju, da ekran odmah osveži brojeve i oznake. */
    private var verzija by mutableStateOf(0)

    /** Posle prvog izbora vozač/baza: ekran ponovo čita brojeve i oznake. */
    fun osvezi() {
        verzija++
    }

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
    fun poreklo(context: Context, vremeUnosa: Long): String? {
        verzija // ekran prati promene
        return postavke(context).getString("p_$vremeUnosa", null)
    }

    /**
     * Prebacuje vožnju sa vozača na dispečara i obratno.
     * Vožnja bez zapisa prvo dobija vozača.
     */
    fun prebaci(context: Context, vremeUnosa: Long) {
        val novo = if (poreklo(context, vremeUnosa) == "V") "D" else "V"
        postavke(context).edit().putString("p_$vremeUnosa", novo).apply()
        verzija++
        // Ako se ta vožnja još meri, pali ili gasi pitanje o putniku.
        Merac.posleprebacivanja(context, vremeUnosa)
    }

    /** Par (dispečar, vozač): koliko vožnji iz liste je počelo kojim dugmetom. */
    fun brojevi(context: Context, voznje: List<Voznja>): Pair<Int, Int> {
        verzija // ekran prati promene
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
