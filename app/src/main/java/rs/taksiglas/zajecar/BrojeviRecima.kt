package rs.taksiglas.zajecar

object BrojeviRecima {

    private const val NIJEDNA = 0
    private const val STOTINE = 1
    private const val DESETICE = 2
    private const val TINEJDZERI = 3
    private const val JEDINICE = 4
    private const val HILJADA = 5
    private const val NULA = 6
    private const val STOTINA_REC = 7

    private val RAZMACI = Regex("\\s+")

    private class Rec(val vrsta: Int, val vrednost: Int)

    private val RECI: Map<String, Rec> = buildMap {
        fun dodaj(vrsta: Int, vrednost: Int, vararg oblici: String) {
            for (oblik in oblici) put(oblik, Rec(vrsta, vrednost))
        }

        dodaj(NULA, 0, "nula")

        dodaj(JEDINICE, 1, "jedan", "jedna", "jedno", "jednu")
        dodaj(JEDINICE, 2, "dva", "dve", "dvije")
        dodaj(JEDINICE, 3, "tri")
        dodaj(JEDINICE, 4, "cetiri")
        dodaj(JEDINICE, 5, "pet")
        dodaj(JEDINICE, 6, "sest")
        dodaj(JEDINICE, 7, "sedam")
        dodaj(JEDINICE, 8, "osam")
        dodaj(JEDINICE, 9, "devet")

        dodaj(TINEJDZERI, 10, "deset")
        dodaj(TINEJDZERI, 11, "jedanaest")
        dodaj(TINEJDZERI, 12, "dvanaest")
        dodaj(TINEJDZERI, 13, "trinaest")
        dodaj(TINEJDZERI, 14, "cetrnaest")
        dodaj(TINEJDZERI, 15, "petnaest")
        dodaj(TINEJDZERI, 16, "sesnaest")
        dodaj(TINEJDZERI, 17, "sedamnaest")
        dodaj(TINEJDZERI, 18, "osamnaest")
        dodaj(TINEJDZERI, 19, "devetnaest")

        dodaj(DESETICE, 20, "dvadeset")
        dodaj(DESETICE, 30, "trideset")
        dodaj(DESETICE, 40, "cetrdeset")
        dodaj(DESETICE, 50, "pedeset")
        dodaj(DESETICE, 60, "sezdeset")
        dodaj(DESETICE, 70, "sedamdeset")
        dodaj(DESETICE, 80, "osamdeset")
        dodaj(DESETICE, 90, "devedeset")

        dodaj(STOTINE, 100, "sto", "stotinu")
        dodaj(STOTINE, 200, "dvesta", "dvesto", "dvjesta")
        dodaj(STOTINE, 300, "trista", "tristo")
        dodaj(STOTINE, 400, "cetiristo", "cetristo")
        dodaj(STOTINE, 500, "petsto")
        dodaj(STOTINE, 600, "sesto")
        dodaj(STOTINE, 700, "sedamsto")
        dodaj(STOTINE, 800, "osamsto")
        dodaj(STOTINE, 900, "devetsto")

        dodaj(HILJADA, 1000, "hiljada", "hiljade", "hiljadu")

        // "pet stotina", "dve stotine": množi prethodnu jedinicu sa 100.
        dodaj(STOTINA_REC, 100, "stotina", "stotine")
    }

    private class Sastavljac {
        var zadnja = NIJEDNA
        var grupa = 0
        var ukupno = 0
        var hiljadaVidjena = false
        var brojPrihvacenih = 0
        var poslednjaJedinica = 0

        fun moze(rec: Rec): Boolean = when (rec.vrsta) {
            NULA -> zadnja == NIJEDNA
            STOTINE -> zadnja == NIJEDNA || zadnja == HILJADA
            DESETICE, TINEJDZERI ->
                zadnja == NIJEDNA || zadnja == STOTINE || zadnja == HILJADA
            JEDINICE ->
                zadnja == NIJEDNA || zadnja == STOTINE ||
                    zadnja == DESETICE || zadnja == HILJADA
            HILJADA -> !hiljadaVidjena && zadnja != NULA
            STOTINA_REC -> zadnja == JEDINICE && poslednjaJedinica in 2..9 && grupa == poslednjaJedinica
            else -> false
        }

        fun dodaj(rec: Rec) {
            if (rec.vrsta == HILJADA) {
                ukupno += (if (grupa == 0) 1 else grupa) * 1000
                grupa = 0
                hiljadaVidjena = true
            } else if (rec.vrsta == STOTINA_REC) {
                // Jedinica koja je već u grupi postaje stotina: 5 -> 500.
                grupa += poslednjaJedinica * 99
            } else {
                grupa += rec.vrednost
                if (rec.vrsta == JEDINICE) poslednjaJedinica = rec.vrednost
            }
            zadnja = if (rec.vrsta == STOTINA_REC) STOTINE else rec.vrsta
            brojPrihvacenih++
        }

        fun vrednost(): Int = ukupno + grupa
    }

    private fun kljuc(rec: String): String = TekstLatinica.bezDijakritika(rec)

    /**
     * Brojeve napisane rečima pretvara u cifre, npr. "dvadeset četiri" postaje "24".
     * Ostale reči ostaju iste. "pet stotina" postaje 500.
     */
    fun zameniBrojeveRecima(tekst: String): String {
        val tokeni = tekst.trim().split(RAZMACI).filter { it.isNotEmpty() }
        val izlaz = ArrayList<String>()
        var i = 0
        while (i < tokeni.size) {
            if (RECI[kljuc(tokeni[i])] == null) {
                izlaz.add(tokeni[i])
                i++
                continue
            }
            val s = Sastavljac()
            var j = i
            while (j < tokeni.size) {
                val rec = RECI[kljuc(tokeni[j])]
                if (rec != null && s.moze(rec)) {
                    s.dodaj(rec)
                    j++
                } else if (
                    rec == null &&
                    kljuc(tokeni[j]) == "i" &&
                    j + 1 < tokeni.size &&
                    (s.zadnja == STOTINE || s.zadnja == HILJADA)
                ) {
                    val sledeca = RECI[kljuc(tokeni[j + 1])]
                    if (sledeca != null && s.moze(sledeca)) {
                        j++
                    } else {
                        break
                    }
                } else {
                    break
                }
            }
            if (s.brojPrihvacenih == 0) {
                izlaz.add(tokeni[i])
                i++
            } else {
                izlaz.add(s.vrednost().toString())
                i = j
            }
        }
        return izlaz.joinToString(" ")
    }
}
