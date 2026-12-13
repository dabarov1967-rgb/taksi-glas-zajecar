package rs.taksiglas.zajecar

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** Providan prozor koji samo traži dozvolu za lokaciju i odmah se zatvara. */
class LokacijaDozvolaActivity : ComponentActivity() {

    private val trazenje = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trazenje.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }
}
