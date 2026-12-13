package rs.taksiglas.zajecar

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat

/**
 * Pri pokretanju postavlja izvor GPS lokacije. Dozvolu za lokaciju traži tek pošto je
 * data dozvola za mikrofon, jednom po pokretanju aplikacije, da se dva prozora ne sudare.
 */
class TaksiApp : Application() {

    private var lokacijaVecTrazena = false

    override fun onCreate() {
        super.onCreate()
        LokacijaPodrska.izvor = AndroidLokacija(this)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity is MainActivity) traziLokacijuAkoTreba(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun traziLokacijuAkoTreba(activity: Activity) {
        if (lokacijaVecTrazena) return
        val imaMikrofon = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!imaMikrofon) return
        val imaLokaciju =
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        if (imaLokaciju) return
        lokacijaVecTrazena = true
        activity.startActivity(Intent(activity, LokacijaDozvolaActivity::class.java))
    }
}
