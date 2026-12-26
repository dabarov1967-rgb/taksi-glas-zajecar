package rs.taksiglas.zajecar

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Dalje vožnje: za njih se dnevnica računa 25%. Vožnja se prepoznaje po vremenu unosa.
 * Čuva se u istim postavkama kao popis, da uđe i u rezervnu kopiju.
 */
object Dalja {
    private const val POSTAVKE = "taksi_glas_popis"
    private const val PREFIKS = "dalja_"

    private var oznacene: Set<Long> by mutableStateOf(emptySet<Long>())

    fun ucitaj(context: Context) {
        val p = context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        oznacene = p.all.keys
            .filter { it.startsWith(PREFIKS) }
            .mapNotNull { it.removePrefix(PREFIKS).toLongOrNull() }
            .toSet()
    }

    fun je(vremeUnosa: Long): Boolean = vremeUnosa in oznacene

    fun postavi(context: Context, vremeUnosa: Long, dalja: Boolean) {
        val p = context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)
        if (dalja) {
            p.edit().putString(PREFIKS + vremeUnosa, "1").apply()
            oznacene = oznacene + vremeUnosa
        } else {
            p.edit().remove(PREFIKS + vremeUnosa).apply()
            oznacene = oznacene - vremeUnosa
        }
    }
}

private val ZLATNA_DALJA = Color(0xFFFFC400)

/** Dugme na kartici vožnje: uključuje i isključuje oznaku dalje vožnje. */
@Composable
fun DaljaDugme(v: Voznja) {
    val kontekst = LocalContext.current
    val ukljuceno = Dalja.je(v.vremeUnosa)
    Button(
        onClick = { Dalja.postavi(kontekst, v.vremeUnosa, !ukljuceno) },
        modifier = Modifier.fillMaxWidth().height(40.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ZLATNA_DALJA),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (ukljuceno) ZLATNA_DALJA else Color(0xFF151518),
            contentColor = if (ukljuceno) Color.Black else ZLATNA_DALJA
        )
    ) {
        Text(
            text = if (ukljuceno) "✓ DALJA VOŽNJA 25%" else "DALJA VOŽNJA?",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
