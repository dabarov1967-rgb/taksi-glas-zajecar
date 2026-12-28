package rs.taksiglas.zajecar

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.concurrent.thread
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

private data class Tacka(val lat: Double, val lon: Double)
private class Veza(val do_: Tacka, val ime: String, val duzina: Double, val tezina: Double)
/** Jedno skretanje: gde je na putu (metri od početka) i gde su bočne ulice pre njega. */
private class Korak(val mesto: Double, val strana: String, val ulica: String, val bocne: List<Double>) {
    fun recenica(predjeno: Double): String {
        if (strana.isEmpty()) return "cilj, $ulica"
        val koja = 1 + bocne.count { it > predjeno + 10 }
        val redni = listOf("prva", "druga", "treća", "četvrta", "peta").getOrNull(koja - 1) ?: "$koja."
        return "$redni $strana" + if (ulica.isEmpty()) "" else ", $ulica"
    }
}

private class Plan(val tekst: String, val tacke: List<Tacka>, val koraci: List<Korak>)

private fun krug(m: Double): Int = (m / 10).roundToInt() * 10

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

    fun plan(adresa: String, gde: Location): Plan {
        fun samo(t: String) = Plan(t, emptyList(), emptyList())
        val (kuca, napomena) = nadjiCilj(adresa)
            ?: return samo("Ne nalazim \"$adresa\" na mapi grada.")
        val ja = Tacka(gde.latitude, gde.longitude)
        val od = veze.keys.minByOrNull { metri(it, ja) } ?: return samo("Mapa je prazna.")
        if (metri(od, ja) > 500) return samo("Predaleko si od ulica na mapi.")
        val cilj = veze.values.asSequence().flatten()
            .minByOrNull { metri(it.do_, kuca) }?.do_ ?: return samo("Mapa je prazna.")
        val tacke = put(od, cilj) ?: return samo("Ne mogu da nađem put.")
        if (tacke.size < 2) return samo("Već si kod adrese.")

        val koraci = ArrayList<Korak>()
        fun imeVeze(a: Tacka, b: Tacka) = veze[a]?.firstOrNull { it.do_ == b }?.ime.orEmpty()
        var ukupno = 0.0
        val levo = ArrayList<Double>()
        val desno = ArrayList<Double>()
        for (i in 1 until tacke.size - 1) {
            val a = tacke[i - 1]
            val b = tacke[i]
            val c = tacke[i + 1]
            ukupno += metri(a, b)
            val dolazni = smer(a, b)
            val skretanje = ugao(dolazni, smer(b, c))
            val bocne = susedi[b].orEmpty().filter { it != a }.map { ugao(dolazni, smer(b, it)) }
            val raskrsnica = bocne.size > 1
            val novoIme = imeVeze(b, c)
            if (abs(skretanje) > 40 && (raskrsnica || novoIme != imeVeze(a, b))) {
                val naDesno = skretanje > 0
                koraci.add(Korak(ukupno, if (naDesno) "desno" else "levo", novoIme,
                    ArrayList(if (naDesno) desno else levo)))
                levo.clear()
                desno.clear()
            } else if (raskrsnica) {
                if (bocne.any { it > 40 && it < 150 }) desno.add(ukupno)
                if (bocne.any { it < -40 && it > -150 }) levo.add(ukupno)
            }
        }
        ukupno += metri(tacke[tacke.size - 2], tacke.last())
        koraci.add(Korak(ukupno, "", adresa, emptyList()))
        var prethodni = 0.0
        val redovi = koraci.map {
            val red = "Za ${krug(it.mesto - prethodni)} m: ${it.recenica(prethodni - 20)}"
            prethodni = it.mesto
            red
        }
        val tekst = (listOf(napomena, "Ukupno: ${krug(ukupno)} m") + redovi)
            .filter { it.isNotEmpty() }.joinToString("\n\n")
        return Plan(tekst, tacke, koraci)
    }
}

/** Prati GPS i glasom najavljuje skretanja. Radi i kad se prozor sa putem zatvori. */
private object Vodjenje : LocationListener {
    var adresa by mutableStateOf("")
        private set
    var tekst by mutableStateOf("")
        private set

    private val glavna = Handler(Looper.getMainLooper())
    private var upravnik: LocationManager? = null
    private var aplikacija: Context? = null
    private var tts: TextToSpeech? = null
    private var ttsSpreman = false
    private var naCekanju = ""
    private var plan: Plan? = null
    private var racuna = false
    private var deo = 0
    private var korak = 0
    private var rekaoDaleko = false
    private var rekaoBlizu = false
    private var vanPuta = 0
    private var pokretanje = 0

    fun kreni(context: Context, nova: String) {
        stani()
        val app = context.applicationContext
        aplikacija = app
        adresa = nova
        tekst = "Tražim put..."
        if (tts == null) {
            tts = TextToSpeech(app) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("sr", "RS")
                    ttsSpreman = true
                    if (naCekanju.isNotEmpty()) reci(naCekanju)
                }
            }
        }
        val gde = poslednjaLokacija(app)
        if (gde == null) tekst = "Čekam GPS..."
        try {
            val u = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            u.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            upravnik = u
        } catch (e: Exception) {
            tekst = "Uključi GPS i dozvoli lokaciju."
            return
        }
        if (gde != null) izracunaj(gde)
    }

    fun stani() {
        pokretanje++
        upravnik?.removeUpdates(this)
        upravnik = null
        tts?.stop()
        plan = null
        racuna = false
        naCekanju = ""
        adresa = ""
        tekst = ""
    }

    private fun reci(recenica: String) {
        if (!ttsSpreman) {
            naCekanju = recenica
            return
        }
        naCekanju = ""
        tts?.speak(recenica, TextToSpeech.QUEUE_ADD, null, "vodi")
    }

    private fun izracunaj(gde: Location) {
        val app = aplikacija ?: return
        val cilj = adresa
        val ovaj = pokretanje
        racuna = true
        thread {
            val novi = try {
                Mapa.ucitaj(app)
                Mapa.plan(cilj, gde)
            } catch (e: Exception) {
                Plan("Greška sa mapom: ${e.message}", emptyList(), emptyList())
            }
            glavna.post {
                if (ovaj != pokretanje) return@post
                racuna = false
                plan = novi
                tekst = novi.tekst
                deo = 0
                korak = 0
                rekaoDaleko = false
                rekaoBlizu = false
                vanPuta = 0
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        if (location.hasAccuracy() && location.accuracy > 50f) return
        val p = plan
        if (p == null) {
            if (!racuna) izracunaj(location)
            return
        }
        if (p.koraci.isEmpty() || racuna) return

        // Gde si na putu: najbliži deo puta, od onog na kom si bio pa unapred.
        val ja = Tacka(location.latitude, location.longitude)
        var najmanje = Double.MAX_VALUE
        var predjeno = 0.0
        var noviDeo = deo
        var doSada = 0.0
        for (i in 0 until p.tacke.size - 1) {
            val a = p.tacke[i]
            val b = p.tacke[i + 1]
            val duzina = metri(a, b)
            if (i >= deo - 2 && i <= deo + 30 && duzina > 0) {
                val kx = 111320.0 * cos(Math.toRadians(a.lat))
                val bx = (b.lon - a.lon) * kx
                val by = (b.lat - a.lat) * 110540.0
                val x = (ja.lon - a.lon) * kx
                val y = (ja.lat - a.lat) * 110540.0
                val t = ((x * bx + y * by) / (bx * bx + by * by)).coerceIn(0.0, 1.0)
                val razmak = hypot(x - t * bx, y - t * by)
                if (razmak < najmanje) {
                    najmanje = razmak
                    predjeno = doSada + t * duzina
                    noviDeo = i
                }
            }
            doSada += duzina
        }
        if (najmanje > 50) {
            vanPuta++
            if (vanPuta >= 3) {
                reci("Računam novi put")
                izracunaj(location)
            }
            return
        }
        vanPuta = 0
        deo = noviDeo

        while (korak < p.koraci.size - 1 && predjeno > p.koraci[korak].mesto + 10) {
            korak++
            rekaoDaleko = false
            rekaoBlizu = false
        }
        val k = p.koraci[korak]
        val ostalo = k.mesto - predjeno
        if (k.strana.isEmpty() && ostalo < 30) {
            reci("Stigao si, $adresa")
            stani()
            return
        }
        tekst = "Za ${krug(ostalo.coerceAtLeast(0.0))} m: ${k.recenica(predjeno)}"
        if (SpeechController.slusaPoDugmetu) return
        if (!rekaoBlizu && ostalo < 45 && k.strana.isNotEmpty()) {
            reci("Sada ${k.strana}")
            rekaoBlizu = true
            rekaoDaleko = true
        } else if (!rekaoDaleko && ostalo < 250) {
            reci("Za ${krug(ostalo).coerceAtLeast(10)} metara, ${k.recenica(predjeno)}")
            rekaoDaleko = true
        }
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Stari Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
}

private fun poslednjaLokacija(context: Context): Location? = try {
    val u = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    u.getProviders(true).mapNotNull { u.getLastKnownLocation(it) }.maxByOrNull { it.time }
} catch (e: SecurityException) {
    null
}

/** Gasi vođenje do ove adrese (kad se upiše cena). */
fun ugasiVodjenje(adresa: String) {
    if (Vodjenje.adresa == adresa) Vodjenje.stani()
}

@Composable
fun VodiMeDugme(adresa: String) {
    val context = LocalContext.current
    var otvoren by remember { mutableStateOf(false) }
    val vodi = Vodjenje.adresa == adresa
    Spacer(modifier = Modifier.height(6.dp))
    Button(
        onClick = {
            if (vodi) {
                Vodjenje.stani()
            } else {
                Vodjenje.kreni(context, adresa)
                otvoren = true
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (vodi) "STANI VOĐENJE" else "VODI ME")
    }
    if (vodi) Text(Vodjenje.tekst, fontSize = 16.sp, maxLines = 4)
    if (otvoren && vodi) {
        AlertDialog(
            onDismissRequest = { otvoren = false },
            title = { Text("Put do: $adresa") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { Text(Vodjenje.tekst, fontSize = 18.sp) }
            },
            confirmButton = { TextButton(onClick = { otvoren = false }) { Text("ZATVORI") } }
        )
    }
}
