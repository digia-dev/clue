package id.clue.app.ui

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import id.clue.app.data.*
import id.clue.app.sistem.LaporanPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

private val rentang = listOf("Hari ini", "7 hari", "Bulan ini", "Bulan lalu", "Tahun ini", "Pilih sendiri")

@Composable
fun HalamanLaporan(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val lingkup = rememberCoroutineScope(); val hari = LocalDate.now()
    var pilih by remember { mutableIntStateOf(2) }
    var dari by remember { mutableStateOf(hari.withDayOfMonth(1)) }; var sampai by remember { mutableStateOf(hari) }
    var pilihan by remember { mutableStateOf(setOf(Bagian.RANGKUMAN, Bagian.KEUANGAN, Bagian.DOMPET)) }
    val l = remember(d, dari, sampai) { Laporan(d, dari, sampai) }
    val ada = pilihan.isNotEmpty()
    fun setel(i: Int) { pilih = i; when (i) {
        0 -> { dari = hari; sampai = hari }; 1 -> { dari = hari.minusDays(6); sampai = hari }; 2 -> { dari = hari.withDayOfMonth(1); sampai = hari }
        3 -> { dari = hari.withDayOfMonth(1).minusMonths(1); sampai = hari.withDayOfMonth(1).minusDays(1) }; 4 -> { dari = hari.withDayOfYear(1); sampai = hari }
    } }
    val simpan = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> if (u != null) lingkup.launch {
        val h = withContext(Dispatchers.IO) { runCatching { k.contentResolver.openOutputStream(u, "wt")!!.use { LaporanPdf(k, l, d, pilihan).tulis(it) } } }
        nav.pesan = if (h.isSuccess) Pesan("PDF tersimpan", "Buka") { runCatching { k.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { nav.pesan = Pesan("Tidak ada aplikasi pembaca PDF") } } else Pesan("PDF gagal disimpan. Coba tempat lain") } }
    fun bagikan() { lingkup.launch {
        val f = withContext(Dispatchers.IO) { runCatching { File(File(k.cacheDir, "laporan").apply { mkdirs() }, l.namaBerkas).also { f -> f.outputStream().use { LaporanPdf(k, l, d, pilihan).tulis(it) } } } }.getOrNull()
        if (f == null) { nav.pesan = Pesan("PDF gagal dibuat"); return@launch }
        val u = FileProvider.getUriForFile(k, "${k.packageName}.berkas", f)
        k.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(l.namaBerkas, u) }, "Bagikan laporan"))
    } }
    Halaman("Laporan", kembali = "Kembali") {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { rentang.forEachIndexed { i, t ->
                Box(Modifier.ketuk { setel(i) }.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(if (i == pilih) c.biru else c.kartu).padding(horizontal = 16.dp), Alignment.Center) { T(t, 15, B6, if (i == pilih) Color.White else c.teks) } } }
            Spacer(Modifier.height(14.dp))
            Kartu {
                Baris("Dari", nilai = dari.pendek(), panah = true) { nav.pilihTanggal("Dari", dari) { pilih = 5; dari = it; if (sampai < it) sampai = it } }; Pemisah()
                Baris("Sampai", nilai = sampai.pendek(), panah = true) { nav.pilihTanggal("Sampai", sampai) { pilih = 5; sampai = it; if (dari > it) dari = it } }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) { Box(Modifier.weight(1f)) { Label("Isi laporan") }
                val semua = pilihan.size == Bagian.entries.size
                T(if (semua) "Kosongkan" else "Pilih semua", 15, B5, c.biru, Modifier.ketuk { pilihan = if (semua) emptySet() else Bagian.entries.toSet() }.padding(16.dp, 8.dp)) }
            Kartu { Bagian.entries.forEachIndexed { i, b -> if (i > 0) Pemisah(58.dp)
                val (ikon, warna) = when (b) { Bagian.RANGKUMAN -> Ikon.BENDERA to c.biru; Bagian.KEUANGAN -> Ikon.TUNAI to c.hijau; Bagian.DOMPET -> Ikon.KARTU to c.toska; Bagian.RUTIN -> Ikon.ULANG to c.abu; Bagian.PENGINGAT -> Ikon.LONCENG to c.merah; Bagian.CATATAN -> Ikon.CATATAN to c.kuning; Bagian.HARIAN -> Ikon.BULAN to c.nila }
                Baris(b.label, l.jumlah(b), ikon = ikon, warnaIkon = warna, belakang = { Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (b in pilihan) c.biru else c.isi), Alignment.Center) { if (b in pilihan) Gambar(Ikon.CENTANG, Color.White, 16.dp, 3f, Modifier.semantics { contentDescription = "Dipilih" }) } }) { pilihan = if (b in pilihan) pilihan - b else pilihan + b }
            } }
            Spacer(Modifier.height(16.dp))
            Tombol("Simpan PDF", Modifier.fillMaxWidth(), Ikon.TURUN, aktif = ada) { simpan.launch(l.namaBerkas) }
            Spacer(Modifier.height(10.dp)); Tombol("Bagikan PDF", Modifier.fillMaxWidth(), kedua = true, aktif = ada) { bagikan() }
            if (Bagian.RANGKUMAN in pilihan) {
                Judul("Ringkasan")
                Kartu { Column(Modifier.padding(16.dp)) { T(l.judulRentang, 14, warna = c.teks2)
                    Row(Modifier.padding(top = 10.dp)) { Column(Modifier.weight(1f)) { T("Masuk", 14, warna = c.teks2); T(rupiah(l.masuk), 18, B6, c.masuk) }; Column(Modifier.weight(1f)) { T("Keluar", 14, warna = c.teks2); T(rupiah(l.keluar), 18, B6) } }
                    Spacer(Modifier.height(10.dp)); T("Selisih", 14, warna = c.teks2); T(rupiah(l.selisih), 26, B7, if (l.selisih < 0) c.merahTeks else c.teks) } }
                if (l.keluarPerKategori.isNotEmpty()) { Judul("Pengeluaran per kategori"); Kartu { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) { l.keluarPerKategori.forEach { (n, j) -> Column { Row { T(n, 15, modifier = Modifier.weight(1f)); T(rupiah(j), 15) }; Spacer(Modifier.height(6.dp)); Batang(j.toFloat() / l.keluarPerKategori[0].second, c.biru) } } } } }
            }
        }
    }
}
