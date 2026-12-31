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

private class Sipanje(val vreme: Long, val km: Int, val cena: Double, val iznos: Double) {
    val litara: Double get() = iznos / cena
}

private const val POSTAVKE_GORIVO = "gorivo"

private fun broj(tekst: String): Double? = tekst.trim().replace(",", ".").toDoubleOrNull()

private fun dve(x: Double): String = String.format(Locale.GERMANY, "%.2f", x)

private fun ucitaj(context: Context): List<Sipanje> =
    context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE)
        .getString("sipanja", "").orEmpty().lines().mapNotNull { red ->
            val d = red.split(";")
            if (d.size != 4) null else try {
                Sipanje(d[0].toLong(), d[1].toInt(), d[2].toDouble(), d[3].toDouble())
            } catch (e: NumberFormatException) {
                null
            }
        }

private fun sacuvaj(context: Context, lista: List<Sipanje>) {
    context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE).edit()
        .putString("sipanja", lista.joinToString("\n") { "${it.vreme};${it.km};${it.cena};${it.iznos}" })
        .apply()
}

/** Jedan opis po sipanju, najnovije prvo, pa prosek na vrhu. */
private fun istorija(lista: List<Sipanje>): List<String> {
    if (lista.isEmpty()) return listOf("Još nema upisanih sipanja.")
    val datum = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY)
    val redovi = lista.mapIndexed { i, s ->
        var red = "${datum.format(Date(s.vreme))}\nKilometraža: ${s.km} km\n" +
            "${dve(s.iznos)} din (${dve(s.cena)} din/l) = ${dve(s.litara)} l"
        if (i > 0) {
            val predjeno = s.km - lista[i - 1].km
            red += "\nPređeno: $predjeno km, potrošnja: ${dve(s.litara * 100 / predjeno)} l na 100 km"
        }
        red
    }.asReversed()
    if (lista.size < 2) return redovi
    val km = lista.last().km - lista.first().km
    val posle = lista.drop(1)
    val prosek = "PROSEK: ${dve(posle.sumOf { it.litara } * 100 / km)} l na 100 km\n" +
        "${dve(posle.sumOf { it.iznos } / km)} din po kilometru ($km km)"
    return listOf(prosek) + redovi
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
    web.loadDataWithBaseURL(
        null, "<meta charset=\"utf-8\"><h2>Istorija sipanja</h2>$telo", "text/html", "utf-8", null
    )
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
    var cena by remember { mutableStateOf(postavke.getString("cena", "").orEmpty()) }
    var km by remember { mutableStateOf("") }
    var iznos by remember { mutableStateOf("") }
    var poruka by remember { mutableStateOf("") }
    var brisanje by remember { mutableStateOf(false) }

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
                lista.lastOrNull()?.let { Text("Prošlo sipanje: ${it.km} km") }
                Polje(km, "Kilometraža sada (na satu)") { km = it }
                Polje(iznos, "Sipano (dinara)") { iznos = it }
                Button(
                    onClick = {
                        val c = broj(cena)
                        val k = km.trim().toIntOrNull()
                        val d = broj(iznos)
                        val prosli = lista.lastOrNull()?.km ?: 0
                        if (c == null || c <= 0 || k == null || d == null || d <= 0) {
                            poruka = "Popuni sva tri polja brojevima."
                        } else if (k <= prosli) {
                            poruka = "Kilometraža mora biti veća od $prosli."
                        } else {
                            lista = lista + Sipanje(System.currentTimeMillis(), k, c, d)
                            sacuvaj(context, lista)
                            km = ""
                            iznos = ""
                            poruka = "Sačuvano."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("SAČUVAJ SIPANJE") }
                if (poruka.isNotEmpty()) Text(poruka)
                Text("Potrošnja je tačna kad sipaš do vrha.", fontSize = 13.sp)
                istorija(lista).forEach { Text(it, fontSize = 15.sp) }
                if (lista.isNotEmpty()) {
                    TextButton(onClick = { stampaj(context, istorija(lista)) }) { Text("ŠTAMPAJ ISTORIJU") }
                    TextButton(onClick = {
                        if (brisanje) {
                            lista = lista.dropLast(1)
                            sacuvaj(context, lista)
                        }
                        brisanje = !brisanje
                    }) { Text(if (brisanje) "DA, OBRIŠI POSLEDNJE" else "OBRIŠI POSLEDNJE SIPANJE") }
                }
            }
        },
        confirmButton = { TextButton(onClick = naZatvori) { Text("ZATVORI") } }
    )
}

/** Potrošnja za popis i izveštaj: kilometri i plin iz popisa smene. */
object GorivoObracun {
    private var cenaPlina: Double? = null
    private var popisi: List<Pair<String, PopisPodaci>> = emptyList()

    fun ucitaj(context: Context) {
        cenaPlina = broj(
            context.getSharedPreferences(POSTAVKE_GORIVO, Context.MODE_PRIVATE)
                .getString("cena", "").orEmpty()
        )?.takeIf { it > 0 }
        val skladiste = PopisSkladiste(context)
        popisi = context.getSharedPreferences("taksi_glas_popis", Context.MODE_PRIVATE)
            .all.keys
            .filter { it.startsWith("popis_") }
            .map { it.removePrefix("popis_") }
            .sorted()
            .map { it to skladiste.ucitaj(it) }
    }

    /** Popis smene počete najviše 24 sata pre [vreme]; "—" dok nema podataka. */
    fun tekst(vreme: Long): String {
        val od = SmenaPravilo.oznakaZa(vreme - 24L * 60L * 60L * 1000L)
        val kraj = SmenaPravilo.oznakaZa(vreme)
        val popis = popisi.lastOrNull { it.first >= od && it.first <= kraj }?.second ?: return "—"
        val pocetna = popis.pocetnaKm ?: return "—"
        val zavrsna = popis.zavrsnaKm ?: return "—"
        val km = zavrsna - pocetna
        if (km <= 0 || (popis.plin <= 0 && popis.plinLitara <= 0.0)) return "—"
        val litara = if (popis.plinLitara > 0) {
            popis.plinLitara
        } else {
            popis.plin / (cenaPlina ?: return "upiši cenu plina u GORIVO")
        }
        return "${dve(litara)} l na $km km = ${dve(litara * 100 / km)} l na 100 km"
    }
}
