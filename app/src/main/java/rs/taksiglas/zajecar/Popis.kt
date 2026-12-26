package rs.taksiglas.zajecar

import android.content.Context
import org.json.JSONObject

/** Podaci popisa za jednu smenu. Vozač i dispičarka su samo imena. */
data class PopisPodaci(
    val vozac: String = "",
    val dispicarka: String = "",
    val pocetnaKm: Int? = null,
    val zavrsnaKm: Int? = null,
    val plin: Int = 0,
    val benzin: Int = 0,
    /** Broj smene (1 ili 2), koji vozač bira u popisu. null dok nije izabran. */
    val smena: Int? = null,
    /** Ulje, pranje i slični troškovi u dinarima. Odbijaju se od pazara na kraju. */
    val ostaliTroskovi: Int = 0,
    val plinLitara: Double = 0.0,
    val benzinLitara: Double = 0.0,
    /** Ručno štiklirane vožnje (po vremenu unosa) za koje važi poseban procenat. */
    val posebneVoznje: Set<Long> = emptySet(),
    val posebanProcenat: Int = PopisPravilo.PROCENAT_POSEBNI,
    /** Sopstveni procenat pojedine neštiklirane vožnje (vreme unosa -> procenat). */
    val procentiVoznji: Map<Long, Int> = emptyMap()
)

/** Izračunate vrednosti popisa. predjeno je null dok kilometraža nije upisana kako treba. */
data class PopisObracun(
    val pazar: Int,
    val predjeno: Int?,
    val procenat: Int?,
    val dnevnica: Int,
    val ostalo: Int,
    /** Zbir neplaćenih vožnji; nije u pazaru, samo se piše na popisu. */
    val neplaceno: Int = 0,
    /** Delovi pazara koji ne idu po 30%: procenat -> iznos. */
    val grupe: Map<Int, Int> = emptyMap()
) {
    /** Šta se piše uz dnevnicu: procenat, ili "minimalna" kad je dnevnica fiksna. */
    val oznaka: String
        get() {
            if (procenat == null) return "minimalna"
            val svi = java.util.TreeMap<Int, Int>(grupe)
            val ostatak = pazar - grupe.values.sum()
            if (ostatak > 0) svi[procenat] = (svi[procenat] ?: 0) + ostatak
            if (svi.isEmpty()) return "$procenat%"
            if (svi.size == 1) return "${svi.firstKey()}%"
            return svi.entries.joinToString(" + ") { "${it.key}% od ${broj(it.value)}" }
        }

    private fun broj(n: Int): String = IzvozPdf.iznos(n).removeSuffix(" RSD")
}

object PopisPravilo {

    const val PROCENAT_DNEVNICE: Int = 30

    /** Dnevnica nikad ne može biti manja od ovoga, bez obzira na visinu pazara. */
    const val MINIMALNA_DNEVNICA: Int = 2_500

    /** Predloženi zajednički procenat za štiklirane vožnje. */
    const val PROCENAT_POSEBNI: Int = 30

    /** Procenat za vožnju označenu kao dalja, ako u popisu nije drugačije izabrano. */
    const val PROCENAT_DALJA: Int = 25

    /**
     * Sve ide po 30%, osim delova iz grupe (procenat -> iznos).
     * Zbir se zaokružuje na ceo dinar (od pola naviše).
     */
    private fun procenatOdPazara(pazar: Int, grupe: Map<Int, Int>): Int {
        var zbir = pazar * PROCENAT_DNEVNICE
        for ((procenat, iznos) in grupe) zbir += iznos * (procenat - PROCENAT_DNEVNICE)
        return (zbir + 50) / 100
    }

    /** Dnevnica nikad nije manja od 2500. Minimum važi za ukupan zbir. */
    fun dnevnica(pazar: Int, grupe: Map<Int, Int> = emptyMap()): Int {
        return maxOf(MINIMALNA_DNEVNICA, procenatOdPazara(pazar, grupe))
    }

    /** Osnovni procenat, ili null dok važi minimalna dnevnica. */
    fun procenat(pazar: Int, grupe: Map<Int, Int> = emptyMap()): Int? {
        return if (procenatOdPazara(pazar, grupe) > MINIMALNA_DNEVNICA) PROCENAT_DNEVNICE else null
    }

    /**
     * Delovi pazara koji ne idu po 30%. Štiklirana vožnja ima zajednički procenat,
     * neštiklirana svoj ako je upisan. Neplaćene daju 0, kao i u pazaru.
     */
    fun posebanPazar(voznje: List<Voznja>, podaci: PopisPodaci): Map<Int, Int> {
        val grupe = HashMap<Int, Int>()
        for (v in voznje) {
            val procenat = if (v.vremeUnosa in podaci.posebneVoznje) {
                podaci.posebanProcenat
            } else {
                podaci.procentiVoznji[v.vremeUnosa] ?: osnovni(v)
            }
            val iznos = Dug.iznos(v)
            if (procenat != PROCENAT_DNEVNICE && iznos > 0) {
                grupe[procenat] = (grupe[procenat] ?: 0) + iznos
            }
        }
        return grupe
    }

    /** Procenat neštiklirane vožnje kad uz nju ništa nije upisano. */
    fun osnovni(v: Voznja): Int =
        if (Dalja.je(v.vremeUnosa)) PROCENAT_DALJA else PROCENAT_DNEVNICE

    fun izracunaj(
        pazar: Int,
        podaci: PopisPodaci,
        grupe: Map<Int, Int> = emptyMap()
    ): PopisObracun {
        val pocetna = podaci.pocetnaKm
        val zavrsna = podaci.zavrsnaKm
        val predjeno =
            if (pocetna != null && zavrsna != null && zavrsna >= pocetna) zavrsna - pocetna else null
        val dnevnica = dnevnica(pazar, grupe)
        val ostalo = pazar - dnevnica - podaci.plin - podaci.benzin - podaci.ostaliTroskovi
        return PopisObracun(
            pazar = pazar,
            predjeno = predjeno,
            procenat = procenat(pazar, grupe),
            dnevnica = dnevnica,
            ostalo = ostalo,
            grupe = grupe
        )
    }

    /** Litri: broj ili zbir, sa zarezom ili tačkom, npr. "30,5+10". Prazno daje 0. */
    fun saberiLitre(tekst: String): Double? {
        val ciste = tekst.replace(" ", "").replace(',', '.')
        if (ciste.isEmpty()) return 0.0
        var zbir = 0.0
        for (deo in ciste.split("+")) {
            if (deo.isEmpty() || !deo.all { c -> c.isDigit() || c == '.' }) return null
            zbir += deo.toDoubleOrNull() ?: return null
            if (zbir > 10_000.0) return null
        }
        return zbir
    }

    /** Npr. 30,5 (najviše dve decimale, bez nepotrebnih nula). */
    fun litri(n: Double): String =
        String.format(java.util.Locale.GERMANY, "%.2f", n).trimEnd('0').trimEnd(',')

    /**
     * Prihvata broj ili zbir više brojeva, npr. "2650+1000". Prazno polje daje 0.
     * Vraća null ako tekst nije jasan broj.
     */
    fun saberi(tekst: String): Int? {
        val ciste = tekst.replace(" ", "").replace(".", "")
        if (ciste.isEmpty()) return 0
        var zbir = 0L
        for (deo in ciste.split("+")) {
            if (deo.isEmpty() || !deo.all { c -> c.isDigit() }) return null
            zbir += deo.toLongOrNull() ?: return null
            if (zbir > 1_000_000L) return null
        }
        return zbir.toInt()
    }
}

/** Čuva popis svake smene u malim postavkama aplikacije (baza se ne dira). */
class PopisSkladiste(context: Context) {

    private val postavke =
        context.applicationContext.getSharedPreferences(IME_POSTAVKI, Context.MODE_PRIVATE)

    /** Popis smene. Ako još nije upisan, vozač i dispičarka se preuzimaju iz poslednjeg popisa. */
    fun ucitaj(oznakaSmene: String): PopisPodaci {
        val sirov = postavke.getString(PREFIKS + oznakaSmene, null)
        if (sirov == null) {
            return PopisPodaci(
                vozac = postavke.getString(KLJUC_VOZAC, "") ?: "",
                dispicarka = postavke.getString(KLJUC_DISPICARKA, "") ?: ""
            )
        }
        return try {
            val o = JSONObject(sirov)
            PopisPodaci(
                vozac = o.optString("vozac", ""),
                dispicarka = o.optString("dispicarka", ""),
                pocetnaKm = if (o.has("pocetnaKm")) o.getInt("pocetnaKm") else null,
                zavrsnaKm = if (o.has("zavrsnaKm")) o.getInt("zavrsnaKm") else null,
                plin = o.optInt("plin", 0),
                benzin = o.optInt("benzin", 0),
                smena = if (o.has("smena")) o.getInt("smena") else null,
                ostaliTroskovi = o.optInt("ostaliTroskovi", 0),
                plinLitara = o.optDouble("plinLitara", 0.0),
                benzinLitara = o.optDouble("benzinLitara", 0.0),
                posebneVoznje = o.optString("posebneVoznje", "")
                    .split(",")
                    .mapNotNull { it.toLongOrNull() }
                    .toSet(),
                posebanProcenat = o.optInt("posebanProcenat", PopisPravilo.PROCENAT_POSEBNI),
                procentiVoznji = o.optString("procentiVoznji", "")
                    .split(",")
                    .mapNotNull { par ->
                        val vreme = par.substringBefore(':').toLongOrNull()
                        val procenat = par.substringAfter(':', "").toIntOrNull()
                        if (vreme != null && procenat != null) vreme to procenat else null
                    }
                    .toMap()
            )
        } catch (e: Exception) {
            PopisPodaci()
        }
    }

    /** Najveća završna kilometraža iz svih popisa, ili null. */
    fun poslednjaKm(): Int? = postavke.all.entries
        .filter { it.key.startsWith(PREFIKS) }
        .mapNotNull { ucitaj(it.key.removePrefix(PREFIKS)).zavrsnaKm }
        .maxOrNull()

    /** Tačno ako je popis ove smene sačuvan. */
    fun imaPopis(oznakaSmene: String): Boolean = postavke.contains(PREFIKS + oznakaSmene)

    /** Broj smene (1 ili 2) upisan u popisu tog dana, ili null ako nije izabran. */
    fun smenaZa(oznakaSmene: String): Int? {
        val sirov = postavke.getString(PREFIKS + oznakaSmene, null) ?: return null
        return try {
            val o = JSONObject(sirov)
            if (o.has("smena")) o.getInt("smena") else null
        } catch (e: Exception) {
            null
        }
    }

    /** Prebacuje popis na novu oznaku dana. */
    fun preimenuj(stara: String, nova: String) {
        val sirov = postavke.getString(PREFIKS + stara, null) ?: return
        postavke.edit()
            .putString(PREFIKS + nova, sirov)
            .remove(PREFIKS + stara)
            .commit()
    }

    /** Vraća tačno ako je popis sačuvan. */
    fun sacuvaj(oznakaSmene: String, podaci: PopisPodaci): Boolean {
        val o = JSONObject()
        o.put("vozac", podaci.vozac)
        o.put("dispicarka", podaci.dispicarka)
        val pocetna = podaci.pocetnaKm
        if (pocetna != null) o.put("pocetnaKm", pocetna)
        val zavrsna = podaci.zavrsnaKm
        if (zavrsna != null) o.put("zavrsnaKm", zavrsna)
        o.put("plin", podaci.plin)
        o.put("benzin", podaci.benzin)
        o.put("ostaliTroskovi", podaci.ostaliTroskovi)
        o.put("plinLitara", podaci.plinLitara)
        o.put("benzinLitara", podaci.benzinLitara)
        o.put("posebneVoznje", podaci.posebneVoznje.joinToString(","))
        o.put("posebanProcenat", podaci.posebanProcenat)
        o.put(
            "procentiVoznji",
            podaci.procentiVoznji.entries.joinToString(",") { "${it.key}:${it.value}" }
        )
        val smena = podaci.smena
        if (smena != null) o.put("smena", smena)
        return postavke.edit()
            .putString(PREFIKS + oznakaSmene, o.toString())
            .putString(KLJUC_VOZAC, podaci.vozac)
            .putString(KLJUC_DISPICARKA, podaci.dispicarka)
            .commit()
    }

    companion object {
        private const val IME_POSTAVKI = "taksi_glas_popis"
        private const val PREFIKS = "popis_"
        private const val KLJUC_VOZAC = "poslednji_vozac"
        private const val KLJUC_DISPICARKA = "poslednja_dispicarka"
    }
}
