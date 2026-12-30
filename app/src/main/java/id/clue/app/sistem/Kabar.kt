package id.clue.app.sistem

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import id.clue.app.R
import id.clue.app.data.*
import id.clue.app.ui.AlarmActivity
import id.clue.app.ui.CatatActivity
import id.clue.app.ui.MainActivity
import java.time.LocalDate

/** Semua notifikasi Clue. */
object Kabar {
    private const val PENTING = "penting"; private const val BIASA = "biasa"; private const val HARIAN = "harian"
    private const val MENETAP = "menetap"; private const val ALARM = "alarm"; private const val URUNG = "urung"
    private const val ID_PAGI = 11; private const val ID_MALAM = 12; private const val ID_PENJAGA = 13; private const val ID_MENETAP = 14; private const val ID_URUNG = 15; private const val ID_CADANGAN = 16
    private const val DASAR_USULAN = 1_000_000
    private const val BIRU = 0xFF0F52F0.toInt()

    fun siapkan(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        fun saluran(id: String, nama: String, kuat: Int, f: NotificationChannel.() -> Unit = {}) =
            nm.createNotificationChannel(NotificationChannel(id, nama, kuat).apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC; f() })
        saluran(ALARM, "Alarm", NotificationManager.IMPORTANCE_HIGH) {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 700, 400, 700, 400, 700)
        }
        saluran(PENTING, "Pengingat penting", NotificationManager.IMPORTANCE_HIGH) { enableVibration(true) }
        saluran(BIASA, "Pengingat biasa dan keuangan", NotificationManager.IMPORTANCE_DEFAULT)
        saluran(HARIAN, "Sapaan pagi dan tinjauan malam", NotificationManager.IMPORTANCE_DEFAULT)
        saluran(URUNG, "Urungkan salah ketuk", NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) }
        saluran(MENETAP, "Catat cepat dan hal berikutnya", NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) }
    }

    fun diizinkan(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun kirim(c: Context, id: Int, n: Notification) {
        if (diizinkan(c)) try { NotificationManagerCompat.from(c).notify(id, n) } catch (_: SecurityException) { }
    }

    fun tutup(c: Context, id: Long) = NotificationManagerCompat.from(c).cancel(id.toInt())
    fun tutupHarian(c: Context) = NotificationManagerCompat.from(c).run { cancel(ID_PAGI); cancel(ID_MALAM); cancel(ID_PENJAGA) }

    private fun buka(c: Context, layar: String, id: Long = 0): PendingIntent = PendingIntent.getActivity(
        c, layar.hashCode() + id.toInt(),
        Intent(c, MainActivity::class.java).putExtra(MainActivity.LAYAR, layar).putExtra(Penerima.ID, id).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun dasar(c: Context, saluran: String, judul: String, isi: String): NotificationCompat.Builder {
        val tutup = Gudang.kini.setelan.sembunyiUang
        return bangun(c, saluran, if (tutup) judul.samarkan() else judul, if (tutup) isi.samarkan() else isi)
    }
    private fun bangun(c: Context, saluran: String, judul: String, isi: String) = NotificationCompat.Builder(c, saluran)
        .setSmallIcon(R.drawable.ic_notif).setColor(BIRU).setContentTitle(judul).setContentText(isi)
        .setStyle(NotificationCompat.BigTextStyle().bigText(isi)).setAutoCancel(true)
        .setVisibility(if (Gudang.kini.setelan.kunciSidikJari) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)

    fun jumlahSisih(t: Tabungan): Long = (t.perBulan(LocalDate.now()) ?: 100_000L).coerceAtMost((t.target - t.terkumpul).coerceAtLeast(0))

    fun sampaikan(c: Context, d: Data, k: Kejadian) {
        val s = d.setelan
        // Notifikasi bisa dimatikan, tetapi Alarm tetap berbunyi.
        if (!s.notifikasi && !(k is Kejadian.Bunyi && k.p.tingkat == Tingkat.SANGAT)) {
            if (k is Kejadian.Bunyi && k.email) Surat.kirimPengingat(c, k.p)
            if (k is Kejadian.KabariOrang) kabariOrang(c, d, k.p)
            if (k is Kejadian.Penjaga && s.email) Surat.kirim(c, "Sudah ${k.hari} hari Clue tidak dibuka", ringkasan(d))
            return
        }
        when (k) {
            is Kejadian.Bunyi -> bunyi(c, k)
            Kejadian.Pagi -> {
                val hari = LocalDate.now()
                val daftar = d.terlewat(hari) + d.padaHari(hari)
                val acara = if (s.kalenderTampil) Kalender.baca(c, hari, 1).take(3).map { "${it.jam()}  ${it.judul}" } else emptyList()
                val isi = (daftar.take(4).map { "${it.waktu!!.jam()}  ${it.judul}" } + acara).joinToString("\n").ifEmpty { "Hari ini belum ada yang harus diingat. Ada yang mau dicatat?" }
                kirim(c, ID_PAGI, dasar(c, HARIAN, "Selamat pagi${if (s.nama.isBlank()) "" else ", ${s.nama}"}", isi).setContentIntent(buka(c, "pagi")).build())
            }
            Kejadian.Malam -> kirim(c, ID_MALAM, dasar(c, HARIAN, "Ada yang belum dicatat?", "Pengingat, uang, dan catatan hari ini. Cukup sebentar.")
                .setContentIntent(buka(c, "malam"))
                .addAction(0, "Ucapkan", catat(c, CatatActivity.SUARA)).addAction(0, "Tinjau", buka(c, "malam")).build())
            is Kejadian.TanyaUang -> {
                val r = k.r
                val b = dasar(c, if (k.besok) BIASA else PENTING, if (k.besok) "Besok: ${r.nama}" else if (r.masuk) "${r.nama} sudah masuk?" else "Sudah bayar ${r.nama}?", "${rupiah(r.jumlah)}, ${d.dompet.firstOrNull { it.id == r.dompet }?.nama ?: ""}")
                    .setContentIntent(buka(c, "rutin", r.id))
                if (!k.besok) b.addAction(0, "Sudah", Penerima.kirim(c, Penerima.UANG_SUDAH, r.id)).addAction(nominal(c, Penerima.UANG_NOMINAL, r.id)).addAction(0, "Lewati", Penerima.kirim(c, Penerima.UANG_LEWATI, r.id))
                kirim(c, r.id.toInt(), b.build())
            }
            is Kejadian.UangTercatat -> kirim(c, k.r.id.toInt(), dasar(c, BIASA, "${k.r.nama} dicatat otomatis", rupiah(k.r.jumlah)).setContentIntent(buka(c, "keuangan")).build())
            is Kejadian.Sisihkan -> kirim(c, k.t.id.toInt(), dasar(c, BIASA, "Waktunya menyisihkan: ${k.t.nama}", "${rupiah(jumlahSisih(k.t))}. Terkumpul ${rupiah(k.t.terkumpul)} dari ${rupiah(k.t.target)}.")
                .setContentIntent(buka(c, "tabungan", k.t.id)).addAction(0, "Sisihkan", Penerima.kirim(c, Penerima.SISIHKAN, k.t.id)).build())
            is Kejadian.KabariOrang -> kabariOrang(c, d, k.p)
            is Kejadian.IsiCatatan -> kirim(c, k.c.id.toInt(), dasar(c, BIASA, "Waktunya mengisi: ${k.c.judul}", "Isi terakhir sudah disiapkan, tinggal diperbarui.").setContentIntent(buka(c, "catatan", k.c.id)).build())
            is Kejadian.Penjaga -> {
                kirim(c, ID_PENJAGA, dasar(c, PENTING, "Clue sudah ${k.hari} hari tidak dibuka", ringkasan(d)).setContentIntent(buka(c, "beranda")).build())
                if (s.email) Surat.kirim(c, "Sudah ${k.hari} hari Clue tidak dibuka", ringkasan(d))
            }
        }
    }

    private fun nominal(c: Context, aksi: String, id: Long) = NotificationCompat.Action.Builder(0, "Nominal lain", Penerima.kirim(c, aksi, id, bisaDiubah = true))
        .addRemoteInput(RemoteInput.Builder(Penerima.TEKS).setLabel("Contoh: 412 ribu").build()).setAllowGeneratedReplies(false).build()

    /** Email ke orang kepercayaan, hanya untuk pengingat yang memang ditandai pengguna. */
    private fun kabariOrang(c: Context, d: Data, p: Pengingat) {
        val siapa = d.setelan.nama.ifBlank { "Pengguna Clue" }
        Surat.kirim(c, "$siapa belum menjawab: ${p.judul}", listOf(
            "Halo${if (d.setelan.orangNama.isBlank()) "" else " ${d.setelan.orangNama}"},", "",
            "$siapa meminta Clue mengabari Anda kalau pengingat ini tidak dijawab:", "", p.judul, p.waktu?.let { "Jadwal: ${it.akrab()}" }.orEmpty(), p.alasan, "",
            "Mungkin $siapa lupa atau tidak memegang ponsel. Tolong diingatkan, ya.").joinToString("\n"), d.setelan.orangEmail)
        kirim(c, p.id.toInt() + 3_000_000, dasar(c, PENTING, "${d.setelan.orangNama.ifBlank { "Orang kepercayaan" }} dikabari", "${p.judul} belum dijawab, jadi Clue mengirim email.").setContentIntent(buka(c, "pengingat", p.id)).build())
    }

    /** Muncul sebentar setelah Selesai ditekan di luar aplikasi. */
    fun tawarkanUrung(c: Context, u: Urungan) = kirim(c, ID_URUNG, dasar(c, URUNG, "Selesai: ${u.teks}", "Salah ketuk? Masih bisa dikembalikan.")
        .setTimeoutAfter(10 * 60_000L).addAction(0, "Urungkan", Penerima.kirim(c, Penerima.URUNGKAN)).build())
    fun tutupUrung(c: Context) = NotificationManagerCompat.from(c).cancel(ID_URUNG)

    fun usulan(c: Context, d: Data, u: Usulan) {
        if (!d.setelan.notifikasi) return
        kirim(c, DASAR_USULAN + u.id.toInt(), dasar(c, BIASA, "Catat ${rupiah(u.jumlah)}?", "${if (u.masuk) "Masuk" else "Keluar"}: ${u.nama}. Dari notifikasi ${u.asal}.").setContentIntent(buka(c, "usulan"))
            .addAction(0, "Catat", Penerima.kirim(c, Penerima.USUL_CATAT, u.id)).addAction(0, "Abaikan", Penerima.kirim(c, Penerima.USUL_ABAIKAN, u.id)).build())
    }
    fun tutupUsulan(c: Context, id: Long) = NotificationManagerCompat.from(c).cancel(DASAR_USULAN + id.toInt())

    fun batasBelanja(c: Context, kategori: String, terpakai: Long, batas: Long) = kirim(c, 2_000_000 + (kategori.hashCode() and 0xFFFF),
        dasar(c, BIASA, if (terpakai >= batas) "Batas $kategori terlewati" else "$kategori hampir mencapai batas", "Terpakai ${rupiah(terpakai)} dari ${rupiah(batas)} bulan ini.").setContentIntent(buka(c, "keuangan")).build())

    fun cadanganGagal(c: Context) = kirim(c, ID_CADANGAN, dasar(c, BIASA, "Cadangan otomatis gagal", "Berkas tujuannya tidak bisa ditulis. Ketuk untuk memilih lagi.").setContentIntent(buka(c, "cadangan")).build())

    private fun ringkasan(d: Data): String {
        val n = d.aktif().filter { it.waktu != null }.sortedBy { it.waktu }.take(5)
        return if (n.isEmpty()) "Ada hal kecil yang perlu dicatat?" else "Yang menunggu:\n" + n.joinToString("\n") { "${it.judul}, ${it.waktu!!.akrab()}" }
    }

    private fun bunyi(c: Context, k: Kejadian.Bunyi) {
        val p = k.p
        val waktu = p.waktu ?: return
        val kapan = if (k.sudahWaktunya) (if (p.diabaikan > 1) "Belum selesai, jadwalnya ${waktu.akrab()}" else "Sekarang, ${waktu.jam()}") else waktu.akrab()
        val isi = listOf(kapan, p.alasan).filter { it.isNotBlank() }.joinToString(". ")
        if (k.email) Surat.kirimPengingat(c, p)
        if (p.tingkat == Tingkat.SANGAT && k.sudahWaktunya) {
            val layar = PendingIntent.getActivity(c, p.id.toInt(), Intent(c, AlarmActivity::class.java).putExtra(Penerima.ID, p.id).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = dasar(c, ALARM, p.judul, isi).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(layar, true).setContentIntent(layar).setOngoing(true).setAutoCancel(false).setTimeoutAfter(4 * 60_000L)
                .addAction(0, "Selesai", Penerima.kirim(c, Penerima.SELESAI, p.id)).addAction(0, "5 menit lagi", Penerima.kirim(c, Penerima.TUNDA_LIMA, p.id)).build()
            // Suara alarm berulang sampai dijawab.
            n.flags = n.flags or Notification.FLAG_INSISTENT
            kirim(c, p.id.toInt(), n)
            return
        }
        val b = dasar(c, if (p.tingkat >= Tingkat.PENTING) PENTING else BIASA, p.judul, isi).setContentIntent(buka(c, "pengingat", p.id)).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, if (p.tagihan != null) "Sudah bayar" else "Selesai", Penerima.kirim(c, Penerima.SELESAI, p.id))
        if (k.sudahWaktunya && p.tagihan != null) b.addAction(nominal(c, Penerima.SELESAI_NOMINAL, p.id)).addAction(0, "Besok pagi", Penerima.kirim(c, Penerima.TUNDA_BESOK, p.id))
        else if (k.sudahWaktunya) b.addAction(0, "1 jam lagi", Penerima.kirim(c, Penerima.TUNDA_JAM, p.id))
            .addAction(0, "Besok pagi", Penerima.kirim(c, Penerima.TUNDA_BESOK, p.id))
        kirim(c, p.id.toInt(), b.build())
    }

    fun saldoTipis(c: Context, w: Dompet, saldo: Long) =
        kirim(c, w.id.toInt() + 5000, dasar(c, BIASA, "Saldo ${w.nama} tinggal ${rupiah(saldo)}", "Di bawah batas ${rupiah(w.batas)}.").setContentIntent(buka(c, "dompet")).build())

    fun catat(c: Context, cara: String): PendingIntent = PendingIntent.getActivity(
        c, cara.hashCode(), CatatActivity.niat(c, cara), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Hal berikutnya, selalu terlihat, dengan kotak balas untuk mencatat. */
    fun menetap(c: Context, d: Data, tersimpan: String? = null) {
        if (!d.setelan.menetap || !d.setelan.sudahMulai) { NotificationManagerCompat.from(c).cancel(ID_MENETAP); return }
        val kini = System.currentTimeMillis()
        val lewat = d.aktif().filter { it.waktu != null && it.waktu < kini && it.tingkat != Tingkat.KECIL }.sortedWith(compareByDescending<Pengingat> { it.tingkat }.thenBy { it.waktu })
        val nanti = d.aktif().filter { it.waktu != null && it.waktu >= kini }.minByOrNull { it.waktu!! }
        // Yang terlewat tetap terlihat sampai dijawab.
        val p = lewat.firstOrNull() ?: nanti
        val judul = tersimpan ?: p?.let { if (lewat.isNotEmpty()) "Belum selesai: ${it.judul}" else "Berikutnya: ${it.judul}" } ?: "Apa yang mau dicatat?"
        val isi = if (tersimpan != null) "Balas lagi untuk mencatat yang lain" else if (lewat.isNotEmpty()) listOfNotNull(p!!.waktu!!.akrab(), if (lewat.size > 1) "${lewat.size - 1} lagi belum selesai" else null, nanti?.let { "Berikutnya ${it.judul}, ${it.waktu!!.akrab()}" }).joinToString(". ")
            else p?.waktu?.akrab() ?: "Balas di sini, tanpa membuka aplikasi"
        val balas = NotificationCompat.Action.Builder(0, "Catat", Penerima.kirim(c, Penerima.BALAS, bisaDiubah = true))
            .addRemoteInput(RemoteInput.Builder(Penerima.TEKS).setLabel("Kopi 20 ribu pakai gopay").build()).setAllowGeneratedReplies(false).build()
        kirim(c, ID_MENETAP, dasar(c, MENETAP, judul, isi).setOngoing(true).setAutoCancel(false).setShowWhen(false).setOnlyAlertOnce(true)
            .setContentIntent(buka(c, "beranda")).addAction(balas)
            .addAction(0, "Ucapkan", catat(c, CatatActivity.SUARA))
            .run { if (lewat.isNotEmpty() && tersimpan == null) addAction(0, if (p!!.tagihan != null) "Sudah bayar" else "Selesai", Penerima.kirim(c, Penerima.SELESAI, p.id)) else addAction(0, "Foto", catat(c, CatatActivity.FOTO)) }.build())
    }
}
