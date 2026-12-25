package rs.taksiglas.zajecar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

private val KOP_ZLATNA = Color(0xFFFFC400)
private val KOP_CRNA = Color(0xFF000000)
private val KOP_TAMNA = Color(0xFF4E4000)

/**
 * Rezervna kopija: sve vožnje, popisi smena, cene sela i oznake plaćanja u jednom fajlu.
 * Vraćanje samo dodaje ono što nedostaje, ništa ne briše i ne menja.
 */
object KopijaPodataka {

    private const val POSTAVKE_SMENA = "taksi_glas_smena"
    private const val PREFIKS_CENE = "stalna_cena_"
    private const val POSTAVKE_POPIS = "taksi_glas_popis"
    private const val POSTAVKE_DUG = "taksi_glas_dug"
    private const val OZNAKA_APLIKACIJE = "taksi-swit"
    private const val VERZIJA = 1

    /** Podfolder u Preuzimanjima u koji idu sve kopije. */
    const val FOLDER = "Kopije"

    fun napraviJson(context: Context): String {
        val koren = JSONObject()
        koren.put("aplikacija", OZNAKA_APLIKACIJE)
        koren.put("verzija", VERZIJA)
        koren.put("napravljeno", System.currentTimeMillis())

        val voznjeNiz = JSONArray()
        val baza = VoznjaBaza(context)
        try {
            for (dan in baza.smene()) {
                for (v in baza.ucitaj(dan.oznaka)) {
                    val o = JSONObject()
                    o.put("radni_dan", dan.oznaka)
                    o.put("broj", v.broj)
                    o.put("adresa", v.adresa)
                    val cena = v.cena
                    if (cena != null) o.put("cena", cena)
                    o.put("vreme_unosa", v.vremeUnosa)
                    val kraj = v.vremeZavrsetka
                    if (kraj != null) o.put("vreme_zavrsetka", kraj)
                    v.startnaAdresa?.let { o.put("start_adresa", it) }
                    v.zavrsnaAdresa?.let { o.put("zavrsna_adresa", it) }
                    v.startLat?.let { o.put("start_lat", it) }
                    v.startLon?.let { o.put("start_lon", it) }
                    v.krajLat?.let { o.put("kraj_lat", it) }
                    v.krajLon?.let { o.put("kraj_lon", it) }
                    if (v.cekanjeMin > 0) o.put("cekanje_min", v.cekanjeMin)
                    if (v.cekanjeIznos > 0) o.put("cekanje_iznos", v.cekanjeIznos)
                    voznjeNiz.put(o)
                }
            }
        } finally {
            baza.close()
        }
        koren.put("voznje", voznjeNiz)

        val cene = JSONObject()
        val postavkeSmena =
            context.applicationContext.getSharedPreferences(POSTAVKE_SMENA, Context.MODE_PRIVATE)
        for ((kljuc, vrednost) in postavkeSmena.all) {
            if (kljuc.startsWith(PREFIKS_CENE) && vrednost is Int) cene.put(kljuc, vrednost)
        }
        koren.put("cene", cene)

        val popis = JSONObject()
        val postavkePopis =
            context.applicationContext.getSharedPreferences(POSTAVKE_POPIS, Context.MODE_PRIVATE)
        for ((kljuc, vrednost) in postavkePopis.all) {
            if (vrednost is String) popis.put(kljuc, vrednost)
        }
        koren.put("popis", popis)

        // Oznake plaćeno / neplaćeno: vreme unosa vožnje -> stanje (1 neplaćeno, 2 plaćeno).
        val placanje = JSONObject()
        val postavkeDug =
            context.applicationContext.getSharedPreferences(POSTAVKE_DUG, Context.MODE_PRIVATE)
        for ((kljuc, vrednost) in postavkeDug.all) {
            if (vrednost is Int) {
                placanje.put(kljuc, vrednost)
            } else if (vrednost is Boolean && vrednost) {
                placanje.put(kljuc, 1)
            }
        }
        koren.put("placanje", placanje)

        // Napomene ko duguje i rokovi za auto.
        for (ime in listOf(NapomeneDuga.IME, PodsetniciAuta.IME)) {
            val zapisi = JSONObject()
            val sacuvano = context.applicationContext.getSharedPreferences(ime, Context.MODE_PRIVATE)
            for ((kljuc, vrednost) in sacuvano.all) {
                if (vrednost is String) zapisi.put(kljuc, vrednost)
            }
            koren.put(ime, zapisi)
        }

        // Izmereni kilometri: vreme unosa vožnje -> metri.
        val kilometri = JSONObject()
        val postavkeKm =
            context.applicationContext.getSharedPreferences("taksi_glas_km", Context.MODE_PRIVATE)
        for ((kljuc, vrednost) in postavkeKm.all) {
            if (vrednost is Float) kilometri.put(kljuc, vrednost.toDouble())
        }
        koren.put("kilometri", kilometri)

        return koren.toString(1)
    }

    /** Datum sa izveštaja (dd.MM.yyyy): početak poslednje smene, a ne dan slanja. */
    private fun datumSaIzvestaja(context: Context): String {
        val izlaz = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val oznaka: String? = try {
            val baza = VoznjaBaza(context)
            try {
                baza.smene().firstOrNull()?.oznaka
            } finally {
                baza.close()
            }
        } catch (e: Exception) {
            null
        }
        return try {
            if (oznaka != null) LocalDate.parse(oznaka.substring(0, 10)).format(izlaz) else null
        } catch (e: Exception) {
            null
        } ?: LocalDate.now().format(izlaz)
    }

    /** Tačno ako u Preuzimanja/Kopije već postoji fajl sa tim imenom. */
    private fun postojiFajl(context: Context, ime: String): Boolean {
        return try {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
                arrayOf(ime, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "/"),
                null
            )?.use { it.moveToFirst() } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Ime fajla kopije: reč "Sweet" i datum sa izveštaja, na primer "Sweet 23.12.2026.json".
     * Datum je početak poslednje smene (kao u Istoriji), a ne dan slanja. Vreme se dodaje na
     * kraj ("Sweet 23.12.2026 14-30.json") kad je [saVremenom] tačno (automatske kopije), ili
     * kad fajl sa imenom bez vremena već postoji, da se zna koja je poslednja.
     */
    fun imeKopije(context: Context, saVremenom: Boolean = false): String {
        val osnova = "Sweet " + datumSaIzvestaja(context)
        val vreme = LocalTime.now().format(DateTimeFormatter.ofPattern("HH-mm"))
        if (saVremenom) return "$osnova $vreme.json"
        val ime = "$osnova.json"
        return if (postojiFajl(context, ime)) "$osnova $vreme.json" else ime
    }

    /** Upisuje fajl u Preuzimanja/Kopije i vraća njegov Uri, ili null ako upis nije uspeo. */
    fun sacuvajUPreuzimanja(context: Context, tekst: String, ime: String): Uri? {
        val vrednosti = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, ime)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, vrednosti)
            ?: return null
        try {
            val izlaz = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Ne mogu da otvorim fajl za upis.")
            izlaz.use { it.write(tekst.toByteArray(Charsets.UTF_8)) }
            val gotovo = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, gotovo, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Otvara Androidov prozor za slanje fajla (mail, Drive, Viber...). */
    fun posalji(context: Context, uri: Uri, ime: String) {
        val saljem = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, ime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val izbor = Intent.createChooser(saljem, "Pošalji kopiju")
        izbor.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(izbor)
    }

    /** Vraća poruku o rezultatu. Dodaje samo ono što u telefonu još ne postoji. */
    fun vrati(context: Context, uri: Uri): String {
        try {
            val tekst = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: return "Ne mogu da otvorim fajl."

            val koren = try {
                JSONObject(tekst)
            } catch (e: Exception) {
                return "Ovo nije fajl sa kopijom."
            }
            if (koren.optString("aplikacija") != OZNAKA_APLIKACIJE) {
                return "Ovo nije kopija ove aplikacije."
            }

            var voznjiDodato = 0
            var voznjiPostojalo = 0
            val niz = koren.optJSONArray("voznje")
            if (niz != null) {
                val baza = VoznjaBaza(context)
                try {
                    for (i in 0 until niz.length()) {
                        val o = niz.getJSONObject(i)
                        val voznja = Voznja(
                            broj = o.getInt("broj"),
                            adresa = o.getString("adresa"),
                            cena = if (o.has("cena")) o.getInt("cena") else null,
                            vremeUnosa = o.getLong("vreme_unosa"),
                            vremeZavrsetka =
                                if (o.has("vreme_zavrsetka")) o.getLong("vreme_zavrsetka") else null,
                            startnaAdresa = if (o.has("start_adresa")) o.getString("start_adresa") else null,
                            zavrsnaAdresa =
                                if (o.has("zavrsna_adresa")) o.getString("zavrsna_adresa") else null,
                            startLat = if (o.has("start_lat")) o.getDouble("start_lat") else null,
                            startLon = if (o.has("start_lon")) o.getDouble("start_lon") else null,
                            krajLat = if (o.has("kraj_lat")) o.getDouble("kraj_lat") else null,
                            krajLon = if (o.has("kraj_lon")) o.getDouble("kraj_lon") else null,
                            cekanjeMin = o.optInt("cekanje_min", 0),
                            cekanjeIznos = o.optInt("cekanje_iznos", 0)
                        )
                        if (baza.dodaj(o.getString("radni_dan"), voznja)) {
                            voznjiDodato++
                        } else {
                            voznjiPostojalo++
                        }
                    }
                } finally {
                    baza.close()
                }
            }

            var ceneDodato = 0
            val cene = koren.optJSONObject("cene")
            if (cene != null) {
                val postavke = context.applicationContext
                    .getSharedPreferences(POSTAVKE_SMENA, Context.MODE_PRIVATE)
                val izmena = postavke.edit()
                val kljucevi = cene.keys()
                while (kljucevi.hasNext()) {
                    val kljuc = kljucevi.next()
                    if (kljuc.startsWith(PREFIKS_CENE) && !postavke.contains(kljuc)) {
                        izmena.putInt(kljuc, cene.getInt(kljuc))
                        ceneDodato++
                    }
                }
                izmena.commit()
            }

            var popisaDodato = 0
            val popis = koren.optJSONObject("popis")
            if (popis != null) {
                val postavke = context.applicationContext
                    .getSharedPreferences(POSTAVKE_POPIS, Context.MODE_PRIVATE)
                val izmena = postavke.edit()
                val kljucevi = popis.keys()
                while (kljucevi.hasNext()) {
                    val kljuc = kljucevi.next()
                    if (!postavke.contains(kljuc)) {
                        izmena.putString(kljuc, popis.getString(kljuc))
                        popisaDodato++
                    }
                }
                izmena.commit()
            }

            for (ime in listOf(NapomeneDuga.IME, PodsetniciAuta.IME)) {
                val zapisi = koren.optJSONObject(ime) ?: continue
                val sacuvano = context.applicationContext
                    .getSharedPreferences(ime, Context.MODE_PRIVATE)
                val izmena = sacuvano.edit()
                val kljucevi = zapisi.keys()
                while (kljucevi.hasNext()) {
                    val kljuc = kljucevi.next()
                    if (!sacuvano.contains(kljuc)) izmena.putString(kljuc, zapisi.getString(kljuc))
                }
                izmena.commit()
            }

            val kilometri = koren.optJSONObject("kilometri")
            if (kilometri != null) {
                val postavke = context.applicationContext
                    .getSharedPreferences("taksi_glas_km", Context.MODE_PRIVATE)
                val izmena = postavke.edit()
                val kljucevi = kilometri.keys()
                while (kljucevi.hasNext()) {
                    val kljuc = kljucevi.next()
                    if (!postavke.contains(kljuc)) {
                        izmena.putFloat(kljuc, kilometri.getDouble(kljuc).toFloat())
                    }
                }
                izmena.commit()
            }

            var placanjeDodato = 0
            val placanje = koren.optJSONObject("placanje")
            if (placanje != null) {
                val postavke = context.applicationContext
                    .getSharedPreferences(POSTAVKE_DUG, Context.MODE_PRIVATE)
                val izmena = postavke.edit()
                val kljucevi = placanje.keys()
                while (kljucevi.hasNext()) {
                    val kljuc = kljucevi.next()
                    if (!postavke.contains(kljuc)) {
                        izmena.putInt(kljuc, placanje.getInt(kljuc))
                        placanjeDodato++
                    }
                }
                izmena.commit()
                Dug.ucitaj(context)
            }

            return "Vraćeno vožnji: $voznjiDodato (već postojalo: $voznjiPostojalo)\n" +
                "Cena sela: $ceneDodato\n" +
                "Podataka iz popisa: $popisaDodato\n" +
                "Oznaka plaćanja: $placanjeDodato\n\n" +
                "Pritisni NAZAD i ponovo otvori Istoriju da vidiš promene."
        } catch (e: Exception) {
            return "Greška pri vraćanju: ${e.message}"
        }
    }
}

@Composable
fun KopijaEkran(naNazad: () -> Unit) {
    val context = LocalContext.current
    var poruka by remember { mutableStateOf("") }
    var mejl by remember { mutableStateOf(MejlKopija.adresa(context)) }
    var lozinkaUnos by remember { mutableStateOf("") }
    var imaLozinku by remember { mutableStateOf(MejlKopija.imaLozinku(context)) }

    val izborFajla = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) poruka = KopijaPodataka.vrati(context, uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KOP_CRNA)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = naNazad,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KOP_ZLATNA,
                    contentColor = KOP_CRNA
                )
            ) {
                Text(text = "NAZAD", fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Rezervna kopija", fontSize = 24.sp, color = KOP_ZLATNA)
        }
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Kopija sadrži sve vožnje, popise smena i cene sela. " +
                "Čuva se u fajlu u Preuzimanjima, u folderu Kopije, a odmah može da se pošalje na mail, Drive ili Viber.",
            fontSize = 16.sp,
            color = KOP_ZLATNA
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Posle svake promene vožnji aplikacija sama pravi kopiju u Preuzimanjima, u folderu Kopije. " +
                "Ime je Sweet, datum smene i vreme kopije, na primer Sweet 23.12.2026 14-30. " +
                "Za svaki datum ostaju dve najnovije, a poslednja je ona sa kasnijim vremenom. " +
                "Vraćaju se dugmetom VRATI IZ KOPIJE.\n" +
                AutoKopija.opisStanja(context),
            fontSize = 14.sp,
            color = KOP_ZLATNA
        )
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                poruka = try {
                    val tekst = KopijaPodataka.napraviJson(context)
                    val ime = KopijaPodataka.imeKopije(context)
                    val uri = KopijaPodataka.sacuvajUPreuzimanja(context, tekst, ime)
                    if (uri == null) {
                        "Ne mogu da sačuvam fajl."
                    } else {
                        KopijaPodataka.posalji(context, uri, ime)
                        "Sačuvano u Preuzimanja/Kopije:\n$ime"
                    }
                } catch (e: Exception) {
                    "Greška: ${e.message}"
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KOP_ZLATNA,
                contentColor = KOP_CRNA
            )
        ) {
            Text(text = "SAČUVAJ I POŠALJI KOPIJU", fontSize = 18.sp)
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Kopija na imejl kad se dan završi", fontSize = 18.sp, color = KOP_ZLATNA)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Kad završiš dan, aplikacija sama pošalje kopiju na tvoj imejl. Upiši imejl adresu i " +
                "lozinku za aplikaciju (za Gmail su to 16 znakova iz Google naloga, Bezbednost, " +
                "Lozinke za aplikacije; ne glavna lozinka). Podaci ostaju samo u ovom telefonu, " +
                "lozinka je šifrovana i ne ulazi u kopiju. Kopija stiže na istu adresu.",
            fontSize = 14.sp,
            color = KOP_ZLATNA
        )
        Spacer(modifier = Modifier.height(8.dp))
        KopPolje(mejl, { mejl = it }, "Imejl adresa", KeyboardType.Email, false)
        Spacer(modifier = Modifier.height(8.dp))
        KopPolje(
            lozinkaUnos,
            { lozinkaUnos = it },
            if (imaLozinku) "Nova lozinka (prazno = ostaje sačuvana)" else "Lozinka za aplikaciju",
            KeyboardType.Password,
            true
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Stanje: adresa " + (if (MejlKopija.adresa(context).isBlank()) "nije upisana" else MejlKopija.adresa(context)) +
                ", lozinka " + (if (imaLozinku) "je sačuvana" else "nije sačuvana") + ".",
            fontSize = 14.sp,
            color = KOP_ZLATNA
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                val adresa = mejl.trim()
                poruka = if (!adresa.contains("@") || !adresa.substringAfter("@").contains(".")) {
                    "Imejl adresa nije ispravna."
                } else if (!imaLozinku && lozinkaUnos.isBlank()) {
                    "Upiši lozinku za aplikaciju."
                } else {
                    try {
                        MejlKopija.sacuvaj(context, adresa, lozinkaUnos)
                        lozinkaUnos = ""
                        imaLozinku = MejlKopija.imaLozinku(context)
                        "Sačuvano. Kopija će se slati na $adresa kad završiš dan."
                    } catch (e: Exception) {
                        "Greška pri čuvanju: ${e.message}"
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KOP_ZLATNA,
                contentColor = KOP_CRNA
            )
        ) {
            Text(text = "SAČUVAJ PODATKE ZA IMEJL", fontSize = 16.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (!MejlKopija.spremno(context)) {
                    poruka = "Prvo sačuvaj imejl adresu i lozinku."
                } else {
                    poruka = "Šaljem probnu kopiju..."
                    MejlKopija.posaljiKopiju(context) { greska ->
                        poruka = greska
                            ?: "Probna kopija je poslata na ${MejlKopija.adresa(context)}. Proveri sanduče."
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KOP_TAMNA,
                contentColor = KOP_ZLATNA
            )
        ) {
            Text(text = "POŠALJI PROBNU KOPIJU", fontSize = 16.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                MejlKopija.obrisi(context)
                mejl = ""
                lozinkaUnos = ""
                imaLozinku = false
                poruka = "Imejl adresa i lozinka su obrisani iz telefona."
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KOP_TAMNA,
                contentColor = KOP_ZLATNA
            )
        ) {
            Text(text = "OBRIŠI PODATKE ZA IMEJL", fontSize = 14.sp)
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Vraćanje samo dodaje ono što u telefonu nedostaje. Ništa se ne briše i ne menja.",
            fontSize = 14.sp,
            color = KOP_ZLATNA
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { izborFajla.launch(arrayOf("*/*")) },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KOP_TAMNA,
                contentColor = KOP_ZLATNA
            )
        ) {
            Text(text = "VRATI IZ KOPIJE", fontSize = 18.sp)
        }

        if (poruka.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))
            Text(text = poruka, fontSize = 18.sp, color = KOP_ZLATNA)
        }
    }
}

/** Polje za unos na ekranu rezervne kopije u zlatnoj boji. */
@Composable
private fun KopPolje(
    vrednost: String,
    naPromenu: (String) -> Unit,
    oznaka: String,
    tastatura: KeyboardType,
    sakrij: Boolean
) {
    OutlinedTextField(
        value = vrednost,
        onValueChange = naPromenu,
        label = { Text(oznaka) },
        singleLine = true,
        visualTransformation = if (sakrij) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = tastatura),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = KOP_ZLATNA,
            unfocusedTextColor = KOP_ZLATNA,
            focusedBorderColor = KOP_ZLATNA,
            unfocusedBorderColor = KOP_ZLATNA,
            focusedLabelColor = KOP_ZLATNA,
            unfocusedLabelColor = KOP_ZLATNA,
            cursorColor = KOP_ZLATNA
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
