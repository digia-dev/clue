package id.clue.app

import id.clue.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MesinTest {
    private fun t(b: Int, h: Int, j: Int, m: Int = 0, y: Int = 2027) = LocalDateTime.of(y, b, h, j, m).milis()
    private val M = 60_000L
    private val awal = Data(setelan = Setelan(sudahMulai = false))

    /** Menjalankan mesin seperti alarm sungguhan, dari satu bangun ke bangun berikutnya. */
    private fun simulasi(d0: Data, dari: Long, sampai: Long): Pair<Data, List<Pair<Long, Kejadian>>> {
        var d = d0; var k = dari; val log = mutableListOf<Pair<Long, Kejadian>>()
        repeat(2000) {
            k = Mesin.bangunBerikut(d, k); if (k > sampai) return d to log
            val (b, e) = Mesin.jalankan(d, k); d = b; e.forEach { log += k to it }
        }
        fail("mesin tidak maju"); return d to log
    }

    @Test fun pentingBerbunyiBertahapLaluTiapSepuluhMenit() {
        val w = t(1, 5, 17)
        val d = awal.simpanPengingat(Pengingat(0, "Bayar listrik", waktu = w, tingkat = Tingkat.PENTING), t(1, 1, 9))
        val (_, log) = simulasi(d, t(1, 1, 9), w + 25 * M)
        assertEquals(listOf(w - 1440 * M, w - 30 * M, w, w + 10 * M, w + 20 * M), log.map { it.first })
    }

    @Test fun biasaDiulangTiapHariSampaiDijawab() {
        val w = t(1, 5, 10)
        val (d, log) = simulasi(awal.simpanPengingat(Pengingat(0, "Telepon", waktu = w), t(1, 5, 9)), t(1, 5, 9), t(1, 8, 12))
        assertEquals(listOf(w, w + 60 * M, t(1, 6, 10), t(1, 7, 10), t(1, 8, 10)), log.map { it.first })
        assertTrue(simulasi(d.selesaikan(d.pengingat[0].id, t(1, 8, 13)), t(1, 8, 13), t(1, 12, 9)).second.isEmpty())
    }

    @Test fun jamTenangMenahanUlanganBukanBunyiPertama() {
        val w = t(1, 5, 23); val d = awal.simpanPengingat(Pengingat(0, "Obat", waktu = w, tingkat = Tingkat.SANGAT), w - M)
        val malam = simulasi(d, w - M, t(1, 6, 8)).second.map { it.first }
        assertEquals(w, malam.first()); assertTrue(malam.none { it > w + 61 * M && it < t(1, 6, 7) }); assertTrue(t(1, 6, 7) in malam)
        val bebas = simulasi(d.copy(setelan = d.setelan.copy(jamTenang = false)), w - M, t(1, 6, 8)).second.map { it.first }
        assertTrue(bebas.any { it > t(1, 6, 1) && it < t(1, 6, 7) })
    }

    @Test fun ulanganBebas() {
        // Jumat 8 Januari 2027, hari kerja: berikutnya Senin.
        var d = awal.simpanPengingat(Pengingat(0, "Absen", waktu = t(1, 8, 8), ulang = Ulang.MINGGUAN, hari = HARI_KERJA), t(1, 8, 7)); val id = d.pengingat[0].id
        d = d.selesaikan(id, t(1, 8, 9)); assertEquals(t(1, 11, 8), d.pengingat.first { it.id == id }.waktu)
        d = d.selesaikan(id, t(1, 11, 9)); assertEquals(t(1, 12, 8), d.pengingat.first { it.id == id }.waktu)
        var e = awal.simpanPengingat(Pengingat(0, "Siram", waktu = t(1, 5, 7), ulang = Ulang.HARIAN, tiap = 3), t(1, 5, 6)); val f = e.pengingat[0].id
        e = e.selesaikan(f, t(1, 5, 8)); assertEquals(t(1, 8, 7), e.pengingat.first { it.id == f }.waktu)
        // Terlambat empat hari: tetap di irama tiga harian, bukan menumpuk.
        e = e.selesaikan(f, t(1, 12, 8)); assertEquals(t(1, 14, 7), e.pengingat.first { it.id == f }.waktu)
    }

    @Test fun tagihanDanPengingatnyaSatuHal() {
        val tempo = t(1, 10, 9)
        for (u in listOf(Ulang.TIDAK, Ulang.BULANAN)) {
            var d = awal.simpanRutin(UangRutin(0, "Listrik", 300_000, dompet = 2, berikut = tempo, ulang = u, ingatkanSehariSebelum = false)); val r = d.nomor
            d = d.simpanPengingat(Pengingat(0, "Bayar Listrik", waktu = t(1, 9, 9), tingkat = Tingkat.PENTING, tagihan = r), t(1, 5, 9))
            val (x, log) = simulasi(d, t(1, 5, 9), t(1, 10, 12)); assertTrue(log.none { it.second is Kejadian.TanyaUang })
            val id = x.pengingat[0].id; val y = x.selesaikanIngat(id, t(1, 10, 12), 275_000)
            assertEquals(-275_000, y.saldo(2)); assertEquals(1, y.transaksi.size); assertTrue(y.pengingat.all { it.selesaiPada != null })
            assertEquals(if (u == Ulang.TIDAK) emptyList() else listOf(t(2, 10, 9)), y.uangRutin.map { it.berikut })
            val z = y.urungkan(); assertEquals(0, z.saldo(2)); assertEquals(tempo, z.uangRutin.single().berikut); assertNull(z.pengingat.single().selesaiPada); assertNull(z.urung)
            // Dibayar dari sisi Keuangan juga menutup pengingatnya.
            assertTrue(x.bayarRutin(r, t(1, 10, 12)).let { it.pengingat.all { p -> p.selesaiPada != null } && it.transaksi.size == 1 })
        }
    }

    @Test fun urungkanPengingatBerulang() {
        val w = t(1, 5, 7); val d = awal.simpanPengingat(Pengingat(0, "Vitamin", waktu = w, ulang = Ulang.HARIAN), w - M)
        val y = d.selesaikanIngat(d.pengingat[0].id, w + M); assertEquals(2, y.pengingat.size); assertEquals(d.pengingat, y.urungkan().pengingat)
    }

    @Test fun orangKepercayaanDikabariSekali() {
        val w = t(1, 5, 10); val s = awal.setelan.copy(email = true, orangEmail = "a@x.id", orangMenit = 60)
        val d = awal.copy(setelan = s).simpanPengingat(Pengingat(0, "Obat", waktu = w, kabari = true), w - M).simpanPengingat(Pengingat(0, "Lain", waktu = w), w - M)
        fun k(x: Data) = simulasi(x, w - M, t(1, 7, 12)).second.filter { it.second is Kejadian.KabariOrang }
        assertEquals(listOf(w + 60 * M), k(d).map { it.first }); assertEquals("Obat", (k(d).single().second as Kejadian.KabariOrang).p.judul)
        assertTrue(k(d.selesaikan(d.pengingat.first { it.judul == "Obat" }.id, w - M / 2)).isEmpty()); assertTrue(k(d.copy(setelan = s.copy(email = false))).isEmpty())
    }

    @Test fun usulanKembarDilewati() {
        val u = Usulan(0, "Kopi", 25_000, false, 4, 1_000_000, "GoPay")
        val d = awal.usulkan(u).usulkan(u.copy(waktu = 1_050_000)); assertEquals(1, d.usulan.size)
        val e = d.terimaUsulan(d.usulan[0].id); assertEquals(-25_000, e.saldo(4)); assertTrue(e.usulan.isEmpty()); assertTrue(e.usulkan(u).usulan.isEmpty())
        assertEquals(1, e.usulkan(u.copy(waktu = 9_000_000)).usulan.size)
    }

    @Test fun dataVersiLamaTetapTerbaca() {
        val j = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val d = j.decodeFromString(Data.serializer(), """{"nomor":101,"pengingat":[{"id":101,"judul":"SIM","waktu":1000,"tingkat":"SANGAT","ulang":"BULANAN","hariAsal":5}],"setelan":{"nama":"Budi","sudahMulai":true}}""")
        assertEquals("SIM", d.pengingat[0].judul); assertTrue(d.setelan.jamTenang); assertEquals(1, d.pengingat[0].tiap)
    }

    @Test fun kecilTidakBerbunyi() = assertTrue(simulasi(awal.simpanPengingat(Pengingat(0, "Beli baterai", waktu = t(1, 5, 10), tingkat = Tingkat.KECIL), t(1, 5, 9)), t(1, 5, 9), t(1, 6, 9)).second.isEmpty())

    @Test fun selesaiMenghentikanBunyi() {
        val w = t(1, 5, 17)
        var d = awal.simpanPengingat(Pengingat(0, "X", waktu = w, tingkat = Tingkat.SANGAT), w - 5 * M)
        d = Mesin.jalankan(d, w).first; assertEquals(w + 5 * M, d.pengingat[0].bunyiBerikut)
        d = d.selesaikan(d.pengingat[0].id, w + M)
        assertNull(d.pengingat[0].bunyiBerikut); assertTrue(simulasi(d, w + M, w + 300 * M).second.isEmpty())
    }

    @Test fun ulangBulananTanggal31() {
        var d = awal.simpanPengingat(Pengingat(0, "Gaji", waktu = t(1, 31, 9), ulang = Ulang.BULANAN), t(1, 1, 9))
        val id = d.pengingat[0].id
        d = d.selesaikan(id, t(1, 31, 10)); assertEquals(t(2, 28, 9), d.pengingat.first { it.id == id }.waktu)
        d = d.selesaikan(id, t(2, 28, 10)); assertEquals(t(3, 31, 9), d.pengingat.first { it.id == id }.waktu)
        assertEquals(2, d.pengingat.count { it.selesaiPada != null })
    }

    @Test fun emailSekaliUntukPenting() {
        val w = t(1, 5, 17)
        val d = awal.copy(setelan = awal.setelan.copy(email = true)).simpanPengingat(Pengingat(0, "X", waktu = w, tingkat = Tingkat.PENTING), w - 5 * M)
            .simpanPengingat(Pengingat(0, "Y", waktu = w, tingkat = Tingkat.BIASA), w - 5 * M)
        assertEquals(1, simulasi(d, w - 5 * M, w + 200 * M).second.count { (it.second as Kejadian.Bunyi).email })
    }

    @Test fun malamTidakDiganggu() {
        val w = t(1, 5, 20)
        val (_, log) = simulasi(awal.simpanPengingat(Pengingat(0, "X", waktu = w, tingkat = Tingkat.PENTING), w - 5 * M), w - 5 * M, t(1, 6, 12))
        assertTrue(log.none { it.first.waktuLokal().hour in 0..6 }); assertTrue(log.any { it.first == t(1, 6, 7) })
    }

    @Test fun pagiMalamDanPenjaga() {
        val d = awal.copy(setelan = Setelan(sudahMulai = true), terakhirDibuka = t(1, 5, 6), pagiTerakhir = LocalDate.of(2027, 1, 4).toEpochDay(), malamTerakhir = LocalDate.of(2027, 1, 4).toEpochDay())
        val (_, log) = simulasi(d, t(1, 5, 6), t(1, 9, 5, 30))
        assertEquals(4, log.count { it.second is Kejadian.Pagi }); assertEquals(4, log.count { it.second is Kejadian.Malam })
        assertEquals(listOf(t(1, 7, 6)), log.filter { it.second is Kejadian.Penjaga }.map { it.first })
    }

    @Test fun uangRutin() {
        var d = awal.simpanRutin(UangRutin(0, "Internet", 385_000, dompet = 2, berikut = t(1, 5, 9)))
            .simpanRutin(UangRutin(0, "Asuransi", 350_000, dompet = 2, berikut = t(1, 5, 9), otomatis = true, ingatkanSehariSebelum = false))
        val (x, log) = simulasi(d, t(1, 1, 9), t(1, 5, 10))
        assertEquals(1, log.count { (it.second as? Kejadian.TanyaUang)?.besok == true }); assertEquals(1, log.count { (it.second as? Kejadian.TanyaUang)?.besok == false })
        assertEquals(-350_000, x.saldo(2))
        d = x.bayarRutin(x.uangRutin.first { !it.otomatis }.id, t(1, 5, 11))
        assertEquals(-735_000, d.saldo(2)); assertTrue(d.uangRutin.all { it.berikut == t(2, 5, 9) })
    }

    @Test fun saldoDanTabungan() {
        var d = awal.cocokkan(2, 12_400_000, 1).cocokkan(1, 500_000, 1)
        d = d.catatUang(Transaksi(0, JenisUang.PINDAH, 200_000, "Tarik", dompet = 2, keDompet = 1, waktu = 2))
        assertEquals(12_200_000, d.saldo(2)); assertEquals(700_000, d.saldo(1)); assertEquals(12_900_000, d.totalUang)
        d = d.simpanTabungan(Tabungan(0, "Persalinan", 10_000_000, 4_600_000, LocalDate.of(2027, 6, 30).toEpochDay(), 2, 0, "hati"), t(12, 30, 9, y = 2026))
        assertEquals(8_300_000, d.bebas); assertEquals(900_000L, d.tabungan[0].perBulan(LocalDate.of(2026, 12, 30)))
    }

    @Test fun catatanRutinDiisi() {
        val d = awal.simpanCatatan(Catatan(0, "Meteran", ulang = Ulang.BULANAN, berikut = t(2, 1, 9)), t(1, 5, 9))
        assertEquals(t(2, 1, 9), d.catatan[0].berikut)
        val (x, log) = simulasi(d, t(1, 5, 9), t(2, 2, 9)); assertEquals(1, log.size); assertEquals(t(3, 1, 9), x.catatan[0].berikut)
        assertEquals(t(3, 1, 9), x.simpanCatatan(x.catatan[0].copy(isi = "4812"), t(2, 2, 10)).catatan[0].berikut)
    }

    @Test fun tundaTidakMenggeserUlangan() {
        val w = t(1, 5, 7); var d = awal.simpanPengingat(Pengingat(0, "Vitamin", waktu = w, ulang = Ulang.HARIAN), w - M)
        val id = d.pengingat[0].id; d = d.tunda(id, w + 60 * M).selesaikan(id, w + 61 * M)
        assertEquals(t(1, 6, 7), d.pengingat.first { it.id == id }.waktu)
    }

    @Test fun jenisTabunganLamaDanBaru() {
        val lama = Tabungan(1, "Dana darurat", 10, dompet = 1, warna = 0xFFC4281C, ikon = "perisai"); assertEquals(JenisTabungan.DARURAT, lama.jenisnya())
        assertEquals(JenisTabungan.LAINNYA, lama.copy(nama = "Persalinan").jenisnya())
        lama.gantiJenis(JenisTabungan.LIBURAN).let { assertEquals("Liburan", it.nama); assertEquals("pesawat", it.ikon); assertEquals("", it.gantiJenis(JenisTabungan.LAINNYA).nama) }
        // Yang sudah diatur sendiri tidak ditimpa.
        lama.copy(nama = "Mudik", ikon = "mobil", warna = 5).gantiJenis(JenisTabungan.LIBURAN).let { assertEquals("Mudik", it.nama); assertEquals("mobil", it.ikon); assertEquals(5L, it.warna); assertEquals(JenisTabungan.LIBURAN, it.jenisnya()) }
    }
}
