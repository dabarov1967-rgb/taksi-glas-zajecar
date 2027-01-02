package rs.taksiglas.zajecar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Stavka(val id: Long, val opis: String, val cena: String, val datum: String)

private val OSTALO_ZLATNA = Color(0xFFFFC400)
private const val OSTALO_IME = "taksi_glas_odrzavanje"

private fun danas(): String = SimpleDateFormat("dd.MM.yyyy.", Locale.GERMANY).format(Date())

private fun din(iznos: Long): String = String.format(Locale.GERMANY, "%,d", iznos)

private fun zbir(lista: List<Stavka>): Long = lista.sumOf { it.cena.toLongOrNull() ?: 0L }

/** Posle upisane cene čeka prazan red bez broja; broj dobija tek kad počne pisanje. */
private fun saPraznom(lista: List<Stavka>): List<Stavka> =
    if (lista.isEmpty() || lista.last().cena.isNotEmpty())
        lista + Stavka(System.nanoTime(), "", "", "")
    else lista

private fun ucitajStavke(context: Context): List<Stavka> {
    val tekst = context.getSharedPreferences(OSTALO_IME, Context.MODE_PRIVATE)
        .getString("stavke", "[]") ?: "[]"
    val niz = JSONArray(tekst)
    return (0 until niz.length()).map {
        val o = niz.getJSONObject(it)
        Stavka(o.getLong("id"), o.getString("opis"), o.getString("cena"), o.getString("datum"))
    }
}

private fun sacuvajStavke(context: Context, lista: List<Stavka>) {
    val niz = JSONArray()
    lista.filter { it.opis.isNotEmpty() || it.cena.isNotEmpty() }.forEach {
        niz.put(
            JSONObject().put("id", it.id).put("opis", it.opis)
                .put("cena", it.cena).put("datum", it.datum)
        )
    }
    context.getSharedPreferences(OSTALO_IME, Context.MODE_PRIVATE).edit()
        .putString("stavke", niz.toString()).apply()
}

private var stampacOstalo: WebView? = null

private fun stampajStavke(context: Context, lista: List<Stavka>) {
    var c = context
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    val aktivnost = c as? Activity ?: return
    val redovi = lista.filter { it.opis.isNotEmpty() || it.cena.isNotEmpty() }
        .mapIndexed { i, s ->
            "<tr><td>${i + 1}.</td><td>${TextUtils.htmlEncode(s.opis)}</td><td>${s.datum}</td>" +
                "<td align=right>${din(s.cena.toLongOrNull() ?: 0L)}</td></tr>"
        }.joinToString("")
    val html = "<meta charset=\"utf-8\"><style>body{font-family:sans-serif}" +
        "h2{background:#FFC400;padding:10px}table{width:100%;border-collapse:collapse}" +
        "td{padding:6px;border-bottom:1px solid #ccc}</style><h2>Auto Održavanje</h2>" +
        "<table>$redovi<tr><td colspan=3><b>TOTAL na dan ${danas()}</b></td>" +
        "<td align=right><b>${din(zbir(lista))} RSD</b></td></tr></table>"
    val web = WebView(aktivnost)
    web.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val manager = aktivnost.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(
                "Odrzavanje", view.createPrintDocumentAdapter("Odrzavanje"),
                PrintAttributes.Builder().build()
            )
        }
    }
    web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    stampacOstalo = web
}

/** Odeljak OSTALO: numerisane stavke, cene poravnate u koloni, total i datum. */
@Composable
fun OstaloOdeljak() {
    val context = LocalContext.current
    var lista by remember { mutableStateOf(saPraznom(ucitajStavke(context))) }
    var zaBrisanje by remember { mutableStateOf<Stavka?>(null) }

    fun promeni(nova: Stavka) {
        val s = if (nova.datum.isEmpty()) nova.copy(datum = danas()) else nova
        lista = saPraznom(lista.map { if (it.id == s.id) s else it })
        sacuvajStavke(context, lista)
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = OSTALO_ZLATNA, thickness = 2.dp)
        Text("OSTALO", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OSTALO_ZLATNA)
        lista.forEachIndexed { i, s ->
            key(s.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (s.opis.isEmpty() && s.cena.isEmpty()) "" else "${i + 1}.",
                        color = OSTALO_ZLATNA, modifier = Modifier.width(24.dp))
                    OutlinedTextField(
                        value = s.opis,
                        onValueChange = { promeni(s.copy(opis = it)) },
                        placeholder = { Text("Šta?") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedTextField(
                        value = s.cena,
                        onValueChange = { t -> promeni(s.copy(cena = t.filter { it.isDigit() }.take(9))) },
                        placeholder = { Text("Cena") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number, imeAction = ImeAction.Next
                        ),
                        textStyle = TextStyle(textAlign = TextAlign.End, color = OSTALO_ZLATNA),
                        singleLine = true,
                        modifier = Modifier.width(96.dp)
                    )
                }
                if (s.datum.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.datum, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 24.dp))
                        TextButton(onClick = { zaBrisanje = s }) { Text("✕ obriši", fontSize = 12.sp) }
                    }
                }
            }
        }
        HorizontalDivider(color = OSTALO_ZLATNA)
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("TOTAL", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${din(zbir(lista))} RSD", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text("Na dan ${danas()}", fontSize = 12.sp)
        TextButton(onClick = { stampajStavke(context, lista) }) { Text("ŠTAMPAJ", color = OSTALO_ZLATNA) }
    }

    zaBrisanje?.let { s ->
        AlertDialog(
            onDismissRequest = { zaBrisanje = null },
            title = { Text("Obrisati stavku?") },
            text = { Text("${s.opis} ${s.cena}") },
            confirmButton = {
                TextButton(onClick = {
                    lista = saPraznom(lista.filter { it.id != s.id })
                    sacuvajStavke(context, lista)
                    zaBrisanje = null
                }) { Text("DA") }
            },
            dismissButton = { TextButton(onClick = { zaBrisanje = null }) { Text("NE") } }
        )
    }
}
