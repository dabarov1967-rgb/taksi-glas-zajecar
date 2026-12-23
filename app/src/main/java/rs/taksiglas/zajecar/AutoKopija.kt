package rs.taksiglas.zajecar

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/**
 * Automatska rezervna kopija posle svake promene vožnji.
 *
 * Kopija se piše u Preuzimanja/Kopije (van podataka aplikacije), pa ostaje i ako aplikacija
 * pukne ili se ugasi usred rada. Ime je "Sweet", datum smene i vreme kopije, na primer
 * "Sweet 23.12.2026 14-30.json", isto kao ručna kopija (koja vreme dobija samo kad već postoji
 * fajl istog imena). Za svaki datum ostaju dve najnovije automatske kopije: dok se piše nova,
 * prethodna je cela, pa uvek postoji bar jedna cela kopija.
 * Fajl ima isti oblik kao ručna kopija, pa se vraća dugmetom "VRATI IZ KOPIJE".
 */
object AutoKopija {

    private const val POSTAVKE = "taksi_glas_auto_kopija"
    private const val KLJUC_IME = "poslednje_ime"
    private const val KLJUC_VREME = "poslednje_vreme"
    private const val KLJUC_VOZNJI = "poslednji_broj_voznji"
    private const val KLJUC_GRESKA = "poslednja_greska"
    private const val KASNJENJE_MS = 1500L

    /** Ime automatske kopije: Sweet, datum i vreme (ručne kopije nemaju vreme i ne dira ih čišćenje). */
    private val AUTO_IME = Regex("^Sweet (\\d{2}\\.\\d{2}\\.\\d{4}) \\d{2}-\\d{2}\\.json$")

    private val glavna = Handler(Looper.getMainLooper())
    private val izvrsilac = Executors.newSingleThreadExecutor()
    private val ceka = AtomicBoolean(false)
    private val TOKEN = Any()

    /** Traži kopiju. Više uzastopnih zahteva se spoji u jedan. odmah = tačno kad se izlazi iz aplikacije. */
    fun zatrazi(context: Context, odmah: Boolean = false) {
        val app = context.applicationContext
        glavna.removeCallbacksAndMessages(TOKEN)
        val kada = SystemClock.uptimeMillis() + (if (odmah) 0L else KASNJENJE_MS)
        glavna.postAtTime({ pokreni(app) }, TOKEN, kada)
    }

    private fun pokreni(app: Context) {
        if (!ceka.compareAndSet(false, true)) return
        izvrsilac.execute {
            ceka.set(false)
            napravi(app)
        }
    }

    private fun napravi(app: Context) {
        val postavke = app.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        try {
            val tekst = KopijaPodataka.napraviJson(app)
            val brojVoznji = JSONObject(tekst).optJSONArray("voznje")?.length() ?: 0
            // Prazna baza nikad ne prepisuje postojeću kopiju.
            if (brojVoznji == 0) return

            val ime = KopijaPodataka.imeKopije(app, saVremenom = true)
            upisi(app, ime, tekst)
            ocisti(app, ime)
            postavke.edit()
                .putString(KLJUC_IME, ime)
                .putLong(KLJUC_VREME, System.currentTimeMillis())
                .putInt(KLJUC_VOZNJI, brojVoznji)
                .remove(KLJUC_GRESKA)
                .apply()
        } catch (e: Exception) {
            postavke.edit().putString(KLJUC_GRESKA, e.message ?: "nepoznata greška").apply()
        }
    }

    /**
     * Za datum nove kopije ostavlja dve najnovije automatske kopije, a starije briše.
     * Ručne kopije (bez vremena u imenu) i kopije drugih datuma se ne diraju.
     */
    private fun ocisti(app: Context, novoIme: String) {
        val datum = AUTO_IME.matchEntire(novoIme)?.groupValues?.get(1) ?: return
        try {
            val resolver = app.contentResolver
            val adresa = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val naden = ArrayList<Triple<Long, Long, String>>()
            resolver.query(
                adresa,
                arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.DATE_MODIFIED
                ),
                "${MediaStore.Downloads.RELATIVE_PATH} = ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                arrayOf(Environment.DIRECTORY_DOWNLOADS + "/" + KopijaPodataka.FOLDER + "/", "Sweet $datum %"),
                null
            )?.use { kursor ->
                while (kursor.moveToNext()) {
                    val naziv = kursor.getString(1) ?: continue
                    if (AUTO_IME.matches(naziv)) {
                        naden.add(Triple(kursor.getLong(0), kursor.getLong(2), naziv))
                    }
                }
            }
            // Najnovija kopija (upravo napisana) uvek ostaje, zatim ona sa kasnijim vremenom izmene.
            val redom = naden.sortedWith(
                compareByDescending<Triple<Long, Long, String>> { it.third == novoIme }
                    .thenByDescending { it.second }
            )
            for (stara in redom.drop(2)) {
                try {
                    resolver.delete(ContentUris.withAppendedId(adresa, stara.first), null, null)
                } catch (e: Exception) {
                    // Fajl koji ne može da se obriše ostaje; ne smeta kopiji.
                }
            }
        } catch (e: Exception) {
            // Čišćenje nije uspelo; kopija je svejedno napisana.
        }
    }

    /** Prepisuje svoj fajl istog imena u Preuzimanjima/Kopije, a ako ga nema (ili ne može), pravi novi. */
    private fun upisi(app: Context, ime: String, tekst: String) {
        val resolver = app.contentResolver
        val postojeci = resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
            arrayOf(ime, Environment.DIRECTORY_DOWNLOADS + "/" + KopijaPodataka.FOLDER + "/"),
            null
        )?.use { kursor ->
            if (kursor.moveToFirst()) {
                ContentUris.withAppendedId(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    kursor.getLong(0)
                )
            } else {
                null
            }
        }
        if (postojeci != null) {
            try {
                val izlaz = resolver.openOutputStream(postojeci, "wt")
                    ?: throw IllegalStateException("Ne mogu da otvorim fajl za upis.")
                izlaz.use { it.write(tekst.toByteArray(Charsets.UTF_8)) }
                return
            } catch (e: Exception) {
                // Fajl ne može da se prepiše: pravi se novi ispod.
            }
        }
        KopijaPodataka.sacuvajUPreuzimanja(app, tekst, ime)
            ?: throw IllegalStateException("Ne mogu da sačuvam kopiju.")
    }

    /** Kratak opis za ekran Rezervna kopija. */
    fun opisStanja(context: Context): String {
        val postavke = context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        val vreme = postavke.getLong(KLJUC_VREME, 0L)
        val greska = postavke.getString(KLJUC_GRESKA, null)
        val poslednja = if (vreme > 0L) {
            val kada = Instant.ofEpochMilli(vreme).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
            val fajl = postavke.getString(KLJUC_IME, null)?.let { "\nFajl: $it" } ?: ""
            "Poslednja automatska kopija: $kada (vožnji: ${postavke.getInt(KLJUC_VOZNJI, 0)}).$fajl"
        } else {
            "Automatska kopija još nije napravljena."
        }
        return if (greska != null) "$poslednja\nGreška: $greska" else poslednja
    }
}
