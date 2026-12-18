package rs.taksiglas.zajecar

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class SmenaStanje(val oznaka: String, val pocetakMs: Long)

object SmenaPravilo {

    const val TRAJANJE_SMENE_MS: Long = 12L * 60L * 60L * 1000L

    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /**
     * Određuje u kojoj smeni je nova vožnja.
     * Ako smena ne postoji (nikad nije počela ili je dan završen dugmetom ZAVRŠI DAN),
     * počinje nova smena u trenutku "sada". Inače vožnja ostaje u trenutnoj, ma koliko
     * dugo ona traje: smena se sama nikad ne zatvara.
     */
    fun zaNovuVoznju(
        trenutna: SmenaStanje?,
        sada: Long,
        zona: ZoneId = ZoneId.systemDefault()
    ): SmenaStanje {
        if (trenutna != null) {
            return trenutna
        }
        return SmenaStanje(oznakaZa(sada, zona), sada)
    }

    /** Oznaka smene je datum i sat početka, npr. 2026-12-07 22:00. */
    fun oznakaZa(vreme: Long, zona: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(vreme).atZone(zona).format(FORMAT)
    }
}
