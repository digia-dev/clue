package id.clue.app.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.*
import java.time.LocalDate

class Masalah(val judul: String, val ket: String, val buka: (Context) -> Intent)

private fun paket(k: Context) = Uri.parse("package:${k.packageName}")
fun Context.mulai(i: Intent) = runCatching { startActivity(i) }.recoverCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket(this))) }

/** Apa saja di ponsel yang bisa membuat pengingat tidak berbunyi. */
fun masalahIzin(k: Context): List<Masalah> = buildList {
    if (!Kabar.diizinkan(k) || !k.getSystemService(NotificationManager::class.java).areNotificationsEnabled())
        add(Masalah("Notifikasi mati", "Tanpa ini Clue tidak bisa mengingatkan") { Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, it.packageName) })
    if (Build.VERSION.SDK_INT >= 31 && !k.getSystemService(AlarmManager::class.java).canScheduleExactAlarms())
        add(Masalah("Alarm tepat waktu mati", "Pengingat bisa terlambat") { Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, paket(it)) })
    if (Build.VERSION.SDK_INT >= 34 && !k.getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
        add(Masalah("Alarm layar penuh mati", "Alarm hanya muncul sebagai notifikasi") { Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, paket(it)) })
    if (!k.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(k.packageName))
        add(Masalah("Hemat baterai masih membatasi Clue", "Ponsel bisa menghentikan pengingat") { @Suppress("BatteryLife") Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, paket(it)) })
    if (Gudang.kini.pengingat.any { it.selesaiPada == null && it.menungguTempat }) {
        if (!Lokasi.izinPenuh(k)) add(Masalah("Lokasi belum diizinkan sepanjang waktu", "Pengingat saat tiba di suatu tempat tidak akan berbunyi") { Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket(it)) })
        else if (!Lokasi.nyala(k)) add(Masalah("Lokasi ponsel mati", "Pengingat saat tiba di suatu tempat tidak akan berbunyi") { Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS) })
    }
}



@Composable
private fun LayarSapa(ikon: String, warna: Color, judul: String, ket: String, bawah: @Composable ColumnScope.() -> Unit, atas: @Composable ColumnScope.() -> Unit = {}, isi: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 16.dp)) {
            atas()
            Spacer(Modifier.height(18.dp)); Gambar(ikon, warna, 42.dp); Spacer(Modifier.height(16.dp))
            T(judul, 34, B7); T(ket, 18, warna = c.teks2, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)); isi()
        }
        Column(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp), content = bawah)
    }

@Composable
fun SapaanPagi(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val hari = LocalDate.now()
    val isi = d.terlewat(hari) + d.padaHari(hari).filter { it.tingkat != Tingkat.KECIL }
    val jam = System.currentTimeMillis().waktuLokal().hour
    val sapa = if (jam < 11) "Selamat pagi" else if (jam < 15) "Selamat siang" else if (jam < 19) "Selamat sore" else "Selamat malam"
    LayarSapa(Ikon.MATAHARI, c.jingga, sapa + if (d.setelan.nama.isBlank()) "" else ", ${d.setelan.nama}", if (isi.isEmpty()) "Hari ini belum ada yang harus diingat." else "Hari ini cukup ingat ${isi.size} hal ini.", {
        Tombol("Mulai hari ini", Modifier.fillMaxWidth()) { Kabar.tutupHarian(k); nav.keUtama(0) }
        Tombol("Tambah yang lain", Modifier.fillMaxWidth(), Ikon.MIKROFON, true) { k.startActivity(CatatActivity.niat(k, CatatActivity.SUARA)) }
    }) {
        if (isi.isNotEmpty()) Daftar(isi) { BarisIngat(it, it.waktu!!.hari() != hari) }
        if (d.setelan.kalenderTampil) DaftarAcara(1)
        val kecil = d.halKecil(); if (kecil.isNotEmpty()) { Judul("Hal kecil"); Daftar(kecil) { BarisIngat(it) } }
        val uang = d.uangRutin.filter { !it.masuk && it.berikut.hari() <= hari }; if (uang.isNotEmpty()) { Judul("Tagihan"); Daftar(uang, 58.dp) { Baris(it.nama, nilai = uang(it.jumlah), ikon = Ikon.PETIR, warnaIkon = c.nila) } }
        val besok = d.padaHari(hari.plusDays(1)); if (besok.isNotEmpty()) { Judul("Besok"); Daftar(besok) { BarisIngat(it) } }
    }
}

@Composable
private fun KartuUcap(judul: String, ket: String) { val k = LocalContext.current
    Kartu(Modifier.ketuk { k.startActivity(CatatActivity.niat(k, CatatActivity.SUARA)) }) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Lencana(Ikon.MIKROFON, c.biru, true, 60.dp); Spacer(Modifier.width(16.dp)); Column { T(judul, 18, B6); T(ket, 15, warna = c.teks2) } } }
}

/** Tinjauan malam: pengingat, uang, lalu catatan harian. */
@Composable
fun TinjauanMalam(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val hari = LocalDate.now(); val kini = System.currentTimeMillis()
    var langkah by remember { mutableIntStateOf(0) }
    val lama = remember { d.harian.firstOrNull { it.tanggal == hari.toEpochDay() }?.jawaban ?: listOf("", "", "") }
    var jawab by remember { mutableStateOf(List(3) { lama.getOrElse(it) { "" } }) }
    var buatBesok by remember { mutableStateOf(true) }
    fun tutup(simpan: Boolean) {
        Gudang.ubah(k) { x ->
            var y = x.copy(malamDiisi = hari.toEpochDay())
            if (simpan && jawab.any { it.isNotBlank() }) y = y.isiHarian(hari, jawab)
            if (simpan && buatBesok && jawab[1].isNotBlank() && jawab[1] != lama.getOrNull(1)) y = y.simpanPengingat(Pengingat(0, jawab[1].trim().take(120), waktu = Mesin.besokPagi(y, kini), tingkat = Tingkat.BIASA), kini)
            y
        }
        Kabar.tutupHarian(k); nav.kembali(); nav.pesan = Pesan(if (simpan) "Hari ini sudah tersimpan" else "Dilewati untuk malam ini")
    }
    val kemajuan: @Composable ColumnScope.() -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Pengingat", "Uang", "Catatan").forEachIndexed { i, n -> Column(Modifier.weight(1f).ketuk { langkah = i }.padding(vertical = 8.dp)) { Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(if (i <= langkah) c.biru else c.isi)); T(n, 13, if (i == langkah) B6 else B4, if (i == langkah) c.teks else c.teks2, Modifier.padding(top = 6.dp)) } }
            Box(Modifier.size(44.dp).ketuk("Tutup") { nav.kembali() }, Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 18.dp) }
        }
    }
    when (langkah) {
        0 -> {
            val belum = d.terlewat(hari) + d.padaHari(hari).filter { it.waktu!! <= kini || it.tingkat == Tingkat.KECIL } + d.halKecil().filter { it.waktu == null }
            LayarSapa(Ikon.BULAN, c.nila, "Ada yang belum dicatat?", "Janji, belanja, uang, atau hal kecil hari ini.", { Tombol("Lanjut ke uang", Modifier.fillMaxWidth()) { langkah = 1 } }, kemajuan) {
                KartuUcap("Ucapkan semuanya", "Clue memisahkannya satu per satu")
                if (belum.isNotEmpty()) { Judul("Masih mau dikerjakan?"); belum.distinctBy { it.id }.forEach { p -> Kartu(Modifier.padding(bottom = 10.dp)) { Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { T(p.judul, 17, modifier = Modifier.weight(1f)); T("Sudah selesai", 15, B6, c.biru, Modifier.ketuk { nav.selesai(k, p) }.padding(8.dp)) }
                    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                        fun ke(w: Long) { Gudang.ubah(k) { it.simpanPengingat(p.copy(waktu = w), kini) }; Kabar.tutup(k, p.id) }
                        TombolKecil("Besok", Modifier.weight(1f)) { ke(Mesin.besokPagi(d, kini)) }
                        TombolKecil("Pilih hari", Modifier.weight(1f)) { nav.pilihWaktu(null) { ke(it) } }
                        TombolKecil("Tidak jadi", Modifier.weight(1f)) { Gudang.ubah(k) { x -> if (p.ulang == Ulang.TIDAK) x.copy(pengingat = x.pengingat.filter { it.id != p.id }) else x.lewatiPengingat(p.id, kini) }; Kabar.tutup(k, p.id); nav.pesan = Pesan("Tidak jadi: ${p.judul}", "Urungkan") { Gudang.ubah(k) { x -> x.copy(pengingat = x.pengingat.filter { it.id != p.id } + p) } } }
                    }
                } } } }
                val beres = d.pengingat.filter { it.selesaiPada?.hari() == hari }; if (beres.isNotEmpty()) { Judul("Selesai hari ini"); Daftar(beres) { BarisIngat(it) } }
            }
        }
        1 -> LayarSapa(Ikon.TUNAI, c.hijau, "Uang hari ini", d.keluarPada(hari).let { if (it == 0L) "Belum ada yang tercatat." else "Tercatat ${uang(it)}. Ada yang lain?" }, { Tombol("Tidak ada lagi", Modifier.fillMaxWidth()) { langkah = 2 } }, kemajuan) {
            if (d.uangCepat.isNotEmpty()) { T("Yang biasa Anda beli", 20, B6, modifier = Modifier.padding(bottom = 10.dp)); d.uangCepat.chunked(2).forEach { b -> Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                b.forEach { u -> val (i, w) = kategoriTampil(u.kategori, false)
                    Row(Modifier.weight(1f).ketuk { nav.uangCepat(k, u) }.clip(RoundedCornerShape(12.dp)).background(c.kartu).padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Lencana(i, w, true, 34.dp); Spacer(Modifier.width(10.dp)); Column { T(u.nama, 16, maks = 1); T(rupiah(u.jumlah), 14, warna = c.teks2) } } }
                if (b.size == 1) Spacer(Modifier.weight(1f)) } } }
            KartuUcap("Ucapkan", "Contoh: beli obat 45 ribu")
            Spacer(Modifier.height(10.dp)); TambahLain("Ketik sendiri") { nav.buka(Layar.UbahUang(0)) }
            val isi = d.transaksi.filter { it.waktu.hari() == hari }; if (isi.isNotEmpty()) { Judul("Sudah dicatat"); Daftar(isi, 64.dp) { BarisTransaksi(d, it) } }
        }
        else -> LayarSapa(Ikon.CATATAN, c.kuning, "Catatan harian", "Jawab singkat saja. Boleh dilewati.", { Tombol("Simpan dan selesai", Modifier.fillMaxWidth()) { tutup(true) }; Tombol("Lewati malam ini", Modifier.fillMaxWidth(), kedua = true) { tutup(false) } }, kemajuan) {
            listOf("Apa yang terjadi hari ini?", "Apa yang harus diingat besok?", "Di mana barang penting ditaruh?").forEachIndexed { i, q -> Kartu(Modifier.padding(bottom = 12.dp)) { Column(Modifier.padding(16.dp)) { T(q, 15, B6, c.teks2); IsianUcap(jawab[i]) { s -> jawab = jawab.mapIndexed { j, x -> if (j == i) s else x } } } } }
            if (jawab[1].isNotBlank()) Kartu { BarisSaklar("Buat pengingat besok", buatBesok, Ikon.LONCENG, c.merah, jawab[1].take(60)) { buatBesok = it } }
        }
    }
}

fun Nav.uangCepat(k: Context, u: UangCepat) {
    val sebelum = Gudang.kini.transaksi.map { it.id }.toSet()
    val x = Gudang.ubah(k) { d -> d.catatUang(Transaksi(0, JenisUang.KELUAR, u.jumlah, u.nama, u.kategori, if (d.dompet.any { it.id == u.dompet }) u.dompet else d.setelan.dompetUtama, null, System.currentTimeMillis())) }
    val id = x.transaksi.first { it.id !in sebelum }.id
    pesan = Pesan("${u.nama} ${rupiah(u.jumlah)} dicatat", "Urungkan") { Gudang.ubah(k) { y -> y.copy(transaksi = y.transaksi.filter { it.id != id }) } }
}

@Composable
fun TombolKecil(teks: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.ketuk(onClick = onClick).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(c.isi).padding(horizontal = 6.dp), Alignment.Center) { T(teks, 15, B6, c.biru, maks = 1) }

/** Isian yang juga bisa diucapkan. */
@Composable
private fun IsianUcap(nilai: String, ubah: (String) -> Unit) {
    val p = rememberPendengar { ubah((nilai.trim() + " " + it).trim()) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) p.mulai() }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Kolom(if (p.mendengar && p.sementara.isNotEmpty()) (nilai + " " + p.sementara).trim() else nilai, if (p.mendengar) "Mendengarkan" else "Ketik atau ucapkan", Modifier.weight(1f).heightIn(min = 44.dp), satuBaris = false, ubah = ubah)
        Box(Modifier.size(48.dp).ketuk(if (p.mendengar) "Berhenti" else "Ucapkan") { if (p.mendengar) p.berhenti() else if (p.diizinkan()) p.mulai() else izin.launch(Manifest.permission.RECORD_AUDIO) }.background(if (p.mendengar) c.merah else c.biru, CircleShape), Alignment.Center) { Gambar(Ikon.MIKROFON, Color.White, 24.dp) }
    }
    p.galat?.let { T(it, 13, warna = c.merahTeks, modifier = Modifier.padding(top = 6.dp)) }
}

/** Dibuka sekali: nama, izin, waktu, dan widget. */
@Composable
fun MulaiPertama(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    var langkah by remember { mutableIntStateOf(0) }
    var nama by remember { mutableStateOf(d.setelan.nama) }
    var pagi by remember { mutableIntStateOf(d.setelan.pagi) }; var malam by remember { mutableIntStateOf(d.setelan.malam) }
    var segar by remember { mutableIntStateOf(0) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { segar++ }
    SaatKembali { segar++ }
    fun selesai() { Gudang.ubah(k) { it.copy(setelan = it.setelan.copy(nama = nama.trim(), pagi = pagi, malam = malam, sudahMulai = true), terakhirDibuka = System.currentTimeMillis(), pagiTerakhir = if (System.currentTimeMillis() >= LocalDate.now().pada(pagi)) LocalDate.now().toEpochDay() else it.pagiTerakhir) }; nav.keUtama(0) }
    when (langkah) {
        0 -> LayarSapa(Ikon.LONCENG, c.biru, "Clue yang mengingat, bukan Anda", "Cukup ucapkan, foto, atau ketik. Clue akan mendatangi Anda pada waktunya.", { Tombol("Lanjut", Modifier.fillMaxWidth()) { langkah = 1 } }) {
            Kartu { BarisIsi(nama, "Nama panggilan (boleh kosong)") { nama = it } }
            Label("Kapan Clue menyapa?")
            Kartu {
                Baris("Sapaan pagi", "Isi hari itu", jam(pagi), Ikon.MATAHARI, c.jingga, panah = true) { nav.pilihJam("Sapaan pagi", pagi) { pagi = it } }; Pemisah(58.dp)
                Baris("Tinjauan malam", "Yang belum tercatat", jam(malam), Ikon.BULAN, c.nila, panah = true) { nav.pilihJam("Tinjauan malam", malam) { malam = it } }
            }
        }
        1 -> LayarSapa(Ikon.PERISAI, c.hijau, "Izinkan Clue berbunyi", "Ini yang membuat pengingat tetap datang walau Clue tidak dibuka.", { Tombol(if (key(segar) { masalahIzin(k) }.isEmpty()) "Lanjut" else "Lanjut saja", Modifier.fillMaxWidth()) { langkah = 2 } }) {
            DaftarIzin(segar) { if (Build.VERSION.SDK_INT >= 33 && !Kabar.diizinkan(k)) izin.launch(Manifest.permission.POST_NOTIFICATIONS) else k.mulai(it) }
        }
        else -> LayarSapa(Ikon.RUMAH, c.biru, "Pasang di layar utama", "Dengan widget, Anda bisa mencatat tanpa membuka Clue, dan selalu melihat yang harus diingat.", {
            Tombol("Pasang widget", Modifier.fillMaxWidth()) { pasangWidget(k); segar++ }; Tombol("Mulai memakai Clue", Modifier.fillMaxWidth(), kedua = true) { selesai() }
        }) { Kosong(if (key(segar) { WidgetClue.terpasang(k) }) "Widget sudah terpasang" else "Kalau tidak muncul pertanyaan", "Tekan lama bagian kosong di layar utama, pilih Widget, lalu cari Clue.") }
    }
}

@Composable
fun DaftarIzin(segar: Int, buka: (Intent) -> Unit) {
    val k = LocalContext.current
    val m = remember(segar) { masalahIzin(k) }
    if (m.isEmpty()) Kartu { Baris("Semua izin sudah siap", "Pengingat bisa berbunyi tepat waktu", ikon = Ikon.CENTANG, warnaIkon = Color(0xFF248A3D)) }
    else Daftar(m, 58.dp) { x -> Baris(x.judul, x.ket, ikon = Ikon.LONCENG, warnaIkon = c.jingga, panah = true) { buka(x.buka(k)) } }
}
