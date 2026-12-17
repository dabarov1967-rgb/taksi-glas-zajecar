package rs.taksiglas.zajecar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Stanje merenja puta za jednu vožnju i obračun cene. */
object Merac {
    const val START_DINARA = 120
    const val KILOMETAR_DINARA = 80

    var aktivan by mutableStateOf(false)
    var metri by mutableStateOf(0.0)
    var smena: String = ""
    var broj: Int = 0

    /** Start plus kilometri, zaokruženo na 10 dinara. */
    fun cena(): Int {
        val tacno = START_DINARA + KILOMETAR_DINARA * metri / 1000.0
        return (tacno / 10.0).roundToInt() * 10
    }

    fun kilometri(): String = String.format(java.util.Locale.GERMANY, "%.2f", metri / 1000.0)

    fun pokreni(context: Context, oznakaSmene: String, brojVoznje: Int) {
        smena = oznakaSmene
        broj = brojVoznje
        metri = 0.0
        aktivan = true
        context.startForegroundService(Intent(context, MeracServis::class.java))
    }

    fun zaustavi(context: Context) {
        aktivan = false
        context.stopService(Intent(context, MeracServis::class.java))
    }
}

/** Meri pređeni put preko GPS-a i kad je ekran ugašen ili je otvorena druga aplikacija. */
class MeracServis : Service(), LocationListener {

    private var prethodna: Location? = null
    private var budnost: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val kanal = NotificationChannel(KANAL, "Merenje vožnje", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(kanal)
            val obavestenje = Notification.Builder(this, KANAL)
                .setContentTitle("Merenje vožnje je uključeno")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .build()
            startForeground(1, obavestenje, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)

            val upravnik = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            upravnik.removeUpdates(this)
            prethodna = null
            upravnik.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper()
            )
            if (budnost == null) {
                budnost = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "taksiglas:merac")
                    .apply { acquire(4 * 60 * 60 * 1000L) }
            }
        } catch (e: SecurityException) {
            Merac.aktivan = false
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        // Neprecizna očitavanja se preskaču.
        if (!location.hasAccuracy() || location.accuracy > 30f) return
        val pre = prethodna
        if (pre == null) {
            prethodna = location
            return
        }
        val put = pre.distanceTo(location)
        // Sitno pomeranje dok auto stoji se ne sabira.
        if (put < 15f) return
        val sekunde = (location.elapsedRealtimeNanos - pre.elapsedRealtimeNanos) / 1_000_000_000.0
        prethodna = location
        // Nemoguć skok (brže od 216 km/h) se ne sabira.
        if (sekunde <= 0 || put / sekunde > 60) return
        Merac.metri += put
    }

    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        budnost?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val KANAL = "merac"
    }
}

/** Dugmad KRENI i STIGAO na glavnom ekranu. */
@Composable
fun MeracKartica(naKreni: () -> Unit, naStigao: () -> Unit, naPrekini: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (Merac.aktivan) {
            Text(
                text = "${Merac.kilometri()} km  -  ${Merac.cena()} din",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFD4AF37)
            )
            Button(onClick = naStigao, modifier = Modifier.fillMaxWidth()) {
                Text("STIGAO", fontSize = 18.sp)
            }
            TextButton(onClick = naPrekini) { Text("Prekini merenje") }
        } else {
            Button(onClick = naKreni, modifier = Modifier.fillMaxWidth()) {
                Text("KRENI (meri kilometre)", fontSize = 18.sp)
            }
        }
    }
}
