package id.clue.app.sistem

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import id.clue.app.data.Pengingat
import id.clue.app.data.akrab
import java.io.BufferedReader
import java.io.Writer
import java.security.KeyStore
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Mengirim email langsung dari ponsel lewat akun pengguna sendiri (sandi aplikasi). */
object Surat {
    fun kirimPengingat(c: Context, p: Pengingat) = kirim(
        c, "${p.tingkat.label}: ${p.judul}",
        listOf(p.judul, p.waktu?.let { "Jadwal: ${it.akrab()}" }.orEmpty(), p.alasan, "", "Buka Clue untuk menandainya selesai.").joinToString("\n"),
    )

    /** Menunggu internet, lalu mengirim. Kalau gagal, dicoba lagi oleh Android. */
    fun kirim(c: Context, judul: String, isi: String, ke: String? = null) {
        val b = PersistableBundle().apply { putString("judul", judul); putString("isi", isi); if (ke != null) putString("ke", ke) }
        c.getSystemService(JobScheduler::class.java).schedule(
            JobInfo.Builder(1000 + (UUID.randomUUID().hashCode() and 0xFFFFF), ComponentName(c, TugasSurat::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(b).setBackoffCriteria(60_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build()
        )
    }

    fun peladen(alamat: String): String? = when (alamat.substringAfter('@', "").lowercase()) {
        "gmail.com", "googlemail.com" -> "smtp.gmail.com"
        "yahoo.com", "yahoo.co.id", "ymail.com" -> "smtp.mail.yahoo.com"
        else -> null
    }

    class SandiDitolak : Exception("Email atau sandi aplikasi ditolak")

    /** Dipanggil di luar thread utama. */
    fun kirimSekarang(dari: String, sandi: String, ke: String, judul: String, isi: String) {
        require(listOf(dari, ke).all { a -> a.contains('@') && a.none { it.isWhitespace() || it == '<' || it == '>' } }) { "Alamat email belum benar" }
        val tuan = peladen(dari) ?: error("Pengirim harus Gmail atau Yahoo")
        (SSLSocketFactory.getDefault().createSocket(tuan, 465) as SSLSocket).use { s ->
            s.soTimeout = 20_000
            s.startHandshake()
            check(HttpsURLConnection.getDefaultHostnameVerifier().verify(tuan, s.session)) { "Sambungan email tidak aman" }
            percakapan(s.inputStream.bufferedReader(), s.outputStream.bufferedWriter(), dari, sandi, ke, judul, isi)
        }
    }

    internal fun percakapan(r: BufferedReader, w: Writer, dari: String, sandi: String, ke: String, judul: String, isi: String) {
        fun baca(harap: Int) {
            var baris: String
            do { baris = r.readLine() ?: error("Sambungan email terputus") } while (baris.length > 3 && baris[3] == '-')
            val kode = baris.take(3).toIntOrNull()
            if (kode == 535 || kode == 534) throw SandiDitolak()
            check(kode == harap) { "Email ditolak: $baris" }
        }
        fun tulis(x: String, harap: Int) { w.write(x + "\r\n"); w.flush(); baca(harap) }
        fun b64(x: String) = java.util.Base64.getEncoder().encodeToString(x.toByteArray())
        baca(220)
        tulis("EHLO clue", 250)
        tulis("AUTH PLAIN " + b64("\u0000$dari\u0000${sandi.replace(" ", "")}"), 235)
        tulis("MAIL FROM:<$dari>", 250); tulis("RCPT TO:<$ke>", 250); tulis("DATA", 354)
        val badan = java.util.Base64.getMimeEncoder().encodeToString(isi.toByteArray())
        val tanggal = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.ENGLISH))
        tulis(listOf("From: Clue <$dari>", "To: <$ke>", "Date: $tanggal", "Message-ID: <${UUID.randomUUID()}@clue>", "Subject: =?UTF-8?B?${b64("Clue: $judul")}?=", "MIME-Version: 1.0",
            "Content-Type: text/plain; charset=UTF-8", "Content-Transfer-Encoding: base64", "", badan, ".").joinToString("\r\n"), 250)
        w.write("QUIT\r\n"); w.flush()
    }
}

class TugasSurat : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Gudang.siap(this)
        val s = Gudang.kini.setelan
        val sandi = Rahasia.baca(this)
        if (!s.email || sandi.isNullOrBlank()) return false
        Thread {
            val ulangi = try {
                Surat.kirimSekarang(s.emailPengirim, sandi, p.extras.getString("ke") ?: s.emailTujuan.ifBlank { s.emailPengirim }, p.extras.getString("judul").orEmpty(), p.extras.getString("isi").orEmpty()); false
            } catch (e: Surat.SandiDitolak) { false } catch (e: Exception) { Log.w("Clue", "Email belum terkirim: ${e.javaClass.simpleName}"); true }
            jobFinished(p, ulangi)
        }.start()
        return true
    }
    override fun onStopJob(p: JobParameters) = true
}

/** Sandi email dienkripsi dengan kunci yang tidak bisa keluar dari ponsel, dan tidak ikut cadangan. */
object Rahasia {
    private const val NAMA = "clue_email"
    private fun kunci(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(NAMA, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(NAMA, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    private fun pref(c: Context) = c.getSharedPreferences("rahasia", Context.MODE_PRIVATE)
    fun simpan(c: Context, sandi: String) {
        val x = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, kunci()) }
        pref(c).edit().putString("s", Base64.encodeToString(x.iv + x.doFinal(sandi.toByteArray()), Base64.NO_WRAP)).apply()
    }
    fun baca(c: Context): String? = runCatching {
        val b = Base64.decode(pref(c).getString("s", null) ?: return null, Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, kunci(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12).decodeToString()
    }.getOrNull()
    fun ada(c: Context) = pref(c).contains("s")
}
