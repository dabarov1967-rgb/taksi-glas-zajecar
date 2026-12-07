package rs.taksiglas.zajecar

sealed class Komanda {
    data class NovaAdresa(val adresa: String) : Komanda()
    data class Nepoznata(val razlog: String) : Komanda()
}

object KomandaParser {

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val CIFRE_I_SLOVO = Regex("^\\d+[a-z]$")
    private val JEDNO_SLOVO = Regex("^[a-z]$")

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
        return Komanda.Nepoznata("komanda nije prepoznata")
    }

    private fun napraviNovuAdresu(reci: List<String>): Komanda {
        // Reč "broj" ispred kućnog broja se izbacuje.
        val bezBroj = reci.filterIndexed { i, rec ->
            val jeBroj = TekstLatinica.bezDijakritika(rec) == "broj"
            val slediCifra = i + 1 < reci.size && SAMO_CIFRE.matches(reci[i + 1])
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
