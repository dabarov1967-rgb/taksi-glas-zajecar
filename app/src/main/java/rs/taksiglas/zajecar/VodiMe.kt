package rs.taksiglas.zajecar

import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.PriorityQueue
import java.util.zip.GZIPInputStream
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Tacka(val lat: Double, val lon: Double)
private class Veza(val do_: Tacka, val ime: String, val duzina: Double, val tezina: Double)
private class Kuca(val ulica: String, val broj: String, val mesto: Tacka)

private fun metri(a: Tacka, b: Tacka): Double {
    val x = (b.lon - a.lon) * 111320.0 * cos(Math.toRadians(a.lat))
    val y = (b.lat - a.lat) * 110540.0
    return sqrt(x * x + y * y)
}

private fun smer(a: Tacka, b: Tacka): Double = Math.toDegrees(
    atan2((b.lon - a.lon) * cos(Math.toRadians(a.lat)), b.lat - a.lat)
)

/** Plus je desno, minus je levo. */
private fun ugao(od: Double, ka: Double): Double = ((ka - od + 540.0) % 360.0) - 180.0

private val CIRILICA = "абвгдђежзијклљмнњопрстћуфхцчџш"
private val LATINICA = listOf(
    "a", "b", "v", "g", "d", "đ", "e", "ž", "z", "i", "j", "k", "l", "lj", "m",
    "n", "nj", "o", "p", "r", "s", "t", "ć", "u", "f", "h", "c", "č", "dž", "š"
)

private fun latinica(tekst: String): String = buildString {
    for (z in tekst) {
        val i = CIRILICA.indexOf(z.lowercaseChar())
        if (i < 0) append(z)
        else if (z.isUpperCase()) append(LATINICA[i].replaceFirstChar { it.uppercase() })
        else append(LATINICA[i])
    }
}

private fun kljuc(tekst: String): String = latinica(tekst).lowercase()
    .replace("đ", "dj").replace("č", "c").replace("ć", "c")
    .replace("š", "s").replace("ž", "z")
    .filter { it.isLetterOrDigit() }

private object Mapa {
    private val veze = HashMap<Tacka, ArrayList<Veza>>()
    private val kuce = ArrayList<Kuca>()

    /** Ulice koje izlaze iz raskrsnice, u oba smera (za brojanje "druga desno"). */
    private val susedi = HashMap<Tacka, HashSet<Tacka>>()

    private fun tacka(s: String): Tacka {
        val d = s.split(",")
        return Tacka(d[0].toDouble(), d[1].toDouble())
    }

    @Synchronized
    fun ucitaj(context: Context) {
        if (kuce.isNotEmpty()) return
        veze.clear()
        susedi.clear()
        GZIPInputStream(context.assets.open("mapa.bin")).bufferedReader().forEachLine { red ->
            val d = red.split("|")
            if (d[0] == "W") {
                val jednosmerna = d[1] == "1"
                val faktor = if (d[2] == "1") 2.0 else 1.0
                val ime = latinica(d[3])
                d[4].split(";").map { tacka(it) }.zipWithNext { a, b ->
                    val m = metri(a, b)
                    veze.getOrPut(a) { ArrayList() }.add(Veza(b, ime, m, m * faktor))
                    if (!jednosmerna) veze.getOrPut(b) { ArrayList() }.add(Veza(a, ime, m, m * faktor))
                    susedi.getOrPut(a) { HashSet() }.add(b)
                    susedi.getOrPut(b) { HashSet() }.add(a)
                }
            } else {
                kuce.add(Kuca(kljuc(d[1]), kljuc(d[2]), tacka(d[3])))
            }
        }
    }

    private fun nadjiCilj(adresa: String): Pair<Tacka, String>? {
        val reci = adresa.trim().split(Regex("\\s+"))
        val gdeBroj = reci.indexOfLast { it.firstOrNull()?.isDigit() == true }
        val imaBroj = gdeBroj > 0
        val ulica = kljuc(if (imaBroj) reci.take(gdeBroj).joinToString(" ") else adresa)
        val broj = if (imaBroj) kljuc(reci.drop(gdeBroj).joinToString("")) else ""
        if (ulica.isEmpty()) return null
        var uUlici = kuce.filter { it.ulica == ulica }
        if (uUlici.isEmpty()) uUlici = kuce.filter { it.ulica.endsWith(ulica) }
        if (uUlici.isEmpty()) return null
        uUlici.firstOrNull { it.broj == broj }?.let { return it.mesto to "" }
        val zeljeni = broj.takeWhile { it.isDigit() }.toIntOrNull()
        val najblizi = uUlici.minByOrNull {
            abs((it.broj.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 9999) - (zeljeni ?: 1))
        } ?: return null
        return najblizi.mesto to "Taj broj nije na mapi, vodim do najbližeg (${najblizi.broj})."
    }

    private fun put(od: Tacka, cilj: Tacka): List<Tacka>? {
        val cena = HashMap<Tacka, Double>()
        val pre = HashMap<Tacka, Tacka>()
        val red = PriorityQueue<Pair<Double, Tacka>>(compareBy<Pair<Double, Tacka>> { it.first })
        cena[od] = 0.0
        red.add(0.0 to od)
        while (red.isNotEmpty()) {
            val (c, t) = red.remove()
            if (t == cilj) break
            if (c > (cena[t] ?: continue)) continue
            for (v in veze[t].orEmpty()) {
                val nova = c + v.tezina
                if (nova < (cena[v.do_] ?: Double.MAX_VALUE)) {
                    cena[v.do_] = nova
                    pre[v.do_] = t
                    red.add(nova to v.do_)
                }
            }
        }
        if (cilj !in cena) return null
        return generateSequence(cilj) { pre[it] }.toList().reversed()
    }

    fun opis(adresa: String, gde: Location): String {
        val (kuca, napomena) = nadjiCilj(adresa)
            ?: return "Ne nalazim \"$adresa\" na mapi grada."
        val ja = Tacka(gde.latitude, gde.longitude)
        val od = veze.keys.minByOrNull { metri(it, ja) } ?: return "Mapa je prazna."
        if (metri(od, ja) > 500) return "Predaleko si od ulica na mapi."
        val cilj = veze.values.asSequence().flatten()
            .minByOrNull { metri(it.do_, kuca) }?.do_ ?: return "Mapa je prazna."
        val tacke = put(od, cilj) ?: return "Ne mogu da nađem put."
        if (tacke.size < 2) return "Već si kod adrese."

        val koraci = ArrayList<String>()
        fun imeVeze(a: Tacka, b: Tacka) = veze[a]?.firstOrNull { it.do_ == b }?.ime.orEmpty()
        var deonica = 0.0
        var ukupno = 0.0
        var levo = 0
        var desno = 0
        for (i in 1 until tacke.size) {
            val a = tacke[i - 1]
            val b = tacke[i]
            deonica += metri(a, b)
            ukupno += metri(a, b)
            if (i == tacke.size - 1) break
            val c = tacke[i + 1]
            val dolazni = smer(a, b)
            val skretanje = ugao(dolazni, smer(b, c))
            val bocne = susedi[b].orEmpty().filter { it != a }.map { ugao(dolazni, smer(b, it)) }
            val raskrsnica = bocne.size > 1
            val novoIme = imeVeze(b, c)
            val skrecem = abs(skretanje) > 40 && (raskrsnica || novoIme != imeVeze(a, b))
            if (skrecem) {
                val strana = if (skretanje > 0) "desno" else "levo"
                val koja = 1 + if (skretanje > 0) desno else levo
                val redni = listOf("prva", "druga", "treća", "četvrta", "peta").getOrNull(koja - 1) ?: "$koja."
                val ulica = if (novoIme.isEmpty()) "" else ", $novoIme"
                koraci.add("Za ${(deonica / 10).roundToInt() * 10} m: $redni $strana$ulica")
                deonica = 0.0
                levo = 0
                desno = 0
            } else if (raskrsnica) {
                if (bocne.any { it > 40 && it < 150 }) desno++
                if (bocne.any { it < -40 && it > -150 }) levo++
            }
        }
        koraci.add("Za ${(deonica / 10).roundToInt() * 10} m: cilj, $adresa")
        val zbir = "Ukupno: ${(ukupno / 10).roundToInt() * 10} m"
        return (listOf(napomena, zbir) + koraci).filter { it.isNotEmpty() }.joinToString("\n\n")
    }
}

private fun poslednjaLokacija(context: Context): Location? = try {
    val u = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    u.getProviders(true).mapNotNull { u.getLastKnownLocation(it) }.maxByOrNull { it.time }
} catch (e: SecurityException) {
    null
}

@Composable
fun VodiMeDugme(adresa: String) {
    val context = LocalContext.current
    var otvoren by remember { mutableStateOf(false) }
    var tekst by remember { mutableStateOf("") }
    Spacer(modifier = Modifier.height(6.dp))
    Button(onClick = { otvoren = true }, modifier = Modifier.fillMaxWidth()) {
        Text("VODI ME")
    }
    if (otvoren) {
        LaunchedEffect(adresa) {
            tekst = "Tražim put..."
            tekst = withContext(Dispatchers.Default) {
                try {
                    val gde = poslednjaLokacija(context)
                    if (gde == null) {
                        "Još nemam GPS lokaciju. Sačekaj malo."
                    } else {
                        Mapa.ucitaj(context)
                        Mapa.opis(adresa, gde)
                    }
                } catch (e: Exception) {
                    "Greška sa mapom: ${e.message}"
                }
            }
        }
        AlertDialog(
            onDismissRequest = { otvoren = false },
            title = { Text("Put do: $adresa") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { Text(tekst, fontSize = 18.sp) }
            },
            confirmButton = { TextButton(onClick = { otvoren = false }) { Text("ZATVORI") } }
        )
    }
}
