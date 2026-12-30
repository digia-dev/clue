package id.clue.app.sistem

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import id.clue.app.data.Data

/** Cadangan otomatis: satu berkas pilihan pengguna, di ponsel atau Google Drive, ditimpa tiap minggu. */
object Cadangan {
    private const val TUGAS = 72
    private const val HARI = 86_400_000L

    fun waktunya(d: Data, kini: Long) = d.setelan.cadanganUri.isNotBlank() && !d.kosong() && kini - d.setelan.cadanganTerakhir >= 7 * HARI - 3_600_000

    fun jadwalkan(c: Context, d: Data) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (d.setelan.cadanganUri.isBlank()) { js.cancel(TUGAS); return }
        if (js.getPendingJob(TUGAS) == null) js.schedule(JobInfo.Builder(TUGAS, ComponentName(c, TugasCadangan::class.java)).setPeriodic(HARI).setPersisted(true).build())
    }

    /** Dipanggil di luar thread utama. Mengembalikan apakah berhasil. */
    @Synchronized
    fun jalankan(c: Context): Boolean {
        val uri = Gudang.kini.setelan.cadanganUri
        if (uri.isBlank()) return false
        val h = runCatching { Gudang.cadangkan(c, Uri.parse(uri)) }.onFailure { Log.w("Clue", "Cadangan gagal: ${it.javaClass.simpleName}") }
        val sudahGagal = Gudang.kini.setelan.cadanganGagal
        Gudang.ubah(c, false) { it.copy(setelan = it.setelan.copy(cadanganTerakhir = if (h.isSuccess) System.currentTimeMillis() else it.setelan.cadanganTerakhir, cadanganGagal = h.isFailure)) }
        if (h.isFailure && !sudahGagal) Kabar.cadanganGagal(c)
        return h.isSuccess
    }

    fun kalauWaktunya(c: Context) { if (waktunya(Gudang.kini, System.currentTimeMillis())) { val app = c.applicationContext; Thread { jalankan(app) }.start() } }
}

class TugasCadangan : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Gudang.siap(this)
        if (!Cadangan.waktunya(Gudang.kini, System.currentTimeMillis())) return false
        Thread { Cadangan.jalankan(applicationContext); jobFinished(p, false) }.start()
        return true
    }
    override fun onStopJob(p: JobParameters) = true
}
