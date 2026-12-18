package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Neplaćene vožnje (putnik će platiti naknadno). Cena ostaje upisana, ali se ne ulazi u
 * pazar, popis ni statistiku. Vožnja se prepoznaje po vremenu unosa.
 */
object Dug {
    private const val IME = "taksi_glas_dug"
    private var skup: Set<Long> by mutableStateOf(emptySet())

    fun ucitaj(context: Context) {
        val p = context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)
        skup = p.all.filter { it.value == true }.keys.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun jeDugMs(vremeUnosa: Long): Boolean = vremeUnosa in skup

    fun jeDug(v: Voznja): Boolean = v.cena != null && v.vremeUnosa in skup

    /** Iznos koji se računa u zbir: neplaćena vožnja daje 0. */
    fun iznos(v: Voznja): Int = if (jeDug(v)) 0 else (v.cena ?: 0)

    /** Iznos neplaćene vožnje; 0 za plaćenu. */
    fun dug(v: Voznja): Int = if (jeDug(v)) (v.cena ?: 0) else 0

    fun postavi(context: Context, v: Voznja, neplaceno: Boolean) {
        val p = context.applicationContext.getSharedPreferences(IME, Context.MODE_PRIVATE)
        if (neplaceno) {
            p.edit().putBoolean(v.vremeUnosa.toString(), true).apply()
            skup = skup + v.vremeUnosa
        } else {
            p.edit().remove(v.vremeUnosa.toString()).apply()
            skup = skup - v.vremeUnosa
        }
    }
}
