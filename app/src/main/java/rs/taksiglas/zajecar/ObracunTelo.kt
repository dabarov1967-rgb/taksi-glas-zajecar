package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private val OBR_ZLATNA = Color(0xFFFFC400)
private val OBR_TAMNA = Color(0xFF4E4000)

/** Jedna smena u obračunu. */
data class RedSmene(
    val datum: LocalDate,
    val pazar: Int,
    val dnevnica: Int,
    val plin: Int,
    val benzin: Int,
    val ostalo: Int,
    val imaPopis: Boolean,
    val ostaliTroskovi: Int = 0
)

/** Zbir svih smena u izabranom periodu. */
data class ZbirObracuna(
    val smene: List<RedSmene>,
    val brojVoznji: Int,
    val pazar: Int,
    val dnevnica: Int,
    val plin: Int,
    val benzin: Int,
    val ostalo: Int,
    val predjeno: Int,
    val bezPopisa: Int,
    val ostaliTroskovi: Int = 0
)

object ObracunPerioda {

    private const val POSTAVKE_POPIS = "taksi_glas_popis"
    private const val PREFIKS_POPIS = "popis_"

    /**
     * Sabira popise svih smena između od i kraj (uključivo). Dnevnica se računa za svaku
     * smenu posebno po istom pravilu kao na popisu, pa se tek onda sabira.
     */
    fun izracunaj(
        context: Context,
        dani: List<SmenaPregled>,
        od: LocalDate,
        kraj: LocalDate
    ): ZbirObracuna {
        val skladiste = PopisSkladiste(context)
        val baza = VoznjaBaza(context)
        val postavke =
            context.applicationContext.getSharedPreferences(POSTAVKE_POPIS, Context.MODE_PRIVATE)

        val smene = ArrayList<RedSmene>()
        var brojVoznji = 0
        var pazar = 0
        var dnevnica = 0
        var plin = 0
        var benzin = 0
        var ostalo = 0
        var predjeno = 0
        var bezPopisa = 0
        var ostaliTroskovi = 0

        for (dan in dani.sortedByDescending { it.oznaka }) {
            val datum = StatistikaAdresa.datumDana(dan.oznaka) ?: continue
            if (datum.isBefore(od) || datum.isAfter(kraj)) continue

            val podaci = skladiste.ucitaj(dan.oznaka)
            val posebno: Map<Int, Int> =
                if (podaci.posebneVoznje.isEmpty() && podaci.procentiVoznji.isEmpty()) {
                emptyMap()
            } else {
                PopisPravilo.posebanPazar(baza.ucitaj(dan.oznaka), podaci)
            }
            val obracun = PopisPravilo.izracunaj(dan.ukupno, podaci, posebno)
            val imaPopis = postavke.contains(PREFIKS_POPIS + dan.oznaka)

            smene.add(
                RedSmene(
                    datum = datum,
                    pazar = dan.ukupno,
                    dnevnica = obracun.dnevnica,
                    plin = podaci.plin,
                    benzin = podaci.benzin,
                    ostalo = obracun.ostalo,
                    imaPopis = imaPopis,
                    ostaliTroskovi = podaci.ostaliTroskovi
                )
            )
            brojVoznji += dan.brojVoznji
            pazar += dan.ukupno
            dnevnica += obracun.dnevnica
            plin += podaci.plin
            benzin += podaci.benzin
            ostaliTroskovi += podaci.ostaliTroskovi
            ostalo += obracun.ostalo
            predjeno += obracun.predjeno ?: 0
            if (!imaPopis) bezPopisa++
        }

        return ZbirObracuna(
            smene = smene,
            brojVoznji = brojVoznji,
            pazar = pazar,
            dnevnica = dnevnica,
            plin = plin,
            benzin = benzin,
            ostalo = ostalo,
            predjeno = predjeno,
            bezPopisa = bezPopisa,
            ostaliTroskovi = ostaliTroskovi
        )
    }

    /** Iznos sa tačkama za hiljade, ispravno i kad je negativan. */
    fun iznos(n: Int): String {
        return if (n < 0) "-" + IzvozPdf.iznos(-n) else IzvozPdf.iznos(n)
    }
}

/** Obračun za period: zbir popisa, pa pregled po smenama. */
@Composable
fun ObracunTelo(zbir: ZbirObracuna, modifier: Modifier) {
    if (zbir.smene.isEmpty()) {
        Column(modifier = modifier) {
            Text(
                text = "Nema smena u ovom periodu.",
                fontSize = 18.sp,
                color = OBR_ZLATNA
            )
        }
        return
    }

    LazyColumn(modifier = modifier) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                RedZbira("Smena", zbir.smene.size.toString(), false)
                RedZbira("Vožnji", zbir.brojVoznji.toString(), false)
                RedZbira("Pazar", ObracunPerioda.iznos(zbir.pazar), false)
                RedZbira("Dnevnica", ObracunPerioda.iznos(zbir.dnevnica), false)
                RedZbira("Plin", ObracunPerioda.iznos(zbir.plin), false)
                RedZbira("Benzin", ObracunPerioda.iznos(zbir.benzin), false)
                RedZbira("Ostali troškovi", ObracunPerioda.iznos(zbir.ostaliTroskovi), false)
                RedZbira("Ostalo", ObracunPerioda.iznos(zbir.ostalo), true)
                RedZbira("Pređeno km", zbir.predjeno.toString(), false)
                if (zbir.bezPopisa > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Smena bez popisa: ${zbir.bezPopisa} (plin, benzin i ostali troškovi su tu 0)",
                        fontSize = 14.sp,
                        color = OBR_ZLATNA
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = "Po smenama:", fontSize = 18.sp, color = OBR_ZLATNA)
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
        items(zbir.smene) { s ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = IzvozPdf.naslovDana(s.datum) + if (s.imaPopis) "" else "  (bez popisa)",
                    fontSize = 18.sp,
                    color = OBR_ZLATNA
                )
                Text(
                    text = "Pazar ${ObracunPerioda.iznos(s.pazar)}   Dnevnica ${ObracunPerioda.iznos(s.dnevnica)}",
                    fontSize = 15.sp,
                    color = OBR_ZLATNA
                )
                Text(
                    text = "Plin ${ObracunPerioda.iznos(s.plin)}   Benzin ${ObracunPerioda.iznos(s.benzin)}",
                    fontSize = 15.sp,
                    color = OBR_ZLATNA
                )
                if (s.ostaliTroskovi > 0) {
                    Text(
                        text = "Ostali troškovi ${ObracunPerioda.iznos(s.ostaliTroskovi)}",
                        fontSize = 15.sp,
                        color = OBR_ZLATNA
                    )
                }
                Text(
                    text = "Ostalo ${ObracunPerioda.iznos(s.ostalo)}",
                    fontSize = 15.sp,
                    color = OBR_ZLATNA
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(OBR_TAMNA)
            )
        }
    }
}

@Composable
private fun RedZbira(oznaka: String, vrednost: String, jako: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = oznaka,
            fontSize = if (jako) 22.sp else 18.sp,
            color = OBR_ZLATNA
        )
        Text(
            text = vrednost,
            fontSize = if (jako) 22.sp else 18.sp,
            color = OBR_ZLATNA
        )
    }
}
