package rs.taksiglas.zajecar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// tip: P = početna, S = sipanje, K = završna
private class Unos(val vreme: Long, val tip: String, val km: Int, val litara: Double, val iznos: Double)

private const val POSTAVKE_GORIVO = "gorivo"

private fun broj(tekst: String): Double? = tekst.trim().replace(",", ".").toDoubleOrNull()

private fun dve(x: Double): String = String.format(Locale.GERMANY, "%.2f", x)

private fun ucitaj(context: Context): List<Unos> {
    val p = context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE)
    val novi = p.getString("unosi", null)
    if (novi != null) {
        return novi.lines().mapNotNull { red ->
            val d = red.split(";")
            if (d.size != 5) null
            else Unos(d[0].toLong(), d[1], d[2].toInt(), d[3].toDouble(), d[4].toDouble())
        }
    }
    // stara sipanja: vreme;km;cena;iznos
    return p.getString("sipanja", "").orEmpty().lines().mapNotNull { red ->
        val d = red.split(";")
        if (d.size != 4) null
        else Unos(d[0].toLong(), "S", d[1].toInt(), d[3].toDouble() / d[2].toDouble(), d[3].toDouble())
    }
}

private fun sacuvaj(context: Context, lista: List<Unos>) {
    context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE).edit()
        .putString("unosi", lista.joinToString("\n") { "${it.vreme};${it.tip};${it.km};${it.litara};${it.iznos}" })
        .apply()
}

/** Za svako sipanje: pređeni km od prethodnog; razmak u kome je vozio kolega se preskače. */
private fun periodi(lista: List<Unos>): List<Pair<Unos, Int>> {
    var poslednji: Int? = null
    var sipanje: Int? = null
    val rezultat = mutableListOf<Pair<Unos, Int>>()
    for (u in lista) {
        if (u.tip == "P" && u.km > (poslednji ?: u.km)) sipanje = null
        if (u.tip == "S") {
            val od = sipanje
            if (od != null && u.km > od) rezultat.add(u to u.km - od)
            sipanje = u.km
        }
        poslednji = u.km
    }
    return rezultat
}

private fun prosek(lista: List<Unos>): Double? {
    val p = periodi(lista)
    return if (p.isEmpty()) null else p.sumOf { it.first.litara } * 100 / p.sumOf { it.second }
}

private fun poslednjeSipanje(lista: List<Unos>): Double? =
    periodi(lista).lastOrNull()?.let { it.first.litara * 100 / it.second }

/** Za svaku završenu smenu: unos završne kilometraže i pređeni kilometri. */
private fun smene(lista: List<Unos>): List<Pair<Unos, Int>> {
    var pocetna: Int? = null
    var zavrsna: Int? = null
    val rezultat = mutableListOf<Pair<Unos, Int>>()
    for (u in lista) {
        if (u.tip == "P") pocetna = u.km
        if (u.tip == "K") {
            val od = pocetna ?: zavrsna
            if (od != null) rezultat.add(u to u.km - od)
            zavrsna = u.km
            pocetna = null
        }
    }
    return rezultat
}

private fun istorija(lista: List<Unos>): List<String> {
    if (lista.isEmpty()) return listOf("Još nema unosa.")
    val datum = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY)
    val predjeno = periodi(lista).toMap()
    val redovi = lista.asReversed().map {
        val opis = when (it.tip) {
            "P" -> "Početna: ${it.km} km"
            "K" -> "Završna: ${it.km} km"
            else -> {
                val km = predjeno[it]
                val obracun = if (km == null) "Početak merenja"
                else "Od prošlog sipanja: $km km\nPotrošnja: ${dve(it.litara * 100 / km)} l na 100 km"
                "Sipanje na ${it.km} km\n${dve(it.iznos)} din = ${dve(it.litara)} l\n$obracun"
            }
        }
        "${datum.format(Date(it.vreme))}\n$opis"
    }
    val p = prosek(lista) ?: return redovi
    return listOf("PROSEK: ${dve(p)} l na 100 km") + redovi
}

private var stampac: WebView? = null

private fun stampaj(context: Context, redovi: List<String>) {
    var c = context
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    val aktivnost = c as? Activity ?: return
    val web = WebView(aktivnost)
    web.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val manager = aktivnost.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(
                "Gorivo", view.createPrintDocumentAdapter("Gorivo"), PrintAttributes.Builder().build()
            )
        }
    }
    val telo = redovi.joinToString("") { "<p>" + it.replace("\n", "<br>") + "</p><hr>" }
    web.loadDataWithBaseURL(null, "<meta charset=\"utf-8\"><h2>Gorivo</h2>$telo", "text/html", "utf-8", null)
    stampac = web
}

@Composable
private fun Polje(vrednost: String, natpis: String, naPromenu: (String) -> Unit) {
    OutlinedTextField(
        value = vrednost,
        onValueChange = naPromenu,
        label = { Text(natpis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun GorivoProzor(naZatvori: () -> Unit) {
    val context = LocalContext.current
    val postavke = context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE)
    var lista by remember { mutableStateOf(ucitaj(context)) }
    val kmIzPopisa = remember { PopisSkladiste(context).poslednjaKm() }
    var cena by remember { mutableStateOf(postavke.getString("cena", "").orEmpty()) }
    var pocetna by remember { mutableStateOf("") }
    var kmSipanja by remember { mutableStateOf("") }
    var iznos by remember { mutableStateOf("") }
    var zavrsna by remember { mutableStateOf("") }
    var poruka by remember { mutableStateOf("") }
    var brisanje by remember { mutableStateOf(false) }

    fun upisi() {
        val novi = lista.toMutableList()
        val sada = System.currentTimeMillis()
        for ((tip, tekst) in listOf("P" to pocetna, "S" to kmSipanja, "K" to zavrsna)) {
            if (tekst.isBlank() && !(tip == "S" && iznos.isNotBlank())) continue
            val km = tekst.trim().toIntOrNull()
            val prosli = novi.lastOrNull()?.km ?: 0
            if (km == null || km < prosli) {
                poruka = "Kilometraža mora biti broj, najmanje $prosli."
                return
            }
            var litara = 0.0
            var din = 0.0
            if (tip == "S") {
                val c = broj(cena)
                val d = broj(iznos)
                if (c == null || c <= 0 || d == null || d <= 0) {
                    poruka = "Upiši cenu i iznos sipanja."
                    return
                }
                litara = d / c
                din = d
            }
            novi.add(Unos(sada, tip, km, litara, din))
        }
        if (novi.size == lista.size) {
            poruka = "Upiši bar jedno polje."
            return
        }
        lista = novi
        sacuvaj(context, novi)
        pocetna = ""
        kmSipanja = ""
        iznos = ""
        zavrsna = ""
        poruka = "Sačuvano."
    }

    AlertDialog(
        onDismissRequest = naZatvori,
        title = { Text("Gorivo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Polje(cena, "Cena plina (din po litru)") {
                    cena = it
                    postavke.edit().putString("cena", it).apply()
                }
                kmIzPopisa?.let { Text("Završna km iz popisa: $it km") }
                Polje(pocetna, "1. Početna km (samo ako preuzimaš auto)") { pocetna = it }
                Polje(kmSipanja, "2. Km kad si sipao") { kmSipanja = it }
                Polje(iznos, "Sipano (dinara)") { iznos = it }
                Polje(zavrsna, "3. Završna km") { zavrsna = it }
                Button(onClick = { upisi() }, modifier = Modifier.fillMaxWidth()) { Text("SAČUVAJ") }
                if (poruka.isNotEmpty()) Text(poruka)
                istorija(lista).forEach { Text(it, fontSize = 15.sp) }
                if (lista.isNotEmpty()) {
                    TextButton(onClick = { stampaj(context, istorija(lista)) }) { Text("ŠTAMPAJ ISTORIJU") }
                    TextButton(onClick = { brisanje = true }) { Text("PONIŠTI POSLEDNJI UNOS") }
                }
            }
        },
        confirmButton = { TextButton(onClick = naZatvori) { Text("ZATVORI") } }
    )

    if (brisanje) {
        PinPonistiDijalog(
            naPotvrdi = {
                lista = lista.dropLast(1)
                sacuvaj(context, lista)
                brisanje = false
            },
            naZatvori = { brisanje = false }
        )
    }
}

/** Dnevna potrošnja za popis i PDF. */
object GorivoObracun {
    private var lista: List<Unos> = emptyList()
    private var cena: Double? = null

    fun ucitaj(context: Context) {
        lista = rs.taksiglas.zajecar.ucitaj(context)
        cena = broj(
            context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE)
                .getString("cena", "").orEmpty()
        )
    }

    fun tekst(vreme: Long): String {
        val smena = smene(lista)
            .minByOrNull { Math.abs(it.first.vreme - vreme) }
            ?.takeIf { Math.abs(it.first.vreme - vreme) <= 18L * 60L * 60L * 1000L }
        val doKraja = if (smena == null) lista.filter { it.vreme <= vreme }
        else lista.take(lista.indexOf(smena.first) + 1)
        val p = prosek(doKraja)
        val zadnje = poslednjeSipanje(doKraja)
        if (p == null || zadnje == null) {
            return if (smena == null) "—" else "${smena.second} km, prosek posle 2. sipanja"
        }
        val oba = "posl. sipanje ${dve(zadnje)} · prosek ${dve(p)} l/100 km"
        if (smena == null) return oba
        val km = smena.second
        val litara = km * p / 100
        val din = cena?.let { " · ${Math.round(litara * it)} din" }.orEmpty()
        return "$km km · ${dve(litara)} l$din · $oba"
    }
}
