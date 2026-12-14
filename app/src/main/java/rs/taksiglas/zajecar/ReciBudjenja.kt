package rs.taksiglas.zajecar

/**
 * Reč za buđenje u stalnom slušanju: komanda počinje rečju „Piši“.
 * Prepoznavač govora je ponekad zapiše kao „piše“, pa se prihvataju oba oblika,
 * latinicom i ćirilicom, sa ili bez zareza posle nje. Ostatak komande se uvek vraća latinicom.
 */
object ReciBudjenja {

    private val OBLICI = setOf("pisi", "pise")
    private val RAZDVAJACI = charArrayOf(' ', ',', '.', ':', ';', '-', '!', '?')

    /**
     * Vraća tekst bez reči za buđenje, ili null kad tekst ne počinje njom
     * ili posle nje nema ničega (samo „Piši“ nije komanda).
     */
    fun skini(tekst: String): String? {
        val celo = tekst.trim()
        if (celo.isEmpty()) return null
        val kraj = celo.indexOfFirst { it in RAZDVAJACI }
        if (kraj < 0) return null
        val prva = celo.substring(0, kraj)
        val kljuc = TekstLatinica.bezDijakritika(TekstLatinica.izCirilice(prva)).lowercase()
        if (kljuc !in OBLICI) return null
        val ostatak = TekstLatinica.izCirilice(celo.substring(kraj)).trimStart(*RAZDVAJACI)
        return ostatak.ifEmpty { null }
    }
}
