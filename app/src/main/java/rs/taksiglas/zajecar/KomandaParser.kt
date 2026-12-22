package rs.taksiglas.zajecar

sealed class Komanda {
    data class NovaAdresa(val adresa: String) : Komanda()
    object NapraviTotal : Komanda()
    object KolikoVoznji : Komanda()
    object Gotovo : Komanda()
    data class Nepoznata(val razlog: String) : Komanda()
}

object KomandaParser {

    private val SAMO_CIFRE = Regex("^\\d+$")
    private val CIFRE_I_SLOVO = Regex("^\\d+[a-z]$")
    private val SLOVO_I_CIFRE = Regex("^[a-z]-?\\d+$")
    private val JEDNO_SLOVO = Regex("^[a-z]$")
    /** Kućni broj sa kosom crtom, npr. 56/3 ili 25/2a. */
    private val BROJ_SA_KOSOM = Regex("^\\d+/\\d+[a-z]?$")
    /** Izgovorena kosa crta između dva broja: "56 kroz 3", "25 kosa crta 2", "12 slash 4". */
    private val IZGOVORENA_KOSA =
        Regex("(?<=\\d)\\s+(?:kroz|kosa\\s+crta|kosu\\s+crtu|slash)\\s+(?=\\d)", RegexOption.IGNORE_CASE)

    /** Prva reč komande za novu vožnju: "nova adresa ..." ili "nova vožnja ...". */
    private val PRVE_RECI_NOVE_VOZNJE = setOf("nova", "novu")
    private val DRUGE_RECI_NOVE_VOZNJE = setOf("adresa", "adresu", "voznja", "voznju")

    /** Reči za upit "koliko imam vožnji" (u svim oblicima). */
    private val RECI_O_VOZNJAMA = setOf("voznja", "voznje", "voznju", "voznji")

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
        val brojevi = BrojeviRecima.zameniBrojeveRecima(ociscen)
        return brojevi.replace(IZGOVORENA_KOSA, "/")
    }

    fun razumi(tekst: String): Komanda {
        val reci = pripremi(tekst)
            .split(" ")
            .filter { rec -> rec.any { c -> c.isLetterOrDigit() } }

        if (reci.size == 1 && TekstLatinica.bezDijakritika(reci[0]).lowercase() == "gotovo") {
            return Komanda.Gotovo
        }

        if (reci.size < 2) return Komanda.Nepoznata("prekratko")

        val prva = TekstLatinica.bezDijakritika(reci[0])
        val druga = TekstLatinica.bezDijakritika(reci[1])

        if (prva in PRVE_RECI_NOVE_VOZNJE && druga in DRUGE_RECI_NOVE_VOZNJE) {
            return napraviNovuAdresu(reci.drop(2))
        }
        if (prva == "napravi" && druga == "total" && reci.size == 2) {
            return Komanda.NapraviTotal
        }
        if (prva == "koliko" && reci.size <= 4 &&
            reci.drop(1).any { TekstLatinica.bezDijakritika(it) in RECI_O_VOZNJAMA }
        ) {
            return Komanda.KolikoVoznji
        }
        if (liciNaSamuAdresu(reci)) {
            return napraviNovuAdresu(reci)
        }
        return Komanda.Nepoznata("komanda nije prepoznata")
    }

    /**
     * Tekst posle pritiska na dugme VOŽNJA: sve što nije komanda ili cena smatra se adresom,
     * i kad nema kućnog broja (npr. samo "Avnoj").
     */
    fun kaoAdresu(tekst: String): Komanda {
        val reci = pripremi(tekst)
            .split(" ")
            .filter { rec -> rec.any { c -> c.isLetterOrDigit() } }

        if (reci.isEmpty() || reci.size > 6) return Komanda.Nepoznata("neodgovarajuca duzina")

        val mala = reci.map { TekstLatinica.bezDijakritika(it) }
        if (mala.any { it in RECI_KOMANDI }) return Komanda.Nepoznata("komanda")
        if (mala[0] in PRVE_RECI_NOVE_VOZNJE) return Komanda.Nepoznata("nepotpuna komanda")

        val imaNaziv = reci.any { rec ->
            rec.length >= 3 && rec.all { c -> c.isLetter() || c == '-' }
        }
        if (!imaNaziv) return Komanda.Nepoznata("adresa nema naziv ulice")

        return napraviNovuAdresu(reci)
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
                BROJ_SA_KOSOM.matches(poslednja) ||
                CIFRE_I_SLOVO.matches(poslednja) ||
                SLOVO_I_CIFRE.matches(poslednja) ||
                poslednja == "bb" ||
                (SAMO_CIFRE.matches(prethodna) && JEDNO_SLOVO.matches(poslednja)) ||
                (JEDNO_SLOVO.matches(prethodna) && SAMO_CIFRE.matches(poslednja))
        if (!krajJeKucniBroj) return false

        return mala.any { rec ->
            rec.length >= 2 &&
                rec != "bb" &&
                rec.any { c -> c.isLetter() } &&
                !CIFRE_I_SLOVO.matches(rec) &&
                !SLOVO_I_CIFRE.matches(rec)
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
            val slediCifra = i + 1 < bezUlice.size &&
                (SAMO_CIFRE.matches(bezUlice[i + 1]) || BROJ_SA_KOSOM.matches(bezUlice[i + 1].lowercase()))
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
            val slovoPreBroja = JEDNO_SLOVO.matches(mala) &&
                i + 2 == bezBroj.size &&
                SAMO_CIFRE.matches(bezBroj[i + 1])

            when {
                slovoPosleBroja -> {
                    izlaz.add(rec + bezBroj[i + 1].uppercase())
                    i += 2
                }
                slovoPreBroja -> {
                    izlaz.add(mala.uppercase() + bezBroj[i + 1])
                    i += 2
                }
                CIFRE_I_SLOVO.matches(mala) -> {
                    izlaz.add(mala.dropLast(1) + mala.last().uppercaseChar())
                    i++
                }
                SLOVO_I_CIFRE.matches(mala) -> {
                    izlaz.add(mala.replace("-", "").uppercase())
                    i++
                }
                mala == "bb" && poslednja -> {
                    izlaz.add("BB")
                    i++
                }
                BROJ_SA_KOSOM.matches(mala) -> {
                    izlaz.add(mala.uppercase())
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
        // Adresa koja počinje tačnim nazivom sela dobija "Selo" ispred, osim kad je rečeno "ulica".
        val rekaoUlicu = prvaBezDijakritika == "ulica" || prvaBezDijakritika == "ul"
        val konacno = if (rekaoUlicu) izlaz else SelaZajecar.saSelom(izlaz)
        return Komanda.NovaAdresa(konacno.joinToString(" "))
    }
}
