package rs.taksiglas.zajecar

/**
 * Sela grada Zaječara (41 naselje, izvor: spisak naselja grada Zaječara).
 * Služi da se adresa bez reči "selo" prepozna kao selo, ali samo kad je naziv sela tačan.
 * Ulice koje liče na sela (Zvezdanska, Vražogrnačka...) nikad se ne pretvaraju u selo.
 */
/** Jedno selo u spisku: ključ za cenu ("selo vrbica"), naziv za prikaz ("Selo Vrbica") i cena ako je zapamćena. */
data class StavkaSela(val kljuc: String, val naziv: String, val cena: Int?)

object SelaZajecar {

    val SVA: List<String> = listOf(
        "Borovac", "Brusnik", "Velika Jasikova", "Veliki Izvor", "Veliki Jasenovac",
        "Vražogrnac", "Vratarnica", "Vrbica", "Gamzigrad", "Glogovica", "Gornja Bela Reka",
        "Gradskovo", "Grlište", "Grljan", "Dubočane", "Zagrađe", "Zvezdan", "Jelašnica",
        "Klenovac", "Koprivnica", "Lasovo", "Lenovac", "Leskovac", "Lubnica", "Mala Jasikova",
        "Mali Izvor", "Mali Jasenovac", "Marinovac", "Metriš", "Nikoličevo", "Planinica",
        "Prlita", "Rgotina", "Salaš", "Selačka", "Tabakovac", "Trnavac", "Halovo",
        "Čokonjar", "Šipikovo", "Šljivar"
    )

    private val KUCNI_BROJ = Regex("^(\\d+[A-Za-z]?|[A-Za-z]-?\\d+|[Bb][Bb])$")

    private val NAZIVI: Set<String> = SVA.map { normalizuj(it) }.toSet()

    private val ULICE: Set<String> by lazy { UliceZajecar.SVE.map { normalizuj(it) }.toSet() }

    private fun normalizuj(tekst: String): String =
        TekstLatinica.bezDijakritika(tekst).trim().replace(Regex("\\s+"), " ")

    /**
     * Prima reči adrese (npr. ["Zvezdan", "12"]). Ako adresa počinje tačnim nazivom sela, a iza
     * njega nema ničega osim kućnog broja, vraća iste reči sa "Selo" ispred.
     * U svakom drugom slučaju (već piše "selo", naziv nije tačan, ima još reči, isto ime ima
     * i ulica u gradu) vraća reči nepromenjene.
     */
    fun saSelom(reci: List<String>): List<String> {
        if (reci.isEmpty()) return reci
        if (normalizuj(reci[0]) == "selo") return reci
        for (duzina in minOf(3, reci.size) downTo 1) {
            val naziv = normalizuj(reci.take(duzina).joinToString(" "))
            if (naziv !in NAZIVI) continue
            val ostatak = reci.drop(duzina)
            if (ostatak.size > 1) return reci
            if (ostatak.isNotEmpty() && !KUCNI_BROJ.matches(ostatak[0])) return reci
            if (naziv in ULICE) return reci
            return listOf("Selo") + reci
        }
        return reci
    }

    /** "selo vrbica" postaje "Selo Vrbica". */
    private fun lepoIme(kljuc: String): String =
        kljuc.split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ") { rec -> rec.replaceFirstChar { c -> c.uppercaseChar() } }

    /**
     * Spisak za ekran "Cene sela": sva sela grada Zaječara (sa cenom ako je zapamćena) i ostala
     * sela kojima je korisnik sam upisao cenu. Poređano po abecedi.
     */
    fun stavke(cene: Map<String, Int>): List<StavkaSela> {
        val rezultat = ArrayList<StavkaSela>()
        val videni = HashSet<String>()
        for (ime in SVA) {
            val kljuc = StalneCene.kljuc("Selo $ime") ?: continue
            videni.add(kljuc)
            rezultat.add(StavkaSela(kljuc, "Selo $ime", cene[kljuc]))
        }
        for ((kljuc, cena) in cene) {
            if (kljuc in videni) continue
            rezultat.add(StavkaSela(kljuc, lepoIme(kljuc), cena))
        }
        return rezultat.sortedBy { normalizuj(it.naziv) }
    }

    /**
     * Sela čije reči počinju ukucanim slovima. Svaka ukucana reč mora biti početak neke reči
     * u nazivu sela ("zvez" nalazi Zvezdan, "izv" nalazi Veliki Izvor i Mali Izvor).
     * Reč "selo" u upitu se preskače. Prazan upit vraća sva sela.
     */
    fun filtriraj(stavke: List<StavkaSela>, upit: String): List<StavkaSela> {
        val reci = normalizuj(upit).split(" ").filter { it.isNotEmpty() && it != "selo" }
        if (reci.isEmpty()) return stavke
        val pogodci = stavke.filter { stavka ->
            val naziv = normalizuj(stavka.naziv).split(" ").filter { it != "selo" }
            reci.all { r -> naziv.any { it.startsWith(r) } }
        }
        // Prvo ona kojima prva reč naziva počinje ukucanim slovima.
        return pogodci.sortedBy { stavka ->
            val prva = normalizuj(stavka.naziv).split(" ").firstOrNull { it != "selo" } ?: ""
            if (prva.startsWith(reci[0])) 0 else 1
        }
    }
}
