package id.clue.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.Gudang
import id.clue.app.sistem.Kabar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@Composable
private fun Hapus(teks: String, ket: String, lakukan: () -> Unit) {
    val nav = LocalNav.current
    Spacer(Modifier.height(28.dp))
    Tombol(teks, Modifier.fillMaxWidth(), kedua = true, warna = c.merahTeks) { nav.yakin("$teks?", ket, "Hapus") { nav.kembali(); lakukan() } }
}

private val hariKerja = listOf("Tidak", "Setiap hari", "Setiap minggu", "Setiap bulan", "Setiap tahun")
private val pilihanRutin = listOf("Sekali saja") + hariKerja.drop(1)
private fun besokJam9() = LocalDate.now().plusDays(1).pada(540)
private fun Long.denganHari(h: LocalDate) = waktuLokal().let { h.pada(it.hour * 60 + it.minute) }
private fun Long.denganJam(m: Int) = hari().pada(m)
private fun Long.menit() = waktuLokal().let { it.hour * 60 + it.minute }

@Composable
fun UbahPengingat(d: Data, id: Long) {
    val nav = LocalNav.current; val k = LocalContext.current
    val awal = remember { d.pengingat.firstOrNull { it.id == id } }
    var p by remember { nav.isian(Layar.UbahPengingat(id)) { awal ?: Pengingat(0, "", waktu = besokJam9()) } }
    Penyunting(if (awal == null) "Pengingat baru" else "Pengingat", p.judul.isNotBlank(), {
        Gudang.ubah(k) { it.simpanPengingat(p.copy(judul = p.judul.trim(), alasan = p.alasan.trim(), ulang = if (p.waktu == null) Ulang.TIDAK else p.ulang, sudahTiba = if (p.tempat != awal?.tempat) false else p.sudahTiba), System.currentTimeMillis()) }; Kabar.tutup(k, p.id); nav.kembali()
    }) {
        Kartu { BarisIsi(p.judul, "Apa yang harus diingat?", fokus = awal == null) { p = p.copy(judul = it) }; Pemisah(); BarisIsi(p.alasan, "Supaya apa? (boleh kosong)", satuBaris = false) { p = p.copy(alasan = it) } }
        Spacer(Modifier.height(18.dp))
        Kartu {
            BarisSaklar("Pakai waktu", p.waktu != null, Ikon.JAM, c.biru) { p = p.copy(waktu = if (it) besokJam9() else null) }
            p.waktu?.let { w ->
                Pemisah(58.dp); Baris("Hari", nilai = w.hari().akrab(), ikon = Ikon.KALENDER, warnaIkon = c.merah, panah = true) { nav.pilihTanggal("Hari", w.hari()) { p = p.copy(waktu = w.denganHari(it)) } }
                Pemisah(58.dp); Baris("Jam", nilai = w.jam(), ikon = Ikon.JAM, warnaIkon = c.biru, panah = true) { nav.pilihJam("Jam", w.menit()) { p = p.copy(waktu = w.denganJam(it)) } }
                Pemisah(58.dp); Baris("Ulangi", nilai = p.ulangTeks(), ikon = Ikon.ULANG, warnaIkon = c.abu, panah = true) { nav.pilihUlang(p.ulang, p.tiap, p.hari) { u, n, h ->
                    // Hari yang dipilih ikut menentukan tanggal pertamanya.
                    var x = p.waktu!!.waktuLokal(); if (u == Ulang.MINGGUAN && h != 0) while (h shr (x.dayOfWeek.value - 1) and 1 == 0) x = x.plusDays(1)
                    p = p.copy(ulang = u, tiap = n, hari = h, waktu = x.milis()) } }
            }
            Pemisah(58.dp)
            Baris(if (p.saatPergi) "Saat pergi dari" else "Saat tiba di", nilai = d.tempat.firstOrNull { it.id == p.tempat }?.nama ?: "Tidak dipakai", ikon = Ikon.TEMPAT, warnaIkon = c.hijau, panah = true) {
                if (d.tempat.isEmpty()) nav.buka(Layar.TempatAtur)
                else nav.pilih("Ingatkan di suatu tempat", listOf("Tidak dipakai") + d.tempat.flatMap { listOf("Tiba di ${it.nama}", "Pergi dari ${it.nama}") } + "Atur tempat", -1) { i ->
                    when { i == 0 -> p = p.copy(tempat = null, saatPergi = false); i > d.tempat.size * 2 -> nav.buka(Layar.TempatAtur)
                        else -> p = p.copy(tempat = d.tempat[(i - 1) / 2].id, saatPergi = i % 2 == 0, waktu = if (p.id == 0L) null else p.waktu) }
                }
            }
        }
        if (p.waktu != null && p.waktu!! < System.currentTimeMillis() && awal?.waktu != p.waktu) Kaki("Waktu ini sudah lewat, jadi Clue tidak akan berbunyi.", c.merahTeks)
        Label("Seberapa penting")
        Segmen(Tingkat.entries.map { it.label }, p.tingkat.ordinal) { p = p.copy(tingkat = Tingkat.entries[it]) }
        Kaki(when (p.tingkat) {
            Tingkat.KECIL -> "Tanpa bunyi. Muncul di widget, sapaan pagi, dan tinjauan malam."
            Tingkat.BIASA -> "Berbunyi pada waktunya, sejam kemudian, lalu sekali sehari sampai Anda menjawab."
            Tingkat.PENTING -> "Diingatkan sehari dan 30 menit sebelumnya, lalu diulang tiap 10 menit sampai Anda menjawab."
            Tingkat.SANGAT -> "Berbunyi seperti alarm di layar penuh, diulang tiap 5 menit sampai Anda menjawab."
        })
        if (d.setelan.jamTenang && p.tingkat >= Tingkat.PENTING) Kaki("Pada jam tenang, pukul ${jam(d.setelan.tenangDari)} sampai ${jam(d.setelan.tenangSampai)}, ulangannya jeda setelah satu jam.")
        if (p.tagihan != null) Kaki("Terhubung dengan tagihan. Saat ditandai sudah bayar, uangnya ikut dicatat.")
        if (p.tingkat >= Tingkat.PENTING) { Spacer(Modifier.height(18.dp)); Kartu { BarisSaklar("Kabari orang kepercayaan", p.kabari, Ikon.ORANG, c.toska, if (d.setelan.orangEmail.isBlank()) "Belum diatur" else "${d.setelan.orangNama.ifBlank { d.setelan.orangEmail }}, kalau tidak dijawab ${d.setelan.orangMenit} menit") { x -> if (x && d.setelan.orangEmail.isBlank()) nav.buka(Layar.OrangAtur) else p = p.copy(kabari = x) } } }
        if (d.setelan.email) { Spacer(Modifier.height(18.dp)); Kartu { BarisSaklar("Kirim email juga", p.email, Ikon.SURAT, c.biru, if (d.setelan.emailHanyaPenting && p.tingkat < Tingkat.PENTING) "Pengaturan Anda hanya mengirim yang penting" else null) { p = p.copy(email = it) } } }
        if (awal != null) Hapus("Hapus pengingat", "Pengingat ini akan hilang dari Clue.") {
            Gudang.ubah(k) { x -> x.copy(pengingat = x.pengingat.filter { it.id != id }) }; Kabar.tutup(k, id)
            nav.pesan = Pesan("Pengingat dihapus", "Urungkan") { Gudang.ubah(k) { it.copy(pengingat = it.pengingat + awal) } }
        }
    }
}

/** Kotak pilihan dompet dengan saldonya. */
@Composable
fun PilihDompet(d: Data, kini: Long, ubah: (Long) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    d.dompet.chunked(2).forEach { b -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        b.forEach { w ->
            Row(Modifier.weight(1f).ketuk { ubah(w.id) }.clip(RoundedCornerShape(12.dp)).background(c.kartu).border(2.dp, if (w.id == kini) c.biru else Color.Transparent, RoundedCornerShape(12.dp)).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Lencana(ikonDompet(w.ikon), Color(w.warna), true, 32.dp); Spacer(Modifier.width(9.dp)); Column { T(w.nama, 15, if (w.id == kini) B6 else B4, maks = 1); if (!d.setelan.kunciSidikJari && !d.setelan.sembunyiUang) T(rupiah(d.saldo(w.id)), 13, warna = c.teks2, maks = 1) }
            }
        }
        if (b.size == 1) Spacer(Modifier.weight(1f))
    } }
}

/** Peringatan kalau pengeluaran ini memakai uang yang disisihkan, atau null. */
fun Data.peringatanTabungan(dompet: Long, jumlah: Long): String? {
    val t = tabungan.filter { it.dompet == dompet && it.kunci && it.terkumpul > 0 }
    val sisa = saldo(dompet) - jumlah
    return if (t.isNotEmpty() && jumlah > 0 && sisa < t.sumOf { it.terkumpul }) "Ini memakai uang ${t.joinToString(" dan ") { it.nama }}." else null
}

@Composable
fun UbahUang(d: Data, id: Long) {
    val nav = LocalNav.current; val k = LocalContext.current
    val awal = remember { d.transaksi.firstOrNull { it.id == id } }
    var t by remember { mutableStateOf(awal ?: Transaksi(0, JenisUang.KELUAR, 0, "", "Lainnya", d.setelan.dompetUtama.takeIf { x -> d.dompet.any { it.id == x } } ?: d.dompet.first().id, null, System.currentTimeMillis())) }
    val khusus = t.jenis == JenisUang.PINDAH || t.jenis == JenisUang.SESUAI
    Penyunting(when { awal == null -> "Catat uang"; t.jenis == JenisUang.PINDAH -> "Pindah uang"; t.jenis == JenisUang.SESUAI -> "Penyesuaian"; else -> "Transaksi" }, t.jumlah != 0L, {
        Gudang.ubah(k) { it.catatUang(t.copy(nama = t.nama.trim().ifBlank { t.kategori })) }; nav.kembali()
    }) {
        if (!khusus) { Segmen(listOf("Keluar", "Masuk"), if (t.jenis == JenisUang.MASUK) 1 else 0) { t = t.copy(jenis = if (it == 1) JenisUang.MASUK else JenisUang.KELUAR, kategori = "Lainnya") }
            KolomUang(t.jumlah, "Jumlah uang", Modifier.fillMaxWidth().padding(vertical = 20.dp), 38, B7, TextAlign.Center, awal == null) { t = t.copy(jumlah = it) }
        } else T(rupiah(t.jumlah), 38, B7, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), rata = TextAlign.Center)
        Kartu {
            BarisIsi(t.nama, "Untuk apa?") { t = t.copy(nama = it) }; Pemisah()
            if (!khusus) { val pil = if (t.jenis == JenisUang.MASUK) kategoriMasuk else d.katKeluar; Baris("Kategori", nilai = t.kategori, panah = true) { nav.pilih("Kategori", pil, pil.indexOf(t.kategori)) { t = t.copy(kategori = pil[it]) } }; Pemisah() }
            Baris("Tanggal", nilai = t.waktu.hari().akrab(), panah = true) { nav.pilihTanggal("Tanggal", t.waktu.hari()) { t = t.copy(waktu = t.waktu.denganHari(it)) } }
        }
        if (!khusus) {
            Label(if (t.jenis == JenisUang.MASUK) "Masuk ke" else "Bayar pakai"); PilihDompet(d, t.dompet) { t = t.copy(dompet = it) }
            if (awal == null && t.jenis == JenisUang.KELUAR) d.peringatanTabungan(t.dompet, t.jumlah)?.let { Kaki(it, c.merahTeks) }
        }
        t.foto?.let { FotoTersimpan(it) }
        if (awal != null) Hapus("Hapus transaksi", "Saldo dompet akan dihitung ulang.") {
            Gudang.ubah(k) { x -> x.copy(transaksi = x.transaksi.filter { it.id != id }) }
            nav.pesan = Pesan("Transaksi dihapus", "Urungkan") { Gudang.ubah(k) { it.catatUang(awal) } }
        }
    }
}

@Composable
fun FotoTersimpan(nama: String) {
    val k = LocalContext.current
    val g by produceState<android.graphics.Bitmap?>(null, nama) { value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(Gudang.folderFoto(k), nama).path) } }
    g?.let { Image(it.asImageBitmap(), "Foto yang disimpan", Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(max = 460.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) }
}

@Composable
fun PindahUang(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    var dari by remember { mutableLongStateOf(d.dompet.maxByOrNull { d.saldo(it.id) }?.id ?: 1) }
    var ke by remember { mutableLongStateOf(d.dompet.firstOrNull { it.id != dari }?.id ?: 1) }
    var n by remember { mutableLongStateOf(0) }; var biaya by remember { mutableLongStateOf(0) }
    fun nama(i: Long) = d.dompet.firstOrNull { it.id == i }?.nama ?: ""
    Penyunting("Pindahkan uang", n > 0 && dari != ke, {
        val kini = System.currentTimeMillis()
        Gudang.ubah(k) { x -> x.catatUang(Transaksi(0, JenisUang.PINDAH, n, "Pindah ke ${nama(ke)}", "Pindah", dari, ke, kini)).let { y -> if (biaya > 0) y.catatUang(Transaksi(0, JenisUang.KELUAR, biaya, "Biaya admin", "Tagihan", dari, null, kini)) else y } }
        nav.kembali(); nav.pesan = Pesan("${rupiah(n)} dipindahkan ke ${nama(ke)}")
    }) {
        KolomUang(n, "Jumlah yang dipindahkan", Modifier.fillMaxWidth().padding(vertical = 18.dp), 38, B7, TextAlign.Center, true) { n = it }
        Label("Dari"); PilihDompet(d, dari) { dari = it }
        Label("Ke"); PilihDompet(d, ke) { ke = it }
        Spacer(Modifier.height(18.dp)); Kartu { BarisUang("Biaya admin", biaya) { biaya = it } }
        if (dari == ke) Kaki("Pilih dua dompet yang berbeda.", c.merahTeks)
        d.peringatanTabungan(dari, n + biaya)?.let { Kaki(it, c.merahTeks) }
    }
}

@Composable
private fun PilihWarna(kini: Long, ubah: (Long) -> Unit) { Label("Warna"); Kartu { Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp)) { pilihanWarna.forEachIndexed { i, w ->
    Box(Modifier.size(48.dp).ketuk("Warna ${i + 1}") { ubah(w) }.border(2.dp, if (w == kini) c.biru else Color.Transparent, CircleShape), Alignment.Center) { Box(Modifier.size(38.dp).background(Color(w), CircleShape)) } } } } }
@Composable
private fun PilihIkon(kini: String, ubah: (String) -> Unit) { Label("Ikon"); Kartu { Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp)) { pilihanIkon.forEach { i ->
    Box(Modifier.size(48.dp).ketuk("Ikon $i") { ubah(i) }.background(if (i == kini) c.biru.copy(alpha = .15f) else Color.Transparent, RoundedCornerShape(10.dp)), Alignment.Center) { Gambar(ikonDompet(i), if (i == kini) c.biru else c.teks2, 26.dp) } } } } }
@Composable
private fun KepalaIkon(ikon: String, warna: Long, nama: String, petunjuk: String, fokus: Boolean, ubah: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) { Lencana(ikonDompet(ikon), Color(warna), true, 80.dp) }
    Kartu { Kolom(nama, petunjuk, Modifier.fillMaxWidth().padding(14.dp), 20, B6, fokus = fokus, rata = TextAlign.Center, ubah = ubah) }
}

@Composable
fun UbahDompet(d: Data, id: Long) {
    val nav = LocalNav.current; val k = LocalContext.current
    val awal = remember { d.dompet.firstOrNull { it.id == id } }
    var w by remember { mutableStateOf(awal ?: Dompet(0, "", JenisDompet.DIGITAL, pilihanWarna[0], "ponsel")) }
    var saldo by remember { mutableLongStateOf(if (awal != null) d.saldo(id) else 0L) }
    var utama by remember { mutableStateOf(awal != null && d.setelan.dompetUtama == id) }
    Penyunting(if (awal == null) "Dompet baru" else "Atur dompet", w.nama.isNotBlank(), {
        val kini = System.currentTimeMillis()
        Gudang.ubah(k) { x ->
            // Sebelum ada transaksi, saldo adalah saldo awal. Sesudahnya, selisih dicatat sebagai penyesuaian.
            val langsung = awal == null || x.transaksi.none { it.dompet == id || it.keDompet == id }
            val lama = x.dompet.map { it.id }.toSet()
            var y = x.simpanDompet(w.copy(nama = w.nama.trim(), saldoAwal = if (langsung) saldo else w.saldoAwal))
            val ini = awal?.id ?: y.dompet.first { it.id !in lama }.id
            if (!langsung && saldo != d.saldo(id)) y = y.cocokkan(ini, saldo, kini)
            if (utama) y.copy(setelan = y.setelan.copy(dompetUtama = ini)) else y
        }; nav.kembali()
    }) {
        KepalaIkon(w.ikon, w.warna, w.nama, "Nama dompet", awal == null) { w = w.copy(nama = it) }
        Label("Jenis"); Segmen(JenisDompet.entries.map { it.label }, w.jenis.ordinal) { i -> val j = JenisDompet.entries[i]; w = w.copy(jenis = j, ikon = listOf("tunai", "bank", "ponsel", "kartu")[i]) }
        Spacer(Modifier.height(16.dp))
        Kartu { BarisUang("Saldo sekarang", saldo) { saldo = it }; Pemisah(); BarisUang("Ingatkan kalau di bawah", w.batas, "Isi nol kalau tidak perlu") { w = w.copy(batas = it) } }
        PilihWarna(w.warna) { w = w.copy(warna = it) }; PilihIkon(w.ikon) { w = w.copy(ikon = it) }
        Spacer(Modifier.height(18.dp))
        Kartu { BarisSaklar("Jadikan dompet utama", utama, ket = "Dipakai kalau Anda tidak menyebut dompet") { if (awal == null || d.setelan.dompetUtama != id) utama = it }; Pemisah(); BarisSaklar("Hitung dalam total uang", w.dihitung) { w = w.copy(dihitung = it) } }
        if (awal != null && d.dompet.size > 1) {
            if (d.dompetDipakai(id)) Kaki("Dompet ini punya riwayat atau tabungan, jadi tidak bisa dihapus. Matikan \"Hitung dalam total uang\" kalau sudah tidak dipakai.")
            else Hapus("Hapus dompet", "Dompet ${awal.nama} akan dihapus.") { Gudang.ubah(k) { x -> x.copy(dompet = x.dompet.filter { it.id != id }).let { y -> if (y.setelan.dompetUtama == id) y.copy(setelan = y.setelan.copy(dompetUtama = y.dompet.first().id)) else y } }; if (nav.atas is Layar.RincianDompet) nav.kembali() }
        }
    }
}

@Composable
fun UbahTabungan(d: Data, id: Long, jenis: JenisTabungan? = null) {
    val nav = LocalNav.current; val k = LocalContext.current; val hari = LocalDate.now()
    val awal = remember { d.tabungan.firstOrNull { it.id == id } }
    var t by remember { mutableStateOf(awal ?: (jenis ?: JenisTabungan.LAINNYA).let { j -> Tabungan(0, namaAwal(j), 0, dompet = d.dompet.firstOrNull { it.jenis == JenisDompet.BANK }?.id ?: d.dompet.first().id, warna = j.warna, ikon = j.ikon, jenis = j) }) }
    Penyunting(if (awal == null) "Tabungan baru" else "Atur tabungan", t.nama.isNotBlank() && t.target > 0, { Gudang.ubah(k) { it.simpanTabungan(t.copy(nama = t.nama.trim()), System.currentTimeMillis()) }; nav.kembali() }) {
        Segmen(JenisTabungan.entries.map { it.label }, t.jenisnya().ordinal) { t = t.gantiJenis(JenisTabungan.entries[it]) }
        Spacer(Modifier.height(18.dp))
        KepalaIkon(t.ikon, t.warna, t.nama, if (t.jenisnya() == JenisTabungan.LIBURAN) "Contoh: Liburan ke Bali" else "Untuk apa? Contoh: Persalinan", awal == null && t.nama.isBlank()) { t = t.copy(nama = it) }
        Spacer(Modifier.height(16.dp))
        Kartu {
            BarisUang("Target", t.target) { t = t.copy(target = it) }; Pemisah(); BarisUang("Sudah terkumpul", t.terkumpul) { t = t.copy(terkumpul = it) }; Pemisah()
            Baris("Dibutuhkan pada", nilai = t.tenggat?.let { x -> LocalDate.ofEpochDay(x).let { "${namaBulan[it.monthValue - 1].take(3)} ${it.year}" } } ?: "Tidak ada", panah = true) {
                nav.pilih("Dibutuhkan pada", listOf("Tidak ada batas waktu", "3 bulan lagi", "6 bulan lagi", "1 tahun lagi", "Pilih tanggal"), -1) { i -> when (i) { 0 -> t = t.copy(tenggat = null); 4 -> nav.pilihTanggal("Dibutuhkan pada", t.tenggat?.let(LocalDate::ofEpochDay) ?: hari.plusMonths(6)) { t = t.copy(tenggat = it.toEpochDay()) }; else -> t = t.copy(tenggat = hari.plusMonths(listOf(0L, 3, 6, 12)[i]).toEpochDay()) } }
            }; Pemisah()
            Baris("Disimpan di", nilai = d.dompet.firstOrNull { it.id == t.dompet }?.nama, panah = true) { nav.pilih("Disimpan di", d.dompet.map { it.nama }, d.dompet.indexOfFirst { it.id == t.dompet }) { t = t.copy(dompet = d.dompet[it].id) } }
        }
        val per = t.perBulan(hari)
        if (per != null && per > 0) { Spacer(Modifier.height(16.dp)); Kartu { Column(Modifier.padding(16.dp)) { T("Supaya tercapai tepat waktu", 15, warna = c.teks2); T("${rupiah(per)} per bulan", 23, B7); T("Kurang ${rupiah(t.target - t.terkumpul)}", 15, warna = c.teks2) } } }
        Label("Sisihkan rutin")
        Kartu {
            BarisSaklar("Ingatkan setiap bulan", t.rutin, Ikon.ULANG, c.hijau) { t = t.copy(rutin = it) }
            if (t.rutin) { Pemisah(58.dp); Baris("Tanggal", nilai = "Setiap tanggal ${t.tanggalRutin}", ikon = Ikon.KALENDER, warnaIkon = c.merah, panah = true) { nav.pilih("Setiap tanggal", (1..31).map { "$it" }, t.tanggalRutin - 1) { t = t.copy(tanggalRutin = it + 1) } } }
            Pemisah(58.dp); BarisSaklar("Kunci tabungan", t.kunci, Ikon.GEMBOK, c.abu, "Beri peringatan sebelum terpakai") { t = t.copy(kunci = it) }
        }
        PilihWarna(t.warna) { t = t.copy(warna = it) }; PilihIkon(t.ikon) { t = t.copy(ikon = it) }
        if (awal != null) Hapus("Hapus tabungan", "Uangnya tetap di dompet dan kembali bebas dipakai.") { Gudang.ubah(k) { x -> x.copy(tabungan = x.tabungan.filter { it.id != id }) }; nav.pesan = Pesan("Tabungan dihapus", "Urungkan") { Gudang.ubah(k) { it.copy(tabungan = it.tabungan + awal) } } }
    }
}

@Composable
fun UbahRutin(d: Data, id: Long) {
    val nav = LocalNav.current; val k = LocalContext.current
    val awal = remember { d.uangRutin.firstOrNull { it.id == id } }
    var r by remember { mutableStateOf(awal ?: UangRutin(0, "", 0, dompet = d.setelan.dompetUtama, berikut = besokJam9())) }
    Penyunting(if (awal == null) "Rutin baru" else "Atur rutin", r.nama.isNotBlank() && r.jumlah > 0, { Gudang.ubah(k) { it.simpanRutin(r.copy(nama = r.nama.trim())) }; Kabar.tutup(k, r.id); nav.kembali() }) {
        Segmen(listOf("Keluar", "Masuk"), if (r.masuk) 1 else 0) { r = r.copy(masuk = it == 1, kategori = if (it == 1) "Gaji" else "Tagihan") }
        Spacer(Modifier.height(16.dp))
        Kartu {
            BarisIsi(r.nama, if (r.masuk) "Contoh: Gaji" else "Contoh: Internet rumah", fokus = awal == null) { r = r.copy(nama = it) }; Pemisah(); BarisUang(if (r.masuk) "Uang masuk" else "Uang keluar", r.jumlah) { r = r.copy(jumlah = it) }; Pemisah()
            val pil = if (r.masuk) kategoriMasuk else d.katKeluar
            Baris("Kategori", nilai = r.kategori, panah = true) { nav.pilih("Kategori", pil, pil.indexOf(r.kategori)) { r = r.copy(kategori = pil[it]) } }; Pemisah()
            Baris("Dompet", nilai = d.dompet.firstOrNull { it.id == r.dompet }?.nama, panah = true) { nav.pilih("Dompet", d.dompet.map { it.nama }, d.dompet.indexOfFirst { it.id == r.dompet }) { r = r.copy(dompet = d.dompet[it].id) } }
        }
        Spacer(Modifier.height(16.dp))
        Kartu {
            Baris("Berulang", nilai = pilihanRutin[r.ulang.ordinal], ikon = Ikon.ULANG, warnaIkon = c.abu, panah = true) { nav.pilih("Berulang", pilihanRutin, r.ulang.ordinal) { r = r.copy(ulang = Ulang.entries[it]) } }; Pemisah(58.dp)
            Baris("Berikutnya", nilai = r.berikut.hari().akrab(), ikon = Ikon.KALENDER, warnaIkon = c.merah, panah = true) { nav.pilihTanggal("Berikutnya", r.berikut.hari()) { r = r.copy(berikut = r.berikut.denganHari(it)) } }; Pemisah(58.dp)
            Baris("Jam", nilai = r.berikut.jam(), ikon = Ikon.JAM, panah = true) { nav.pilihJam("Jam", r.berikut.menit()) { r = r.copy(berikut = r.berikut.denganJam(it)) } }
            if (!r.masuk) { Pemisah(58.dp); BarisSaklar("Ingatkan sehari sebelumnya", r.ingatkanSehariSebelum, Ikon.LONCENG, c.nila) { r = r.copy(ingatkanSehariSebelum = it) } }
        }
        Label("Saat waktunya tiba")
        Kartu { listOf(false to ("Tanya dulu" to "\"Sudah bayar ${r.nama.ifBlank { "internet" }}?\""), true to ("Catat otomatis" to "Untuk potongan yang pasti terjadi")).forEachIndexed { i, (o, x) -> if (i > 0) Pemisah(); Baris(x.first, x.second, belakang = { if (r.otomatis == o) Gambar(Ikon.CENTANG, c.biru, 22.dp, 2.6f) }) { r = r.copy(otomatis = o) } } }
        if (awal != null) Hapus("Hapus yang rutin", "Transaksi yang sudah tercatat tetap ada.") { Gudang.ubah(k) { x -> x.copy(uangRutin = x.uangRutin.filter { it.id != id }) }; Kabar.tutup(k, id); nav.pesan = Pesan("${awal.nama} dihapus", "Urungkan") { Gudang.ubah(k) { it.copy(uangRutin = it.uangRutin + awal) } } }
    }
}

@Composable
fun UbahCatatan(d: Data, id: Long, rutin: Boolean) {
    val nav = LocalNav.current; val k = LocalContext.current
    val awal = remember { d.catatan.firstOrNull { it.id == id } }
    var x by remember { mutableStateOf(awal ?: Catatan(0, "", ulang = if (rutin) Ulang.MINGGUAN else Ulang.TIDAK, berikut = if (rutin) besokJam9() else null)) }
    var baru by remember { mutableStateOf("") }
    // Catatan tidak pernah hilang karena lupa menekan Simpan.
    fun simpan() {
        val y = if (baru.isBlank()) x else x.copy(butir = x.butir + Butir(baru.trim()))
        if (y != awal && (y.judul.isNotBlank() || y.isi.isNotBlank() || y.butir.isNotEmpty() || y.foto != null))
            Gudang.ubah(k) { it.simpanCatatan(y.copy(judul = y.judul.trim().ifBlank { y.isi.lineSequence().first().take(40).ifBlank { "Catatan ${LocalDate.now().pendek()}" } }), System.currentTimeMillis()) }
        Kabar.tutup(k, id); nav.kembali()
    }
    BackHandler(nav.atas is Layar.UbahCatatan && nav.lembar == null) { simpan() }
    Penyunting("Catatan", true, ::simpan, "Buang", "Selesai", batal = { if (x == awal || x.judul.isBlank() && x.isi.isBlank() && x.butir.isEmpty()) nav.kembali() else nav.yakin("Buang perubahan?", "Yang baru Anda tulis tidak disimpan.", "Buang") { nav.kembali() } }) {
        Kolom(x.judul, "Judul", Modifier.fillMaxWidth().padding(4.dp, 4.dp), 27, B7, satuBaris = false, fokus = awal == null) { x = x.copy(judul = it.replace("\n", "")) }
        Kolom(x.isi, "Tulis di sini", Modifier.fillMaxWidth().heightIn(min = 90.dp).padding(4.dp, 8.dp), satuBaris = false) { x = x.copy(isi = it) }
        x.foto?.let { FotoTersimpan(it) }
        Label("Daftar")
        Kartu {
            x.butir.forEachIndexed { i, b ->
                Row(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Bulatan(b.selesai, false, b.teks) { x = x.copy(butir = x.butir.mapIndexed { j, y -> if (j == i) y.copy(selesai = !y.selesai) else y }) }
                    Kolom(b.teks, "Isi daftar", Modifier.weight(1f)) { s -> x = x.copy(butir = x.butir.mapIndexed { j, y -> if (j == i) y.copy(teks = s) else y }) }
                    Box(Modifier.size(48.dp).ketuk("Hapus ${b.teks}") { x = x.copy(butir = x.butir.filterIndexed { j, _ -> j != i }) }, Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 15.dp) }
                }; Pemisah(52.dp)
            }
            Row(Modifier.padding(horizontal = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Gambar(Ikon.TAMBAH, c.biru, 20.dp); Spacer(Modifier.width(16.dp))
                Kolom(baru, "Tambah ke daftar", Modifier.weight(1f), selesai = { if (baru.isNotBlank()) { x = x.copy(butir = x.butir + Butir(baru.trim())); baru = "" } }) { baru = it }
            }
        }
        Spacer(Modifier.height(18.dp))
        Kartu {
            BarisSaklar("Sematkan di atas", x.sematkan, Ikon.SEMATAN, c.jingga) { x = x.copy(sematkan = it) }; Pemisah(58.dp)
            Baris("Isi rutin", nilai = hariKerja[x.ulang.ordinal], ikon = Ikon.ULANG, warnaIkon = c.abu, panah = true) { nav.pilih("Isi rutin", hariKerja, x.ulang.ordinal) { i -> x = x.copy(ulang = Ulang.entries[i], berikut = if (i == 0) null else x.berikut ?: besokJam9()) } }
            x.berikut?.let { w -> Pemisah(58.dp); Baris("Berikutnya", nilai = w.akrab(), ikon = Ikon.KALENDER, warnaIkon = c.merah, panah = true) { nav.pilihWaktu(w) { x = x.copy(berikut = it) } } }
        }
        if (x.ulang != Ulang.TIDAK) Kaki("Clue mengingatkan pada waktunya. Isi terakhir tetap ada, dan centang di daftar dikosongkan lagi.")
        if (awal != null) Hapus("Hapus catatan", "Catatan ini akan dihapus.") { Gudang.ubah(k) { y -> y.copy(catatan = y.catatan.filter { it.id != id }) }; nav.pesan = Pesan("Catatan dihapus", "Urungkan") { Gudang.ubah(k) { it.copy(catatan = it.catatan + awal) } } }
    }
}
