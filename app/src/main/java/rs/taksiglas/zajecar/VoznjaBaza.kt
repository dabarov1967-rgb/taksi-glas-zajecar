package rs.taksiglas.zajecar

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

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
                UNIQUE (radni_dan, broj)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, staraVerzija: Int, novaVerzija: Int) {
        // Za sada postoji samo jedna verzija baze.
    }

    /** Upisuje vožnju. Vraća false ako upis nije uspeo. */
    fun dodaj(radniDan: String, voznja: Voznja): Boolean {
        val cena = voznja.cena
        val vrednosti = ContentValues().apply {
            put("radni_dan", radniDan)
            put("broj", voznja.broj)
            put("adresa", voznja.adresa)
            if (cena == null) putNull("cena") else put("cena", cena)
            put("vreme_unosa", voznja.vremeUnosa)
        }
        return writableDatabase.insert(TABELA, null, vrednosti) != -1L
    }

    /** Vraća sve vožnje jednog radnog dana, od najmanjeg broja. */
    fun ucitaj(radniDan: String): List<Voznja> {
        val rezultat = ArrayList<Voznja>()
        readableDatabase.query(
            TABELA,
            arrayOf("broj", "adresa", "cena", "vreme_unosa"),
            "radni_dan = ?",
            arrayOf(radniDan),
            null,
            null,
            "broj ASC"
        ).use { kursor ->
            while (kursor.moveToNext()) {
                val cena = if (kursor.isNull(2)) null else kursor.getInt(2)
                rezultat.add(
                    Voznja(
                        broj = kursor.getInt(0),
                        adresa = kursor.getString(1),
                        cena = cena,
                        vremeUnosa = kursor.getLong(3)
                    )
                )
            }
        }
        return rezultat
    }

    companion object {
        private const val IME_BAZE = "taksi_glas.db"
        private const val VERZIJA = 1
        private const val TABELA = "voznje"

        /** Datum u obliku 2026-12-07. Za sada je radni dan običan datum. */
        fun danas(): String = LocalDate.now().toString()
    }
}
