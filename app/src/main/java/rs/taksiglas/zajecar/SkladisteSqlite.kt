package rs.taksiglas.zajecar

import android.content.Context

/** Čuva vožnje u SQLite bazi, a podatke o trenutnoj smeni i cene sela u malim postavkama aplikacije. */
class SkladisteSqlite(context: Context) : Skladiste {

    private val baza = VoznjaBaza(context)
    private val postavke =
        context.applicationContext.getSharedPreferences(IME_POSTAVKI, Context.MODE_PRIVATE)

    override fun ucitaj(oznakaSmene: String): List<Voznja> = baza.ucitaj(oznakaSmene)

    override fun dodaj(oznakaSmene: String, voznja: Voznja): Boolean =
        baza.dodaj(oznakaSmene, voznja)

    override fun azuriraj(oznakaSmene: String, voznja: Voznja): Boolean =
        baza.azuriraj(oznakaSmene, voznja)

    override fun obrisi(oznakaSmene: String, broj: Int): Boolean =
        baza.obrisi(oznakaSmene, broj)

    /** Menja datum dana. Dan koji je u toku se ne menja. */
    fun preimenujSmenu(stara: String, nova: String): Boolean {
        if (ucitajSmenu()?.oznaka == stara) return false
        return baza.preimenujSmenu(stara, nova)
    }

    /** Svi sačuvani dani, od najnovijeg ka najstarijem. */
    fun smene(): List<SmenaPregled> = baza.smene()

    override fun ucitajSmenu(): SmenaStanje? {
        val oznaka = postavke.getString(KLJUC_OZNAKA, null) ?: return null
        if (!postavke.contains(KLJUC_POCETAK)) return null
        return SmenaStanje(oznaka, postavke.getLong(KLJUC_POCETAK, 0L))
    }

    override fun sacuvajSmenu(smena: SmenaStanje?) {
        val izmena = postavke.edit()
        if (smena == null) {
            izmena.remove(KLJUC_OZNAKA).remove(KLJUC_POCETAK)
        } else {
            izmena.putString(KLJUC_OZNAKA, smena.oznaka).putLong(KLJUC_POCETAK, smena.pocetakMs)
        }
        izmena.commit()
    }

    override fun stalneCene(): Map<String, Int> {
        val rezultat = HashMap<String, Int>()
        for ((kljuc, vrednost) in postavke.all) {
            if (kljuc.startsWith(PREFIKS_CENE) && vrednost is Int) {
                rezultat[kljuc.removePrefix(PREFIKS_CENE)] = vrednost
            }
        }
        return rezultat
    }

    override fun zapamtiCenu(kljuc: String, cena: Int) {
        postavke.edit().putInt(PREFIKS_CENE + kljuc, cena).commit()
    }

    /** Briše zapamćenu cenu sela pri poništavanju radnje koja ju je tek napravila. */
    override fun zaboraviCenu(kljuc: String) {
        obrisiCenu(kljuc)
    }

    /** Briše zapamćenu cenu sela. Vraća tačno ako je brisanje sačuvano. */
    fun obrisiCenu(kljuc: String): Boolean {
        return postavke.edit().remove(PREFIKS_CENE + kljuc).commit()
    }

    companion object {
        private const val IME_POSTAVKI = "taksi_glas_smena"
        private const val KLJUC_OZNAKA = "oznaka"
        private const val KLJUC_POCETAK = "pocetak"
        private const val PREFIKS_CENE = "stalna_cena_"
    }
}
