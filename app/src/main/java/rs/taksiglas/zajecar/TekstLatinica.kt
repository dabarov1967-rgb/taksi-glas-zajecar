package rs.taksiglas.zajecar

object TekstLatinica {

    private val CIRILICA: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'ђ' to "đ", 'е' to "e", 'ж' to "ž", 'з' to "z", 'и' to "i",
        'ј' to "j", 'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m",
        'н' to "n", 'њ' to "nj", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'ћ' to "ć", 'у' to "u", 'ф' to "f",
        'х' to "h", 'ц' to "c", 'ч' to "č", 'џ' to "dž", 'ш' to "š"
    )

    private val TACKA_HILJADA = Regex("(?<=\\d)\\.(?=\\d{3}(?!\\d))")
    private val SVE_OSIM_SLOVA_I_BROJEVA = Regex("[^\\p{L}\\p{N}\\s\\u0001-]")
    private val VISE_RAZMAKA = Regex("\\s+")
    private val KOSA_IZMEDJU_BROJEVA = Regex("(?<=\\d)\\s*/\\s*(?=\\d)")
    private const val KOSA_OZNAKA = "\u0001"

    /** Pretvara ćirilicu u latinicu. Latinica i cifre ostaju iste. */
    fun izCirilice(tekst: String): String {
        val rezultat = StringBuilder()
        for (znak in tekst) {
            val zamena = CIRILICA[znak.lowercaseChar()]
            if (zamena == null) {
                rezultat.append(znak)
            } else if (znak.isUpperCase()) {
                rezultat.append(zamena.replaceFirstChar { it.uppercaseChar() })
            } else {
                rezultat.append(zamena)
            }
        }
        return rezultat.toString()
    }

    /** Uklanja interpunkciju i višak razmaka. Tačka u broju poput 1.500 postaje 1500. */
    fun ocisti(tekst: String): String {
        // Kosa crta između dva broja (npr. 56/3) je deo kućnog broja i ostaje.
        return tekst
            .replace(TACKA_HILJADA, "")
            .replace(KOSA_IZMEDJU_BROJEVA, KOSA_OZNAKA)
            .replace(SVE_OSIM_SLOVA_I_BROJEVA, " ")
            .replace(KOSA_OZNAKA, "/")
            .replace(VISE_RAZMAKA, " ")
            .trim()
    }

    /** Mala slova bez kvačica (č, ć → c; š → s; ž → z; đ → dj). Služi za poređenje. */
    fun bezDijakritika(tekst: String): String {
        val rezultat = StringBuilder()
        for (znak in tekst.lowercase()) {
            when (znak) {
                'č', 'ć' -> rezultat.append('c')
                'š' -> rezultat.append('s')
                'ž' -> rezultat.append('z')
                'đ' -> rezultat.append("dj")
                else -> rezultat.append(znak)
            }
        }
        return rezultat.toString()
    }
}
