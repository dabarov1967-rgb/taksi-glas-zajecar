package rs.taksiglas.zajecar

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.time.LocalDate
import java.util.Properties
import javax.activation.DataHandler
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.mail.AuthenticationFailedException
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource

/**
 * Slanje kopije poslovanja imejlom (SMTP). Imejl adresa i lozinka za aplikaciju upisuju se u
 * aplikaciji i ostaju samo u ovom telefonu: lozinka je šifrovana ključem koji čuva Android
 * (Keystore), a nikad nije u kodu niti u rezervnoj kopiji. Kopija se šalje na istu adresu sa
 * koje se šalje. Za Gmail se koristi posebna "lozinka za aplikacije" (16 znakova), ne glavna lozinka.
 */
object MejlKopija {
    private const val POSTAVKE = "taksi_glas_mejl"
    private const val KLJUC_ADRESA = "adresa"
    private const val KLJUC_LOZINKA = "lozinka_sifrovana"
    private const val KLJUC_ALIAS = "taksi_glas_mejl_kljuc"
    private const val KEYSTORE = "AndroidKeyStore"

    private fun postavke(context: Context) =
        context.applicationContext.getSharedPreferences(POSTAVKE, Context.MODE_PRIVATE)

    /** Sačuvana imejl adresa, ili prazan tekst. */
    fun adresa(context: Context): String = postavke(context).getString(KLJUC_ADRESA, "") ?: ""

    /** Tačno ako je lozinka sačuvana i može da se otključa na ovom telefonu. */
    fun imaLozinku(context: Context): Boolean = lozinka(context) != null

    /** Tačno ako su adresa i lozinka upisane, pa slanje može da se pokuša. */
    fun spremno(context: Context): Boolean = adresa(context).isNotBlank() && imaLozinku(context)

    /** Čuva adresu i (šifrovanu) lozinku. Prazna lozinka ostavlja staru lozinku. */
    fun sacuvaj(context: Context, adresa: String, novaLozinka: String) {
        val izmena = postavke(context).edit().putString(KLJUC_ADRESA, adresa.trim())
        // Lozinka za aplikaciju se često prepisuje sa razmacima (4 grupe po 4 znaka).
        val cista = novaLozinka.filter { !it.isWhitespace() }
        if (cista.isNotEmpty()) izmena.putString(KLJUC_LOZINKA, sifruj(cista))
        izmena.apply()
    }

    /** Briše adresu i lozinku sa telefona. */
    fun obrisi(context: Context) {
        postavke(context).edit().clear().apply()
    }

    /**
     * Pravi kopiju i šalje je u pozadini. [naKraju] se poziva na glavnoj niti: null ako je
     * poruka poslata, inače tekst greške.
     */
    fun posaljiKopiju(context: Context, naKraju: (String?) -> Unit) {
        val app = context.applicationContext
        uPozadini(naKraju) { posaljiKopijuSada(app) }
    }

    /** Šalje samo PDF izveštaj za izabrani period, u pozadini. [naKraju] kao kod kopije. */
    fun posaljiIzvestaj(
        context: Context,
        imeFajla: String,
        naslov: String,
        dani: List<DanIzvoza>,
        naKraju: (String?) -> Unit
    ) {
        val app = context.applicationContext
        uPozadini(naKraju) {
            val pdf = IzvozPdf.uBajtove(app, naslov, dani)
            salji(
                app,
                "Izveštaj vožnji: $naslov",
                "Izveštaj vožnji (Taksi Sweet): $naslov. PDF je u prilogu.",
                listOf(Prilog(imeFajla, "application/pdf", pdf))
            )
        }
    }

    private class Prilog(val ime: String, val tip: String, val sadrzaj: ByteArray)

    private fun uPozadini(naKraju: (String?) -> Unit, posao: () -> String?) {
        val glavna = Handler(Looper.getMainLooper())
        Thread {
            val rezultat: String? = try {
                posao()
            } catch (e: AuthenticationFailedException) {
                "Imejl ili lozinka nisu tačni. Za Gmail treba lozinka za aplikacije (16 znakova)."
            } catch (e: Exception) {
                "Slanje nije uspelo. Proveri internet i pokušaj ponovo."
            }
            glavna.post { naKraju(rezultat) }
        }.start()
    }

    private fun posaljiKopijuSada(app: Context): String? {
        val ime = KopijaPodataka.imeKopije(app)
        val sadrzaj = KopijaPodataka.napraviJson(app).toByteArray(Charsets.UTF_8)

        // Ako PDF ne uspe, kopija se ipak šalje.
        val izvestaj: Pair<String, ByteArray>? = try {
            napraviIzvestaj(app)
        } catch (e: Exception) {
            null
        }

        val prilozi = mutableListOf(Prilog(ime, "application/json", sadrzaj))
        if (izvestaj != null) {
            prilozi.add(Prilog(izvestaj.first, "application/pdf", izvestaj.second))
        }
        val uzIzvestaj = if (izvestaj != null) {
            " i izveštaj vožnji: ${izvestaj.first}"
        } else {
            ". PDF izveštaj nije napravljen"
        }
        return salji(
            app,
            ime.removeSuffix(".json"),
            "Kopija poslovanja (Taksi Sweet). Dan je zatvoren. U prilogu: $ime$uzIzvestaj.",
            prilozi
        )
    }

    /** Šalje poruku. Vraća poruku o grešci ili null ako je poslato. */
    private fun salji(
        app: Context,
        predmet: String,
        sadrzajPoruke: String,
        prilozi: List<Prilog>
    ): String? {
        val adresa = adresa(app)
        val lozinka = lozinka(app)
        if (adresa.isBlank()) return "Nije upisana imejl adresa."
        if (lozinka == null) return "Nije upisana lozinka (upiši je ponovo)."

        val (host, port) = smtpServer(adresa)
        val svojstva = Properties().apply {
            put("mail.smtp.host", host)
            put("mail.smtp.port", port.toString())
            put("mail.smtp.auth", "true")
            put("mail.smtp.ssl.enable", "true")
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "30000")
            put("mail.smtp.writetimeout", "30000")
        }
        val sesija = Session.getInstance(svojstva, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(adresa, lozinka)
        })

        val telo = MimeMultipart()
        telo.addBodyPart(MimeBodyPart().apply { setText(sadrzajPoruke, "UTF-8") })
        for (prilog in prilozi) {
            telo.addBodyPart(MimeBodyPart().apply {
                dataHandler = DataHandler(ByteArrayDataSource(prilog.sadrzaj, prilog.tip))
                fileName = prilog.ime
            })
        }
        val poruka = MimeMessage(sesija).apply {
            setFrom(InternetAddress(adresa))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(adresa))
            setSubject(predmet, "UTF-8")
            setContent(telo)
        }
        Transport.send(poruka)
        return null
    }

    /** PDF izveštaj za poslednji datum sa vožnjama (sve smene tog datuma): ime i sadržaj. */
    private fun napraviIzvestaj(app: Context): Pair<String, ByteArray>? {
        val baza = VoznjaBaza(app)
        try {
            val saDatumom = baza.smene().mapNotNull { smena ->
                try {
                    LocalDate.parse(smena.oznaka.take(10)) to smena.oznaka
                } catch (e: Exception) {
                    null
                }
            }
            val datum = saDatumom.maxOfOrNull { it.first } ?: return null
            val skladiste = SkladisteSqlite(app)
            val dani = saDatumom.filter { it.first == datum }
                .map { DanIzvoza(datum, baza.ucitaj(it.second), it.second, skladiste.brojSmene(it.second)) }
                .filter { it.voznje.isNotEmpty() }
            if (dani.isEmpty()) return null
            val pdf = IzvozPdf.uBajtove(app, IzvozPdf.naslovDana(datum), dani)
            return "Izvestaj_voznji_$datum.pdf" to pdf
        } finally {
            baza.close()
        }
    }

    /** SMTP server za adresu: Gmail i Yahoo imaju poznate servere, za ostale se pogađa smtp.domen. */
    private fun smtpServer(adresa: String): Pair<String, Int> {
        val domen = adresa.substringAfterLast('@').lowercase()
        return when {
            domen == "gmail.com" || domen == "googlemail.com" -> "smtp.gmail.com" to 465
            domen.startsWith("yahoo.") -> "smtp.mail.yahoo.com" to 465
            else -> "smtp.$domen" to 465
        }
    }

    // ---- šifrovanje lozinke ključem iz Android Keystore-a ----

    private fun kljuc(): SecretKey {
        val skladiste = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (skladiste.getKey(KLJUC_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KLJUC_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun sifruj(tekst: String): String {
        val sifrator = Cipher.getInstance("AES/GCM/NoPadding")
        sifrator.init(Cipher.ENCRYPT_MODE, kljuc())
        val sifra = sifrator.doFinal(tekst.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sifrator.iv + sifra, Base64.NO_WRAP)
    }

    /** Otključana lozinka, ili null ako je nema ili se ne može otključati (npr. posle nove instalacije). */
    private fun lozinka(context: Context): String? {
        val zapis = postavke(context).getString(KLJUC_LOZINKA, null) ?: return null
        return try {
            val bajtovi = Base64.decode(zapis, Base64.NO_WRAP)
            val iv = bajtovi.copyOfRange(0, 12)
            val sifra = bajtovi.copyOfRange(12, bajtovi.size)
            val desifrator = Cipher.getInstance("AES/GCM/NoPadding")
            desifrator.init(Cipher.DECRYPT_MODE, kljuc(), GCMParameterSpec(128, iv))
            String(desifrator.doFinal(sifra), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}
