package rs.taksiglas.zajecar

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Ono što je ukucano u prozoru za ispravku vožnje. */
data class UnosIzmene(
    val adresa: String,
    val pocetak: String,
    val kraj: String,
    val cena: String,
    /** Startna (GPS) adresa. null = ne dirati; prazan tekst = obrisati adresu. */
    val startna: String? = null,
    /** Završna (GPS) adresa. null = ne dirati; prazan tekst = obrisati adresu. */
    val zavrsna: String? = null
)

sealed class IzmenaRezultat {
    data class Uspesno(val voznja: Voznja) : IzmenaRezultat()
    data class Greska(val poruka: String) : IzmenaRezultat()
}

object IzmenaVoznje {

    private val FORMAT_VREMENA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val OZNAKA_ULAZ: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val OZNAKA_IZLAZ: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm")
    private val VISE_RAZMAKA = Regex("\\s+")

    fun formatVreme(ms: Long, zona: ZoneId): String {
        return Instant.ofEpochMilli(ms).atZone(zona).format(FORMAT_VREMENA)
    }

    /** Oznaka dana 2026-12-07 22:00 se prikazuje kao 07.12.2026. 22:00 */
    fun lepaOznaka(oznaka: String): String {
        return try {
            LocalDateTime.parse(oznaka, OZNAKA_ULAZ).format(OZNAKA_IZLAZ)
        } catch (e: Exception) {
            oznaka
        }
    }

    /** Prihvata 14:30, 14.30, 14,30, 1430, 930, 14 ili 9. Vraća null ako nije jasno vreme. */
    fun parsirajVreme(tekst: String): SatMinut? {
        val ciste = tekst.trim().replace(" ", "")
        if (ciste.isEmpty()) return null

        var sat = 0
        var minut = 0
        val delovi = ciste.split(":", ".", ",")
        if (delovi.size == 2) {
            if (!delovi.all { d -> d.isNotEmpty() && d.all { c -> c.isDigit() } }) return null
            sat = delovi[0].toIntOrNull() ?: return null
            minut = delovi[1].toIntOrNull() ?: return null
        } else if (delovi.size == 1 && ciste.all { c -> c.isDigit() }) {
            when (ciste.length) {
                1, 2 -> sat = ciste.toIntOrNull() ?: return null
                3 -> {
                    sat = ciste.substring(0, 1).toIntOrNull() ?: return null
                    minut = ciste.substring(1).toIntOrNull() ?: return null
                }
                4 -> {
                    sat = ciste.substring(0, 2).toIntOrNull() ?: return null
                    minut = ciste.substring(2).toIntOrNull() ?: return null
                }
                else -> return null
            }
        } else {
            return null
        }

        if (sat !in 0..23 || minut !in 0..59) return null
        return SatMinut(sat, minut)
    }

    /** Pojavljivanje zadatog sata i minuta koje je najbliže starom vremenu (dan pre, isti dan ili dan posle). */
    fun najblizeVreme(trenutnoMs: Long, sat: Int, minut: Int, zona: ZoneId): Long {
        val trenutno = Instant.ofEpochMilli(trenutnoMs).atZone(zona)
        var najbolje = trenutnoMs
        var razlika = Long.MAX_VALUE
        for (pomeraj in -1L..1L) {
            val kandidat = trenutno.toLocalDate()
                .plusDays(pomeraj)
                .atTime(sat, minut)
                .atZone(zona)
                .toInstant()
                .toEpochMilli()
            val r = abs(kandidat - trenutnoMs)
            if (r < razlika) {
                razlika = r
                najbolje = kandidat
            }
        }
        return najbolje
    }

    /** Proverava ukucano i vraća izmenjenu vožnju ili poruku šta nije u redu. */
    fun primeni(stara: Voznja, unos: UnosIzmene, zona: ZoneId): IzmenaRezultat {
        val adresa = unos.adresa.trim().replace(VISE_RAZMAKA, " ")
        if (adresa.isEmpty()) return IzmenaRezultat.Greska("Adresa ne sme biti prazna.")

        // Početak
        val tekstPocetka = unos.pocetak.trim()
        if (tekstPocetka.isEmpty()) return IzmenaRezultat.Greska("Početak ne sme biti prazan.")
        val vremePocetka = parsirajVreme(tekstPocetka)
            ?: return IzmenaRezultat.Greska("Početak nije u redu. Upiši npr. 22:15.")
        val staroPocetak = Instant.ofEpochMilli(stara.vremeUnosa).atZone(zona)
        val pocetak =
            if (vremePocetka.sat == staroPocetak.hour && vremePocetka.minut == staroPocetak.minute) {
                stara.vremeUnosa
            } else {
                najblizeVreme(stara.vremeUnosa, vremePocetka.sat, vremePocetka.minut, zona)
            }

        // Kraj
        var kraj: Long? = null
        val tekstKraja = unos.kraj.trim()
        if (tekstKraja.isNotEmpty()) {
            val vremeKraja = parsirajVreme(tekstKraja)
                ?: return IzmenaRezultat.Greska("Kraj nije u redu. Upiši npr. 22:40 ili ostavi prazno.")
            val staroKraj = stara.vremeZavrsetka
            if (staroKraj != null && pocetak == stara.vremeUnosa) {
                val s = Instant.ofEpochMilli(staroKraj).atZone(zona)
                if (s.hour == vremeKraja.sat && s.minute == vremeKraja.minut) kraj = staroKraj
            }
            if (kraj == null) {
                kraj = VremeZavrsetka.izracunaj(pocetak, vremeKraja.sat, vremeKraja.minut, zona)
                    ?: return IzmenaRezultat.Greska("Kraj ne može biti više od 12 sati posle početka.")
            }
        }

        // Cena
        var cena: Int? = null
        val tekstCene = unos.cena.trim().replace(".", "").replace(" ", "")
        if (tekstCene.isNotEmpty()) {
            if (!tekstCene.all { c -> c.isDigit() }) {
                return IzmenaRezultat.Greska("Cena mora biti broj, npr. 450.")
            }
            val iznos = tekstCene.toIntOrNull()
                ?: return IzmenaRezultat.Greska("Cena mora biti broj, npr. 450.")
            if (iznos < CenaParser.MIN_CENA || iznos > CenaParser.MAX_CENA) {
                return IzmenaRezultat.Greska(
                    "Cena mora biti između ${CenaParser.MIN_CENA} i ${CenaParser.MAX_CENA} dinara."
                )
            }
            cena = iznos
        }

        // Startna i završna adresa: koordinate se uvek zadržavaju radi kasnije provere.
        return IzmenaRezultat.Uspesno(
            stara.copy(
                adresa = adresa,
                cena = cena,
                vremeUnosa = pocetak,
                vremeZavrsetka = kraj,
                startnaAdresa = ispravkaAdrese(unos.startna, stara.startnaAdresa),
                zavrsnaAdresa = ispravkaAdrese(unos.zavrsna, stara.zavrsnaAdresa)
            )
        )
    }

    /** null = ostaje staro; prazan tekst briše adresu; inače nova adresa bez viška razmaka. */
    private fun ispravkaAdrese(uneto: String?, staro: String?): String? {
        if (uneto == null) return staro
        val cisto = uneto.trim().replace(VISE_RAZMAKA, " ")
        return cisto.ifEmpty { null }
    }
}
