package id.clue.app.data

import java.time.LocalDate

/** Bagian laporan yang bisa dipilih satu per satu. */
enum class Bagian(val label: String) {
    RANGKUMAN("Rangkuman"), KEUANGAN("Transaksi keuangan"), DOMPET("Dompet dan tabungan"), RUTIN("Keuangan rutin"), PENGINGAT("Pengingat"), CATATAN("Catatan"), HARIAN("Catatan harian"),
}

/** Isi laporan untuk satu rentang tanggal, termasuk hari pertama dan terakhir. */
class Laporan(d: Data, val dari: LocalDate, val sampai: LocalDate) {
    val transaksi = d.transaksi.filter { it.waktu.hari() in dari..sampai }.sortedBy { it.waktu }
    val masuk = transaksi.filter { it.jenis == JenisUang.MASUK }.sumOf { it.jumlah }
    val keluar = transaksi.filter { it.jenis == JenisUang.KELUAR }.sumOf { it.jumlah }
    val selisih = masuk - keluar
    private fun per(j: JenisUang) = transaksi.filter { it.jenis == j }.groupBy { it.kategori }.map { it.key to it.value.sumOf(Transaksi::jumlah) }.sortedByDescending { it.second }
    val keluarPerKategori = per(JenisUang.KELUAR)
    val masukPerKategori = per(JenisUang.MASUK)
    /** Saldo tiap dompet pada akhir hari terakhir. */
    val saldoAkhir = d.copy(transaksi = d.transaksi.filter { it.waktu.hari() <= sampai }).let { x -> x.dompet.map { it.nama to x.saldo(it.id) } }
    val tabungan = d.tabungan
    val rutin = d.uangRutin.sortedBy { it.berikut }
    val catatan = d.catatan.filter { it.diubah.hari() in dari..sampai }.sortedBy { it.diubah }
    val selesai = d.pengingat.filter { it.selesaiPada != null && it.selesaiPada.hari() in dari..sampai }.sortedBy { it.selesaiPada }
    val belum = d.pengingat.filter { it.selesaiPada == null && it.waktu != null && it.waktu.hari() in dari..sampai }.sortedBy { it.waktu }
    val harian = d.harian.filter { LocalDate.ofEpochDay(it.tanggal) in dari..sampai && it.jawaban.any(String::isNotBlank) }.sortedBy { it.tanggal }
    val judulRentang = if (dari == sampai) "${dari.lengkap()}" else "${dari.lengkap()} sampai ${sampai.lengkap()}"
    val namaBerkas = "laporan-clue-$dari-$sampai.pdf"
}

/** Keterangan singkat jumlah isi tiap bagian. */
fun Laporan.jumlah(b: Bagian) = when (b) {
    Bagian.RANGKUMAN -> "Masuk, keluar, dan hal penting"
    Bagian.KEUANGAN -> "${transaksi.size} transaksi"
    Bagian.DOMPET -> "${saldoAkhir.size} dompet, ${tabungan.size} tabungan"
    Bagian.RUTIN -> "${rutin.size} yang rutin"
    Bagian.PENGINGAT -> "${selesai.size} selesai, ${belum.size} belum"
    Bagian.CATATAN -> "${catatan.size} catatan"
    Bagian.HARIAN -> "${harian.size} hari terisi"
}

fun LocalDate.lengkap() = "$dayOfMonth ${namaBulan[monthValue - 1]} $year"
fun Transaksi.masukDompet() = jenis == JenisUang.MASUK || jenis == JenisUang.SESUAI && jumlah > 0
