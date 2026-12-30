package id.clue.app.ui

import android.app.KeyguardManager
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.clue.app.BuildConfig
import id.clue.app.R
import id.clue.app.data.*
import id.clue.app.sistem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SaatKembali(f: () -> Unit) {
    val p = LocalLifecycleOwner.current; val g by rememberUpdatedState(f)
    DisposableEffect(p) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) g() }; p.lifecycle.addObserver(o); onDispose { p.lifecycle.removeObserver(o) } }
}

fun pasangWidget(k: Context): Boolean = AppWidgetManager.getInstance(k)?.let { it.isRequestPinAppWidgetSupported && it.requestPinAppWidget(ComponentName(k, WidgetClue::class.java), null, null) } == true

private fun atur(k: Context, f: (Setelan) -> Setelan) = Gudang.ubah(k) { it.copy(setelan = f(it.setelan)) }

@Composable
fun Pengaturan(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan; val lingkup = rememberCoroutineScope()
    val simpanKe = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) lingkup.launch {
        val h = withContext(Dispatchers.IO) { runCatching { Gudang.cadangkan(k, u) } }; nav.pesan = Pesan(if (h.isSuccess) "Cadangan tersimpan" else "Cadangan gagal dibuat") } }
    val ambil = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) nav.yakin("Ganti semua data?", "Isi Clue sekarang akan diganti dengan isi cadangan.", "Ganti") { lingkup.launch {
        val h = withContext(Dispatchers.IO) { runCatching { Gudang.pulihkan(k, u) } }; nav.pesan = Pesan(if (h.isSuccess) "Data sudah dipulihkan" else "Berkas ini bukan cadangan Clue") } } }
    Halaman("Pengaturan", kembali = "Beranda") {
        item {
            Kartu { BarisIsi(s.nama, "Nama panggilan") { v -> atur(k) { it.copy(nama = v) } } }
            Label("Mengingatkan")
            Kartu {
                Baris("Anti lupa", "Sapaan, widget, dan izin", ikon = Ikon.MATAHARI, warnaIkon = c.jingga, panah = true) { nav.buka(Layar.AntiLupa) }; Pemisah(58.dp)
                BarisSaklar("Notifikasi ponsel", s.notifikasi, Ikon.LONCENG, c.merah) { v -> atur(k) { it.copy(notifikasi = v) } }; Pemisah(58.dp)
                Baris("Kirim email juga", nilai = if (s.email) "Nyala" else "Mati", ikon = Ikon.SURAT, panah = true) { nav.buka(Layar.EmailAtur) }; Pemisah(58.dp)
                Baris("Orang kepercayaan", nilai = if (s.orangEmail.isBlank()) "Atur" else s.orangNama.ifBlank { "Nyala" }, ikon = Ikon.ORANG, warnaIkon = c.toska, panah = true) { nav.buka(Layar.OrangAtur) }; Pemisah(58.dp)
                Baris("Tempat", nilai = if (d.tempat.isEmpty()) "Tambah" else "${d.tempat.size}", ikon = Ikon.TEMPAT, warnaIkon = c.hijau, panah = true) { nav.buka(Layar.TempatAtur) }; Pemisah(58.dp)
                Baris("Google Calendar", nilai = if (Kalender.diizinkan(k) && (s.kalenderTujuan != null || s.kalenderTampil)) "Tersambung" else "Sambungkan", ikon = Ikon.KALENDER, warnaIkon = c.merah, panah = true) { nav.buka(Layar.KalenderAtur) }
            }
            Kaki(if (s.notifikasi) "Pengingat Alarm berbunyi di layar penuh sampai dijawab." else "Notifikasi dimatikan. Hanya pengingat Alarm yang tetap berbunyi.")
            Label("Keuangan")
            Kartu {
                Baris("Kategori dan batas belanja", ikon = Ikon.MAKAN, warnaIkon = c.jingga, panah = true) { nav.buka(Layar.KategoriAtur) }; Pemisah(58.dp)
                Baris("Baca notifikasi bank", nilai = if (d.aplikasiUang.isNotEmpty() && PendengarBank.aktif(k)) "Nyala" else "Mati", ikon = Ikon.BANK, panah = true) { nav.buka(Layar.BankAtur) }; Pemisah(58.dp)
                BarisSaklar("Sembunyikan nominal", s.sembunyiUang, Ikon.MATA, c.nila, "Di aplikasi, widget, dan notifikasi") { v -> atur(k) { it.copy(sembunyiUang = v) } }
            }
            Label("Tampilan"); val tema = listOf("Ikuti ponsel", "Terang", "Gelap")
            Kartu { Baris("Mode gelap", nilai = tema[s.tema], ikon = Ikon.BULAN, warnaIkon = c.nila, panah = true) { nav.pilih("Tampilan", tema, s.tema) { i -> atur(k) { it.copy(tema = i) } } } }
            Label("Keamanan dan data")
            Kartu {
                BarisSaklar("Kunci dengan sidik jari", s.kunciSidikJari, Ikon.GEMBOK, c.hijau) { v ->
                    if (v && !k.getSystemService(KeyguardManager::class.java).isDeviceSecure) nav.pesan = Pesan("Pasang sidik jari atau PIN di ponsel dulu") else atur(k) { it.copy(kunciSidikJari = v) } }; Pemisah(58.dp)
                Baris("Laporan PDF", ikon = Ikon.CATATAN, warnaIkon = c.nila, panah = true) { nav.buka(Layar.Laporan) }; Pemisah(58.dp)
                Baris("Cadangan otomatis", nilai = if (s.cadanganUri.isBlank()) "Mati" else if (s.cadanganGagal) "Gagal" else "Tiap minggu", ikon = Ikon.ULANG, warnaIkon = c.hijau, panah = true) { nav.buka(Layar.CadanganAtur) }; Pemisah(58.dp)
                Baris("Simpan cadangan", ikon = Ikon.AWAN, panah = true) { simpanKe.launch("clue-${LocalDate.now()}.zip") }; Pemisah(58.dp)
                Baris("Ambil dari cadangan", ikon = Ikon.TURUN, warnaIkon = c.abu, panah = true) { ambil.launch(arrayOf("application/zip", "application/octet-stream")) }
            }
            Kaki("Data tersimpan di ponsel ini, dan ikut cadangan otomatis Google kalau fitur itu aktif di ponsel. Nyalakan juga cadangan otomatis ke Google Drive. Kunci hanya menutup aplikasi. Widget tetap menampilkan pengingat.")
            Label("Tentang"); Kartu { Baris("Clue", "Huruf Inter, lisensi SIL Open Font", "Versi ${BuildConfig.VERSION_NAME}") }
        }
    }
}

@Composable
fun AntiLupa(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan
    var segar by remember { mutableIntStateOf(0) }; SaatKembali { segar++ }
    Halaman("Anti lupa", kembali = "Kembali") {
        item {
            Label("Izin ponsel"); DaftarIzin(segar) { k.mulai(it) }
            if (listOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "infinix", "tecno", "huawei", "honor").any { Build.MANUFACTURER.contains(it, true) })
                Kaki("Di ponsel ${Build.MANUFACTURER}, nyalakan juga \"Mulai otomatis\" untuk Clue di pengaturan aplikasi ponsel, supaya pengingat tidak dihentikan.")
            Label("Sapaan harian")
            Kartu {
                Baris("Sapaan pagi", nilai = jam(s.pagi), ikon = Ikon.MATAHARI, warnaIkon = c.jingga, panah = true) { nav.pilihJam("Sapaan pagi", s.pagi) { v -> atur(k) { it.copy(pagi = v) } } }; Pemisah(58.dp)
                Baris("Tinjauan malam", nilai = jam(s.malam), ikon = Ikon.BULAN, warnaIkon = c.nila, panah = true) { nav.pilihJam("Tinjauan malam", s.malam) { v -> atur(k) { it.copy(malam = v) } } }; Pemisah(58.dp)
                BarisSaklar("Saat ponsel dicas malam", s.saatDicas, Ikon.PETIR, c.hijau, "Bertanya sekali lagi kalau belum diisi") { v -> atur(k) { it.copy(saatDicas = v) } }
            }
            Label("Selalu terlihat")
            Kartu {
                Baris("Widget layar utama", nilai = if (remember(segar) { WidgetClue.terpasang(k) }) "Terpasang" else "Pasang", ikon = Ikon.RUMAH, panah = true) { nav.buka(Layar.WidgetAtur) }; Pemisah(58.dp)
                BarisSaklar("Notifikasi hal berikutnya", s.menetap, Ikon.GEMBOK, c.abu, "Selalu ada, dan bisa dibalas untuk mencatat") { v -> atur(k) { it.copy(menetap = v) } }
            }
            Label("Kalau saya tidak menjawab")
            Kartu { Baris("Penting", nilai = "Ulang 10 menit", ikon = Ikon.LONCENG, warnaIkon = c.merah); Pemisah(58.dp); Baris("Alarm", nilai = "Ulang 5 menit", ikon = Ikon.BENDERA, warnaIkon = c.merah) }
            Label("Jam tenang")
            Kartu {
                BarisSaklar("Tahan ulangan saat tidur", s.jamTenang, Ikon.BULAN, c.nila) { v -> atur(k) { it.copy(jamTenang = v) } }
                if (s.jamTenang) { Pemisah(58.dp); Baris("Mulai", nilai = jam(s.tenangDari), ikon = Ikon.JAM, warnaIkon = c.abu, panah = true) { nav.pilihJam("Mulai", s.tenangDari) { v -> atur(k) { it.copy(tenangDari = v) } } }; Pemisah(58.dp)
                    Baris("Sampai", nilai = jam(s.tenangSampai), ikon = Ikon.JAM, warnaIkon = c.abu, panah = true) { nav.pilihJam("Sampai", s.tenangSampai) { v -> atur(k) { it.copy(tenangSampai = v) } } } }
            }
            Kaki("Pengingat tetap berbunyi pada jadwalnya, termasuk malam hari. Yang ditahan hanya ulangannya, setelah satu jam pertama.")
            Label("Penjaga"); val h = listOf(0, 1, 2, 3, 7); val n = listOf("Mati", "1 hari", "2 hari", "3 hari", "7 hari")
            Kartu { Baris("Clue tidak dibuka", nilai = n[h.indexOf(s.penjagaHari).coerceAtLeast(0)], ikon = Ikon.PERISAI, warnaIkon = c.toska, panah = true) { nav.pilih("Ingatkan kalau Clue tidak dibuka", n, h.indexOf(s.penjagaHari)) { i -> atur(k) { it.copy(penjagaHari = h[i]) } } } }
            Kaki("Clue mengirim notifikasi" + if (s.email) " dan email." else ". Nyalakan email supaya dikirim ke sana juga.")
        }
    }
}

@Composable
fun WidgetAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current
    Halaman("Widget", kembali = "Kembali") {
        item {
            Tombol("Pasang widget di layar utama", Modifier.fillMaxWidth()) { if (!pasangWidget(k)) nav.pesan = Pesan("Tekan lama layar utama, pilih Widget, lalu cari Clue") }
            Kaki("Ukurannya bisa ditarik: kecil, lebar, atau besar dengan daftar hari ini.")
            if (Build.VERSION.SDK_INT >= 33) { Spacer(Modifier.height(14.dp)); Tombol("Tambah tombol di panel cepat", Modifier.fillMaxWidth(), kedua = true) {
                k.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(k, KotakCepat::class.java), k.getString(R.string.kotak), Icon.createWithResource(k, R.drawable.ic_notif), k.mainExecutor) {} }
                Kaki("Usap layar dari atas untuk mencatat saat memakai aplikasi lain.") }
            Label("Uang sekali ketuk")
            Kartu {
                d.uangCepat.forEachIndexed { i, u -> Baris(u.nama, d.dompet.firstOrNull { it.id == u.dompet }?.nama, rupiah(u.jumlah), panah = true) { nav.ubahCepat(k, i) }; Pemisah() }
                Baris("Tambah tombol", warnaJudul = c.biru) { nav.ubahCepat(k, -1) }
            }
            Kaki("Tiga yang pertama muncul di widget besar. Semuanya muncul di tinjauan malam.")
        }
    }
}

private fun Nav.ubahCepat(k: Context, i: Int) {
    lembar = {
        val d = Gudang.kini
        var u by remember { mutableStateOf(d.uangCepat.getOrNull(i) ?: UangCepat("", 10_000, "Makan dan belanja", d.setelan.dompetUtama)) }
        JudulLembar(if (i < 0) "Tombol baru" else "Ubah tombol", "Simpan") { if (u.nama.isNotBlank() && u.jumlah > 0) { val x = u.copy(nama = u.nama.trim()); Gudang.ubah(k) { y -> y.copy(uangCepat = if (i < 0) y.uangCepat + x else y.uangCepat.mapIndexed { j, z -> if (j == i) x else z }) }; lembar = null } }
        Kartu { BarisIsi(u.nama, "Nama, contoh: Kopi") { u = u.copy(nama = it) }; Pemisah(); BarisUang("Jumlah", u.jumlah) { u = u.copy(jumlah = it) }; Pemisah()
            Baris("Kategori", nilai = u.kategori, panah = true) { u = u.copy(kategori = d.katKeluar[(d.katKeluar.indexOf(u.kategori) + 1) % d.katKeluar.size]) }; Pemisah()
            Baris("Dompet", nilai = d.dompet.firstOrNull { it.id == u.dompet }?.nama ?: "", panah = true) { u = u.copy(dompet = d.dompet[(d.dompet.indexOfFirst { it.id == u.dompet } + 1) % d.dompet.size].id) } }
        Kaki("Ketuk kategori atau dompet untuk menggantinya.")
        if (i >= 0) { Spacer(Modifier.height(14.dp)); Tombol("Hapus tombol", Modifier.fillMaxWidth(), kedua = true, warna = c.merahTeks) { Gudang.ubah(k) { y -> y.copy(uangCepat = y.uangCepat.filterIndexed { j, _ -> j != i }) }; lembar = null } }
    }
}

@Composable
fun EmailAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan; val lingkup = rememberCoroutineScope()
    var sandi by remember { mutableStateOf("") }; var ada by remember { mutableStateOf(Rahasia.ada(k)) }; var sibuk by remember { mutableStateOf(false) }
    val email = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false)
    val dikenal = s.emailPengirim.isBlank() || Surat.peladen(s.emailPengirim) != null
    Halaman("Email", kembali = "Kembali") {
        item {
            Kartu { BarisSaklar("Kirim email juga", s.email, Ikon.SURAT) { v -> atur(k) { it.copy(email = v) } } }
            Kaki("Clue mengirim email dari akun Anda sendiri, langsung dari ponsel ini.")
            if (s.email) {
                Label("Akun pengirim (Gmail atau Yahoo)")
                Kartu { BarisIsi(s.emailPengirim, "nama@gmail.com", papan = email) { v -> atur(k) { it.copy(emailPengirim = v.trim()) } }; Pemisah()
                    BarisIsi(sandi, if (ada) "Sandi aplikasi sudah tersimpan" else "Sandi aplikasi, 16 huruf", papan = KeyboardOptions(keyboardType = KeyboardType.Password), sandi = true) { sandi = it } }
                if (!dikenal) Kaki("Pengirim harus alamat Gmail atau Yahoo.", c.merahTeks)
                Kaki("Ini bukan sandi email biasa. Untuk Gmail, nyalakan verifikasi 2 langkah, lalu buat sandi aplikasi di halaman Google.")
                Spacer(Modifier.height(10.dp)); Tombol("Buat sandi aplikasi Google", Modifier.fillMaxWidth(), kedua = true) { k.mulai(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords"))) }
                Label("Dikirim ke"); Kartu { BarisIsi(s.emailTujuan, "Kosong berarti ke alamat yang sama", papan = email) { v -> atur(k) { it.copy(emailTujuan = v.trim()) } }; Pemisah(); BarisSaklar("Hanya yang penting", s.emailHanyaPenting) { v -> atur(k) { it.copy(emailHanyaPenting = v) } } }
                Spacer(Modifier.height(18.dp))
                Tombol(if (sibuk) "Mengirim" else "Simpan dan kirim percobaan", Modifier.fillMaxWidth(), aktif = !sibuk && dikenal && s.emailPengirim.contains('@') && (ada || sandi.isNotBlank())) {
                    sibuk = true
                    lingkup.launch {
                        val h = withContext(Dispatchers.IO) { runCatching {
                            if (sandi.isNotBlank()) Rahasia.simpan(k, sandi.trim())
                            Surat.kirimSekarang(s.emailPengirim, Rahasia.baca(k) ?: error("Sandi belum tersimpan"), s.emailTujuan.ifBlank { s.emailPengirim }, "Email percobaan", "Email dari Clue sudah berhasil. Pengingat penting akan dikirim ke sini juga.")
                        } }
                        ada = Rahasia.ada(k); sibuk = false; if (h.isSuccess) sandi = ""
                        nav.pesan = Pesan(if (h.isSuccess) "Terkirim. Periksa kotak masuk Anda" else if (h.exceptionOrNull() is Surat.SandiDitolak) "Email atau sandi aplikasi ditolak" else "Belum terkirim. Periksa internet Anda")
                    }
                }
            }
        }
    }
}
