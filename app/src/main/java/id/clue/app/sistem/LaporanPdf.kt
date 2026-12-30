package id.clue.app.sistem

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import id.clue.app.R
import id.clue.app.data.*
import java.io.OutputStream
import java.time.LocalDate

/** Kertas tujuan. Berkas PDF saat dipakai, gambar biasa saat diuji. */
interface Kertas { fun mulai(nomor: Int): Canvas; fun selesai() }
class KertasPdf : Kertas {
    val pdf = PdfDocument(); private var hal: PdfDocument.Page? = null
    override fun mulai(nomor: Int): Canvas = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, nomor).create()).also { hal = it }.canvas
    override fun selesai() { pdf.finishPage(hal) }
}

/** Menggambar laporan di kertas A4. Teksnya tetap teks, jadi bisa dicari dan disalin. */
class LaporanPdf(private val c: Context, private val l: Laporan, private val d: Data, private val pilihan: Set<Bagian>) {
    private val lebar = 595; private val tinggi = 842; private val tepi = 44f; private val kanan = lebar - tepi
    private val hitam = 0xFF111114.toInt(); private val abu = 0xFF5F6068.toInt(); private val biru = 0xFF0F52F0.toInt(); private val hijau = 0xFF1D7F37.toInt(); private val garis = 0xFFDADCE2.toInt()
    private val biasa = ResourcesCompat.getFont(c, R.font.inter_regular); private val tebal = ResourcesCompat.getFont(c, R.font.inter_semibold)
    private lateinit var kertas: Kertas; private var kanvas: Canvas? = null; private var nomor = 0; private var y = 0f
    private val k: Canvas get() = kanvas!!

    private fun kuas(u: Float, w: Int = hitam, b: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = u; color = w; typeface = if (b) tebal else biasa }
    private fun baru() { tutup(); nomor++; kanvas = kertas.mulai(nomor); y = tepi }
    private fun tutup() { kanvas?.let { val p = kuas(9f, abu); k.drawText("Clue, ${l.judulRentang}", tepi, tinggi - 24f, p); val t = "Halaman $nomor"; k.drawText(t, kanan - p.measureText(t), tinggi - 24f, p); kertas.selesai() }; kanvas = null }
    private fun butuh(t: Float): Boolean = if (y + t > tinggi - 50) { baru(); true } else false
    private fun kananTeks(t: String, x: Float, dasar: Float, p: TextPaint) = k.drawText(t, x - p.measureText(t), dasar, p)
    private fun potong(t: String, p: TextPaint, w: Float) = android.text.TextUtils.ellipsize(t, p, w, android.text.TextUtils.TruncateAt.END).toString()
    private fun batas() = k.drawLine(tepi, y, kanan, y, Paint().apply { color = garis; strokeWidth = .6f })
    private fun bab(t: String) { if (y + 74 > tinggi - 50) baru() else y += 18; k.drawText(t, tepi, y + 14, kuas(15f, hitam, true)); y += 24 }

    private fun baris(kiri: String, nilai: String, ket: String? = null, warna: Int = hitam, b: Boolean = false) {
        val t = if (ket != null) 32f else 21f; butuh(t)
        val pn = kuas(10.5f, warna, b); val pk = kuas(10.5f, hitam, b)
        k.drawText(potong(kiri, pk, kanan - tepi - pn.measureText(nilai) - 16), tepi, y + 14, pk); kananTeks(nilai, kanan, y + 14, pn)
        if (ket != null) { val p = kuas(9f, abu); k.drawText(potong(ket, p, kanan - tepi), tepi, y + 26, p) }
        y += t; batas()
    }

    private fun batang(isi: List<Pair<String, Long>>) { val maks = isi.maxOf { it.second }.coerceAtLeast(1); val total = isi.sumOf { it.second }.coerceAtLeast(1)
        isi.forEach { (n, j) -> butuh(31f); val p = kuas(10.5f); k.drawText(n, tepi, y + 12, p); kananTeks("${rupiah(j)}  (${j * 100 / total}%)", kanan, y + 12, p)
            k.drawRoundRect(RectF(tepi, y + 18, tepi + maxOf(4f, (kanan - tepi) * j / maks), y + 23), 2.5f, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = biru }); y += 31 } }

    private fun paragraf(t: String, w: Int = hitam) { val p = kuas(10.5f, w)
        val s = StaticLayout.Builder.obtain(t, 0, t.length, p, (kanan - tepi).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        // Digambar per baris supaya jawaban yang panjang bisa menyambung ke halaman berikutnya.
        for (i in 0 until s.lineCount) { val h = (s.getLineBottom(i) - s.getLineTop(i)).toFloat(); butuh(h); k.drawText(t.substring(s.getLineStart(i), s.getLineEnd(i)).trimEnd(), tepi, y + s.getLineBaseline(i) - s.getLineTop(i), p); y += h } }

    fun tulis(o: OutputStream) { val p = KertasPdf(); try { gambar(p); p.pdf.writeTo(o) } finally { p.pdf.close() } }

    fun gambar(ke: Kertas) {
        kertas = ke; nomor = 0; baru()
        k.drawText("Laporan Clue", tepi, y + 24, kuas(26f, hitam, true)); y += 40
        k.drawText(l.judulRentang, tepi, y + 8, kuas(12f, abu)); y += 18
        k.drawText("Dibuat ${LocalDate.now().lengkap()}, dari yang dicatat di Clue", tepi, y + 6, kuas(9.5f, abu)); y += 16
        Bagian.entries.filter { it in pilihan }.forEach { when (it) {
            Bagian.RANGKUMAN -> rangkuman(); Bagian.KEUANGAN -> keuangan(); Bagian.DOMPET -> dompet(); Bagian.RUTIN -> rutin()
            Bagian.PENGINGAT -> pengingat(); Bagian.CATATAN -> catatan(); Bagian.HARIAN -> harian()
        } }
        tutup()
    }

    private fun rangkuman() {
        y += 8; butuh(64f)
        k.drawRoundRect(RectF(tepi, y, kanan, y + 58), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F4FC.toInt() })
        listOf(Triple("Uang masuk", rupiah(l.masuk), hijau), Triple("Uang keluar", rupiah(l.keluar), hitam), Triple("Selisih", rupiah(l.selisih), hitam)).forEachIndexed { i, (a, n, w) -> val x = tepi + 14 + i * (kanan - tepi) / 3; k.drawText(a, x, y + 21, kuas(10f, abu)); k.drawText(n, x, y + 42, kuas(15f, w, true)) }
        y += 66
        baris("Total uang pada ${l.sampai.lengkap()}", rupiah(l.saldoAkhir.sumOf { it.second })); baris("Pengingat selesai", "${l.selesai.size}"); baris("Pengingat belum selesai", "${l.belum.size}"); baris("Catatan dibuat atau diubah", "${l.catatan.size}")
        if (l.keluarPerKategori.isNotEmpty()) { bab("Pengeluaran per kategori"); batang(l.keluarPerKategori) }
        if (l.masukPerKategori.isNotEmpty()) { bab("Pemasukan per kategori"); batang(l.masukPerKategori) }
    }

    private fun keuangan() { bab("Transaksi"); if (l.transaksi.isEmpty()) paragraf("Tidak ada transaksi pada rentang ini.", abu) else tabel() }

    private fun dompet() {
        bab("Saldo dompet pada ${l.sampai.lengkap()}"); l.saldoAkhir.forEach { (n, s) -> baris(n, rupiah(s)) }; baris("Total", rupiah(l.saldoAkhir.sumOf { it.second }), b = true)
        if (l.tabungan.isNotEmpty()) { bab("Tabungan saat ini"); l.tabungan.forEach { t -> baris(t.nama, "${rupiah(t.terkumpul)} dari ${rupiah(t.target)}" + if (t.target > 0) " (${t.terkumpul * 100 / t.target}%)" else "") } }
    }

    private fun rutin() { bab("Keuangan rutin saat ini"); if (l.rutin.isEmpty()) paragraf("Belum ada yang rutin.", abu)
        l.rutin.forEach { baris(it.nama, (if (it.masuk) "+" else "−") + rupiah(it.jumlah), "${if (it.ulang == Ulang.TIDAK) "Sekali" else it.ulang.label}, berikutnya ${it.berikut.hari().lengkap()}", if (it.masuk) hijau else hitam) } }

    private fun catatan() { bab("Catatan"); if (l.catatan.isEmpty()) paragraf("Tidak ada catatan pada rentang ini.", abu)
        l.catatan.forEach { x -> butuh(40f); val p = kuas(9f, abu); val t = x.diubah.hari().lengkap(); kananTeks(t, kanan, y + 14, p); val b = kuas(11f, hitam, true); k.drawText(potong(x.judul, b, kanan - tepi - p.measureText(t) - 14), tepi, y + 14, b); y += 21
            if (x.isi.isNotBlank()) paragraf(x.isi); x.butir.forEach { paragraf((if (it.selesai) "[x] " else "[  ] ") + it.teks) }; y += 8 } }

    private fun tabel() {
        val kolom = listOf(tepi, tepi + 74, tepi + 238, tepi + 348)
        fun kepala() { val p = kuas(9f, abu, true); listOf("Tanggal", "Untuk", "Kategori", "Dompet").forEachIndexed { i, t -> k.drawText(t, kolom[i], y + 11, p) }; kananTeks("Jumlah", kanan, y + 11, p); y += 17; batas() }
        kepala()
        l.transaksi.forEach { t ->
            if (butuh(19f)) kepala()
            val p = kuas(9.5f); val nama = { id: Long? -> d.dompet.firstOrNull { it.id == id }?.nama ?: "Dompet" }
            val dompet = if (t.jenis == JenisUang.PINDAH) "${nama(t.dompet)} ke ${nama(t.keDompet)}" else nama(t.dompet)
            k.drawText(t.waktu.hari().let { "${it.dayOfMonth} ${namaBulan[it.monthValue - 1].take(3)} ${it.year}" }, kolom[0], y + 13, p)
            k.drawText(potong(t.nama, p, 156f), kolom[1], y + 13, p); k.drawText(potong(t.kategori, p, 104f), kolom[2], y + 13, p); k.drawText(potong(dompet, p, 82f), kolom[3], y + 13, p)
            val masuk = t.masukDompet(); kananTeks(if (t.jenis == JenisUang.PINDAH) rupiah(t.jumlah) else (if (masuk) "+" else "−") + rupiah(kotlin.math.abs(t.jumlah)), kanan, y + 13, kuas(9.5f, if (masuk) hijau else hitam)); y += 19; batas()
        }
    }

    private fun pengingat() {
        bab("Pengingat yang selesai (${l.selesai.size})"); if (l.selesai.isEmpty()) paragraf("Tidak ada.", abu)
        l.selesai.forEach { baris(it.judul, it.selesaiPada!!.let { w -> "${w.hari().pendek()}, ${w.jam()}" }, it.alasan.ifBlank { null }) }
        if (l.belum.isNotEmpty()) { bab("Belum selesai (${l.belum.size})"); l.belum.forEach { baris(it.judul, it.waktu!!.let { w -> "${w.hari().pendek()}, ${w.jam()}" }, listOf(it.tingkat.label, it.alasan).filter(String::isNotBlank).joinToString(", ")) } }
    }

    private fun harian() {
        bab("Catatan harian"); if (l.harian.isEmpty()) paragraf("Tidak ada catatan pada rentang ini.", abu)
        val tanya = listOf("Yang terjadi", "Diingat besok", "Letak barang")
        l.harian.forEach { h -> butuh(40f); k.drawText(LocalDate.ofEpochDay(h.tanggal).let { "${it.panjang()} ${it.year}" }, tepi, y + 14, kuas(11f, hitam, true)); y += 21
            h.jawaban.forEachIndexed { i, j -> if (j.isNotBlank()) paragraf("${tanya.getOrElse(i) { "Catatan" }}: $j") }; y += 8 }
    }
}
