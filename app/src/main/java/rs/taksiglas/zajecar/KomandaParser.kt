package rs.taksiglas.zajecar

sealed class Komanda {
    data class NovaAdresa(val adresa: String) : Komanda()
    data class Nepoznata(val razlog: String) : Komanda()
}

object KomandaParser {

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val CIFRE_I_SLOVO = Regex("^\\d+[a-z]$")
    private val JEDNO_SLOVO = Regex("^[a-z]$")

    /** Reči koje se ne mogu naći u običnoj adresi (cena i druge komande). */
    private val RECI_KOMANDI = setOf(
        "cena", "cenu", "cene", "dinara", "dinar", "din", "rsd",
        "voznja", "voznju", "voznje", "obrisi", "ispravi", "promeni",
        "napravi", "total", "ponovi", "zavrsi", "koliko", "prikazi", "izvestaj"
    )

    /** Ćirilica u latinicu, čišćenje teksta i brojevi rečima u cifre. */
    fun pripremi(tekst: String): String {
        val latinica = TekstLatinica.izCirilice(tekst)
        val ociscen = TekstLatinica.ocisti(latinica)
        return BrojeviRecima.zameniBrojeveRecima(ociscen)
    }

    fun razumi(tekst: String): Komanda {
        val reci = pripremi(tekst)
            .split(" ")
            .filter { rec -> rec.any { c -> c.isLetterOrDigit() } }

        if (reci.size < 2) return Komanda.Nepoznata("prekratko")

        val prva = TekstLatinica.bezDijakritika(reci[0])
        val druga = TekstLatinica.bezDijakritika(reci[1])

        if (prva == "nova" && (druga == "adresa" || druga == "adresu")) {
            return napraviNovuAdresu(reci.drop(2))
        }
        if (liciNaSamuAdresu(reci)) {
            return napraviNovuAdresu(reci)
        }
        return Komanda.Nepoznata("komanda nije prepoznata")
    }

    /** Sama adresa bez reči "nova adresa": mora da se završava kućnim brojem. */
    private fun liciNaSamuAdresu(reci: List<String>): Boolean {
        if (reci.size > 8) return false
        val mala = reci.map { it.lowercase() }
        if (mala.any { TekstLatinica.bezDijakritika(it) in RECI_KOMANDI }) return false

        val poslednja = mala.last()
        val prethodna = mala[mala.size - 2]
        val krajJeKucniBroj =
            SAMO_CIFRE.matches(poslednja) ||
                CIFRE_I_SLOVO.matches(poslednja) ||
                poslednja == "bb" ||
                (SAMO_CIFRE.matches(prethodna) && JEDNO_SLOVO.matches(poslednja))
        if (!krajJeKucniBroj) return false

        return mala.any { rec ->
            rec.length >= 2 &&
                rec != "bb" &&
                rec.any { c -> c.isLetter() } &&
                !CIFRE_I_SLOVO.matches(rec)
        }
    }

    private fun napraviNovuAdresu(reci: List<String>): Komanda {
        // Reč "ulica" na početku se izbacuje.
        val prvaBezDijakritika = reci.firstOrNull()?.let { TekstLatinica.bezDijakritika(it) }
        val bezUlice =
            if (prvaBezDijakritika == "ulica" || prvaBezDijakritika == "ul") reci.drop(1) else reci

        // Reč "broj" ispred kućnog broja se izbacuje.
        val bezBroj = bezUlice.filterIndexed { i, rec ->
            val jeBroj = TekstLatinica.bezDijakritika(rec) == "broj"
            val slediCifra = i + 1 < bezUlice.size && SAMO_CIFRE.matches(bezUlice[i + 1])
            !(jeBroj && slediCifra)
        }

        val imaNaziv = bezBroj.any { rec -> rec.length >= 2 && rec.any { c -> c.isLetter() } }
        if (!imaNaziv) return Komanda.Nepoznata("adresa nema naziv ulice")

        val izlaz = ArrayList<String>()
        var i = 0
        while (i < bezBroj.size) {
            val rec = bezBroj[i]
            val mala = rec.lowercase()
            val poslednja = i == bezBroj.size - 1
            val slovoPosleBroja = SAMO_CIFRE.matches(rec) &&
                i + 2 == bezBroj.size &&
                JEDNO_SLOVO.matches(bezBroj[i + 1].lowercase())

            when {
                slovoPosleBroja -> {
                    izlaz.add(rec + bezBroj[i + 1].uppercase())
                    i += 2
                }
                CIFRE_I_SLOVO.matches(mala) -> {
                    izlaz.add(mala.dropLast(1) + mala.last().uppercaseChar())
                    i++
                }
                mala == "bb" && poslednja -> {
                    izlaz.add("BB")
                    i++
                }
                SAMO_CIFRE.matches(rec) -> {
                    izlaz.add(rec)
                    i++
                }
                else -> {
                    izlaz.add(mala.replaceFirstChar { c -> c.uppercaseChar() })
                    i++
                }
            }
        }
        return Komanda.NovaAdresa(izlaz.joinToString(" "))
    }
}
