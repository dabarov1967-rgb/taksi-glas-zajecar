package rs.taksiglas.zajecar

import android.content.Context

/**
 * Upoređuje prepoznatu adresu sa spiskom ulica. Gleda i ostale ponude prepoznavača,
 * a ako nijedna nije tačna, traži najsličniju ulicu.
 */
object IzborUlice {

    /** [proveri] je tačno kad je ime ispravljeno, pa vozača treba pitati. */
    class Izbor(val adresa: String, val proveri: Boolean)

    private class Delovi(val ulica: String, val broj: String)

    private const val POSTAVKE = "naucene_ulice"

    /** Ključ pogrešno čutog imena -> tačna ulica, naučeno iz ručnih ispravki. */
    private val naucene = HashMap<String, String>()

    fun ucitaj(context: Context) {
        naucene.clear()
        context.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE).all.forEach { (k, v) ->
            if (v is String) naucene[k] = v
        }
    }

    /**
     * Pamti ispravku samo kad staro ime ne postoji u spisku, novo postoji i imena su slična.
     * Tako se promena odredišta (druga prava ulica) ne pamti kao greška u slušanju.
     */
    fun zapamti(context: Context, staraAdresa: String, novaAdresa: String, ulice: List<String>) {
        val stara = kljuc(razdvoji(staraAdresa).ulica)
        val nova = razdvoji(novaAdresa).ulica
        val novaKljuc = kljuc(nova)
        if (stara == novaKljuc) return
        val postavke = context.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        // Vraćeno na staro ime: ono što je ranije naučeno za njega se zaboravlja.
        if (naucene.remove(novaKljuc) != null) postavke.edit().remove(novaKljuc).apply()
        if (stara.length < 4 || ulice.any { kljuc(it) == stara }) return
        val tacna = ulice.firstOrNull { kljuc(it) == novaKljuc } ?: return
        if (razlika(stara, novaKljuc) > maxOf(stara.length, novaKljuc.length) / 2) return
        naucene[stara] = tacna
        postavke.edit().putString(stara, tacna).apply()
    }

    private fun kljuc(tekst: String): String =
        TekstLatinica.bezDijakritika(tekst).lowercase()
            .replace("đ", "dj")
            .filter { it.isLetterOrDigit() }

    private fun razdvoji(adresa: String): Delovi {
        val reci = adresa.trim().split(" ")
        // Kućni broj su reči na kraju: "12", "12A", "A3", "BB". Prva reč je uvek deo imena.
        var od = reci.size
        while (od > 1 && (reci[od - 1].any { it.isDigit() } || reci[od - 1] == "BB")) od--
        return Delovi(reci.take(od).joinToString(" "), reci.drop(od).joinToString(" "))
    }

    private fun spoji(ulica: String, broj: String) = if (broj.isEmpty()) ulica else "$ulica $broj"

    fun izaberi(adresa: String, ostalePonude: List<String>, ulice: List<String>): Izbor {
        if (ulice.isEmpty() || kljuc(adresa).startsWith("selo")) return Izbor(adresa, false)
        val poKljucu = HashMap<String, String>()
        for (u in ulice) poKljucu.putIfAbsent(kljuc(u), u)

        val prva = razdvoji(adresa)
        poKljucu[kljuc(prva.ulica)]?.let { return Izbor(spoji(it, prva.broj), false) }

        naucene[kljuc(prva.ulica)]?.let { return Izbor(spoji(it, prva.broj), false) }

        val ostale = ostalePonude.mapNotNull { tekst ->
            val komanda = KomandaParser.razumi(tekst) as? Komanda.NovaAdresa
                ?: KomandaParser.kaoAdresu(tekst) as? Komanda.NovaAdresa
            komanda?.let { razdvoji(it.adresa) }
        }
        for (d in ostale) {
            val nadjena = poKljucu[kljuc(d.ulica)] ?: continue
            return Izbor(spoji(nadjena, prva.broj.ifEmpty { d.broj }), true)
        }

        val trazi = kljuc(prva.ulica)
        if (trazi.length < 4) return Izbor(adresa, false)
        val dozvoljeno = if (trazi.length <= 6) 1 else 2
        val razlike = poKljucu.keys.map { it to razlika(trazi, it) }.filter { it.second <= dozvoljeno }
        val najmanja = razlike.minOfOrNull { it.second } ?: return Izbor(adresa, false)
        // Ako su dve ulice jednako slične, ne pogađa se.
        val najbolja = razlike.singleOrNull { it.second == najmanja } ?: return Izbor(adresa, false)
        return Izbor(spoji(poKljucu.getValue(najbolja.first), prva.broj), true)
    }

    /** Koliko slova treba promeniti, dodati ili izbaciti (Levenštajn). */
    private fun razlika(a: String, b: String): Int {
        var red = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val novi = IntArray(b.length + 1)
            novi[0] = i
            for (j in 1..b.length) {
                val zamena = red[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                novi[j] = minOf(zamena, red[j] + 1, novi[j - 1] + 1)
            }
            red = novi
        }
        return red[b.length]
    }
}
