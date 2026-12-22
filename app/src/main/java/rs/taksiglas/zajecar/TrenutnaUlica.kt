package rs.taksiglas.zajecar

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Naziv ulice u kojoj se vozač trenutno nalazi. Uzima se iz GPS-a svakih pet sekundi,
 * samo dok je glavni ekran na vidiku. Kućni broj se ne prikazuje.
 * Ulica se izgovara naglas čim se prvi put sazna i svaki put kad se promeni.
 */
object TrenutnaUlica {
    private const val RAZMAK_MS = 5_000L

    // Ulica se briše sa ekrana tek posle minut bez očitavanja (12 puta po pet sekundi).
    private const val NEUSPEHA_DO_BRISANJA = 12

    var naziv by mutableStateOf("")
        private set

    /** Govor kojim se ulica izgovara. Postavlja ga AndroidGovor kad se napravi. */
    @Volatile
    var govor: Govor? = null

    private var poslednjaIzgovorena = ""

    private val glavna = Handler(Looper.getMainLooper())
    private var izvor: LokacijaIzvor? = null
    private var radi = false
    private var upit = false
    private var neuspeha = 0

    private val petlja = object : Runnable {
        override fun run() {
            if (!radi) return
            osvezi()
            glavna.postDelayed(this, RAZMAK_MS)
        }
    }

    fun pocni(context: Context) {
        if (radi) return
        izvor = AndroidLokacija(context.applicationContext)
        radi = true
        glavna.post(petlja)
    }

    fun stani() {
        radi = false
        glavna.removeCallbacks(petlja)
    }

    private fun osvezi() {
        if (upit) return
        val i = izvor ?: return
        upit = true
        try {
            i.zatrazi { mesto ->
                upit = false
                val ulica = mesto?.adresa?.let { bezKucnogBroja(it) }
                if (!ulica.isNullOrEmpty()) {
                    naziv = ulica
                    neuspeha = 0
                    izgovoriAkoSeMenja(ulica)
                } else {
                    neuspeha++
                    if (neuspeha >= NEUSPEHA_DO_BRISANJA) naziv = ""
                }
            }
        } catch (e: Exception) {
            upit = false
        }
    }

    /**
     * Izgovara ulicu ako nije ista kao poslednja izgovorena. Dok vozač govori adresu posle
     * pritiska na dugme, izgovaranje se odlaže i pokušava ponovo pri sledećem očitavanju.
     */
    private fun izgovoriAkoSeMenja(ulica: String) {
        if (ulica == poslednjaIzgovorena) return
        if (SpeechController.slusaPoDugmetu) return
        val g = govor ?: return
        poslednjaIzgovorena = ulica
        g.reci(ulica)
    }

    private fun bezKucnogBroja(adresa: String): String =
        adresa.trim().replace(Regex("\\s+\\d+\\S*$"), "")
}

/** Zlatno uokvireni boks (oko 6 cm sa 6 mm) sa nazivom ulice u kojoj se nalaziš, belim slovima. */
@Composable
fun UlicaBoks() {
    val context = LocalContext.current
    val vlasnik = context as? LifecycleOwner
    DisposableEffect(vlasnik) {
        val posmatrac = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                TrenutnaUlica.pocni(context)
            }

            override fun onStop(owner: LifecycleOwner) {
                TrenutnaUlica.stani()
            }
        }
        if (vlasnik == null) {
            TrenutnaUlica.pocni(context)
        } else {
            vlasnik.lifecycle.addObserver(posmatrac)
        }
        onDispose {
            vlasnik?.lifecycle?.removeObserver(posmatrac)
            TrenutnaUlica.stani()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 378.dp)
                .fillMaxWidth()
                .height(38.dp)
                .border(2.dp, Color(0xFFFFC400), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = TrenutnaUlica.naziv,
                fontSize = 16.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
