package id.clue.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Address
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

/* ---------- Cari dan tanya ---------- */

/** Mengucapkan jawaban, hanya kalau pertanyaannya juga diucapkan. */
@Composable
private fun Ucapkan(teks: String, boleh: Boolean) {
    val k = LocalContext.current; var siap by remember { mutableStateOf(false) }
    val alat = remember(boleh) { if (!boleh) null else runCatching { TextToSpeech(k.applicationContext) { siap = it == TextToSpeech.SUCCESS } }.getOrNull() }
    DisposableEffect(alat) { onDispose { runCatching { alat?.stop(); alat?.shutdown() } } }
    LaunchedEffect(siap, teks) { if (siap && alat != null) runCatching {
        // Tanpa suara bahasa Indonesia, lebih baik diam daripada salah ucap.
        if (alat.setLanguage(Locale("id", "ID")) >= TextToSpeech.LANG_AVAILABLE) alat.speak(teks.replace("Rp", "rupiah ").take(300), TextToSpeech.QUEUE_FLUSH, null, "jawab")
    } }
}

@Composable
fun KartuJawaban(d: Data, tanya: String, suara: Boolean) {
    val j = remember(tanya, d) { Penjawab.jawab(tanya, d) }
    val teks = samar(j.teks)
    Ucapkan(teks, suara)
    Kartu { Row(Modifier.padding(16.dp)) { Lencana(Ikon.CARI, c.biru, true, 36.dp); Spacer(Modifier.width(12.dp)); T(teks, 19, B6, modifier = Modifier.weight(1f)) } }
}

@Composable
fun CariTanya(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    var q by remember { nav.isian(Layar.Cari) { "" } }
    var suara by remember { mutableStateOf(false) }
    val p = rememberPendengar { q = it; suara = true }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) p.mulai() }
    Halaman("Cari atau tanya", kembali = "Beranda") {
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.isi).padding(start = 12.dp).heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                Gambar(Ikon.CARI, c.teks2, 18.dp); Spacer(Modifier.width(9.dp))
                Kolom(if (p.mendengar) p.sementara else q, if (p.mendengar) "Mendengarkan" else "Contoh: di mana kunci cadangan?", Modifier.weight(1f), fokus = q.isEmpty()) { q = it; suara = false }
                if (q.isNotEmpty() && !p.mendengar) Box(Modifier.size(44.dp).ketuk("Hapus") { q = "" }, Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 15.dp) }
                Box(Modifier.size(50.dp).ketuk(if (p.mendengar) "Berhenti" else "Ucapkan") { if (p.mendengar) p.berhenti() else if (p.diizinkan()) p.mulai() else izin.launch(Manifest.permission.RECORD_AUDIO) }, Alignment.Center) { Gambar(Ikon.MIKROFON, if (p.mendengar) c.merah else c.biru, 24.dp) }
            }
            p.galat?.let { Kaki(it, c.merahTeks) }
            Spacer(Modifier.height(14.dp))
        }
        val t = q.trim()
        if (t.length < 2) item {
            Label("Bisa ditanya seperti ini")
            Kartu { listOf("Di mana kunci cadangan?", "Besok ada apa saja?", "Berapa pengeluaran makan bulan ini?", "Kapan terakhir servis motor?", "Berapa saldo GoPay?").forEachIndexed { i, x -> if (i > 0) Pemisah(); Baris(x, warnaJudul = c.biru) { q = x; suara = false } } }
            Kaki("Clue menjawab dari catatan Anda sendiri, tanpa internet.")
        } else if (Penjawab.pertanyaan(t)) {
            val j = Penjawab.jawab(t, d)
            item { KartuJawaban(d, t, suara) }
            hasil(d, j.pengingat, j.transaksi, j.catatan, j.harian, j.dompet, nav)
        } else {
            fun cocok(vararg s: String) = t.split(' ').filter { it.isNotBlank() }.all { kata -> s.any { it.contains(kata, true) } }
            val a = d.pengingat.filter { cocok(it.judul, it.alasan) }.sortedBy { it.selesaiPada != null }.take(20); val b = d.transaksi.filter { cocok(it.nama, it.kategori) }.take(20)
            val e = d.catatan.filter { x -> cocok(x.judul, x.isi, x.butir.joinToString(" ") { it.teks }) }.sortedByDescending { it.diubah }.take(20)
            val f = d.harian.filter { x -> cocok(*x.jawaban.toTypedArray()) }.sortedByDescending { it.tanggal }.take(10)
            if (a.isEmpty() && b.isEmpty() && e.isEmpty() && f.isEmpty()) item { Kosong("Tidak ditemukan", "Coba satu kata saja, misalnya nama barangnya.") }
            hasil(d, a, b, e, f, emptyList(), nav)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.hasil(d: Data, p: List<Pengingat>, t: List<Transaksi>, n: List<Catatan>, h: List<HarianIsi>, w: List<Dompet>, nav: Nav) {
    if (n.isNotEmpty()) item { Judul("Catatan"); Daftar(n, 16.dp) { x -> Baris(x.judul.ifBlank { "Tanpa judul" }, x.cuplikan(), tebal = true, panah = true) { nav.buka(Layar.UbahCatatan(x.id)) } } }
    if (p.isNotEmpty()) item { Judul("Pengingat"); Daftar(p) { BarisIngat(it, true) } }
    if (t.isNotEmpty()) item { Judul("Keuangan"); Daftar(t, 64.dp) { BarisTransaksi(d, it) } }
    if (h.isNotEmpty()) item { Judul("Catatan harian"); Daftar(h, 16.dp) { x -> Baris(LocalDate.ofEpochDay(x.tanggal).akrab(), x.jawaban.filter { it.isNotBlank() }.joinToString("\n"), tebal = true) } }
    if (w.isNotEmpty()) item { Judul("Dompet"); Daftar(w, 64.dp) { x -> Baris(x.nama, nilai = uang(d.saldo(x.id)), ikon = ikonDompet(x.ikon), warnaIkon = Color(x.warna), bulat = true, panah = true) { nav.buka(Layar.RincianDompet(x.id)) } } }
}

/* ---------- Kategori dan batas ---------- */

@Composable
fun KategoriAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val hari = LocalDate.now()
    Halaman("Batas belanja", kembali = "Kembali") {
        item {
            Label("Kategori dan batas sebulan")
            Kartu { d.katKeluar.forEachIndexed { i, n -> val (g, w) = kategoriTampil(n, false); val b = d.batasBelanja[n] ?: 0
                if (i > 0) Pemisah(64.dp)
                Baris(n, "Bulan ini ${uang(d.belanjaBulan(n, hari))}", if (b > 0) uang(b) else "Tanpa batas", g, w, true, true) { nav.aturKategori(k, n) } } }
            Kaki("Clue memberi tahu saat belanja mencapai 80 persen, dan saat batasnya terlewati.")
            Spacer(Modifier.height(14.dp)); TambahLain("Tambah kategori") { nav.aturKategori(k, null) }
        }
    }
}

private fun Nav.aturKategori(k: Context, nama: String?) {
    lembar = {
        val d = Gudang.kini
        var n by remember { mutableStateOf(nama.orEmpty()) }; var b by remember { mutableLongStateOf(d.batasBelanja[nama] ?: 0L) }
        val kembar = nama == null && d.katKeluar.any { it.equals(n.trim(), true) }
        JudulLembar(nama ?: "Kategori baru", "Simpan") { val x = n.trim(); if (x.isNotBlank() && !kembar) {
            Gudang.ubah(k) { y -> y.copy(kategoriSendiri = if (nama == null) y.kategoriSendiri + x else y.kategoriSendiri, batasBelanja = if (b > 0) y.batasBelanja + (x to b) else y.batasBelanja - x) }; lembar = null } }
        Kartu { if (nama == null) { BarisIsi(n, "Nama, contoh: Kucing", fokus = true) { n = it.take(30) }; Pemisah() }; BarisUang("Batas sebulan", b, "Nol berarti tanpa batas") { b = it } }
        if (kembar) Kaki("Kategori ini sudah ada.", c.merahTeks)
        if (nama != null && nama in d.kategoriSendiri) { Spacer(Modifier.height(14.dp)); Tombol("Hapus kategori", Modifier.fillMaxWidth(), kedua = true, warna = c.merahTeks) {
            Gudang.ubah(k) { y -> y.copy(kategoriSendiri = y.kategoriSendiri - nama, batasBelanja = y.batasBelanja - nama) }; lembar = null; pesan = Pesan("Kategori dihapus. Transaksi lamanya tetap ada") } }
    }
}

/* ---------- Notifikasi bank ---------- */

@Composable
fun BankAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    var segar by remember { mutableIntStateOf(0) }; SaatKembali { segar++ }
    val nyala = remember(segar) { PendengarBank.aktif(k) }
    Halaman("Notifikasi bank", kembali = "Kembali") {
        item {
            Kartu { Baris("Izin membaca notifikasi", if (nyala) "Sudah nyala" else "Belum nyala", ikon = Ikon.LONCENG, warnaIkon = if (nyala) c.hijau else c.jingga, panah = true) {
                val i = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, PendengarBank.komponen(k).flattenToString()) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                runCatching { k.startActivity(i) }.onFailure { k.mulai(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } } }
            Kaki("Clue hanya membaca notifikasi dari aplikasi yang Anda pilih di bawah. Isinya diolah di ponsel ini dan tidak dikirim ke mana pun. Setiap transaksi ditanyakan dulu sebelum dicatat.")
            if (!nyala && Build.VERSION.SDK_INT >= 33) {
                Label("Kalau tombolnya tidak bisa dinyalakan")
                Kartu { Baris("Buka info aplikasi Clue", "Ketuk titik tiga di kanan atas, pilih \"Izinkan setelan terbatas\", lalu kembali ke sini", ikon = Ikon.GEMBOK, warnaIkon = c.abu, panah = true) { k.mulai(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${k.packageName}"))) } }
                Kaki("Android meminta langkah ini untuk aplikasi yang tidak dipasang dari Play Store.")
            }
            Label("Aplikasi yang dibaca")
            if (d.aplikasiUang.isNotEmpty()) { Daftar(d.aplikasiUang, 58.dp) { a -> Baris(a.nama, "Masuk ke dompet ${d.dompet.firstOrNull { it.id == a.dompet }?.nama ?: "utama"}", ikon = Ikon.PONSEL, panah = true) {
                nav.pilih(a.nama, listOf("Ganti dompet", "Berhenti membaca"), -1) { i -> if (i == 0) nav.pilih("Dompet", d.dompet.map { it.nama }, d.dompet.indexOfFirst { it.id == a.dompet }) { j -> Gudang.ubah(k) { x -> x.copy(aplikasiUang = x.aplikasiUang.map { if (it.paket == a.paket) it.copy(dompet = d.dompet[j].id) else it }) } }
                    else Gudang.ubah(k) { x -> x.copy(aplikasiUang = x.aplikasiUang.filter { it.paket != a.paket }) } } } }; Spacer(Modifier.height(12.dp)) }
            TambahLain("Tambah aplikasi") {
                val semua = PendengarBank.daftarAplikasi(k).filter { x -> d.aplikasiUang.none { it.paket == x.first } }
                nav.pilih("Pilih aplikasi", semua.map { it.second }, -1) { i -> val a = semua[i]
                    nav.pilih("Uangnya di dompet mana?", d.dompet.map { it.nama }, d.dompet.indexOfFirst { w -> a.second.contains(w.nama.removePrefix("Bank "), true) }) { j ->
                        Gudang.ubah(k) { x -> x.copy(aplikasiUang = x.aplikasiUang + AplikasiUang(a.first, a.second, d.dompet[j].id)) } } }
            }
        }
    }
}

@Composable
fun UsulanUang(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    Halaman("Perlu diperiksa", kembali = "Kembali") {
        if (d.usulan.isEmpty()) item { Kosong("Semua sudah diperiksa", "Transaksi baru dari notifikasi bank akan muncul di sini.") }
        d.usulan.forEach { u -> item(u.id) {
            Kartu(Modifier.padding(bottom = 12.dp).animateItem()) { Column(Modifier.padding(16.dp)) {
                Row { Column(Modifier.weight(1f)) { T(u.nama, 18, B6); T("${u.asal}, ${u.waktu.akrab()}", 15, warna = c.teks2) }; T((if (u.masuk) "+" else "−") + uang(u.jumlah), 18, B6, if (u.masuk) c.masuk else c.teks) }
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Tombol("Catat", Modifier.weight(1f), tinggi = 44.dp) { Gudang.ubah(k) { it.terimaUsulan(u.id) }; Kabar.tutupUsulan(k, u.id); nav.pesan = Pesan("${u.nama} dicatat") }
                    if (!u.masuk) Tombol("Kategori", Modifier.weight(1f), kedua = true, tinggi = 44.dp) { nav.pilih("Catat sebagai", d.katKeluar, -1) { i -> Gudang.ubah(k) { it.terimaUsulan(u.id, d.katKeluar[i]) }; Kabar.tutupUsulan(k, u.id) } }
                    Tombol("Abaikan", Modifier.weight(1f), kedua = true, tinggi = 44.dp) { Gudang.ubah(k) { it.buangUsulan(u.id) }; Kabar.tutupUsulan(k, u.id); nav.pesan = Pesan("Diabaikan", "Urungkan") { Gudang.ubah(k) { it.copy(usulan = listOf(u) + it.usulan) } } }
                }
            } }
        } }
        if (d.usulan.isNotEmpty()) item { Kaki("Kalau transaksinya sudah Anda catat sendiri, atau hanya pindah dompet, pilih Abaikan.") }
    }
}

/* ---------- Orang kepercayaan ---------- */

@Composable
fun OrangAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan
    fun atur(f: (Setelan) -> Setelan) = Gudang.ubah(k) { it.copy(setelan = f(it.setelan)) }
    val benar = s.orangEmail.isBlank() || Regex("[^\\s@<>]+@[^\\s@<>]+\\.[^\\s@<>]+").matches(s.orangEmail)
    val siap = s.email && s.emailPengirim.isNotBlank() && Rahasia.ada(k)
    Halaman("Orang kepercayaan", kembali = "Kembali") {
        item {
            T("Kalau pengingat yang Anda tandai tidak dijawab, Clue mengirim email ke orang ini supaya Anda diingatkan langsung.", 16, warna = c.teks2, modifier = Modifier.padding(horizontal = 4.dp))
            Label("Siapa")
            Kartu { BarisIsi(s.orangNama, "Nama") { v -> atur { it.copy(orangNama = v) } }; Pemisah(); BarisIsi(s.orangEmail, "Alamat email", papan = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false)) { v -> atur { it.copy(orangEmail = v.trim()) } } }
            if (!benar) Kaki("Alamat email ini belum lengkap.", c.merahTeks)
            Spacer(Modifier.height(16.dp)); val m = listOf(15, 30, 60, 120, 240); val n = listOf("15 menit", "30 menit", "1 jam", "2 jam", "4 jam")
            Kartu { Baris("Dikabari setelah", nilai = n[m.indexOf(s.orangMenit).coerceAtLeast(0)], ikon = Ikon.JAM, panah = true) { nav.pilih("Dikabari setelah", n, m.indexOf(s.orangMenit)) { i -> atur { it.copy(orangMenit = m[i]) } } } }
            if (!siap) { Label("Perlu diatur dulu"); Kartu { Baris("Email pengirim", "Clue mengirim lewat email Anda sendiri", ikon = Ikon.SURAT, warnaIkon = c.jingga, panah = true) { nav.buka(Layar.EmailAtur) } } }
            else if (s.orangEmail.isNotBlank() && benar) { Spacer(Modifier.height(16.dp)); Tombol("Kirim email perkenalan", Modifier.fillMaxWidth(), kedua = true) {
                Surat.kirim(k, "Anda menjadi orang kepercayaan", "Halo ${s.orangNama},\n\n${s.nama.ifBlank { "Seseorang yang mengenal Anda" }} memakai aplikasi pengingat Clue dan memilih Anda sebagai orang kepercayaan. Kalau ada pengingat penting yang tidak dijawab, Anda akan menerima email seperti ini.", s.orangEmail)
                nav.pesan = Pesan("Email perkenalan akan dikirim") } }
            Kaki("Nyalakan \"Kabari orang kepercayaan\" di tiap pengingat yang memerlukannya. Yang tidak ditandai tidak pernah dikirim.")
        }
    }
}

/* ---------- Tempat ---------- */

@Composable
fun TempatAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val lingkup = rememberCoroutineScope()
    var segar by remember { mutableIntStateOf(0) }; SaatKembali { segar++; Lokasi.atur(k, Gudang.kini) }
    val dekat = remember(segar) { Lokasi.izinDekat(k) }; val penuh = remember(segar) { Lokasi.izinPenuh(k) }
    var nama by remember { mutableStateOf("") }; var alamat by remember { mutableStateOf("") }; var sibuk by remember { mutableStateOf(false) }; var galat by remember { mutableStateOf<String?>(null) }
    var hasil by remember { mutableStateOf<List<Address>>(emptyList()) }
    fun simpan(n: String, a: Double, b: Double) { Gudang.ubah(k) { x -> val (y, id) = x.idBaru(); y.copy(tempat = y.tempat + Tempat(id, n.trim().ifBlank { "Tempat ${y.tempat.size + 1}" }, a, b)) }; nama = ""; alamat = ""; hasil = emptyList(); galat = null; nav.pesan = Pesan("Tempat disimpan") }
    val izinLatar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { segar++; if (!it) k.mulai(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${k.packageName}"))) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { segar++ }
    Halaman("Tempat", kembali = "Kembali") {
        item {
            if (!penuh) {
                Kosong(if (!dekat) "Izinkan lokasi" else "Satu izin lagi", if (!dekat) "Supaya Clue bisa mengingatkan saat Anda tiba di suatu tempat." else "Pilih \"Izinkan sepanjang waktu\", supaya pengingat tetap berbunyi saat Clue tidak dibuka.")
                Spacer(Modifier.height(12.dp))
                Tombol(if (!dekat) "Izinkan lokasi" else "Izinkan sepanjang waktu", Modifier.fillMaxWidth()) { if (!dekat) izin.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) else if (Build.VERSION.SDK_INT >= 29) izinLatar.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
            }
            if (d.tempat.isNotEmpty()) { Label("Tempat tersimpan"); Daftar(d.tempat, 58.dp) { t -> Baris(t.nama, "Dalam jarak ${t.jari} meter", ikon = Ikon.TEMPAT, warnaIkon = c.hijau, panah = true) {
                nav.pilih(t.nama, listOf("Jarak 100 meter", "Jarak 200 meter", "Jarak 500 meter", "Lihat di peta", "Hapus tempat"), listOf(100, 200, 500).indexOf(t.jari)) { i -> when (i) {
                    in 0..2 -> Gudang.ubah(k) { x -> x.copy(tempat = x.tempat.map { if (it.id == t.id) it.copy(jari = listOf(100, 200, 500)[i]) else it }) }
                    3 -> runCatching { k.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${t.lintang},${t.bujur}?q=${t.lintang},${t.bujur}"))) }.onFailure { nav.pesan = Pesan("Tidak ada aplikasi peta di ponsel ini") }
                    else -> if (d.pengingat.any { it.selesaiPada == null && it.menungguTempat && it.tempat == t.id }) nav.pesan = Pesan("Masih dipakai pengingat yang belum selesai") else Gudang.ubah(k) { x -> x.copy(tempat = x.tempat.filter { it.id != t.id }) } } } } } }
            Label("Tambah tempat")
            Kartu { BarisIsi(nama, "Nama, contoh: Rumah") { nama = it } }
            Spacer(Modifier.height(10.dp))
            Tombol(if (sibuk) "Mencari lokasi" else "Pakai lokasi saya sekarang", Modifier.fillMaxWidth(), Ikon.TEMPAT, aktif = !sibuk) {
                if (!dekat) izin.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else if (!Lokasi.nyala(k)) k.mulai(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                else { sibuk = true; galat = null; Lokasi.sekarang(k) { l -> sibuk = false; if (l == null) galat = "Lokasi belum ditemukan. Coba di dekat jendela atau di luar." else if (l.accuracy > 300) galat = "Lokasinya belum cukup tepat. Coba lagi sebentar." else simpan(nama, l.latitude, l.longitude) } }
            }
            Label("Atau cari alamatnya")
            Kartu { BarisIsi(alamat, "Contoh: Pasar Minggu, Jakarta") { alamat = it } }
            Spacer(Modifier.height(10.dp))
            Tombol("Cari alamat", Modifier.fillMaxWidth(), kedua = true, aktif = alamat.length > 3 && !sibuk) { sibuk = true; galat = null; lingkup.launch {
                val h = withContext(Dispatchers.IO) { runCatching { Lokasi.cari(k, alamat.trim()) } }; sibuk = false; hasil = h.getOrDefault(emptyList())
                if (hasil.isEmpty()) galat = if (h.isFailure) "Pencarian alamat butuh internet. Coba lagi." else "Alamat tidak ditemukan. Tambahkan nama kota." } }
            galat?.let { Kaki(it, c.merahTeks) }
            if (hasil.isNotEmpty()) { Spacer(Modifier.height(12.dp)); Daftar(hasil, 16.dp) { a -> Baris((0..a.maxAddressLineIndex).joinToString(", ") { a.getAddressLine(it) }.ifBlank { a.featureName ?: "Tanpa nama" }, panah = true) { simpan(nama.ifBlank { alamat.substringBefore(',') }, a.latitude, a.longitude) } } }
            Kaki("Setelah disimpan, cukup ucapkan \"kalau sampai rumah, siram tanaman\". Pengingatnya bisa terlambat beberapa menit, karena ponsel menghemat baterai.")
        }
    }
}

/* ---------- Cadangan otomatis ---------- */

@Composable
fun CadanganAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan; val lingkup = rememberCoroutineScope()
    var sibuk by remember { mutableStateOf(false) }
    fun jalan() { sibuk = true; lingkup.launch { val ok = withContext(Dispatchers.IO) { Cadangan.jalankan(k) }; sibuk = false; nav.pesan = Pesan(if (ok) "Cadangan tersimpan" else "Cadangan gagal. Pilih tempat lain") } }
    val pilih = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) {
        val izin = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val tetap = runCatching { k.contentResolver.takePersistableUriPermission(u, izin) }.isSuccess
        if (!tetap) nav.pesan = Pesan("Tempat ini tidak bisa dipakai untuk cadangan otomatis")
        else { if (s.cadanganUri.isNotBlank() && s.cadanganUri != u.toString()) runCatching { k.contentResolver.releasePersistableUriPermission(Uri.parse(s.cadanganUri), izin) }
            Cadangan.jadwalkan(k, Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(cadanganUri = u.toString(), cadanganGagal = false)) }); jalan() }
    } }
    Halaman("Cadangan otomatis", kembali = "Kembali") {
        item {
            if (s.cadanganUri.isBlank()) {
                Kosong("Simpan sendiri tiap minggu", "Pilih tempatnya sekali saja. Pilih Google Drive supaya data tetap ada kalau ponsel hilang atau rusak.")
                Spacer(Modifier.height(14.dp)); Tombol("Pilih tempat", Modifier.fillMaxWidth()) { pilih.launch("clue-cadangan.zip") }
            } else {
                Kartu {
                    Baris("Cadangan terakhir", nilai = if (s.cadanganTerakhir == 0L) "Belum ada" else s.cadanganTerakhir.akrab(), ikon = Ikon.AWAN, warnaIkon = if (s.cadanganGagal) c.merah else c.hijau); Pemisah(58.dp)
                    Baris("Ganti tempat", ikon = Ikon.TUKAR, panah = true) { pilih.launch("clue-cadangan.zip") }
                }
                if (s.cadanganGagal) Kaki("Yang terakhir gagal. Pilih tempatnya lagi.", c.merahTeks)
                Spacer(Modifier.height(14.dp)); Tombol(if (sibuk) "Menyimpan" else "Simpan sekarang", Modifier.fillMaxWidth(), aktif = !sibuk) { jalan() }
                Spacer(Modifier.height(10.dp)); Tombol("Matikan", Modifier.fillMaxWidth(), kedua = true, warna = c.merahTeks) { Cadangan.jadwalkan(k, Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(cadanganUri = "", cadanganGagal = false)) }) }
            }
            Kaki("Isinya semua catatan, keuangan, dan foto. Sandi email tidak ikut disimpan. Berkas yang sama ditimpa tiap minggu.")
        }
    }
}
