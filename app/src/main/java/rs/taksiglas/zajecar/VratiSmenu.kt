package rs.taksiglas.zajecar

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Vraća slučajno završenu smenu i na nju nadovezuje vožnje upisane posle toga. */
object VratiSmenu {

    /**
     * Poslednji raniji dan u bazi (zatvoren ili otvoren u drugoj smeni, ali ne trenutni),
     * ili null ako ga nema.
     */
    fun prethodna(skladiste: SkladisteSqlite): String? {
        val trenutna = skladiste.ucitajSmenu()?.oznaka
        return skladiste.smene()
            .map { it.oznaka }
            .filter { it != trenutna && (trenutna == null || it < trenutna) }
            .maxOrNull()
    }

    fun opis(skladiste: SkladisteSqlite): String {
        val stara = prethodna(skladiste) ?: return "Nema prethodne smene."
        val nove = skladiste.ucitajSmenu()?.let { skladiste.ucitaj(it.oznaka).size } ?: 0
        val dodatak = if (nove > 0) " Vožnje iz nove smene ($nove) dodaju se na kraj." else ""
        return "Vraćam smenu $stara, vožnji ${skladiste.ucitaj(stara).size}.$dodatak"
    }

    /** Vraća poruku za izgovor. */
    fun vrati(skladiste: SkladisteSqlite): String {
        val stara = prethodna(skladiste) ?: return "Nema prethodne smene."
        val trenutna = skladiste.ucitajSmenu()?.oznaka
        val nove = if (trenutna == null) emptyList() else skladiste.ucitaj(trenutna)

        var broj = skladiste.ucitaj(stara).maxOfOrNull { it.broj } ?: 0
        val dodate = ArrayList<Int>()
        for (voznja in nove) {
            broj += 1
            if (!skladiste.dodaj(stara, voznja.copy(broj = broj))) {
                // Ništa se ne briše dok sve vožnje nisu prepisane.
                dodate.forEach { skladiste.obrisi(stara, it) }
                return "Smena nije vraćena. Ništa nije promenjeno."
            }
            dodate.add(broj)
        }
        if (trenutna != null) {
            nove.forEach { skladiste.obrisi(trenutna, it.broj) }
        }
        val otvoreniSlot = (1..2).firstOrNull { skladiste.slotSmene(it)?.oznaka == stara }
        if (otvoreniSlot != null) {
            // Taj dan je već otvoren u svom krugu: samo ga ponovo pokreni, bez dupliranja.
            val aktivni = skladiste.aktivniSlot()
            if (aktivni != null && aktivni != otvoreniSlot) skladiste.sacuvajSlot(aktivni, null)
            skladiste.postaviAktivniSlot(otvoreniSlot)
        } else {
            skladiste.sacuvajSmenu(SmenaStanje(stara, pocetak(stara)))
        }
        return "Smena je vraćena. Vožnji ${skladiste.ucitaj(stara).size}."
    }

    /** Početak smene iz oznake. Ako je starija od 12 sati, računa se od sada. */
    private fun pocetak(oznaka: String): Long {
        val sada = System.currentTimeMillis()
        val vreme = try {
            LocalDateTime.parse(oznaka, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            sada
        }
        return if (sada - vreme > SmenaPravilo.TRAJANJE_SMENE_MS) sada else vreme
    }
}

/** Prvo PIN, pa potvrda. */
@Composable
fun VratiSmenuDijalog(opis: String, naPotvrdi: () -> Unit, naZatvori: () -> Unit) {
    var otkljucano by remember { mutableStateOf(false) }
    if (!otkljucano) {
        PinDijalog(
            nazivDana = "Vraćanje prethodne smene",
            naPotvrdi = { otkljucano = true },
            naZatvori = naZatvori
        )
        return
    }

    val zlatna = Color(0xFFFFC400)
    AlertDialog(
        onDismissRequest = naZatvori,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = zlatna,
        textContentColor = zlatna,
        title = { Text("Vrati prethodnu smenu?") },
        text = { Text(opis, fontSize = 18.sp) },
        confirmButton = {
            TextButton(onClick = naPotvrdi) { Text("DA, VRATI", fontSize = 18.sp, color = zlatna) }
        },
        dismissButton = {
            TextButton(onClick = naZatvori) { Text("NE", fontSize = 18.sp, color = zlatna) }
        }
    )
}
