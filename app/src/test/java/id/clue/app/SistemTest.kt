package id.clue.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import id.clue.app.data.*
import id.clue.app.sistem.*
import id.clue.app.ui.susunBaris
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.StringWriter
import java.time.LocalDate

/** Kalender tiruan, cukup untuk menguji kapan Clue menambah, mengubah, dan menghapus acara. */
class KalenderTiruan : ContentProvider() {
    val acara = linkedMapOf<Long, ContentValues>(); var nomor = 10L
    override fun onCreate() = true
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
        val m = MatrixCursor(p)
        when (u.pathSegments[0]) {
            "calendars" -> m.addRow(arrayOf<Any>(7L, "Pribadi", "contoh", "com.google"))
            "events" -> {
                val isi = if (u.pathSegments.size > 1) acara.filterKeys { it == u.lastPathSegment!!.toLong() } else acara.filterValues { it.getAsString(Events.TITLE) == a!![0] && it.getAsLong(Events.DTSTART).toString() == a[1] }
                isi.forEach { (id, v) -> m.addRow(p!!.map { k -> if (k == Events._ID) id else if (k == Events.DELETED) 0 else v.get(k) }) }
            }
            "instances" -> acara.forEach { (id, v) -> val w = v.getAsLong(Events.DTSTART); m.addRow(arrayOf<Any?>(id, v.getAsString(Events.TITLE), w, 0, w.hari().toEpochDay() + 2440588, "", v.getAsString(Events.DESCRIPTION))) }
        }
        return m
    }
    override fun insert(u: Uri, v: ContentValues?): Uri { acara[++nomor] = ContentValues(v); return ContentUris.withAppendedId(Events.CONTENT_URI, nomor) }
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = acara[u.lastPathSegment!!.toLong()]?.let { it.putAll(v!!); 1 } ?: 0
    override fun delete(u: Uri, s: String?, a: Array<String>?) = if (acara.remove(u.lastPathSegment!!.toLong()) != null) 1 else 0
    override fun getType(u: Uri): String? = null
}

@RunWith(RobolectricTestRunner::class)
class SistemTest {
    private val k: Context = ApplicationProvider.getApplicationContext()
    private val kini get() = System.currentTimeMillis()
    private val notif get() = shadowOf(k.getSystemService(NotificationManager::class.java))

    @Before fun mulai() { shadowOf(k as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); Gudang.siap(k); Gudang.ubah(k) { Data(setelan = Setelan(sudahMulai = true), terakhirDibuka = kini, pagiTerakhir = 99999, malamTerakhir = 99999) } }

    private fun kirim(aksi: String, id: Long = 0, urutan: Int = 0) = Penerima().onReceive(k, Intent(aksi).putExtra(Penerima.ID, id).putExtra(Penerima.URUTAN, urutan))
    private fun ingat(judul: String, t: Tingkat = Tingkat.PENTING, w: Long = kini + 600_000, u: Ulang = Ulang.TIDAK) = Gudang.ubah(k) { it.simpanPengingat(Pengingat(0, judul, waktu = w, tingkat = t, ulang = u), kini) }.pengingat.first { it.judul == judul }

    @Test fun alarmDipasangUntukYangTerdekat() {
        val p = ingat("Bayar listrik", Tingkat.BIASA)
        val a = shadowOf(k.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertTrue(a.joinToString { "${it.type}/${it.triggerAtMs}" } + " cari ${p.waktu}, tepat ${Penjadwal.bisaTepat(k)}", a.any { it.triggerAtMs == p.waktu })
    }

    @Test fun alarmBerbunyiLaluSelesaiDariNotifikasi() {
        val p = ingat("Perpanjang SIM", Tingkat.SANGAT)
        Gudang.ubah(k) { d -> d.copy(pengingat = d.pengingat.map { it.copy(waktu = kini - 1000, bunyiBerikut = kini - 1000) }) }
        kirim(Penerima.BANGUN)
        val n = notif.getNotification(p.id.toInt())
        assertNotNull(n); assertNotNull(n.fullScreenIntent); assertEquals("alarm", n.channelId); assertTrue(n.flags and android.app.Notification.FLAG_INSISTENT != 0)
        assertTrue(Gudang.kini.pengingat.single().bunyiBerikut!! > kini + 200_000)
        kirim(Penerima.SELESAI, p.id)
        assertNull(notif.getNotification(p.id.toInt())); assertNotNull(Gudang.kini.pengingat.single().selesaiPada)
    }

    @Test fun uangSekaliKetukDanBatal() {
        kirim(Penerima.UANG_CEPAT, urutan = 0); assertEquals(20_000L, Gudang.kini.transaksi.single().jumlah)
        kirim(Penerima.BATAL_CEPAT); assertTrue(Gudang.kini.transaksi.isEmpty())
    }

    @Test fun balasanNotifikasiTersimpan() {
        val i = Intent(Penerima.BALAS); androidx.core.app.RemoteInput.addResultsToIntent(arrayOf(androidx.core.app.RemoteInput.Builder(Penerima.TEKS).build()), i, android.os.Bundle().apply { putCharSequence(Penerima.TEKS, "kopi 20 ribu pakai gopay") })
        Penerima().onReceive(k, i)
        assertEquals(4L, Gudang.kini.transaksi.single().dompet)
    }

    @Test fun notifikasiMenetapAdaTombolBalas() { ingat("Telepon dokter"); val n = notif.getNotification(14); assertEquals("Berikutnya: Telepon dokter", n.extras.getString("android.title")); assertNotNull(n.actions[0].remoteInputs) }

    private fun balas(aksi: String, id: Long, teks: String) { val i = Intent(aksi).putExtra(Penerima.ID, id); androidx.core.app.RemoteInput.addResultsToIntent(arrayOf(androidx.core.app.RemoteInput.Builder(Penerima.TEKS).build()), i, android.os.Bundle().apply { putCharSequence(Penerima.TEKS, teks) }); Penerima().onReceive(k, i) }

    @Test fun terlewatPalingAtasLaluSelesaiDanDiurungkan() {
        ingat("Telepon dokter"); val p = ingat("Beli obat", w = kini + 900_000)
        Gudang.ubah(k) { d -> d.copy(pengingat = d.pengingat.map { if (it.id == p.id) it.copy(waktu = kini - 5000, bunyiBerikut = null) else it }) }
        assertEquals("Belum selesai: Beli obat", notif.getNotification(14).extras.getString("android.title"))
        kirim(Penerima.SELESAI, p.id); assertEquals("Berikutnya: Telepon dokter", notif.getNotification(14).extras.getString("android.title"))
        assertEquals("Urungkan", notif.getNotification(15).actions[0].title); kirim(Penerima.URUNGKAN)
        assertNull(Gudang.kini.pengingat.first { it.id == p.id }.selesaiPada); assertNull(notif.getNotification(15))
    }

    @Test fun nominalTagihanDariBalasan() {
        val r = Gudang.ubah(k) { it.simpanRutin(UangRutin(0, "Listrik", 300_000, dompet = 2, berikut = kini + 5_000_000)) }.uangRutin.single()
        balas(Penerima.UANG_NOMINAL, r.id, "entahlah"); assertTrue(Gudang.kini.transaksi.isEmpty()); assertNotNull(notif.getNotification(r.id.toInt()))
        balas(Penerima.UANG_NOMINAL, r.id, "412 ribu"); assertEquals(412_000L, Gudang.kini.transaksi.single().jumlah)
    }

    /** Play Protect memblokir pemasangan aplikasi di luar Play Store yang menyatakan salah satu izin ini. */
    @Test fun tidakMemintaIzinYangDiblokirPlayProtect() {
        val i = k.packageManager.getPackageInfo(k.packageName, android.content.pm.PackageManager.GET_PERMISSIONS or android.content.pm.PackageManager.GET_SERVICES)
        val semua = i.requestedPermissions.orEmpty().toList() + i.services.orEmpty().mapNotNull { it.permission }
        assertTrue(semua.size > 5)
        assertEquals(emptyList<String>(), semua.filter { x -> listOf("RECEIVE_SMS", "READ_SMS", "BIND_NOTIFICATION_LISTENER_SERVICE", "BIND_ACCESSIBILITY_SERVICE").any(x::endsWith) })
    }

    @Test fun tibaDiTempatMembunyikan() {
        val p = Gudang.ubah(k) { it.copy(tempat = listOf(Tempat(77, "Rumah", -6.2, 106.8))).simpanPengingat(Pengingat(0, "Siram tanaman", tempat = 77), kini) }.pengingat.single()
        Lokasi.terjadi(k, "77/pergi"); assertNull(notif.getNotification(p.id.toInt()))
        Lokasi.terjadi(k, "77/tiba"); assertNotNull(notif.getNotification(p.id.toInt())); val t = Gudang.kini.pengingat.single().diabaikan; Lokasi.terjadi(k, "77/tiba"); assertEquals(t, Gudang.kini.pengingat.single().diabaikan)
    }

    @Test fun cadanganOtomatisDanKegagalannya() {
        ingat("SIM"); val f = File(k.cacheDir, "o.zip")
        Gudang.ubah(k) { it.copy(setelan = it.setelan.copy(cadanganUri = Uri.fromFile(f).toString())) }
        assertTrue(Cadangan.waktunya(Gudang.kini, kini)); assertTrue(Cadangan.jalankan(k)); assertTrue(f.length() > 100); assertFalse(Cadangan.waktunya(Gudang.kini, kini)); assertTrue(Cadangan.waktunya(Gudang.kini, kini + 7 * 86_400_000L))
        Gudang.ubah(k) { it.copy(setelan = it.setelan.copy(cadanganUri = "file:///tidak/ada/o.zip")) }
        assertFalse(Cadangan.jalankan(k)); assertTrue(Gudang.kini.setelan.cadanganGagal); assertNotNull(notif.getNotification(16))
    }

    @Test fun nominalTersembunyiDiNotifikasi() {
        Gudang.ubah(k) { d -> d.copy(setelan = d.setelan.copy(sembunyiUang = true), dompet = d.dompet.map { if (it.id == 4L) it.copy(saldoAwal = 60_000, batas = 50_000) else it }) }
        Gudang.ubah(k) { it.catatUang(Transaksi(0, JenisUang.KELUAR, 20_000, "Kopi", dompet = 4, waktu = kini)) }
        assertFalse(notif.getNotification(5004).extras.getString("android.title")!!.contains("40.000"))
    }

    @Test fun batasBelanjaDiberitahukan() {
        Gudang.ubah(k) { it.copy(batasBelanja = mapOf("Transportasi" to 100_000L)) }; val awal = notif.size()
        fun beli(n: Long) = Gudang.ubah(k) { it.catatUang(Transaksi(0, JenisUang.KELUAR, n, "Bensin", "Transportasi", 1, null, kini)) }
        beli(50_000); assertEquals(awal, notif.size()); beli(40_000); assertEquals(awal + 1, notif.size())
    }

    @Test fun saldoTipisDiberitahukanSekali() {
        Gudang.ubah(k) { d -> d.copy(dompet = d.dompet.map { if (it.id == 4L) it.copy(saldoAwal = 60_000, batas = 50_000) else it }) }
        Gudang.ubah(k) { it.catatUang(Transaksi(0, JenisUang.KELUAR, 20_000, "Kopi", dompet = 4, waktu = kini)) }
        assertNotNull(notif.getNotification(5004))
    }

    @Test fun semuaUkuranWidgetBisaDigambar() {
        ingat("Telepon dokter gigi")
        for (v in listOf(WidgetClue.kecil(k, Gudang.kini), WidgetClue.lebar(k, Gudang.kini), WidgetClue.besar(k, Gudang.kini))) assertNotNull(v.apply(k, FrameLayout(k)))
        assertEquals("Telepon dokter gigi", WidgetClue.besar(k, Gudang.kini).apply(k, FrameLayout(k)).findViewById<TextView>(R.id.teks1).text)
    }

    @Test fun cadanganUtuhSetelahDipulihkan() {
        ingat("Penting sekali"); File(Gudang.folderFoto(k), "a.jpg").writeText("gambar")
        val f = File(k.cacheDir, "c.zip"); val u = Uri.fromFile(f); Gudang.cadangkan(k, u)
        val isi = Gudang.kini; Gudang.ubah(k) { Data() }; File(Gudang.folderFoto(k), "a.jpg").delete()
        Gudang.pulihkan(k, u); assertEquals(isi.pengingat, Gudang.kini.pengingat); assertEquals("gambar", File(Gudang.folderFoto(k), "a.jpg").readText())
        f.writeText("rusak"); assertThrows(Exception::class.java) { Gudang.pulihkan(k, u) }; assertEquals(isi.pengingat, Gudang.kini.pengingat)
    }

    @Test fun emailSesuaiAturanSmtp() {
        val w = StringWriter()
        Surat.percakapan("220 a\r\n250-a\r\n250 b\r\n235 ok\r\n250 a\r\n250 a\r\n354 a\r\n250 a\r\n".reader().buffered(), w, "a@gmail.com", "abcd efgh", "b@x.id", "Penting: SIM", "Bawa KTP")
        val t = w.toString(); assertTrue(t.contains("AUTH PLAIN " + java.util.Base64.getEncoder().encodeToString("\u0000a@gmail.com\u0000abcdefgh".toByteArray()))); assertTrue(t.contains("RCPT TO:<b@x.id>")); assertTrue(t.contains("\r\n.\r\n"))
        assertThrows(Surat.SandiDitolak::class.java) { Surat.percakapan("220 a\r\n250 b\r\n535 no\r\n".reader().buffered(), StringWriter(), "a@gmail.com", "x", "b@x.id", "", "") }
    }

    @Test fun kalenderDuaArah() {
        shadowOf(k as android.app.Application).grantPermissions(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)
        val t = Robolectric.buildContentProvider(KalenderTiruan::class.java).create(CalendarContract.AUTHORITY).get()
        fun set() = Kalender.sinkronSekarang(k)
        // Acara milik pengguna tidak boleh tersentuh.
        val besok = LocalDate.now().plusDays(1).pada(600)
        t.acara[1] = ContentValues().apply { put(Events.TITLE, "Rapat"); put(Events.DTSTART, besok); put(Events.CALENDAR_ID, 7L) }
        Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(kalenderTujuan = 7, kalenderTampil = true)) }
        val p = Gudang.ubah(k, false) { it.simpanPengingat(Pengingat(0, "Perpanjang SIM", waktu = besok), kini) }.pengingat.single()
        Gudang.ubah(k, false) { it.simpanPengingat(Pengingat(0, "Rapat", waktu = besok), kini) }
        set(); set()
        assertEquals(2, t.acara.size); assertEquals(listOf("Rapat"), Kalender.acara.value.map { it.judul })
        val id = t.acara.entries.first { it.value.getAsString(Events.TITLE) == "Perpanjang SIM" }.key
        // Dipindah jamnya di Google Calendar.
        t.acara[id]!!.put(Events.DTSTART, besok + 3_600_000); set()
        assertEquals(besok + 3_600_000, Gudang.kini.pengingat.first { it.id == p.id }.waktu)
        // Diubah judulnya di Clue.
        Gudang.ubah(k, false) { d -> d.simpanPengingat(d.pengingat.first { it.id == p.id }.copy(judul = "Perpanjang SIM C"), kini) }; set()
        assertEquals("Perpanjang SIM C", t.acara[id]!!.getAsString(Events.TITLE))
        // Dihapus di Google Calendar: tidak dibuat ulang, pengingat tetap ada.
        t.acara.remove(id); set(); set(); assertEquals(1, t.acara.size); assertTrue(Gudang.kini.pengingat.any { it.id == p.id })
        // Semua dihapus di Clue: acara pengguna tetap utuh.
        Gudang.ubah(k, false) { it.copy(pengingat = emptyList()) }; set(); assertEquals("Rapat", t.acara[1]!!.getAsString(Events.TITLE))
        assertEquals("FREQ=MONTHLY;BYMONTHDAY=28,29,30,31;BYSETPOS=-1", Kalender.aturan(Pengingat(1, "a", ulang = Ulang.BULANAN, hariAsal = 31)))
    }

    @Test fun laporanHanyaBerisiRentangnya() {
        val h = LocalDate.of(2026, 12, 15)
        fun t(j: JenisUang, n: Long, w: LocalDate, m: Int = 600) = Transaksi(0, j, n, "Belanja", dompet = 1, keDompet = if (j == JenisUang.PINDAH) 2 else null, waktu = w.pada(m))
        val d = listOf(t(JenisUang.MASUK, 1_000_000, h.minusDays(20)), t(JenisUang.KELUAR, 10_000, h, 0), t(JenisUang.KELUAR, 5_000, h.plusDays(5), 1439), t(JenisUang.PINDAH, 200_000, h), t(JenisUang.KELUAR, 99_000, h.plusDays(6))).fold(Data()) { x, y -> x.catatUang(y) }
        val l = Laporan(d, h, h.plusDays(5))
        assertEquals(0L, l.masuk); assertEquals(15_000L, l.keluar); assertEquals(3, l.transaksi.size)
        assertEquals(785_000L, l.saldoAkhir.first().second); assertEquals(200_000L, l.saldoAkhir[1].second)
    }

    @Test fun potonganStrukSejajarDisatukan() = assertEquals(listOf("Beras 5 kg 74.500", "TOTAL 108.000"), susunBaris(listOf(Triple("74.500", 300, 12..32), Triple("Beras 5 kg", 10, 10..30), Triple("TOTAL", 10, 50..70), Triple("108.000", 300, 53..73))))
}
