package rs.taksiglas.zajecar

import android.content.Context

/** Čuva vožnje u SQLite bazi, a podatke o trenutnoj smeni u malim postavkama aplikacije. */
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

    companion object {
        private const val IME_POSTAVKI = "taksi_glas_smena"
        private const val KLJUC_OZNAKA = "oznaka"
        private const val KLJUC_POCETAK = "pocetak"
    }
}
