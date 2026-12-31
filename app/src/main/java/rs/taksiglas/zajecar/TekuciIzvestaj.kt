package rs.taksiglas.zajecar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import java.time.LocalDate

/** Štampa izveštaj smene koja je u toku. Samo čita podatke: smena se ne završava i ništa se ne menja. */
object TekuciIzvestaj {

    fun stampaj(context: Context) {
        var c = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        val aktivnost = c as? Activity ?: return
        try {
            val skladiste = SkladisteSqlite(aktivnost)
            val oznaka = skladiste.ucitajSmenu()?.oznaka
            val voznje = oznaka?.let { skladiste.ucitaj(it) }.orEmpty()
                .sortedWith(compareBy<Voznja>({ it.vremeUnosa }, { it.broj }))
            if (oznaka == null || voznje.isEmpty()) {
                Toast.makeText(aktivnost, "Nema vožnji u ovoj smeni.", Toast.LENGTH_LONG).show()
                return
            }
            val datum = LocalDate.parse(oznaka.take(10))
            val dan = DanIzvoza(datum, voznje, oznaka, skladiste.brojSmene(oznaka))
            IzvozPdf.stampaj(
                aktivnost,
                "Tekuci_izvestaj_" + datum + "_smena" + dan.smena,
                IzvozPdf.naslovSmene(dan),
                listOf(dan)
            )
        } catch (e: Exception) {
            Toast.makeText(aktivnost, "Greška: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
