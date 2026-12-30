package id.clue.app.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.*
import java.time.LocalDate

@Composable
fun KalenderAtur(d: Data) {
    val nav = LocalNav.current; val k = LocalContext.current; val s = d.setelan
    var segar by remember { mutableIntStateOf(0) }; SaatKembali { segar++ }
    val boleh = remember(segar) { Kalender.diizinkan(k) }; val daftar = remember(segar) { Kalender.daftar(k) }
    fun atur(f: (Setelan) -> Setelan) = Gudang.ubah(k) { it.copy(setelan = f(it.setelan)) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { h ->
        segar++
        if (h.values.all { it }) { val g = Kalender.daftar(k).firstOrNull { it.google }; atur { it.copy(kalenderTampil = true, kalenderTujuan = g?.id) } }
        else k.mulai(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${k.packageName}")))
    }
    Halaman("Google Calendar", kembali = "Kembali") {
        item {
            if (!boleh) {
                Kosong("Sambungkan kalender", "Pengingat Clue muncul di Google Calendar, dan acara dari Google Calendar muncul di Clue.")
                Spacer(Modifier.height(14.dp)); Tombol("Sambungkan", Modifier.fillMaxWidth()) { izin.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) }
                Kaki("Clue memakai akun Google yang sudah masuk di ponsel ini, jadi tidak perlu masuk lagi.")
            } else {
                val tujuan = daftar.firstOrNull { it.id == s.kalenderTujuan }
                Kartu {
                    BarisSaklar("Tampilkan acara di Clue", s.kalenderTampil, Ikon.KALENDER, c.merah, "Di Beranda dan sapaan pagi") { v -> atur { it.copy(kalenderTampil = v) } }; Pemisah(58.dp)
                    BarisSaklar("Kirim pengingat ke kalender", tujuan != null, Ikon.LONCENG, c.biru) { v ->
                        if (v && daftar.isEmpty()) nav.pesan = Pesan("Belum ada kalender di ponsel ini") else atur { it.copy(kalenderTujuan = if (v) daftar.first().id else null) } }
                    if (tujuan != null) { Pemisah(58.dp); Baris("Kalender", tujuan.akun, tujuan.nama, Ikon.CATATAN, c.jingga, panah = true) { nav.pilih("Kirim ke kalender", daftar.map { if (it.nama == it.akun) it.nama else "${it.nama} (${it.akun})" }, daftar.indexOf(tujuan)) { i -> atur { it.copy(kalenderTujuan = daftar[i].id) } } } }
                }
                Kaki("Pengingat yang punya waktu ikut dikirim, kecuali hal kecil. Kalau jam atau judulnya diubah di Google Calendar, di Clue ikut berubah saat Clue dibuka. Alarmnya tetap dari Clue, supaya tidak berbunyi dua kali.")
                if (daftar.none { it.google }) {
                    Spacer(Modifier.height(16.dp)); Kosong("Akun Google belum terlihat", "Masuk ke akun Google di ponsel, buka Google Calendar sekali, lalu kembali ke sini.")
                    Spacer(Modifier.height(10.dp)); Tombol("Buka pengaturan akun", Modifier.fillMaxWidth(), kedua = true) { k.mulai(Intent(Settings.ACTION_SYNC_SETTINGS)) }
                }
            }
        }
    }
}

@Composable
fun DaftarAcara(hari: Int) {
    val nav = LocalNav.current; val k = LocalContext.current
    val semua by Kalender.acara.collectAsState()
    val kini = System.currentTimeMillis(); val batas = LocalDate.now().plusDays(hari.toLong())
    val isi = semua.filter { it.hari < batas && (it.seharian || it.mulai > kini - 3_600_000) }.take(8)
    if (isi.isEmpty()) return
    Column {
        Judul("Di Google Calendar")
        Daftar(isi, 58.dp) { a -> Baris(a.judul, a.tempat.ifBlank { null }, if (a.hari == LocalDate.now()) a.jam() else if (a.seharian) a.hari.akrab() else "${a.hari.akrab()}, ${a.jam()}", Ikon.KALENDER, c.merah, panah = true) {
            nav.pilih(a.judul, listOf("Ingatkan lewat Clue", "Buka di kalender"), -1) { i ->
                if (i == 0) { Gudang.ubah(k) { it.simpanPengingat(Pengingat(0, a.judul, a.tempat, if (a.seharian) a.hari.pada(it.setelan.pagi + 60) else a.mulai, Tingkat.PENTING), System.currentTimeMillis()) }; nav.pesan = Pesan("Clue akan mengingatkan ${a.judul}") }
                else runCatching { k.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, a.id)).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, a.mulai)) }.onFailure { nav.pesan = Pesan("Tidak ada aplikasi kalender di ponsel ini") }
            }
        } }
    }
}
