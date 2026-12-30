package id.clue.app

import id.clue.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class PembacaTest {
    private val kini = LocalDateTime.of(2026, 12, 30, 9, 41) // Rabu
    private val d = Data()
    private fun baca(s: String) = Pembaca.baca(s, d, kini)
    private fun ingat(s: String) = baca(s).single() as Tebakan.Ingat
    private fun uang(s: String) = baca(s).single() as Tebakan.Uang
    private fun w(b: Int, h: Int, j: Int, m: Int = 0, t: Int = 2027) = LocalDateTime.of(t, b, h, j, m).milis()

    @Test fun kopiGopay() = uang("Kopi 20 ribu pakai gopay").let {
        assertEquals("Kopi", it.nama); assertEquals(20_000, it.jumlah); assertEquals(4, it.dompet); assertFalse(it.masuk); assertEquals("Makan dan belanja", it.kategori)
    }

    @Test fun tigaHalSekaligus() {
        val r = baca("Beli obat 45 ribu pakai tunai, besok jam 8 perpanjang SIM, kunci cadangan ada di laci kerja")
        assertEquals(3, r.size)
        (r[0] as Tebakan.Uang).let { assertEquals("Beli obat", it.nama); assertEquals(45_000, it.jumlah); assertEquals(1, it.dompet); assertEquals("Kesehatan", it.kategori) }
        (r[1] as Tebakan.Ingat).let { assertEquals("Perpanjang SIM", it.judul); assertEquals(w(12, 31, 8, t = 2026), it.waktu); assertEquals(Tingkat.PENTING, it.tingkat) }
        (r[2] as Tebakan.Tulis).let { assertEquals("Kunci cadangan", it.judul); assertEquals("Di laci kerja", it.isi) }
    }

    @Test fun bayarListrik() = ingat("Bayar listrik besok jam 5 sore").let {
        assertEquals("Bayar listrik", it.judul); assertEquals(w(12, 31, 17, t = 2026), it.waktu); assertEquals(Tingkat.PENTING, it.tingkat)
    }

    @Test fun alasan() = ingat("bayar listrik jam 5 sore supaya tidak kena denda").let {
        assertEquals("Bayar listrik", it.judul); assertEquals("Supaya tidak kena denda", it.alasan); assertEquals(w(12, 30, 17, t = 2026), it.waktu)
    }

    @Test fun waktuLain() {
        assertEquals(w(1, 5, 9), ingat("bayar internet tanggal 5").waktu)
        assertEquals(w(1, 20, 9), ingat("servis motor 20 januari").waktu)
        assertEquals(w(1, 4, 13), ingat("rapat klien senin jam 1 siang").waktu)
        assertEquals(w(1, 1, 9), ingat("telepon Andi lusa").waktu)
        assertEquals(w(12, 30, 19, t = 2026), ingat("beli obat nanti malam").waktu)
        assertEquals(w(12, 30, 10, 11, 2026), ingat("angkat jemuran 30 menit lagi").waktu)
        assertEquals(w(12, 30, 15, t = 2026), ingat("jemput anak jam 3").waktu)
        assertEquals(w(12, 31, 7, 30, 2026), ingat("rapat besok jam setengah delapan pagi").waktu)
        assertEquals(w(12, 30, 17, 15, 2026), ingat("ambil kue jam 17.15").waktu)
        assertEquals(w(1, 6, 9), ingat("kontrol dokter minggu depan").waktu)
    }

    @Test fun rutin() {
        ingat("minum vitamin setiap hari jam 7 pagi").let { assertEquals(Ulang.HARIAN, it.ulang); assertEquals("Minum vitamin", it.judul); assertEquals(w(12, 31, 7, t = 2026), it.waktu) }
        ingat("bayar kos setiap tanggal 5").let { assertEquals(Ulang.BULANAN, it.ulang); assertEquals(w(1, 5, 9), it.waktu); assertEquals("Bayar kos", it.judul) }
        ingat("olahraga setiap senin jam 6 pagi").let { assertEquals(Ulang.MINGGUAN, it.ulang); assertEquals(w(1, 4, 6), it.waktu) }
    }

    @Test fun jumlahUang() {
        fun j(s: String) = Pembaca.cariJumlah(s)?.first
        assertEquals(1_500_000L, j("1,5 juta")); assertEquals(1_500_000L, j("1.5jt")); assertEquals(20_000L, j("20rb")); assertEquals(35_000L, j("35k"))
        assertEquals(1_650_000L, j("Rp1.650.000")); assertEquals(45_000L, j("Rp 45.000")); assertEquals(12_500L, j("12500"))
        assertEquals(25_000L, j("dua puluh lima ribu")); assertEquals(115_000L, j("seratus lima belas ribu")); assertEquals(1_200_000L, j("satu juta dua ratus ribu"))
        assertEquals(500_000L, j("setengah juta")); assertEquals(1_250_000L, j("1 juta 250 ribu"))
        assertNull(j("jam 17.00")); assertNull(j("beli 2 baterai")); assertNull(j("tahun 2027"))
    }

    @Test fun uangMasukDanBelanja() {
        uang("terima transfer dari klien 1,5 juta ke bca").let { assertTrue(it.masuk); assertEquals(1_500_000, it.jumlah); assertEquals(2, it.dompet) }
        uang("gajian 7 juta masuk bca").let { assertTrue(it.masuk); assertEquals("Gaji", it.kategori) }
        uang("Belanja beras dan minyak Rp95.500 pakai cash").let { assertEquals("Belanja beras dan minyak", it.nama); assertEquals(95_500, it.jumlah); assertEquals(1, it.dompet) }
        uang("kemarin parkir 5 ribu pakai e-money").let { assertEquals("Parkir", it.nama); assertEquals(3, it.dompet); assertEquals(LocalDate.of(2026, 12, 29), it.waktu.hari()) }
        uang("makan siang 35rb shopeepay").let { assertEquals("Makan siang", it.nama); assertEquals("Makan dan belanja", it.kategori); assertEquals(5, it.dompet) }
    }

    @Test fun duaHalDenganDan() {
        val r = baca("beli obat 45 ribu dan telepon Andi besok")
        assertEquals(2, r.size); assertTrue(r[0] is Tebakan.Uang); assertEquals("Telepon Andi", (r[1] as Tebakan.Ingat).judul)
        assertEquals(1, baca("beli beras dan minyak").size)
    }

    @Test fun keteranganMenempel() {
        val r = baca("perpanjang SIM, besok jam 8, supaya tidak mati")
        assertEquals(1, r.size); (r[0] as Tebakan.Ingat).let { assertEquals(w(12, 31, 8, t = 2026), it.waktu); assertEquals("Supaya tidak mati", it.alasan) }
    }

    @Test fun halKecilTanpaWaktu() = ingat("beli baterai").let { assertNull(it.waktu); assertEquals(Tingkat.KECIL, it.tingkat) }

    @Test fun pengingatDenganJumlah() = ingat("bayar tagihan air 96 ribu besok jam 9").let { assertEquals("Bayar tagihan air, Rp96.000", it.judul) }

    @Test fun kosong() { assertTrue(baca("").isEmpty()); assertTrue(baca("  ,  ").isEmpty()) }

    @Test fun struk() {
        val h = PembacaFoto.baca(listOf("TOKO CONTOH", "Jl. Melati 12345", "30-12-2026 09.12", "Beras 5 kg 74.500", "Minyak 1 L 21.000", "Sabun mandi 12.500", "SUBTOTAL 108.000", "TOTAL 108.000", "TUNAI 110.000", "KEMBALI 2.000"), kini.toLocalDate())
        assertEquals(108_000L, h.total); assertEquals("Toko Contoh", h.toko); assertEquals(LocalDate.of(2026, 12, 30), h.tanggal); assertEquals(3, h.rincian.size); assertFalse(h.tagihan)
    }

    @Test fun tagihan() {
        val h = PembacaFoto.baca(listOf("TAGIHAN AIR", "Periode Desember 2026", "Jumlah Rp96.000", "Jatuh tempo 20 Januari 2027"), kini.toLocalDate())
        assertEquals(96_000L, h.total); assertEquals(LocalDate.of(2027, 1, 20), h.jatuhTempo)
    }

    @Test fun ulanganDanTempatBaru() {
        ingat("setiap hari kerja jam 8 absen").let { assertEquals(Ulang.MINGGUAN, it.ulang); assertEquals(HARI_KERJA, it.hari); assertEquals("Absen", it.judul) }
        assertEquals(HARI_KERJA, ingat("setiap senin sampai jumat jam 7 antar anak").hari)
        assertEquals(1 or 8, ingat("setiap senin dan kamis jam 6 olahraga").hari)
        ingat("siram tanaman tiap 3 hari jam 7 pagi").let { assertEquals(Ulang.HARIAN, it.ulang); assertEquals(3, it.tiap); assertEquals("Siram tanaman", it.judul) }
        val x = Data(tempat = listOf(Tempat(9, "Rumah", 0.0, 0.0)))
        (Pembaca.baca("kalau sampai rumah siram tanaman", x, kini).single() as Tebakan.Ingat).let { assertEquals(9L, it.tempat); assertEquals("Siram tanaman", it.judul); assertFalse(it.saatPergi) }
        assertEquals("Kucing", (Pembaca.baca("makanan kucing 50 ribu", Data(kategoriSendiri = listOf("Kucing")), kini).single() as Tebakan.Uang).kategori)
    }
}
