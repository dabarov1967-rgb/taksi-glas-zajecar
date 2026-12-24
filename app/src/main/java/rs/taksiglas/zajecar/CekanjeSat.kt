package rs.taksiglas.zajecar

import android.content.Context

/**
 * Čekanje koje vozač sam pali i gasi. Naplaćuje se po punom minutu, po ceni sata.
 * Početak se čuva u telefonu, pa čekanje teče i kad se aplikacija ugasi.
 */
object CekanjeSat {
    const val PODRAZUMEVANA_CENA = 700
    private const val REC = "Čekanje "

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences("taksi_glas_cekanje", Context.MODE_PRIVATE)

    /** Vreme početka u milisekundama, ili 0 ako se ne čeka. */
    fun pocetak(context: Context): Long = postavke(context).getLong("pocetak", 0L)

    fun radi(context: Context): Boolean = pocetak(context) > 0L

    /** Pali sat za vožnju koja je upisana u trenutku [voznja] (vremeUnosa). */
    fun pocni(context: Context, voznja: Long) {
        postavke(context).edit()
            .putLong("pocetak", System.currentTimeMillis())
            .putLong("voznja", voznja)
            .apply()
    }

    /** vremeUnosa vožnje za koju sat teče, ili 0. */
    fun voznja(context: Context): Long = postavke(context).getLong("voznja", 0L)

    fun ugasi(context: Context) {
        postavke(context).edit().remove("pocetak").remove("voznja").apply()
    }

    fun cenaSata(context: Context): Int = postavke(context).getInt("cena_sata", PODRAZUMEVANA_CENA)

    fun sacuvajCenuSata(context: Context, cena: Int) {
        postavke(context).edit().putInt("cena_sata", cena).apply()
    }

    fun minuti(odMs: Long, doMs: Long): Int = ((doMs - odMs).coerceAtLeast(0L) / 60_000L).toInt()

    /** Iznos zaokružen na ceo dinar. */
    fun iznos(minuti: Int, cenaSata: Int): Int = (minuti * cenaSata + 30) / 60

    fun naziv(minuti: Int): String = REC + minuti + " min"

    fun jeCekanje(adresa: String): Boolean = adresa.startsWith(REC) && adresa.endsWith(" min")

    /** Proteklo vreme kao 00:25 (minuti i sekunde) ili 1:05:00. */
    fun vreme(ms: Long): String {
        val s = ms.coerceAtLeast(0L) / 1000L
        val sati = s / 3600
        val ostatak = "%02d:%02d".format((s % 3600) / 60, s % 60)
        return if (sati > 0) "$sati:$ostatak" else ostatak
    }
}
