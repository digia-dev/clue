package id.clue.app

import android.app.NotificationManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.test.platform.app.InstrumentationRegistry
import id.clue.app.data.*
import id.clue.app.sistem.*
import id.clue.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Bagian yang hanya bisa diuji di Android sungguhan: PDF, baca foto, kalender, penyimpanan sandi, dan alarm. */
class PonselTest {
    private val k: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val kini get() = System.currentTimeMillis()

    @Test fun pdfBisaDibuka() {
        val h = LocalDate.now(); val d = (1..50).fold(Data()) { x, i -> x.catatUang(Transaksi(0, JenisUang.KELUAR, i * 1000L, "Belanja $i", "Tagihan", 1, null, h.pada(i))) }
        val f = File(k.cacheDir, "uji.pdf"); f.outputStream().use { LaporanPdf(k, Laporan(d, h, h), d, Bagian.entries.toSet()).tulis(it) }
        PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertTrue("${it.pageCount} halaman", it.pageCount >= 2) }
    }

    @Test fun fotoStrukTerbaca() {
        val b = Bitmap.createBitmap(900, 1100, Bitmap.Config.ARGB_8888); val g = Canvas(b); g.drawColor(Color.WHITE); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 44f; typeface = Typeface.MONOSPACE }
        g.drawText("TOKO CONTOH", 280f, 100f, p); g.drawText("30-12-2026 09:12", 230f, 170f, p)
        listOf("Beras 5 kg" to "74.500", "Minyak 1 L" to "21.000", "Sabun mandi" to "12.500", "TOTAL" to "108.000", "TUNAI" to "110.000").forEachIndexed { i, (a, n) -> g.drawText(a, 60f, 290f + i * 90, p); g.drawText(n, 640f, 290f + i * 90, p) }
        val f = File(k.cacheDir, "s.jpg"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val baris = runBlocking { bacaTeks(k, siapkan(k, Uri.fromFile(f))) }; val h = PembacaFoto.baca(baris, LocalDate.of(2026, 12, 30))
        assertEquals(baris.toString(), 108_000L, h.total); assertEquals(LocalDate.of(2026, 12, 30), h.tanggal); assertEquals(baris.toString(), 3, h.rincian.size)
    }

    @Test fun sandiTerenkripsiBisaDibacaLagi() { Rahasia.simpan(k, "abcd efgh"); assertEquals("abcd efgh", Rahasia.baca(k)) }

    @Test fun kalenderAsliTersambung() {
        val uri = Calendars.CONTENT_URI.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true").appendQueryParameter(Calendars.ACCOUNT_NAME, "uji").appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        val kal = ContentUris.parseId(k.contentResolver.insert(uri, ContentValues().apply { put(Calendars.ACCOUNT_NAME, "uji"); put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL); put(Calendars.NAME, "uji"); put(Calendars.CALENDAR_DISPLAY_NAME, "Uji"); put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER); put(Calendars.OWNER_ACCOUNT, "uji"); put(Calendars.VISIBLE, 1); put(Calendars.SYNC_EVENTS, 1) })!!)
        try {
            val besok = LocalDate.now().plusDays(1).pada(600)
            k.contentResolver.insert(Events.CONTENT_URI, ContentValues().apply { put(Events.CALENDAR_ID, kal); put(Events.TITLE, "Rapat"); put(Events.DTSTART, besok); put(Events.DTEND, besok + 3_600_000); put(Events.EVENT_TIMEZONE, "UTC") })
            Gudang.ubah(k, false) { it.copy(pengingat = emptyList(), setelan = it.setelan.copy(kalenderTujuan = kal, kalenderTampil = true)) }
            for (u in Ulang.entries) Gudang.ubah(k, false) { it.simpanPengingat(Pengingat(0, "Uji ${u.name}", waktu = besok, ulang = u), kini) }
            Kalender.sinkronSekarang(k)
            fun judul() = buildMap { k.contentResolver.query(Events.CONTENT_URI, arrayOf(Events._ID, Events.TITLE), "${Events.CALENDAR_ID} = $kal AND ${Events.DELETED} = 0", null, null)!!.use { while (it.moveToNext()) put(it.getString(1), it.getLong(0)) } }
            assertEquals(6, judul().size); assertEquals(listOf("Rapat"), Kalender.acara.value.filter { it.hari == LocalDate.now().plusDays(1) }.map { it.judul })
            k.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, judul()["Uji TIDAK"]!!), ContentValues().apply { put(Events.DTSTART, besok + 3_600_000); put(Events.DTEND, besok + 7_200_000) }, null, null)
            Kalender.sinkronSekarang(k); assertEquals(besok + 3_600_000, Gudang.kini.pengingat.first { it.judul == "Uji TIDAK" }.waktu)
            Gudang.ubah(k, false) { it.copy(pengingat = emptyList()) }; Kalender.sinkronSekarang(k); assertEquals(setOf("Rapat"), judul().keys)
        } finally { k.contentResolver.delete(ContentUris.withAppendedId(uri, kal), null, null); Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(kalenderTujuan = null, kalenderTampil = false)) } }
    }

    /** Alarm sungguhan lewat AlarmManager, bukan dipanggil langsung. */
    @Test fun alarmBerbunyiSendiri() {
        val w = kini + 12_000
        val p = Gudang.ubah(k) { it.simpanPengingat(Pengingat(0, "Uji alarm", waktu = w, tingkat = Tingkat.SANGAT), kini) }.pengingat.first { it.judul == "Uji alarm" }
        val nm = k.getSystemService(NotificationManager::class.java); val batas = kini + 90_000
        while (kini < batas && nm.activeNotifications.none { it.id == p.id.toInt() }) Thread.sleep(500)
        val n = nm.activeNotifications.firstOrNull { it.id == p.id.toInt() }
        assertNotNull("tidak berbunyi", n); assertEquals("alarm", n!!.notification.channelId); assertTrue("terlambat ${n.postTime - w}", n.postTime - w in 0..60_000)
        k.sendBroadcast(android.content.Intent(k, Penerima::class.java).setAction(Penerima.SELESAI).putExtra(Penerima.ID, p.id)); Thread.sleep(4000)
        assertNotNull(Gudang.kini.pengingat.first { it.id == p.id }.selesaiPada)
    }

    /** Butuh izin lokasi dan "appops set id.clue.app android:mock_location allow". Tanpa itu dilewati. */
    @Test fun tibaDiTempatBerbunyi() {
        org.junit.Assume.assumeTrue(Lokasi.izinPenuh(k) && Lokasi.nyala(k))
        val p = Gudang.ubah(k) { it.copy(tempat = listOf(Tempat(900, "Rumah", -6.2, 106.8))).simpanPengingat(Pengingat(0, "Uji tempat", tempat = 900), kini) }.pengingat.first { it.judul == "Uji tempat" }
        val lm = k.getSystemService(android.location.LocationManager::class.java); val f = "fused"
        try { lm.addTestProvider(f, false, false, false, false, true, true, true, 1, 1) } catch (_: SecurityException) { org.junit.Assume.assumeTrue("posisi tiruan tidak diizinkan", false) }
        fun di(a: Double, b: Double) { lm.setTestProviderLocation(f, android.location.Location(f).apply { latitude = a; longitude = b; accuracy = 10f; time = kini; elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos() }); Thread.sleep(2500) }
        fun tiba() = Gudang.kini.pengingat.first { it.id == p.id }.sudahTiba
        try {
            lm.setTestProviderEnabled(f, true)
            repeat(3) { di(-6.9, 107.6) }; assertFalse(tiba())
            val habis = kini + 40_000; while (kini < habis && !tiba()) di(-6.2, 106.8)
            assertTrue(tiba()); val nm = k.getSystemService(NotificationManager::class.java); Thread.sleep(1500); assertTrue(nm.activeNotifications.any { it.id == p.id.toInt() })
        } finally { lm.removeTestProvider(f) }
        Gudang.ubah(k) { it.copy(pengingat = it.pengingat.filter { x -> x.id != p.id }, tempat = emptyList()) }
    }
}
