package rs.taksiglas.zajecar

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Zakazuje obaveštenja 10, 5 i 1 dan pre svakog roka sa datumom, u 9 ujutru. */
object PodsetniciAlarm {
    private val DANI_PRE = listOf(10L, 5L, 1L)
    private const val SAT = 9
    const val KLJUC = "kljuc"

    fun zakazi(context: Context) {
        val app = context.applicationContext
        val alarmi = app.getSystemService(AlarmManager::class.java)
        val sada = System.currentTimeMillis()
        PodsetniciAuta.ROKOVI.forEachIndexed { redni, rok ->
            if (rok.poKm) return@forEachIndexed
            val datum = PodsetniciAuta.datumRoka(app, rok.kljuc)
            DANI_PRE.forEachIndexed { i, dana ->
                val namera = Intent(app, PodsetnikPrijemnik::class.java).putExtra(KLJUC, rok.kljuc)
                val cekajuca = PendingIntent.getBroadcast(
                    app,
                    redni * 10 + i,
                    namera,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                // Stari termin se uvek otkazuje, jer je datum možda promenjen ili obrisan.
                alarmi.cancel(cekajuca)
                if (datum != null) {
                    val kada = datum.minusDays(dana).atTime(SAT, 0)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (kada > sada) {
                        alarmi.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, kada, cekajuca)
                    }
                }
            }
        }
    }
}

/** Prikazuje obaveštenje o roku; posle restarta telefona ili nove verzije zakazuje ponovo. */
class PodsetnikPrijemnik : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            PodsetniciAlarm.zakazi(context)
            return
        }
        val kljuc = intent.getStringExtra(PodsetniciAlarm.KLJUC) ?: return
        val redni = PodsetniciAuta.ROKOVI.indexOfFirst { it.kljuc == kljuc }
        if (redni < 0) return
        val datum = PodsetniciAuta.datumRoka(context, kljuc) ?: return
        val dana = ChronoUnit.DAYS.between(LocalDate.now(), datum)
        if (dana < 0) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val upravljac = context.getSystemService(NotificationManager::class.java)
        upravljac.createNotificationChannel(
            NotificationChannel(KANAL, "Podsetnici za auto", NotificationManager.IMPORTANCE_HIGH)
        )
        val otvori = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val kada = when (dana) {
            0L -> "danas"
            1L -> "sutra"
            else -> "za $dana dana"
        }
        val obavestenje = Notification.Builder(context, KANAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${PodsetniciAuta.ROKOVI[redni].naziv}: $kada")
            .setContentText("Rok je ${IzvozPdf.datumTekst(datum)}")
            .setContentIntent(otvori)
            .setAutoCancel(true)
            .build()
        upravljac.notify(ID_OBAVESTENJA + redni, obavestenje)
    }

    private companion object {
        const val KANAL = "podsetnici_auta"
        const val ID_OBAVESTENJA = 7000
    }
}
