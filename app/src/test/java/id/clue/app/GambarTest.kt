package id.clue.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import id.clue.app.data.*
import id.clue.app.sistem.*
import id.clue.app.ui.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Membuka tiap layar dengan isi contoh, memakainya, dan menyimpan gambarnya di build/gambar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GambarTest {
    @get:Rule val r = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val k: Context = ApplicationProvider.getApplicationContext()
    private val nav = Nav()

    @Before fun isi() {
        val h = LocalDate.now(); val kini = System.currentTimeMillis()
        fun p(j: String, a: String, w: Long?, t: Tingkat, u: Ulang = Ulang.TIDAK) = Pengingat(0, j, a, w, t, u, dibuat = kini)
        Gudang.siap(k)
        Gudang.ubah(k, false) {
            var d = Data(setelan = Setelan(nama = "Budi", sudahMulai = true), dompet = dompetAwal.zip(listOf(350_000L, 12_400_000, 75_000, 185_000, 90_000)) { w, s -> w.copy(saldoAwal = s) })
            listOf(p("Telepon dokter gigi", "Supaya dapat jadwal minggu ini", h.pada(23 * 60 + 40), Tingkat.BIASA), p("Bayar listrik", "Supaya tidak kena denda", h.pada(23 * 60 + 50), Tingkat.PENTING, Ulang.BULANAN), p("Beli baterai", "", null, Tingkat.KECIL),
                p("Perpanjang SIM", "Bawa KTP dan SIM lama", h.plusDays(1).pada(480), Tingkat.SANGAT), p("Kado Ibu", "", null, Tingkat.BIASA)).forEach { x -> d = d.simpanPengingat(x, kini) }
            d = d.catatUang(Transaksi(0, JenisUang.KELUAR, 35_000, "Sarapan", "Makan dan belanja", 4, null, kini)).catatUang(Transaksi(0, JenisUang.KELUAR, 50_000, "Bensin", "Transportasi", 1, null, kini))
            d = d.simpanTabungan(Tabungan(0, "Dana darurat", 15_000_000, 6_000_000, h.plusYears(1).toEpochDay(), 2, 0xFFC4281C, "perisai"), kini).simpanTabungan(Tabungan(0, "Persalinan", 10_000_000, 4_600_000, h.plusMonths(6).toEpochDay(), 2, 0xFFD6246E, "hati"), kini)
            d = d.simpanRutin(UangRutin(0, "Internet rumah", 385_000, dompet = 2, berikut = h.plusDays(6).pada(540))).simpanRutin(UangRutin(0, "Gaji", 7_000_000, true, "Gaji", 2, berikut = h.plusDays(20).pada(540)))
            d.simpanCatatan(Catatan(0, "Kunci cadangan", "Di laci kerja, sebelah kiri", sematkan = true), kini).simpanCatatan(Catatan(0, "Daftar belanja", butir = listOf(Butir("Beras"), Butir("Minyak", true)), ulang = Ulang.MINGGUAN, berikut = h.plusDays(3).pada(540)), kini)
        }
    }

    private fun buka() = r.setContent { val d = Gudang.data.collectAsState().value; Tema(d) { Aplikasi(nav, d) } }
    /** Menggambar lewat jalur perangkat keras supaya efek kaca ikut terlihat. */
    private fun foto(n: String) { r.waitForIdle(); r.runOnUiThread {
        val v = r.activity.window.decorView; val w = v.width; val t = v.height
        val node = android.graphics.RenderNode("foto").apply { setPosition(0, 0, w, t) }; v.draw(node.beginRecording()); node.endRecording()
        android.media.ImageReader.newInstance(w, t, android.graphics.PixelFormat.RGBA_8888, 1).use { baca ->
            val h = android.graphics.HardwareRenderer().apply { setContentRoot(node); setSurface(baca.surface); isOpaque = true }
            h.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            baca.acquireNextImage().use { g -> val p = g.planes[0]; val b = Bitmap.createBitmap(p.rowStride / p.pixelStride, t, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(p.buffer)
                File("build/gambar").mkdirs(); File("build/gambar/$n.png").outputStream().use { o -> Bitmap.createScaledBitmap(b, 540, 540 * t / w, true).compress(Bitmap.CompressFormat.PNG, 90, o) } }
            h.destroy()
        }
    } }
    private fun ke(l: Layar, n: String) { r.runOnIdle { nav.keUtama(0); nav.buka(l) }; foto(n) }

    @Test fun menuUtama() { buka(); foto("01-beranda"); r.runOnIdle { nav.tab = 1 }; foto("02-pengingat"); r.runOnIdle { nav.tab = 2 }; foto("03-uang"); listOf("dompet", "tabungan", "rutin").forEachIndexed { i, n -> r.runOnIdle { nav.bagianUang = i + 1 }; foto("0${4 + i}-$n") }; r.runOnIdle { nav.tab = 3 }; foto("07-catatan"); r.onNodeWithText("Rutin").performClick(); foto("08-catatan-rutin") }
    @Test fun widget() { r.setContent { androidx.compose.ui.viewinterop.AndroidView({ x -> android.widget.LinearLayout(x).apply { orientation = 1; setBackgroundColor(0xFF3A5FCD.toInt()); setPadding(40, 60, 40, 40); val s = x.resources.displayMetrics.density
        listOf(WidgetClue.besar(k, Gudang.kini) to (380 to 330), WidgetClue.lebar(k, Gudang.kini) to (380 to 100), WidgetClue.kecil(k, Gudang.kini) to (170 to 160)).forEach { (v, u) -> addView(v.apply(x, this), android.widget.LinearLayout.LayoutParams((u.first * s).toInt(), (u.second * s).toInt()).apply { topMargin = 40 }) } } }, androidx.compose.ui.Modifier.fillMaxSize()) }; foto("34-widget") }
    @Test fun laporanPdf() {
        val h = LocalDate.now()
        Gudang.ubah(k, false) { d -> (1..60).fold(d) { x, i -> x.catatUang(Transaksi(0, if (i % 15 == 0) JenisUang.MASUK else JenisUang.KELUAR, i * 7_500L, "Belanja nomor $i dengan nama yang cukup panjang", kategoriKeluar[i % 7], 1 + i % 5L, null, h.minusDays(i % 20L).pada(600))) }
            .isiHarian(h, listOf("Dokter gigi dapat jadwal Senin. " + "Laporan sudah dikirim dan semuanya lancar. ".repeat(6), "Bawa KTP", "Kunci di laci")) }
        val d = Gudang.kini; File("build/gambar").mkdirs(); val lembar = mutableListOf<Bitmap>()
        LaporanPdf(k, Laporan(d, h.minusDays(30), h.plusDays(2)), d, Bagian.entries.toSet()).gambar(object : Kertas {
            override fun mulai(nomor: Int) = android.graphics.Canvas(Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888).also { it.eraseColor(-1); lembar += it })
            override fun selesai() {}
        })
        lembar.forEachIndexed { i, b -> File("build/gambar/pdf-$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        assertTrue(lembar.size in 3..8)
    }
    @Test fun gelap() { Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(tema = 2)) }; buka(); foto("09-gelap") }
    @Test fun aturan() { buka(); ke(Layar.Pengaturan, "10-pengaturan"); ke(Layar.AntiLupa, "11-antilupa"); ke(Layar.WidgetAtur, "12-widget"); Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(email = true)) }; ke(Layar.EmailAtur, "13-email"); ke(Layar.KalenderAtur, "14-kalender"); ke(Layar.Laporan, "35-laporan") }
    @Test fun penyunting() { buka(); val d = Gudang.kini; ke(Layar.UbahPengingat(d.pengingat[1].id), "15-ubah-pengingat"); ke(Layar.UbahTabungan(d.tabungan[1].id), "16-ubah-tabungan"); ke(Layar.UbahDompet(4), "17-ubah-dompet"); ke(Layar.UbahRutin(d.uangRutin[0].id), "18-ubah-rutin"); ke(Layar.UbahCatatan(d.catatan[1].id), "19-ubah-catatan"); ke(Layar.UbahUang(0), "20-catat-uang"); ke(Layar.Pindah, "21-pindah") }
    @Test fun harian() { buka(); ke(Layar.Pagi, "22-pagi"); ke(Layar.Malam, "23-malam"); r.onNodeWithText("Lanjut ke uang").performClick(); foto("24-malam-uang"); r.onNodeWithText("Tidak ada lagi").performClick(); foto("25-malam-catatan"); ke(Layar.Mulai, "26-mulai") }
    @Test fun lembar() { buka(); r.runOnIdle { nav.pilihCara(k) }; foto("27-tambah"); r.runOnIdle { nav.pilihTanggal("Hari", LocalDate.of(2027, 1, 31)) {} }; foto("28-tanggal"); r.runOnIdle { nav.pilihJam("Jam", 615) {} }; foto("29-jam") }
    @Test fun alarm() { r.setContent { CompositionLocalProvider(LocalWarna provides Warna(false)) { LayarAlarm(Gudang.kini.pengingat.first { it.tingkat == Tingkat.SANGAT }, {}, {}, {}) } }; foto("30-alarm") }
    @Test fun ketikLaluSimpan() {
        var t: String? = null
        r.setContent { val d = Gudang.data.collectAsState().value; Tema(d) { CompositionLocalProvider(LocalNav provides nav) { PanelCatat(d, CatatActivity.KETIK, {}) { t = it } } } }
        r.onNodeWithContentDescription("Contoh: kopi 20 ribu pakai gopay").performTextInput("beli obat 45 ribu pakai tunai, besok jam 8 perpanjang paspor, kunci cadangan ada di laci")
        foto("31-ketik"); r.onNodeWithText("Simpan 3 hal").performClick(); r.waitForIdle()
        assertTrue(t!!.startsWith("Tersimpan")); assertTrue(Gudang.kini.transaksi.any { it.jumlah == 45_000L && it.dompet == 1L }); assertTrue(Gudang.kini.pengingat.any { it.judul == "Perpanjang paspor" })
    }
    @Test fun selesaiLaluUrungkan() { buka(); r.onAllNodesWithText("Selesai").onFirst().performClick(); r.waitForIdle(); assertNotNull(Gudang.kini.pengingat.first { it.judul == "Telepon dokter gigi" }.selesaiPada); foto("32-urungkan"); r.onNodeWithText("Urungkan").performClick(); r.waitForIdle(); assertNull(Gudang.kini.pengingat.first { it.judul == "Telepon dokter gigi" }.selesaiPada) }
    @Test fun pengingatBaruDariTombol() { buka(); r.runOnIdle { nav.buka(Layar.UbahPengingat(0)) }; r.onNodeWithContentDescription("Apa yang harus diingat?").performTextInput("Ambil paket"); r.onNodeWithText("Simpan").performClick(); r.waitForIdle(); assertTrue(Gudang.kini.pengingat.any { it.judul == "Ambil paket" && it.bunyiBerikut != null }); assertEquals(Layar.Utama, nav.atas) }
    @Test fun periksaStruk() { val f = File(k.cacheDir, "x.jpg").apply { outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) } }
        val h = PembacaFoto.baca(listOf("TOKO CONTOH", "Beras 5 kg 74.500", "Minyak 21.000", "TOTAL 95.500")); var t: String? = null
        r.setContent { val d = Gudang.data.value; Tema(d) { CompositionLocalProvider(LocalNav provides nav) { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(c.latar)) { PeriksaFoto(d, f, h, {}) { t = it } } } } }
        foto("33-struk"); r.onNodeWithText("Simpan").performClick(); r.waitForIdle(); assertTrue(Gudang.kini.transaksi.any { it.jumlah == 95_500L && it.foto != null }) }

    @Test fun layarBaru() {
        val kini = System.currentTimeMillis()
        Gudang.ubah(k, false) { it.copy(kategoriSendiri = listOf("Kucing"), batasBelanja = mapOf("Transportasi" to 60_000L, "Makan dan belanja" to 1_500_000L), tempat = listOf(Tempat(900, "Rumah", -6.2, 106.8)), aplikasiUang = listOf(AplikasiUang("a.b", "GoPay", 4)))
            .usulkan(Usulan(0, "KOPI KITA", 25_000, false, 4, kini, "GoPay")).simpanDraf(Draf(0, CatatActivity.KETIK, kini, "Beli kado untuk")) }
        buka(); foto("40-beranda-draf"); ke(Layar.Cari, "41-cari"); r.onNodeWithText("Di mana kunci cadangan?").performClick(); foto("42-jawaban"); r.onAllNodesWithText("Di laci kerja", substring = true, useUnmergedTree = true).onFirst().assertExists()
        ke(Layar.KategoriAtur, "43-kategori"); ke(Layar.OrangAtur, "45-orang"); ke(Layar.TempatAtur, "46-tempat"); ke(Layar.CadanganAtur, "47-cadangan")
        ke(Layar.UsulanUang, "48-usulan"); r.onNodeWithText("Catat").performClick(); r.waitForIdle(); assertTrue(Gudang.kini.usulan.isEmpty()); assertTrue(Gudang.kini.transaksi.any { it.nama == "KOPI KITA" })
    }
    @Test fun nominalDisembunyikan() { Gudang.ubah(k, false) { it.copy(setelan = it.setelan.copy(sembunyiUang = true)) }; buka(); r.runOnIdle { nav.tab = 2 }; foto("49-sembunyi"); r.onAllNodesWithText("12.400.000", substring = true).assertCountEquals(0) }
    @Test fun ulanganBebasDipilih() { buka(); r.runOnIdle { nav.pilihUlang(Ulang.MINGGUAN, 1, HARI_KERJA) { _, _, _ -> } }; foto("50-ulang") }
    @Test fun panelMenyimpanDrafDanMenjawab() {
        val x = Isian(); var t: String? = null
        r.setContent { val d = Gudang.data.collectAsState().value; Tema(d) { CompositionLocalProvider(LocalNav provides nav) { PanelCatat(d, CatatActivity.KETIK, {}, x) { t = it } } } }
        val kolom = r.onNodeWithContentDescription("Contoh: kopi 20 ribu pakai gopay"); kolom.performTextInput("beli kado"); r.waitForIdle(); assertEquals("beli kado", x.kini!!.teks)
        kolom.performTextReplacement("di mana kunci cadangan"); r.waitForIdle(); assertNull(x.kini); foto("51-tanya"); r.onNodeWithText("laci kerja", substring = true, useUnmergedTree = true).assertExists()
    }
    @Test fun periksaTagihan() { val h = PembacaFoto.baca(listOf("PLN", "Tagihan listrik", "Jatuh tempo 20-01-2027", "TOTAL TAGIHAN Rp 312.500")); var t: String? = null
        r.setContent { val d = Gudang.data.value; Tema(d) { CompositionLocalProvider(LocalNav provides nav) { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(c.latar)) { PeriksaFoto(d, File(k.cacheDir, "y.jpg").apply { outputStream().use { Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) } }, h, {}) { t = it } } } } }
        foto("52-tagihan"); r.onNodeWithText("Simpan").performClick(); r.waitForIdle(); val p = Gudang.kini.pengingat.first { it.tagihan != null }; assertTrue(Gudang.kini.uangRutin.any { it.id == p.tagihan && it.jumlah == 312_500L }) }
    @Test fun jenisTabungan() {
        Gudang.ubah(k, false) { it.copy(tabungan = emptyList()) }; buka(); r.runOnIdle { nav.tab = 2; nav.bagianUang = 2 }; foto("60-tabungan-kosong")
        r.onNodeWithText("Liburan").performClick(); foto("61-liburan"); r.onNodeWithText("Lainnya").performClick(); foto("62-lainnya"); r.onNodeWithText("Liburan").performClick(); r.waitForIdle()
        r.onNodeWithText("Batal").performClick(); r.waitForIdle()
        val h = LocalDate.now().plusMonths(8).toEpochDay()
        Gudang.ubah(k, false) { it.simpanTabungan(Tabungan(0, "Bali bareng keluarga", 8_000_000, 2_000_000, h, 2, JenisTabungan.LIBURAN.warna, "pesawat", jenis = JenisTabungan.LIBURAN), 1) }
        foto("63-tabungan"); r.onNodeWithText("Tambah tabungan lain").performClick(); foto("64-pilih-jenis"); r.onNodeWithText("Dana darurat").performClick(); r.waitForIdle()
        assertEquals(Layar.UbahTabungan(0, JenisTabungan.DARURAT), nav.atas)
    }
}
