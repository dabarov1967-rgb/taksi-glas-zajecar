package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Glasovne komande: „prebaci vožnju 3 na dispečara / vozača“ i „gorivo“. */
object GlasDodatne {
    private class Prebacivanje(val voznja: Voznja, val cilj: String)

    private var gorivo by mutableStateOf(false)
    private var prebacivanje by mutableStateOf<Prebacivanje?>(null)

    private val BROJEVI = listOf(
        "jedan", "dva", "tri", "cetiri", "pet", "sest", "sedam", "osam", "devet", "deset",
        "jedanaest", "dvanaest", "trinaest", "cetrnaest", "petnaest", "sesnaest",
        "sedamnaest", "osamnaest", "devetnaest", "dvadeset"
    )

    private val PREBACI = Regex("^prebaci (?:voznju |voznja )?(.+?) na (bazu|baza|vozaca|vozac)$")

    /** Tačno ako je rečenica jedna od ovih komandi. [greska] dobija poruku kad vožnje nema. */
    fun obradi(tekst: String, voznje: List<Voznja>, greska: (String) -> Unit): Boolean {
        val t = TekstLatinica.bezDijakritika(TekstLatinica.izCirilice(tekst))
            .lowercase().trim().trimEnd('.', '!', '?')
        if (t == "gorivo" || t == "otvori gorivo") {
            gorivo = true
            return true
        }
        val nadjeno = PREBACI.find(t) ?: return false
        val rec = nadjeno.groupValues[1].removePrefix("broj ").trim()
        val voznja = if (rec == "poslednju" || rec == "poslednja") {
            voznje.maxByOrNull { it.broj }
        } else {
            val broj = rec.toIntOrNull() ?: (BROJEVI.indexOf(rec) + 1)
            voznje.firstOrNull { it.broj == broj }
        }
        if (voznja == null) {
            greska("Nema te vožnje: $rec")
        } else {
            val cilj = if (nadjeno.groupValues[2].startsWith("vozac")) "V" else "D"
            prebacivanje = Prebacivanje(voznja, cilj)
        }
        return true
    }

    private fun prebaci(context: Context, p: Prebacivanje) {
        var pokusaj = 0
        while (PorekloVoznji.poreklo(context, p.voznja.vremeUnosa) != p.cilj && pokusaj < 2) {
            PorekloVoznji.prebaci(context, p.voznja.vremeUnosa)
            pokusaj++
        }
    }

    @Composable
    fun Prozori() {
        val context = LocalContext.current
        if (gorivo) GorivoProzor(naZatvori = { gorivo = false })
        prebacivanje?.let { p ->
            val kome = if (p.cilj == "V") "vozača" else "bazu"
            PinDijalog(
                nazivDana = "Vožnja ${p.voznja.broj} na $kome",
                naPotvrdi = {
                    prebaci(context, p)
                    prebacivanje = null
                },
                naZatvori = { prebacivanje = null }
            )
        }
    }
}
