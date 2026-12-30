package id.clue.app.sistem

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import id.clue.app.data.Data
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Satu-satunya tempat data disimpan: satu berkas JSON di penyimpanan pribadi aplikasi. */
object Gudang {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private lateinit var app: Context
    private val arus = MutableStateFlow(Data())
    val data: StateFlow<Data> get() = arus
    val kini: Data get() = arus.value

    private val berkas get() = AtomicFile(File(app.filesDir, "clue.json"))
    fun folderFoto(c: Context) = File(c.filesDir, "foto").apply { mkdirs() }

    @Synchronized
    fun siap(c: Context) {
        val sudah = ::app.isInitialized
        app = c.applicationContext
        if (sudah) return
        val f = File(app.filesDir, "clue.json")
        arus.value = if (!f.exists()) Data() else runCatching { json.decodeFromString<Data>(berkas.readFully().decodeToString()) }.getOrElse {
            Log.e("Clue", "Data tidak terbaca", it)
            // Berkas yang rusak disimpan, tidak pernah ditimpa.
            f.copyTo(File(app.filesDir, "clue-rusak-${System.currentTimeMillis()}.json"), overwrite = true)
            Data()
        }
    }

    /** Mengubah data, menyimpannya, lalu menyegarkan alarm, widget, dan notifikasi menetap. */
    fun ubah(c: Context, segarkan: Boolean = true, f: (Data) -> Data): Data {
        siap(c)
        var tipis = emptyList<id.clue.app.data.Dompet>()
        var boros = emptyList<Triple<String, Long, Long>>()
        val baru = synchronized(this) {
            val b = f(arus.value)
            val lama = arus.value
            if (b != lama) { tulis(b); arus.value = b; if (b.transaksi != lama.transaksi) tipis = b.dompet.filter { w -> w.batas > 0 && b.saldo(w.id) < w.batas && lama.saldo(w.id) >= w.batas }
                if (b.transaksi != lama.transaksi && b.batasBelanja.isNotEmpty()) { val h = java.time.LocalDate.now(); boros = b.batasBelanja.mapNotNull { (kat, batas) ->
                    val dulu = lama.belanjaBulan(kat, h); val kini = b.belanjaBulan(kat, h)
                    if (batas > 0 && (dulu < batas && kini >= batas || dulu < batas * 8 / 10 && kini >= batas * 8 / 10)) Triple(kat, kini, batas) else null } }
            }
            b
        }
        if (segarkan) { segarkan(app); Lokasi.atur(app, baru); Kalender.sinkron(app) }
        if (baru.setelan.notifikasi) tipis.forEach { Kabar.saldoTipis(app, it, baru.saldo(it.id)) }
        if (baru.setelan.notifikasi) boros.forEach { (kat, n, batas) -> Kabar.batasBelanja(app, kat, n, batas) }
        return baru
    }

    fun segarkan(c: Context) {
        Penjadwal.atur(c, kini)
        WidgetClue.segarkan(c)
        Kabar.menetap(c, kini)
    }

    private fun tulis(d: Data) {
        val a = berkas
        val o = a.startWrite()
        try { o.write(json.encodeToString(d).encodeToByteArray()); a.finishWrite(o) } catch (e: Exception) { a.failWrite(o); throw e }
    }

    fun cadangkan(c: Context, tujuan: Uri) {
        // "wt" mengosongkan berkas lama dulu, supaya sisa cadangan yang lebih panjang tidak tertinggal.
        val aliran = (runCatching { c.contentResolver.openOutputStream(tujuan, "wt") }.getOrNull() ?: c.contentResolver.openOutputStream(tujuan)) ?: error("Berkas tujuan tidak bisa dibuka")
        ZipOutputStream(aliran.buffered()).use { z ->
            z.putNextEntry(ZipEntry("clue.json")); z.write(json.encodeToString(kini).encodeToByteArray()); z.closeEntry()
            folderFoto(c).listFiles()?.forEach { f -> z.putNextEntry(ZipEntry("foto/${f.name}")); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
    }

    fun pulihkan(c: Context, asal: Uri) {
        var isi: Data? = null
        val sementara = File(c.cacheDir, "pulih").apply { deleteRecursively(); mkdirs() }
        val aliran = c.contentResolver.openInputStream(asal) ?: error("Berkas tidak bisa dibuka")
        ZipInputStream(aliran.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "clue.json") isi = json.decodeFromString<Data>(z.readBytes().decodeToString())
                // Hanya nama berkas yang dipakai, sehingga isi zip tidak bisa menulis ke folder lain.
                else if (e.name.startsWith("foto/") && !e.isDirectory) File(sementara, File(e.name).name).outputStream().use { z.copyTo(it) }
            }
        }
        val d = isi ?: error("Ini bukan cadangan Clue")
        sementara.listFiles()?.forEach { it.copyTo(File(folderFoto(c), it.name), overwrite = true) }
        // Izin berkas cadangan hanya berlaku di ponsel yang memilihnya.
        ubah(c) { x -> d.copy(setelan = d.setelan.copy(cadanganUri = x.setelan.cadanganUri, cadanganTerakhir = x.setelan.cadanganTerakhir, cadanganGagal = x.setelan.cadanganGagal)) }
    }
}
