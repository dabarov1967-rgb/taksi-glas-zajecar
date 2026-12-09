package rs.taksiglas.zajecar

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class SatMinut(val sat: Int, val minut: Int)

object VremeZavrsetka {

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val RECI_SATA = setOf("i", "sati", "sata", "sat", "casova", "casa", "cas")
    private val RECI_MINUTA = setOf("minuta", "minut", "minute")

    /**
     * Reči vremena (već bez kvačica i sa ciframa), npr. "14 30", "14 i 30",
     * "14 sati 30 minuta" ili samo "14". Vraća null ako nije jasno vreme.
     */
    fun izReci(reci: List<String>): SatMinut? {
        var i = 0
        if (i >= reci.size || !SAMO_CIFRE.matches(reci[i])) return null
        val sat = reci[i].toIntOrNull() ?: return null
        i++
        if (i < reci.size && reci[i] in RECI_SATA) i++

        var minut = 0
        if (i < reci.size && SAMO_CIFRE.matches(reci[i])) {
            minut = reci[i].toIntOrNull() ?: return null
            i++
            if (i < reci.size && reci[i] in RECI_MINUTA) i++
        }
        if (i != reci.size) return null
        if (sat !in 0..23 || minut !in 0..59) return null
        return SatMinut(sat, minut)
    }

    /**
     * Prvo pojavljivanje zadatog sata i minuta koje nije pre početka vožnje
     * (do na minut). Vraća null ako bi vožnja trajala duže od 12 sati.
     */
    fun izracunaj(pocetakMs: Long, sat: Int, minut: Int, zona: ZoneId): Long? {
        val pocetak = Instant.ofEpochMilli(pocetakMs).atZone(zona)
        val pocetakNaMinut = pocetak.truncatedTo(ChronoUnit.MINUTES)
        var kandidat = pocetak.toLocalDate().atTime(sat, minut).atZone(zona)
        if (kandidat.isBefore(pocetakNaMinut)) {
            kandidat = kandidat.plusDays(1)
        }
        val kraj = maxOf(kandidat.toInstant().toEpochMilli(), pocetakMs)
        if (kraj - pocetakMs > SmenaPravilo.TRAJANJE_SMENE_MS) return null
        return kraj
    }
}
