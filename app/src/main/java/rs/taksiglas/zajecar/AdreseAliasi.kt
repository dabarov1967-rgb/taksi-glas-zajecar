package rs.taksiglas.zajecar

import android.content.Context
import org.json.JSONObject

/**
 * Spojene adrese: kad prepoznavanje govora istu adresu upiše na dva načina, vozač ih spoji
 * i statistika ih računa kao jednu. Čuva se samo koja adresa (ključ) ide u koju.
 *
 * Čuva se u istim postavkama kao popis, da uđe i u rezervnu kopiju.
 */
object AdreseAliasi {

    private const val POSTAVKE = "taksi_glas_popis"
    private const val KLJUC_POSTAVKE = "adrese_aliasi"

    fun ucitaj(context: Context): Map<String, String> {
        val postavke = context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        val sirov = postavke.getString(KLJUC_POSTAVKE, null) ?: return emptyMap()
        return try {
            val o = JSONObject(sirov)
            val rezultat = HashMap<String, String>()
            val kljucevi = o.keys()
            while (kljucevi.hasNext()) {
                val k = kljucevi.next()
                rezultat[k] = o.getString(k)
            }
            rezultat
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Vraća tačno ako je sačuvano. */
    fun sacuvaj(context: Context, aliasi: Map<String, String>): Boolean {
        val o = JSONObject()
        for ((k, v) in aliasi) o.put(k, v)
        val postavke = context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        return postavke.edit().putString(KLJUC_POSTAVKE, o.toString()).commit()
    }

    /** Ključ grupe u koju adresa spada: prati spajanja do kraja. */
    fun razresi(kljuc: String, aliasi: Map<String, String>): String {
        var trenutni = kljuc
        var koraka = 0
        while (koraka < 10) {
            val sledeci = aliasi[trenutni] ?: return trenutni
            if (sledeci == trenutni) return trenutni
            trenutni = sledeci
            koraka++
        }
        return trenutni
    }

    /** Spaja grupu izvor u grupu cilj. Vraća novu mapu. */
    fun spoji(
        aliasi: Map<String, String>,
        izvorKljuc: String,
        ciljKljuc: String
    ): Map<String, String> {
        val izvor = razresi(izvorKljuc, aliasi)
        val cilj = razresi(ciljKljuc, aliasi)
        if (izvor == cilj) return aliasi
        val nova = HashMap<String, String>()
        for ((k, v) in aliasi) {
            nova[k] = if (razresi(v, aliasi) == izvor) cilj else v
        }
        nova[izvor] = cilj
        return nova
    }

    /** Ima li adresa koje su spojene u ovu grupu. */
    fun imaSpojenih(aliasi: Map<String, String>, grupaKljuc: String): Boolean {
        val grupa = razresi(grupaKljuc, aliasi)
        for (k in aliasi.keys) {
            if (k != grupa && razresi(k, aliasi) == grupa) return true
        }
        return false
    }

    /** Raspaja sve adrese koje su spojene u ovu grupu. Vraća novu mapu. */
    fun raspoji(aliasi: Map<String, String>, grupaKljuc: String): Map<String, String> {
        val grupa = razresi(grupaKljuc, aliasi)
        val nova = HashMap<String, String>()
        for ((k, v) in aliasi) {
            if (razresi(k, aliasi) != grupa) nova[k] = v
        }
        return nova
    }
}
