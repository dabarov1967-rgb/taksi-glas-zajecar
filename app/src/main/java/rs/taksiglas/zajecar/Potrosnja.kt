package rs.taksiglas.zajecar

/**
 * Prosečna potrošnja goriva za jedan dan (smenu): litri plina i benzina zajedno,
 * podeljeni sa pređenim kilometrima (po kilometar-satu), na 100 km.
 */
object Potrosnja {

    /** Litara na 100 km, ili null dok nisu upisani i pređeni kilometri i litri. */
    fun naStotinu(plinLitara: Double, benzinLitara: Double, predjenoKm: Int?): Double? {
        val km = predjenoKm ?: return null
        val litara = plinLitara + benzinLitara
        if (km <= 0 || litara <= 0.0) return null
        return litara * 100.0 / km
    }

    /** Npr. "12,4 l na 100 km", ili prazan tekst kad se potrošnja ne može izračunati. */
    fun tekst(plinLitara: Double, benzinLitara: Double, predjenoKm: Int?): String {
        val v = naStotinu(plinLitara, benzinLitara, predjenoKm) ?: return ""
        return PopisPravilo.litri(v) + " l na 100 km"
    }
}
