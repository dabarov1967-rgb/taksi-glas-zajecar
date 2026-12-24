package rs.taksiglas.zajecar

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Jedan sačuvan dan (smena) sa brojem vožnji i zbirom cena. */
data class SmenaPregled(val oznaka: String, val brojVoznji: Int, val ukupno: Int)

class VoznjaBaza(context: Context) :
    SQLiteOpenHelper(context.applicationContext, IME_BAZE, null, VERZIJA) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABELA (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                radni_dan TEXT NOT NULL,
                broj INTEGER NOT NULL,
                adresa TEXT NOT NULL,
                cena INTEGER,
                vreme_unosa INTEGER NOT NULL,
                vreme_zavrsetka INTEGER,
                start_adresa TEXT,
                zavrsna_adresa TEXT,
                start_lat REAL,
                start_lon REAL,
                kraj_lat REAL,
                kraj_lon REAL,
                cekanje_min INTEGER NOT NULL DEFAULT 0,
                cekanje_iznos INTEGER NOT NULL DEFAULT 0,
                UNIQUE (radni_dan, broj)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, staraVerzija: Int, novaVerzija: Int) {
        if (staraVerzija < 2) {
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN vreme_zavrsetka INTEGER")
        }
        if (staraVerzija < 3) {
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN start_adresa TEXT")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN zavrsna_adresa TEXT")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN start_lat REAL")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN start_lon REAL")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN kraj_lat REAL")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN kraj_lon REAL")
        }
        if (staraVerzija < 4) {
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN cekanje_min INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABELA ADD COLUMN cekanje_iznos INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Upisuje vožnju. Vraća false ako upis nije uspeo. */
    fun dodaj(radniDan: String, voznja: Voznja): Boolean {
        val cena = voznja.cena
        val kraj = voznja.vremeZavrsetka
        val vrednosti = ContentValues().apply {
            put("radni_dan", radniDan)
            put("broj", voznja.broj)
            put("adresa", voznja.adresa)
            if (cena == null) putNull("cena") else put("cena", cena)
            put("vreme_unosa", voznja.vremeUnosa)
            if (kraj == null) putNull("vreme_zavrsetka") else put("vreme_zavrsetka", kraj)
            staviGps(voznja)
        }
        return writableDatabase.insert(TABELA, null, vrednosti) != -1L
    }

    /**
     * Menja adresu, cenu, početak i vreme završetka postojeće vožnje.
     * Vraća false ako vožnja ne postoji.
     */
    fun azuriraj(radniDan: String, voznja: Voznja): Boolean {
        val cena = voznja.cena
        val kraj = voznja.vremeZavrsetka
        val vrednosti = ContentValues().apply {
            put("adresa", voznja.adresa)
            if (cena == null) putNull("cena") else put("cena", cena)
            put("vreme_unosa", voznja.vremeUnosa)
            if (kraj == null) putNull("vreme_zavrsetka") else put("vreme_zavrsetka", kraj)
            staviGps(voznja)
        }
        val promenjeno = writableDatabase.update(
            TABELA,
            vrednosti,
            "radni_dan = ? AND broj = ?",
            arrayOf(radniDan, voznja.broj.toString())
        )
        return promenjeno == 1
    }

    /** Upisuje tri adrese i koordinate; prazna vrednost se čuva kao NULL. */
    private fun ContentValues.staviGps(voznja: Voznja) {
        put("cekanje_min", voznja.cekanjeMin)
        put("cekanje_iznos", voznja.cekanjeIznos)
        staviTekst("start_adresa", voznja.startnaAdresa)
        staviTekst("zavrsna_adresa", voznja.zavrsnaAdresa)
        staviBroj("start_lat", voznja.startLat)
        staviBroj("start_lon", voznja.startLon)
        staviBroj("kraj_lat", voznja.krajLat)
        staviBroj("kraj_lon", voznja.krajLon)
    }

    private fun ContentValues.staviTekst(kolona: String, vrednost: String?) {
        if (vrednost == null) putNull(kolona) else put(kolona, vrednost)
    }

    private fun ContentValues.staviBroj(kolona: String, vrednost: Double?) {
        if (vrednost == null) putNull(kolona) else put(kolona, vrednost)
    }

    /** Briše vožnju. Vraća false ako vožnja ne postoji. */
    fun obrisi(radniDan: String, broj: Int): Boolean {
        val obrisano = writableDatabase.delete(
            TABELA,
            "radni_dan = ? AND broj = ?",
            arrayOf(radniDan, broj.toString())
        )
        return obrisano == 1
    }

    /**
     * Briše vožnju i spušta brojeve kasnijih za jedan, sve u jednoj transakciji:
     * ako bilo šta ne uspe, ništa se ne menja.
     */
    fun obrisiIPoravnaj(radniDan: String, broj: Int): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (!obrisi(radniDan, broj)) return false
            val kasnije = ArrayList<Int>()
            db.query(
                TABELA,
                arrayOf("broj"),
                "radni_dan = ? AND broj > ?",
                arrayOf(radniDan, broj.toString()),
                null,
                null,
                "broj ASC"
            ).use { kursor ->
                while (kursor.moveToNext()) kasnije.add(kursor.getInt(0))
            }
            for (b in kasnije) {
                val vrednosti = ContentValues().apply { put("broj", b - 1) }
                val n = db.update(
                    TABELA,
                    vrednosti,
                    "radni_dan = ? AND broj = ?",
                    arrayOf(radniDan, b.toString())
                )
                if (n != 1) return false
            }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    /** Vraća sve vožnje jedne smene, od najmanjeg broja. */
    fun ucitaj(radniDan: String): List<Voznja> {
        val rezultat = ArrayList<Voznja>()
        readableDatabase.query(
            TABELA,
            arrayOf(
                "broj", "adresa", "cena", "vreme_unosa", "vreme_zavrsetka",
                "start_adresa", "zavrsna_adresa", "start_lat", "start_lon", "kraj_lat", "kraj_lon",
                "cekanje_min", "cekanje_iznos"
            ),
            "radni_dan = ?",
            arrayOf(radniDan),
            null,
            null,
            "broj ASC"
        ).use { kursor ->
            while (kursor.moveToNext()) {
                val cena = if (kursor.isNull(2)) null else kursor.getInt(2)
                val kraj = if (kursor.isNull(4)) null else kursor.getLong(4)
                rezultat.add(
                    Voznja(
                        broj = kursor.getInt(0),
                        adresa = kursor.getString(1),
                        cena = cena,
                        vremeUnosa = kursor.getLong(3),
                        vremeZavrsetka = kraj,
                        startnaAdresa = if (kursor.isNull(5)) null else kursor.getString(5),
                        zavrsnaAdresa = if (kursor.isNull(6)) null else kursor.getString(6),
                        startLat = if (kursor.isNull(7)) null else kursor.getDouble(7),
                        startLon = if (kursor.isNull(8)) null else kursor.getDouble(8),
                        krajLat = if (kursor.isNull(9)) null else kursor.getDouble(9),
                        krajLon = if (kursor.isNull(10)) null else kursor.getDouble(10),
                        cekanjeMin = kursor.getInt(11),
                        cekanjeIznos = kursor.getInt(12)
                    )
                )
            }
        }
        return rezultat
    }

    /** Menja oznaku dana svim njegovim vožnjama. Vraća false ako nova oznaka već postoji. */
    fun preimenujSmenu(stara: String, nova: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val postoji = db.rawQuery(
                "SELECT COUNT(*) FROM $TABELA WHERE radni_dan = ?", arrayOf(nova)
            ).use { it.moveToFirst() && it.getInt(0) > 0 }
            if (postoji) return false
            db.execSQL("UPDATE $TABELA SET radni_dan = ? WHERE radni_dan = ?", arrayOf(nova, stara))
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    /** Vraća sve sačuvane dane, od najnovijeg ka najstarijem. Neplaćene vožnje nisu u zbiru. */
    fun smene(): List<SmenaPregled> {
        val broj = LinkedHashMap<String, Int>()
        val zbir = HashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT radni_dan, cena, vreme_unosa FROM $TABELA ORDER BY radni_dan DESC",
            null
        ).use { kursor ->
            while (kursor.moveToNext()) {
                val dan = kursor.getString(0)
                val cena = if (kursor.isNull(1)) 0 else kursor.getInt(1)
                val dug = Dug.jeDugMs(kursor.getLong(2))
                broj[dan] = (broj[dan] ?: 0) + 1
                zbir[dan] = (zbir[dan] ?: 0) + (if (dug) 0 else cena)
            }
        }
        return broj.map { SmenaPregled(it.key, it.value, zbir[it.key] ?: 0) }
    }

    companion object {
        private const val IME_BAZE = "taksi_glas.db"
        private const val VERZIJA = 4
        private const val TABELA = "voznje"
    }
}
