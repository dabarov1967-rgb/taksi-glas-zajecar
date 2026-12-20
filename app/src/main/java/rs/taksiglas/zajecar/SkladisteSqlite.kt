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

    override fun obrisiIPoravnaj(oznakaSmene: String, broj: Int): Boolean =
        baza.obrisiIPoravnaj(oznakaSmene, broj)

    /** Menja datum dana. Dan koji je u toku (u smeni 1 ili 2) se ne menja. */
    fun preimenujSmenu(stara: String, nova: String): Boolean {
        if (stara in otvoreneOznake()) return false
        return baza.preimenujSmenu(stara, nova)
    }

    /** Svi sačuvani dani, od najnovijeg ka najstarijem. */
    fun smene(): List<SmenaPregled> = baza.smene()

    /** Smena koja trenutno radi (1 ili 2), ili null ako nijedna ne radi. */
    override fun ucitajSmenu(): SmenaStanje? = aktivniSlot()?.let { slotSmene(it) }

    /**
     * Čuva smenu koja trenutno radi. Sa null zatvara samo nju (druga smena ostaje otvorena).
     * Kad nijedna ne radi, nova smena ide u slot koji je poslednji radio, ili u slobodan.
     */
    override fun sacuvajSmenu(smena: SmenaStanje?) {
        if (smena == null) {
            aktivniSlot()?.let { sacuvajSlot(it, null) }
            postaviAktivniSlot(null)
            return
        }
        val slot = aktivniSlot() ?: slobodanSlot()
        sacuvajSlot(slot, smena)
        postaviAktivniSlot(slot)
    }

    override fun slotSmene(slot: Int): SmenaStanje? {
        val oznaka = postavke.getString(kljucOznake(slot), null) ?: return null
        if (!postavke.contains(kljucPocetka(slot))) return null
        return SmenaStanje(oznaka, postavke.getLong(kljucPocetka(slot), 0L))
    }

    override fun sacuvajSlot(slot: Int, smena: SmenaStanje?) {
        val izmena = postavke.edit()
        if (smena == null) {
            izmena.remove(kljucOznake(slot)).remove(kljucPocetka(slot))
        } else {
            izmena.putString(kljucOznake(slot), smena.oznaka)
                .putLong(kljucPocetka(slot), smena.pocetakMs)
            // Trajno pamti da je ova smena radila kao smena 1 ili 2, i posle zatvaranja dana.
            val kljuc = KLJUC_BROJ_SMENE + smena.oznaka
            if (!postavke.contains(kljuc)) izmena.putInt(kljuc, slot)
        }
        izmena.commit()
    }

    /**
     * Broj smene (1 ili 2) kojoj dan pripada. Prvo gleda koja smena trenutno drži taj dan
     * (to je tačno i za dane otvorene pre ove izmene), pa sačuvanu oznaku. Tek za zatvorene
     * stare dane računa po satu početka: pre 18:00 je smena 1, od 18:00 smena 2.
     */
    fun brojSmene(oznaka: String): Int {
        for (slot in 1..2) {
            if (slotSmene(slot)?.oznaka == oznaka) {
                val kljuc = KLJUC_BROJ_SMENE + oznaka
                if (postavke.getInt(kljuc, 0) != slot) postavke.edit().putInt(kljuc, slot).commit()
                return slot
            }
        }
        val sacuvano = postavke.getInt(KLJUC_BROJ_SMENE + oznaka, 0)
        if (sacuvano == 1 || sacuvano == 2) return sacuvano
        val sat = oznaka.substringAfter(' ', "").substringBefore(':').toIntOrNull() ?: return 1
        return if (sat >= 18) 2 else 1
    }

    /**
     * Broj smene koja radi. Kod starijih verzija aplikacije taj podatak ne postoji,
     * pa smena 1, ako je otvorena, radi.
     */
    override fun aktivniSlot(): Int? {
        val sacuvano = postavke.getInt(KLJUC_AKTIVNA, -1)
        val slot = if (sacuvano == -1) 1 else sacuvano
        if (slot != 1 && slot != 2) return null
        return if (slotSmene(slot) != null) slot else null
    }

    override fun postaviAktivniSlot(slot: Int?) {
        val izmena = postavke.edit().putInt(KLJUC_AKTIVNA, slot ?: 0)
        if (slot != null) izmena.putInt(KLJUC_POSLEDNJA, slot)
        izmena.commit()
    }

    /** Oznake svih otvorenih smena (smena 1 i smena 2), i one koja trenutno ne radi. */
    fun otvoreneOznake(): Set<String> =
        listOfNotNull(slotSmene(1), slotSmene(2)).map { it.oznaka }.toSet()

    /** Slot za novu smenu: poslednji koji je radio ako je prazan, inače drugi prazan. */
    private fun slobodanSlot(): Int {
        val prvi = if (postavke.getInt(KLJUC_POSLEDNJA, 1) == 2) 2 else 1
        val drugi = 3 - prvi
        return when {
            slotSmene(prvi) == null -> prvi
            slotSmene(drugi) == null -> drugi
            else -> prvi
        }
    }

    private fun kljucOznake(slot: Int) = if (slot == 2) KLJUC_OZNAKA_2 else KLJUC_OZNAKA

    private fun kljucPocetka(slot: Int) = if (slot == 2) KLJUC_POCETAK_2 else KLJUC_POCETAK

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
        private const val KLJUC_OZNAKA_2 = "oznaka_2"
        private const val KLJUC_POCETAK_2 = "pocetak_2"
        private const val KLJUC_BROJ_SMENE = "broj_smene_"
        private const val KLJUC_AKTIVNA = "aktivna_smena"
        private const val KLJUC_POSLEDNJA = "poslednja_smena"
        private const val PREFIKS_CENE = "stalna_cena_"
    }
}
