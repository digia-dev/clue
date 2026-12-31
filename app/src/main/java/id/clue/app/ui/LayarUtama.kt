package id.clue.app.ui

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.Gudang
import id.clue.app.sistem.Kabar
import java.time.LocalDate

private val BAWAH = 110.dp

/** Menandai selesai, dengan kesempatan mengurungkan. Untuk tagihan, nominalnya diperiksa dulu. */
fun Nav.selesai(k: Context, p: Pengingat) {
    val r = Gudang.kini.uangRutin.firstOrNull { it.id == p.tagihan }
    if (r == null) beres(k, p, null) else tanyaNominal(if (r.masuk) "${r.nama} masuk" else "Bayar ${r.nama}", r) { beres(k, p, it) }
}
private fun Nav.beres(k: Context, p: Pengingat, nominal: Long?) {
    Gudang.ubah(k) { it.selesaikanIngat(p.id, System.currentTimeMillis(), nominal) }
    Kabar.tutup(k, p.id)
    pesan = Pesan(if (nominal != null) "${p.judul}: ${rupiah(nominal)} dicatat" else "Selesai: ${p.judul}", "Urungkan") { Gudang.ubah(k) { it.urungkan() } }
}

/** Nominal bisa berbeda tiap kali, misalnya listrik. */
fun Nav.tanyaNominal(judul: String, r: UangRutin, simpan: (Long) -> Unit) {
    lembar = {
        var n by remember { mutableLongStateOf(r.jumlah) }
        JudulLembar(judul, "Simpan") { if (n > 0) { lembar = null; simpan(n) } }
        T("Ubah kalau nominalnya berbeda kali ini.", 15, warna = c.teks2)
        KolomUang(n, "Nominal", Modifier.fillMaxWidth().padding(vertical = 22.dp), 34, B7, androidx.compose.ui.text.style.TextAlign.Center) { n = it }
        Tombol("Simpan ${rupiah(n)}", Modifier.fillMaxWidth(), aktif = n > 0) { lembar = null; simpan(n) }
    }
}

fun Nav.tunda(k: Context, p: Pengingat) {
    val kini = System.currentTimeMillis()
    val d = Gudang.kini
    val w = listOf(kini + 3_600_000, Mesin.nantiMalam(d, kini), Mesin.besokPagi(d, kini))
    pilih("Ingatkan lagi", listOf("1 jam lagi, ${w[0].jam()}", "Nanti, ${w[1].akrab()}", "Besok pagi, ${w[2].jam()}", "Pilih hari dan jam"), -1) { i ->
        fun simpan(t: Long) { Gudang.ubah(k) { it.tunda(p.id, t) }; Kabar.tutup(k, p.id); pesan = Pesan("Diingatkan lagi ${t.akrab()}") }
        if (i < 3) simpan(w[i]) else pilihWaktu(p.waktu) { simpan(it) }
    }
}

fun Nav.pilihWaktu(awal: Long?, hasil: (Long) -> Unit) =
    pilihTanggal("Hari", awal?.hari() ?: LocalDate.now()) { h -> pilihJam("Jam", awal?.waktuLokal()?.let { it.hour * 60 + it.minute } ?: 540) { m -> hasil(h.pada(m)) } }

@Composable
fun BarisIngat(p: Pengingat, denganTanggal: Boolean = false) {
    val nav = LocalNav.current; val k = LocalContext.current
    val beres = p.selesaiPada != null
    val tempat = if (p.menungguTempat) Gudang.kini.tempat.firstOrNull { it.id == p.tempat }?.nama else null
    Baris(
        samar(p.judul), listOfNotNull(samar(p.alasan).ifBlank { null }, if (p.ulang != Ulang.TIDAK) p.ulangTeks() else null, tempat?.let { (if (p.saatPergi) "Saat pergi dari " else "Saat tiba di ") + it }).joinToString(". "), coret = beres,
        nilai = p.waktu?.let { if (denganTanggal) it.akrab() else it.jam() },
        warnaNilai = if (!beres && p.waktu != null && p.waktu < System.currentTimeMillis()) c.merahTeks else c.teks2,
        depan = {
            Bulatan(beres, p.tingkat >= Tingkat.PENTING, p.judul) {
                if (beres) Gudang.ubah(k) { it.batalSelesai(p.id, System.currentTimeMillis()) } else nav.selesai(k, p)
            }
            Spacer(Modifier.width(0.dp))
        },
        belakang = { if (p.tingkat >= Tingkat.PENTING && !beres) { Spacer(Modifier.width(8.dp)); Gambar(Ikon.BENDERA, if (p.tingkat == Tingkat.SANGAT) c.merah else c.jingga, 17.dp) } },
    ) { nav.buka(Layar.UbahPengingat(p.id)) }
}

@Composable
fun <X> Daftar(isi: List<X>, kiri: androidx.compose.ui.unit.Dp = 52.dp, baris: @Composable (X) -> Unit) = Kartu(Modifier.animateContentSize()) {
    isi.forEachIndexed { i, x -> baris(x); if (i < isi.lastIndex) Pemisah(kiri) }
}

@Composable
fun Kosong(teks: String, ket: String) = Kartu { Column(Modifier.padding(16.dp, 18.dp)) { T(teks, tebal = B6); T(ket, 15, warna = c.teks2, modifier = Modifier.padding(top = 3.dp)) } }

/** Satu hal utama dan paling banyak tiga berikutnya. Sisanya dilipat, supaya tidak perlu dibaca semua. */
@Composable
fun Beranda(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    val hari = LocalDate.now(); val kini = System.currentTimeMillis()
    val urut = (d.terlewat(hari) + d.padaHari(hari)).filter { it.tingkat != Tingkat.KECIL }
    val utama = urut.firstOrNull { it.waktu!! <= kini && it.tingkat >= Tingkat.PENTING } ?: urut.firstOrNull { it.waktu!! <= kini } ?: urut.firstOrNull()
        ?: d.aktif().filter { it.waktu != null && it.waktu > kini }.minByOrNull { it.waktu!! }
    val lain = (urut + d.halKecil() + d.padaHari(hari.plusDays(1)) + d.aktif().filter { it.menungguTempat }).distinctBy { it.id }.filter { it.id != utama?.id }
    val rapi = d.perluDirapikan()
    val sisa = lain.drop(3)
    var semua by remember { mutableStateOf(false) }
    val masalah = masalahIzin(k)
    Halaman("Apa sekarang?", hari.panjang(), kanan = "Pengaturan", onKanan = { nav.buka(Layar.Pengaturan) }, bawah = BAWAH) {
        item {
            Row(Modifier.fillMaxWidth().ketuk("Cari atau tanya Clue") { nav.buka(Layar.Cari) }.clip(RoundedCornerShape(12.dp)).background(c.isi).padding(horizontal = 12.dp).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                Gambar(Ikon.CARI, c.teks2, 18.dp); Spacer(Modifier.width(9.dp)); T("Cari atau tanya Clue", warna = c.teks2, modifier = Modifier.weight(1f)); Gambar(Ikon.MIKROFON, c.biru, 22.dp)
            }
            Spacer(Modifier.height(14.dp))
        }
        if (masalah.isNotEmpty()) item {
            Kartu(Modifier.padding(bottom = 14.dp)) { Baris("Pengingat bisa tidak berbunyi", if (masalah.size == 1) masalah[0].judul else "${masalah.size} izin perlu dinyalakan", ikon = Ikon.LONCENG, warnaIkon = c.jingga, panah = true) { nav.buka(Layar.AntiLupa) } }
        }
        item {
            if (utama == null) Kosong("Belum ada yang harus diingat", "Ketuk tombol tambah, lalu ucapkan apa saja yang terlintas.")
            else Kartu {
                Column(Modifier.padding(16.dp)) {
                    val telat = utama.waktu!! < kini
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(if (telat) "Terlewat, ${utama.waktu.akrab()}" else "Berikutnya, ${utama.waktu.akrab()}", 16, B6, if (telat) c.merahTeks else c.biru, Modifier.weight(1f))
                        if (utama.tingkat >= Tingkat.PENTING) Cap(utama.tingkat.label)
                    }
                    T(samar(utama.judul), 26, B7, modifier = Modifier.ketuk { nav.buka(Layar.UbahPengingat(utama.id)) }.fillMaxWidth().padding(top = 3.dp))
                    if (utama.alasan.isNotBlank()) T(samar(utama.alasan), 17, warna = c.teks2)
                    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                        Tombol(if (utama.tagihan != null) "Sudah bayar" else "Selesai", Modifier.weight(1f)) { nav.selesai(k, utama) }
                        Tombol("Tunda", Modifier.weight(1f), kedua = true) { nav.tunda(k, utama) }
                    }
                }
            }
        }
        if (d.draf.isNotEmpty()) item {
            Judul("Belum disimpan")
            Daftar(d.draf, 58.dp) { x -> Baris(samar(x.judul()), "Dari ${x.pada.akrab().lowercase()}", ikon = if (x.foto != null) Ikon.FOTO else if (x.cara == CatatActivity.UANG) Ikon.TUNAI else Ikon.PAPAN, warnaIkon = c.jingga, panah = true) {
                nav.pilih("Belum disimpan", listOf("Lanjutkan", "Buang"), -1) { i -> if (i == 0) k.startActivity(CatatActivity.niat(k, x.cara, x.id)) else { Gudang.ubah(k) { it.copy(draf = it.draf.filter { y -> y.id != x.id }) }; nav.pesan = Pesan("Draf dibuang", "Urungkan") { Gudang.ubah(k) { it.simpanDraf(x) } } } }
            } }
        }
        if (d.usulan.isNotEmpty()) item {
            Spacer(Modifier.height(14.dp))
            Kartu { Baris("${d.usulan.size} transaksi perlu diperiksa", "Dari notifikasi ${d.usulan.map { it.asal }.distinct().take(2).joinToString(" dan ")}", ikon = Ikon.TUNAI, warnaIkon = c.hijau, panah = true) { nav.buka(Layar.UsulanUang) } }
        }
        if (lain.isNotEmpty()) item { Judul("Berikutnya"); Daftar(lain.take(3)) { BarisIngat(it, it.waktu?.hari() != hari) } }
        if (sisa.isNotEmpty() || rapi.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Kartu { Baris(if (semua) "Sembunyikan" else "Lihat ${sisa.size + rapi.size} lagi", if (!semua && rapi.isNotEmpty()) "${rapi.size} belum punya waktu" else null, warnaJudul = c.biru, belakang = { Gambar(Ikon.PANAH, c.biru, 18.dp, 2.6f, Modifier.graphicsLayer { rotationZ = if (semua) -90f else 90f }) }) { semua = !semua } }
            }
            if (semua && sisa.isNotEmpty()) item { Spacer(Modifier.height(12.dp)); Daftar(sisa) { BarisIngat(it, it.waktu?.hari() != hari) } }
            if (semua && rapi.isNotEmpty()) item {
                Judul("Perlu dirapikan")
                Daftar(rapi, 58.dp) { p -> Baris(samar(p.judul), "Dicatat ${p.dibuat.hari().akrab().lowercase()}", "Kapan?", Ikon.CATATAN, c.kuning, panah = true) { nav.pilihWaktu(null) { w -> Gudang.ubah(k) { it.simpanPengingat(p.copy(waktu = w), System.currentTimeMillis()) } } } }
            }
        }
        if (d.setelan.kalenderTampil) item { DaftarAcara(1) }
        item {
            Judul("Hari ini")
            Kartu {
                Baris("Uang keluar", nilai = uang(d.keluarPada(hari)), ikon = Ikon.KARTU, warnaIkon = c.jingga, panah = true) { nav.buka(Layar.SemuaTransaksi) }
                Pemisah(58.dp)
                Baris("Tinjauan malam", nilai = if (d.malamDiisi >= hari.toEpochDay()) "Sudah" else "Belum", ikon = Ikon.BULAN, warnaIkon = c.nila, panah = true) { nav.buka(Layar.Malam) }
            }
        }
    }
}

@Composable
fun HalamanPengingat(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    var bagian by remember { mutableIntStateOf(0) }
    val hari = LocalDate.now()
    val kelompok: List<Pair<String, List<Pengingat>>> = when (bagian) {
        0 -> buildList {
            add("Terlewat" to d.terlewat(hari)); add("Hari ini" to d.padaHari(hari)); add("Besok" to d.padaHari(hari.plusDays(1)))
            d.aktif().filter { it.waktu != null && it.waktu.hari() > hari.plusDays(1) }.sortedBy { it.waktu }
                .groupBy { val h = it.waktu!!.hari(); if (h <= hari.plusDays(6)) "Minggu ini" else namaBulan[h.monthValue - 1] + if (h.year != hari.year) " ${h.year}" else "" }.forEach { add(it.key to it.value) }
            add("Menunggu tempat" to d.aktif().filter { it.menungguTempat && it.waktu == null }); add("Tanpa waktu" to d.aktif().filter { it.waktu == null && !it.menungguTempat })
        }
        1 -> d.aktif().filter { it.ulang != Ulang.TIDAK }.sortedBy { it.waktu }.groupBy { it.ulang }.toSortedMap().map { "Setiap " + mapOf(Ulang.HARIAN to "hari", Ulang.MINGGUAN to "minggu", Ulang.BULANAN to "bulan", Ulang.TAHUNAN to "tahun")[it.key] to it.value }
        else -> d.pengingat.filter { it.selesaiPada != null }.sortedByDescending { it.selesaiPada }.take(200).groupBy { it.selesaiPada!!.hari().akrab() }.map { it.key to it.value }
    }.filter { it.second.isNotEmpty() }
    Halaman("Pengingat", kanan = if (bagian == 2) null else "Tambah", onKanan = { nav.buka(Layar.UbahPengingat(0)) }, bawah = BAWAH) {
        item { Segmen(listOf("Aktif", "Rutin", "Selesai"), bagian) { bagian = it } }
        if (kelompok.isEmpty()) item {
            Spacer(Modifier.height(18.dp))
            when (bagian) {
                0 -> Kosong("Belum ada pengingat", "Contoh: \"besok jam 8 perpanjang SIM\".")
                1 -> Kosong("Belum ada yang rutin", "Pengingat yang berulang, seperti minum vitamin tiap hari, muncul di sini.")
                else -> Kosong("Belum ada yang selesai", "Yang sudah Anda tandai selesai muncul di sini.")
            }
        }
        items(kelompok, key = { it.first }) { (j, isi) -> Column(Modifier.animateItem()) { Judul(j); Daftar(isi) { BarisIngat(it, denganTanggal = j != "Hari ini" && j != "Besok" && bagian != 2) } } }
        if (bagian == 2 && kelompok.isNotEmpty()) item {
            Spacer(Modifier.height(20.dp))
            Tombol("Hapus semua yang selesai", Modifier.fillMaxWidth(), kedua = true, warna = c.merahTeks) {
                nav.yakin("Hapus riwayat?", "Semua pengingat yang sudah selesai akan dihapus dan tidak bisa dikembalikan.", "Hapus") { Gudang.ubah(k) { x -> x.copy(pengingat = x.pengingat.filter { it.selesaiPada == null }) } }
            }
        }
    }
}

/* ---------- Keuangan ---------- */

@Composable
fun HalamanUang(d: Data) {
    val nav = LocalNav.current
    val b = nav.bagianUang
    val kanan = listOf("Catat", "Tambah Dompet", "Tambah Tabungan", "Tambah Rutin")[b]
    Halaman("Keuangan", kanan = kanan, onKanan = { if (b == 2) nav.tabunganBaru() else nav.buka(listOf(Layar.UbahUang(0), Layar.UbahDompet(0), Layar.UbahTabungan(0), Layar.UbahRutin(0))[b]) }, bawah = BAWAH, tombol = {
        val k = LocalContext.current; val tutup = d.setelan.sembunyiUang
        Box(Modifier.size(48.dp).ketuk(if (tutup) "Tampilkan nominal" else "Sembunyikan nominal") { Gudang.ubah(k) { it.copy(setelan = it.setelan.copy(sembunyiUang = !tutup)) } }, Alignment.Center) { Gambar(Ikon.MATA, if (tutup) c.teks2 else c.biru, 24.dp) }
        Spacer(Modifier.width(8.dp))
    }) {
        item { Segmen(listOf("Ringkasan", "Dompet", "Tabungan", "Rutin"), b) { nav.bagianUang = it }; Spacer(Modifier.height(14.dp)) }
        when (b) {
            0 -> item { RingkasanUang(d) }
            1 -> item { DaftarDompet(d) }
            2 -> item { DaftarTabungan(d) }
            else -> item { DaftarRutin(d) }
        }
    }
}

@Composable
private fun DuaAngka(a: String, na: String, b: String, nb: String, wa: Color = c.teks) = Row(Modifier.padding(top = 12.dp)) {
    Column(Modifier.weight(1f)) { T(a, 14, warna = c.teks2); T(na, 17, B6, wa) }
    Column(Modifier.weight(1f)) { T(b, 14, warna = c.teks2); T(nb, 17, B6) }
}

@Composable
fun BarisTransaksi(d: Data, t: Transaksi) {
    val nav = LocalNav.current
    val masuk = t.jenis == JenisUang.MASUK || t.jenis == JenisUang.SESUAI && t.jumlah > 0
    val (ikon, warna) = kategoriTampil(if (t.jenis == JenisUang.PINDAH) "Pindah" else t.kategori, t.jenis == JenisUang.MASUK)
    val dompet = d.dompet.firstOrNull { it.id == t.dompet }?.nama ?: "Dompet"
    val ket = if (t.jenis == JenisUang.PINDAH) "$dompet ke ${d.dompet.firstOrNull { it.id == t.keDompet }?.nama ?: "dompet"}" else dompet
    Baris(t.nama, "${t.waktu.hari().akrab()}, $ket", if (t.jenis == JenisUang.PINDAH) uang(t.jumlah) else (if (masuk) "+" else "−") + uang(kotlin.math.abs(t.jumlah)), ikon, warna, true, warnaNilai = if (masuk) c.masuk else c.teks) { nav.buka(Layar.UbahUang(t.id)) }
}

@Composable
private fun RingkasanUang(d: Data) = Column {
    val nav = LocalNav.current; val hari = LocalDate.now()
    val bulan = d.transaksi.filter { it.waktu.hari().let { h -> h.year == hari.year && h.monthValue == hari.monthValue } }
    val keluar = bulan.filter { it.jenis == JenisUang.KELUAR }; val masuk = bulan.filter { it.jenis == JenisUang.MASUK }.sumOf { it.jumlah }
    Kartu { Column(Modifier.padding(16.dp)) {
        T("Bebas dipakai", 15, warna = c.teks2); T(uang(d.bebas), 34, B7, if (d.bebas < 0) c.merahTeks else c.teks)
        Spacer(Modifier.height(10.dp)); Pemisah(0.dp)
        DuaAngka("Total uang", uang(d.totalUang), "Disisihkan", uang(d.disisihkan))
        DuaAngka("Masuk ${namaBulan[hari.monthValue - 1]}", uang(masuk), "Keluar ${namaBulan[hari.monthValue - 1]}", uang(keluar.sumOf { it.jumlah }), c.masuk)
    } }
    if (d.dompet.all { d.saldo(it.id) == 0L } && d.transaksi.isEmpty()) {
        Spacer(Modifier.height(14.dp))
        Kartu { Baris("Isi saldo dompet dulu", "Supaya sisa uang Anda dihitung dengan benar.", ikon = Ikon.TUNAI, warnaIkon = c.hijau, panah = true) { nav.bagianUang = 1 } }
    }
    if (d.usulan.isNotEmpty()) { Spacer(Modifier.height(12.dp)); Kartu { Baris("${d.usulan.size} transaksi perlu diperiksa", "Dari notifikasi bank dan dompet digital", ikon = Ikon.TUNAI, warnaIkon = c.hijau, panah = true) { nav.buka(Layar.UsulanUang) } } }
    Spacer(Modifier.height(12.dp))
    Kartu { Baris("Laporan", "Pilih rentang, lalu simpan sebagai PDF", ikon = Ikon.CATATAN, warnaIkon = c.nila, panah = true) { nav.buka(Layar.Laporan) } }
    Judul("Dompet", "${d.dompet.size} dompet") { nav.bagianUang = 1 }
    d.dompet.take(6).chunked(2).forEach { baris ->
        Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
            baris.forEach { w ->
                Row(Modifier.weight(1f).ketuk { nav.buka(Layar.RincianDompet(w.id)) }.clip(RoundedCornerShape(12.dp)).background(c.kartu).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Lencana(ikonDompet(w.ikon), Color(w.warna), true, 34.dp); Spacer(Modifier.width(10.dp))
                    Column { T(w.nama, 14, warna = c.teks2, maks = 1); T(uang(d.saldo(w.id)), 15, B6, maks = 1) }
                }
            }
            if (baris.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    if (d.tabungan.isNotEmpty()) {
        Judul("Tabungan", "Lihat Semua") { nav.bagianUang = 2 }
        Kartu { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            d.tabungan.take(4).forEach { t -> val b = if (t.target > 0) t.terkumpul.toFloat() / t.target else 0f
                Column { Row { T(t.nama, 15, modifier = Modifier.weight(1f)); T("${(b * 100).toInt()}%", 15, warna = c.teks2) }; Spacer(Modifier.height(6.dp)); Batang(b, Color(t.warna)) } }
        } }
    }
    val per = keluar.groupBy { it.kategori }.mapValues { it.value.sumOf(Transaksi::jumlah) } + d.batasBelanja.keys.filter { x -> keluar.none { it.kategori == x } }.associateWith { 0L }
    Judul("Pengeluaran ${namaBulan[hari.monthValue - 1]}", "Atur batas") { nav.buka(Layar.KategoriAtur) }
    if (per.isEmpty()) Kosong("Belum ada pengeluaran", "Ketuk Atur batas untuk membuat kategori dan batas belanja sebulan.")
    else Kartu { Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
        val besar = per.values.max().coerceAtLeast(1)
        per.toList().sortedByDescending { it.second }.forEach { (n, j) ->
            val batas = d.batasBelanja[n] ?: 0
            Column {
                Row { T(n, 16, modifier = Modifier.weight(1f)); T(uang(j), 16, if (batas in 1..j) B6 else B4, if (batas in 1..j) c.merahTeks else c.teks) }
                Spacer(Modifier.height(6.dp)); Batang(j.toFloat() / if (batas > 0) batas else besar, if (batas == 0L) c.biru else if (j >= batas) c.merah else if (j >= batas * 8 / 10) c.jingga else c.hijau)
                if (batas > 0) T(if (j >= batas) "Lewat ${uang(j - batas)} dari batas ${uang(batas)}" else "Sisa ${uang(batas - j)} dari ${uang(batas)}", 15, warna = if (j >= batas) c.merahTeks else c.teks2, modifier = Modifier.padding(top = 5.dp))
            }
        }
    } }
    Judul("Transaksi", if (d.transaksi.isNotEmpty()) "Lihat Semua" else null) { nav.buka(Layar.SemuaTransaksi) }
    if (d.transaksi.isEmpty()) Kosong("Belum ada transaksi", "Contoh: \"kopi 20 ribu pakai gopay\".") else Daftar(d.transaksi.take(8), 64.dp) { BarisTransaksi(d, it) }
}

@Composable
fun SemuaTransaksi(d: Data, dompet: Long? = null) {
    val nav = LocalNav.current; val k = LocalContext.current
    val w = d.dompet.firstOrNull { it.id == dompet }
    val isi = d.transaksi.filter { dompet == null || it.dompet == dompet || it.keDompet == dompet }.groupBy { it.waktu.hari() }.toList()
    Halaman(w?.nama ?: "Transaksi", w?.let { "Saldo ${uang(d.saldo(it.id))}" }, "Kembali", if (w != null) "Atur" else "Catat", { nav.buka(if (w != null) Layar.UbahDompet(w.id) else Layar.UbahUang(0)) }) {
        if (w != null) item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tombol("Pindahkan uang", Modifier.weight(1f)) { nav.buka(Layar.Pindah) }
                Tombol("Cocokkan saldo", Modifier.weight(1f), kedua = true) { nav.cocokkan(k, w) }
            }
        }
        if (isi.isEmpty()) item { Spacer(Modifier.height(18.dp)); Kosong("Belum ada transaksi", "Uang masuk dan keluar akan muncul di sini.") }
        items(isi, key = { it.first.toEpochDay() }) { (h, t) -> Judul(h.akrab()); Daftar(t, 64.dp) { BarisTransaksi(d, it) } }
    }
}

fun Nav.cocokkan(k: Context, w: Dompet) {
    lembar = {
        var n by remember { mutableLongStateOf(Gudang.kini.saldo(w.id).coerceAtLeast(0)) }
        JudulLembar("Cocokkan ${w.nama}", "Simpan") { Gudang.ubah(k) { it.cocokkan(w.id, n, System.currentTimeMillis()) }; lembar = null; pesan = Pesan("Saldo ${w.nama} sekarang ${rupiah(n)}") }
        T("Tulis saldo yang sebenarnya. Selisihnya dicatat sebagai penyesuaian.", 15, warna = c.teks2)
        KolomUang(n, "Saldo sebenarnya", Modifier.fillMaxWidth().padding(vertical = 22.dp), 34, B7, androidx.compose.ui.text.style.TextAlign.Center, true) { n = it }
    }
}

@Composable
private fun DaftarDompet(d: Data) = Column {
    val nav = LocalNav.current; val k = LocalContext.current
    T("Total semua dompet", 15, warna = c.teks2, modifier = Modifier.padding(start = 4.dp)); T(uang(d.totalUang), 32, B7, modifier = Modifier.padding(start = 4.dp))
    T("Dihitung dari yang Anda catat", 14, warna = c.teks2, modifier = Modifier.padding(start = 4.dp))
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        Tombol("Pindahkan", Modifier.weight(1f), Ikon.TUKAR, aktif = d.dompet.size > 1) { nav.buka(Layar.Pindah) }
        Tombol("Cocokkan", Modifier.weight(1f), kedua = true) { nav.pilih("Cocokkan saldo", d.dompet.map { it.nama }, -1) { nav.cocokkan(k, d.dompet[it]) } }
    }
    val (fisik, digital) = d.dompet.partition { it.jenis == JenisDompet.TUNAI || it.jenis == JenisDompet.BANK }
    listOf("Uang tunai dan bank" to fisik, "Uang elektronik" to digital).filter { it.second.isNotEmpty() }.forEach { (j, isi) ->
        Judul(j)
        Daftar(isi, 64.dp) { w ->
            Baris(w.nama, listOfNotNull(when (w.jenis) { JenisDompet.TUNAI -> "Tunai"; JenisDompet.BANK -> "Rekening"; JenisDompet.DIGITAL -> "Dompet digital"; JenisDompet.KARTU -> "Kartu" }, if (w.id == d.setelan.dompetUtama) "utama" else null, if (!w.dihitung) "tidak dihitung" else null).joinToString(", "),
                uang(d.saldo(w.id)), ikonDompet(w.ikon), Color(w.warna), true, warnaNilai = c.teks) { nav.buka(Layar.RincianDompet(w.id)) }
        }
    }
    Spacer(Modifier.height(14.dp)); TambahLain("Tambah dompet lain") { nav.buka(Layar.UbahDompet(0)) }
}

@Composable
fun TambahLain(teks: String, onClick: () -> Unit) = Kartu { Baris(teks, warnaJudul = c.biru, depan = { Gambar(Ikon.TAMBAH, c.biru, 20.dp); Spacer(Modifier.width(14.dp)) }, onClick = onClick) }

@Composable
private fun DaftarTabungan(d: Data) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val nav = LocalNav.current; val k = LocalContext.current; val hari = LocalDate.now()
    Column(Modifier.padding(start = 4.dp)) { T("Sudah disisihkan", 15, warna = c.teks2); T(uang(d.disisihkan), 32, B7) }
    if (d.tabungan.isEmpty()) {
        Kosong("Belum ada tabungan", "Pilih salah satu di bawah, atau buat sendiri.")
        JenisTabungan.entries.forEach { j -> Kartu { Baris(j.label, when (j) { JenisTabungan.DARURAT -> "Untuk hal yang tidak terduga"; JenisTabungan.LIBURAN -> "Untuk jalan-jalan atau mudik"; JenisTabungan.LAINNYA -> "Beri nama sendiri, contoh: Persalinan" },
            ikon = ikonDompet(j.ikon), warnaIkon = Color(j.warna), bulat = true, panah = true) { nav.buka(Layar.UbahTabungan(0, j)) } } }
    }
    d.tabungan.forEach { t ->
        val b = if (t.target > 0) t.terkumpul.toFloat() / t.target else 0f
        Kartu(Modifier.ketuk { nav.buka(Layar.UbahTabungan(t.id)) }) { Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Lencana(ikonDompet(t.ikon), Color(t.warna), true, 36.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { T(t.nama, 18, B6); if (t.jenisnya() != JenisTabungan.LAINNYA && !t.nama.equals(t.jenisnya().label, true)) T(t.jenisnya().label, 15, warna = c.teks2) }; T("${(b * 100).toInt()}%", 20, B7) }
            Spacer(Modifier.height(12.dp)); Batang(b, Color(t.warna), 9.dp); Spacer(Modifier.height(10.dp))
            T("${uang(t.terkumpul)} dari ${uang(t.target)}", 15)
            val per = t.perBulan(hari)
            T(if (t.terkumpul >= t.target) "Sudah tercapai" else if (per != null) "${uang(per)} per bulan supaya tercapai ${LocalDate.ofEpochDay(t.tenggat!!).let { "${namaBulan[it.monthValue - 1]} ${it.year}" }}" else "Tanpa batas waktu", 14, warna = c.teks2)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Tombol("Sisihkan", Modifier.weight(1f), tinggi = 44.dp) { nav.sisih(k, t, true) }
                Tombol("Pakai", Modifier.weight(1f), kedua = true, tinggi = 44.dp, aktif = t.terkumpul > 0) { nav.sisih(k, t, false) }
            }
        } }
    }
    if (d.tabungan.isNotEmpty()) TambahLain("Tambah tabungan lain") { nav.tabunganBaru() }
    Kaki("Uangnya tetap di dompet Anda. Clue hanya menandainya supaya tidak ikut terpakai.")
}

fun Nav.tabunganBaru() = pilih("Jenis tabungan", JenisTabungan.entries.map { it.label }, -1) { buka(Layar.UbahTabungan(0, JenisTabungan.entries[it])) }

fun Nav.sisih(k: Context, t: Tabungan, tambah: Boolean) {
    lembar = {
        var n by remember { mutableLongStateOf(if (tambah) Kabar.jumlahSisih(t) else 0L) }
        val berlebih = !tambah && n > t.terkumpul
        JudulLembar(if (tambah) "Sisihkan" else "Pakai tabungan", "Simpan") {
            if (n > 0 && !berlebih) { Gudang.ubah(k) { it.sisihkan(t.id, if (tambah) n else -n) }; lembar = null; pesan = Pesan(if (tambah) "${rupiah(n)} disisihkan untuk ${t.nama}" else "${rupiah(n)} dari ${t.nama} sekarang bebas dipakai") }
        }
        T(if (berlebih) "Yang terkumpul hanya ${rupiah(t.terkumpul)}." else if (tambah) "Untuk ${t.nama}." else if (t.kunci) "Tabungan ini dikunci. Yakin mau memakainya sekarang?" else "Dari ${t.nama}.", 15, warna = if (berlebih || !tambah && t.kunci) c.merahTeks else c.teks2)
        KolomUang(n, "Jumlah", Modifier.fillMaxWidth().padding(vertical = 22.dp), 34, B7, androidx.compose.ui.text.style.TextAlign.Center, true) { n = it }
    }
}

@Composable
private fun DaftarRutin(d: Data) = Column {
    val nav = LocalNav.current; val k = LocalContext.current; val kini = System.currentTimeMillis()
    fun kali(u: Ulang) = when (u) { Ulang.HARIAN -> 30.0; Ulang.MINGGUAN -> 52 / 12.0; Ulang.BULANAN -> 1.0; Ulang.TAHUNAN -> 1 / 12.0; Ulang.TIDAK -> 0.0 }
    val masuk = d.uangRutin.filter { it.masuk }.sumOf { it.jumlah * kali(it.ulang) }.toLong(); val keluar = d.uangRutin.filter { !it.masuk }.sumOf { it.jumlah * kali(it.ulang) }.toLong()
    Kartu { Column(Modifier.padding(16.dp)) { T("Sisa sebulan setelah semua yang rutin", 15, warna = c.teks2); T(uang(masuk - keluar), 30, B7); Spacer(Modifier.height(8.dp)); Pemisah(0.dp); DuaAngka("Masuk rutin", uang(masuk), "Keluar rutin", uang(keluar), c.masuk) } }
    val tunggu = d.uangRutin.filter { it.berikut <= kini }
    if (tunggu.isNotEmpty()) {
        Judul("Sudah waktunya")
        tunggu.forEach { r -> Kartu(Modifier.padding(bottom = 10.dp)) { Column(Modifier.padding(16.dp)) {
            T(if (r.masuk) "${r.nama} sudah masuk?" else "Sudah bayar ${r.nama}?", 18, B6); T("${uang(r.jumlah)}, ${r.berikut.hari().akrab()}", 15, warna = c.teks2)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Tombol("Sudah", Modifier.weight(1f), tinggi = 44.dp) { nav.tanyaNominal(if (r.masuk) "${r.nama} masuk" else "Bayar ${r.nama}", r) { n -> Gudang.ubah(k) { it.bayarRutin(r.id, System.currentTimeMillis(), n) }; Kabar.tutup(k, r.id); nav.pesan = Pesan("${r.nama}, ${rupiah(n)} dicatat") } }
                Tombol("Lewati", Modifier.weight(1f), kedua = true, tinggi = 44.dp) { Gudang.ubah(k) { it.lewatiRutin(r.id) }; Kabar.tutup(k, r.id) }
            }
        } } }
    }
    listOf(Ulang.TIDAK to "Sekali bayar", Ulang.HARIAN to "Setiap hari", Ulang.MINGGUAN to "Setiap minggu", Ulang.BULANAN to "Setiap bulan", Ulang.TAHUNAN to "Setiap tahun").forEach { (u, j) ->
        val isi = d.uangRutin.filter { it.ulang == u }.sortedBy { it.berikut }
        if (isi.isNotEmpty()) { Judul(j); Daftar(isi, 64.dp) { r -> val (i, w) = kategoriTampil(r.kategori, r.masuk)
            Baris(r.nama, "${r.berikut.hari().pendek()}, ${if (r.otomatis) "catat otomatis" else "tanya dulu"}", (if (r.masuk) "+" else "−") + uang(r.jumlah), i, w, true, warnaNilai = if (r.masuk) c.masuk else c.teks) { nav.buka(Layar.UbahRutin(r.id)) } } }
    }
    Spacer(Modifier.height(14.dp)); TambahLain("Tambah yang rutin") { nav.buka(Layar.UbahRutin(0)) }
    Kaki("Gaji, tagihan, dan langganan. Pada tanggalnya Clue bertanya, atau langsung mencatat.")
}

/* ---------- Catatan ---------- */

@Composable
fun HalamanCatatan(d: Data) {
    val nav = LocalNav.current
    var bagian by remember { mutableIntStateOf(0) }
    var cari by remember { mutableStateOf("") }
    val hari = LocalDate.now()
    Halaman("Catatan", kanan = if (bagian == 0) "Tulis" else "Tambah Rutin", onKanan = { nav.buka(Layar.UbahCatatan(0, bagian == 1)) }, bawah = BAWAH) {
        item { Segmen(listOf("Semua", "Rutin"), bagian) { bagian = it } }
        if (bagian == 0) {
            item {
                Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.isi).padding(horizontal = 10.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Gambar(Ikon.CARI, c.teks2, 18.dp); Spacer(Modifier.width(8.dp)); Kolom(cari, "Cari catatan, pengingat, uang", Modifier.weight(1f)) { cari = it }
                    if (cari.isNotEmpty()) Box(Modifier.size(44.dp).ketuk("Hapus pencarian") { cari = "" }, Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 16.dp) }
                }
            }
            val q = cari.trim()
            fun cocok(vararg s: String) = q.isEmpty() || q.split(' ').filter { it.isNotBlank() }.all { kata -> s.any { it.contains(kata, true) } }
            val isi = d.catatan.filter { x -> cocok(x.judul, x.isi, x.butir.joinToString(" ") { it.teks }) }.sortedByDescending { it.diubah }
            val kelompok = isi.groupBy { if (it.sematkan) "Disematkan" else when (hari.toEpochDay() - it.diubah.hari().toEpochDay()) { 0L -> "Hari ini"; 1L -> "Kemarin"; in 2..7 -> "7 hari sebelumnya"; else -> "Lebih lama" } }
            if (q.isNotEmpty()) {
                val p = d.pengingat.filter { cocok(it.judul, it.alasan) }.take(20); val t = d.transaksi.filter { cocok(it.nama, it.kategori) }.take(20)
                if (isi.isEmpty() && p.isEmpty() && t.isEmpty()) item { Spacer(Modifier.height(18.dp)); Kosong("Tidak ditemukan", "Coba satu kata saja, misalnya nama barangnya.") }
                if (p.isNotEmpty()) item { Judul("Pengingat"); Daftar(p) { BarisIngat(it, true) } }
                if (t.isNotEmpty()) item { Judul("Keuangan"); Daftar(t, 64.dp) { BarisTransaksi(d, it) } }
            } else if (isi.isEmpty()) item { Spacer(Modifier.height(18.dp)); Kosong("Belum ada catatan", "Contoh: \"kunci cadangan ada di laci kerja\".") }
            listOf("Disematkan", "Hari ini", "Kemarin", "7 hari sebelumnya", "Lebih lama").forEach { j -> kelompok[j]?.let { x -> item(j) { Judul(j); Daftar(x, 16.dp) { BarisCatatan(it) } } } }
            val h = if (q.isEmpty()) d.harian.sortedByDescending { it.tanggal }.take(7) else d.harian.filter { x -> cocok(*x.jawaban.toTypedArray()) }.sortedByDescending { it.tanggal }.take(20)
            if (h.isNotEmpty()) item { Judul("Catatan harian"); Daftar(h, 16.dp) { x -> Baris(LocalDate.ofEpochDay(x.tanggal).let { "${it.akrab()}, ${it.pendek()}" }.let { s -> if (s.substringBefore(",") == s.substringAfter(", ")) s.substringBefore(",") else s }, x.jawaban.filter { it.isNotBlank() }.joinToString("\n").ifBlank { "Dilewati" }, tebal = true) } }
        } else {
            item {
                Judul("Setiap hari")
                Kartu { Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Catatan harian", tebal = B6); T("Tiga pertanyaan, pukul ${jam(d.setelan.malam)}", 14, warna = c.teks2) }; Tombol("Isi", Modifier.width(72.dp), tinggi = 44.dp) { nav.buka(Layar.Malam) } }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
                        d.tujuhHari(hari).forEach { (h, ada) -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(if (ada) Color(0xFF248A3D) else if (h == hari) Color.Transparent else c.isi).then(if (h == hari && !ada) Modifier.border(2.dp, c.biru, CircleShape) else Modifier), Alignment.Center) { if (ada) Gambar(Ikon.CENTANG, Color.White, 18.dp, 2.8f) }
                            T(namaHari[h.dayOfWeek.value - 1].take(3), 13, asli = true, warna = c.teks2, modifier = Modifier.padding(top = 5.dp))
                        } }
                    }
                } }
            }
            listOf(Ulang.HARIAN to null, Ulang.MINGGUAN to "Setiap minggu", Ulang.BULANAN to "Setiap bulan", Ulang.TAHUNAN to "Setiap tahun").forEach { (u, j) ->
                val isi = d.catatan.filter { it.ulang == u }.sortedBy { it.berikut }
                if (isi.isNotEmpty()) item { if (j != null) Judul(j) else Spacer(Modifier.height(12.dp)); Daftar(isi, 58.dp) { x ->
                    val kapan = x.berikut?.let { b -> when (u) { Ulang.HARIAN -> b.jam(); Ulang.MINGGUAN -> namaHari[b.hari().dayOfWeek.value - 1]; Ulang.BULANAN -> "Tanggal ${x.hariAsal.takeIf { it > 0 } ?: b.hari().dayOfMonth}"; else -> b.hari().pendek() } }
                    Baris(x.judul, x.cuplikan(), kapan, Ikon.CATATAN, listOf(c.jingga, c.kuning, c.nila, c.toska, c.biru)[(x.id % 5).toInt()], panah = true) { nav.buka(Layar.UbahCatatan(x.id)) } } }
            }
            item { Spacer(Modifier.height(14.dp)); TambahLain("Tambah catatan rutin") { nav.buka(Layar.UbahCatatan(0, true)) }; Kaki("Contoh: daftar belanja mingguan, meteran listrik, atau tekanan darah. Isi terakhirnya tetap ada, jadi tinggal diperbarui.") }
        }
    }
}

fun Catatan.cuplikan() = (isi.replace('\n', ' ').trim() + if (butir.isNotEmpty()) (if (isi.isNotBlank()) ", " else "") + "${butir.count { !it.selesai }} dari ${butir.size} belum: " + butir.filter { !it.selesai }.joinToString(", ") { it.teks } else "").take(90)

@Composable
private fun BarisCatatan(x: Catatan) {
    val nav = LocalNav.current
    Baris(x.judul.ifBlank { "Tanpa judul" }, listOf(if (x.diubah.hari() == LocalDate.now()) x.diubah.jam() else x.diubah.hari().pendek(), x.cuplikan()).filter { it.isNotBlank() }.joinToString("  "), tebal = true,
        belakang = { if (x.foto != null) Gambar(Ikon.FOTO, c.teks2, 18.dp); if (x.sematkan) { Spacer(Modifier.width(8.dp)); Gambar(Ikon.SEMATAN, c.jingga, 18.dp) } }) { nav.buka(Layar.UbahCatatan(x.id)) }
}
