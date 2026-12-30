package id.clue.app.sistem

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.RemoteInput
import id.clue.app.data.*
import java.time.LocalDate

/** Satu alarm saja yang dipasang, yaitu untuk hal terdekat. Setelah berbunyi, alarm berikutnya dipasang lagi. */
object Penjadwal {
    private const val TUGAS_CAS = 71

    fun bisaTepat(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun atur(c: Context, d: Data) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pada = Mesin.bangunBerikut(d, System.currentTimeMillis())
        val pi = PendingIntent.getBroadcast(c, 1, Intent(c, Penerima::class.java).setAction(Penerima.BANGUN), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Hal penting dipasang sebagai jam alarm, supaya tidak ditahan saat ponsel tidur.
        val penting = d.pengingat.any { it.selesaiPada == null && it.tingkat >= Tingkat.PENTING && it.bunyiBerikut != null && it.bunyiBerikut <= pada }
        if (bisaTepat(c) && penting) am.setAlarmClock(AlarmManager.AlarmClockInfo(pada, PendingIntent.getActivity(c, 2, Intent(c, id.clue.app.ui.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)), pi)
        else if (bisaTepat(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, pada, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, pada, pi)
    }

    fun jalankan(c: Context) {
        var kejadian = emptyList<Kejadian>()
        val d = Gudang.ubah(c) { awal -> Mesin.jalankan(awal, System.currentTimeMillis()).also { kejadian = it.second }.first }
        kejadian.forEach { Kabar.sampaikan(c, d, it) }
        if (Kejadian.Malam in kejadian && d.setelan.saatDicas) tungguDicas(c)
    }

    /** Tinjauan malam muncul lagi begitu ponsel dicas, kalau belum diisi. */
    private fun tungguDicas(c: Context) {
        val tugas = JobInfo.Builder(TUGAS_CAS, ComponentName(c, TugasCas::class.java))
            .setRequiresCharging(true).setMinimumLatency(30 * 60_000L).build()
        c.getSystemService(JobScheduler::class.java).schedule(tugas)
    }
}

class TugasCas : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Gudang.siap(this)
        val d = Gudang.kini
        val hari = LocalDate.now()
        val malam = System.currentTimeMillis().waktuLokal().hour.let { it >= 18 || it < 3 }
        if (malam && d.malamDiisi < hari.toEpochDay()) Kabar.sampaikan(this, d, Kejadian.Malam)
        return false
    }
    override fun onStopJob(p: JobParameters) = false
}

/** Menerima alarm, ponsel menyala, dan tombol pada notifikasi serta widget. */
class Penerima : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Gudang.siap(c)
        val id = i.getLongExtra(ID, 0)
        val kini = System.currentTimeMillis()
        when (i.action) {
            SELESAI -> selesai(c, id, kini, null)
            SELESAI_NOMINAL -> nominal(i)?.let { selesai(c, id, kini, it) } ?: Kabar.sampaikan(c, Gudang.kini, Kejadian.Bunyi(Gudang.kini.pengingat.firstOrNull { it.id == id } ?: return, true, false))
            URUNGKAN -> { Gudang.ubah(c) { it.urungkan() }; Kabar.tutupUrung(c) }
            TUNDA_JAM -> tunda(c, id, kini + 3_600_000)
            TUNDA_LIMA -> tunda(c, id, kini + 300_000)
            TUNDA_MALAM -> tunda(c, id, Mesin.nantiMalam(Gudang.kini, kini))
            TUNDA_BESOK -> tunda(c, id, Mesin.besokPagi(Gudang.kini, kini))
            UANG_SUDAH -> { Gudang.ubah(c) { it.bayarRutin(id, kini) }; Kabar.tutup(c, id) }
            UANG_NOMINAL -> {
                val n = nominal(i)
                if (n != null) { Gudang.ubah(c) { it.bayarRutin(id, kini, n) }; Kabar.tutup(c, id) }
                // Tidak terbaca sebagai uang: ditanyakan lagi, supaya balasannya tidak hilang diam-diam.
                else Gudang.kini.uangRutin.firstOrNull { it.id == id }?.let { Kabar.sampaikan(c, Gudang.kini, Kejadian.TanyaUang(it, false)) }
            }
            USUL_CATAT -> { Gudang.ubah(c) { it.terimaUsulan(id) }; Kabar.tutupUsulan(c, id) }
            USUL_ABAIKAN -> { Gudang.ubah(c) { it.buangUsulan(id) }; Kabar.tutupUsulan(c, id) }
            UANG_LEWATI -> { Gudang.ubah(c) { it.lewatiRutin(id) }; Kabar.tutup(c, id) }
            SISIHKAN -> {
                Gudang.ubah(c) { d -> d.tabungan.firstOrNull { it.id == id }?.let { t -> d.sisihkan(id, Kabar.jumlahSisih(t)) } ?: d }
                Kabar.tutup(c, id)
            }
            UANG_CEPAT -> {
                val n = i.getIntExtra(URUTAN, 0)
                Gudang.ubah(c) { d ->
                    val u = d.uangCepat.getOrNull(n) ?: return@ubah d
                    val dompet = if (d.dompet.any { it.id == u.dompet }) u.dompet else d.setelan.dompetUtama
                    val x = d.catatUang(Transaksi(0, JenisUang.KELUAR, u.jumlah, u.nama, u.kategori, dompet, null, kini))
                    x.copy(baruDisimpan = x.nomor, baruPada = kini)
                }
                WidgetClue.hapusTandaNanti(c)
            }
            BATAL_CEPAT -> Gudang.ubah(c) { d -> d.copy(transaksi = d.transaksi.filter { it.id != d.baruDisimpan }, baruDisimpan = null) }
            BALAS -> {
                val teks = RemoteInput.getResultsFromIntent(i)?.getCharSequence(TEKS)?.toString().orEmpty()
                val t = Pembaca.baca(teks, Gudang.kini)
                if (t.isNotEmpty()) {
                    val d = Gudang.ubah(c, segarkan = false) { it.simpanTebakan(t, kini) }
                    Gudang.segarkan(c)
                    Kabar.menetap(c, d, "Tersimpan: " + t.joinToString("; ") { it.ringkas(d) })
                } else Kabar.menetap(c, Gudang.kini)
            }
            SEGARKAN -> WidgetClue.segarkan(c)
            else -> {
                if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) { Lokasi.atur(c, Gudang.kini, true); Cadangan.jadwalkan(c, Gudang.kini) }
                Penjadwal.jalankan(c)
            }
        }
        // Memakai widget atau notifikasi juga berarti Clue tidak dilupakan.
        if (i.action in dariPengguna) Gudang.ubah(c, false) { it.copy(terakhirDibuka = kini) }
    }

    private fun nominal(i: Intent): Long? = RemoteInput.getResultsFromIntent(i)?.getCharSequence(TEKS)?.toString()?.let { t ->
        Pembaca.cariJumlah(t)?.first ?: t.filter(Char::isDigit).toLongOrNull()
    }?.takeIf { it > 0 }

    private fun selesai(c: Context, id: Long, kini: Long, nominal: Long?) {
        val d = Gudang.ubah(c) { it.selesaikanIngat(id, kini, nominal) }
        Kabar.tutup(c, id)
        d.urung?.takeIf { it.pada == kini }?.let { Kabar.tawarkanUrung(c, it); WidgetClue.hapusTandaNanti(c) }
    }

    private fun tunda(c: Context, id: Long, sampai: Long) { Gudang.ubah(c) { it.tunda(id, sampai) }; Kabar.tutup(c, id) }

    companion object {
        const val BANGUN = "id.clue.BANGUN"; const val SELESAI = "id.clue.SELESAI"
        const val TUNDA_JAM = "id.clue.TUNDA_JAM"; const val TUNDA_LIMA = "id.clue.TUNDA_LIMA"
        const val SELESAI_NOMINAL = "id.clue.SELESAI_NOMINAL"; const val UANG_NOMINAL = "id.clue.UANG_NOMINAL"; const val URUNGKAN = "id.clue.URUNGKAN"
        const val USUL_CATAT = "id.clue.USUL_CATAT"; const val USUL_ABAIKAN = "id.clue.USUL_ABAIKAN"
        const val TUNDA_MALAM = "id.clue.TUNDA_MALAM"; const val TUNDA_BESOK = "id.clue.TUNDA_BESOK"
        const val UANG_SUDAH = "id.clue.UANG_SUDAH"; const val UANG_LEWATI = "id.clue.UANG_LEWATI"; const val SISIHKAN = "id.clue.SISIHKAN"
        const val UANG_CEPAT = "id.clue.UANG_CEPAT"; const val BATAL_CEPAT = "id.clue.BATAL_CEPAT"
        const val BALAS = "id.clue.BALAS"; const val SEGARKAN = "id.clue.SEGARKAN"
        const val ID = "id"; const val URUTAN = "urutan"; const val TEKS = "teks"

        private val dariPengguna = setOf(SELESAI, SELESAI_NOMINAL, URUNGKAN, TUNDA_JAM, TUNDA_LIMA, TUNDA_MALAM, TUNDA_BESOK, UANG_SUDAH, UANG_NOMINAL, UANG_LEWATI, SISIHKAN, UANG_CEPAT, BATAL_CEPAT, BALAS, USUL_CATAT, USUL_ABAIKAN)

        fun kirim(c: Context, aksi: String, id: Long = 0, urutan: Int = 0, bisaDiubah: Boolean = false): PendingIntent =
            PendingIntent.getBroadcast(
                c, (aksi.hashCode() * 31 + id.toInt()) * 31 + urutan,
                Intent(c, Penerima::class.java).setAction(aksi).putExtra(ID, id).putExtra(URUTAN, urutan),
                PendingIntent.FLAG_UPDATE_CURRENT or if (bisaDiubah && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else if (bisaDiubah) 0 else PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
