package id.clue.app

import id.clue.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TanyaTest {
    private fun kabar(isi: String, judul: String = "") = PembacaKabar.baca(judul, isi, "BCA")

    @Test fun notifikasiTransaksi() {
        assertEquals(HasilKabar("KOPI KENANGAN", 25_000, false), kabar("Pembayaran QRIS Rp25.000 ke KOPI KENANGAN berhasil"))
        assertEquals(1_500_000L, kabar("Transfer Rp 1.500.000,00 ke BUDI SANTOSO berhasil")!!.jumlah)
        kabar("Anda menerima transfer Rp500.000 dari SITI AMINAH")!!.let { assertTrue(it.masuk); assertEquals("SITI AMINAH", it.nama) }
        assertEquals(75_000L, kabar("IDR 75,000.00 debit di INDOMARET")!!.jumlah)
        assertEquals("Bayar pakai BCA", kabar("Transaksi Rp10.000 berhasil")!!.nama)
    }

    @Test fun iklanDanRahasiaDilewati() = listOf("Promo! Bayar cuma Rp10.000 hari ini", "Kode OTP 123456 untuk transaksi Rp50.000", "Tagihan Anda Rp300.000 jatuh tempo besok", "Pembayaran Rp50.000 gagal", "Cashback hingga Rp20.000", "Halo, ada pesan baru")
        .forEach { assertNull(it, kabar(it)) }

    private val kini = LocalDateTime.of(2026, 12, 30, 9, 41); private val w = kini.milis()
    private val d = Data().cocokkan(4, 185_000, w - 40L * 86_400_000)
        .catatUang(Transaksi(0, JenisUang.KELUAR, 35_000, "Sarapan", "Makan dan belanja", 4, null, w - 3_600_000))
        .catatUang(Transaksi(0, JenisUang.KELUAR, 250_000, "Servis motor", "Transportasi", 1, null, LocalDate.of(2026, 11, 12).pada(600)))
        .simpanCatatan(Catatan(0, "Kunci cadangan", "Di laci kerja, sebelah kiri"), w)
        .simpanPengingat(Pengingat(0, "Perpanjang SIM", waktu = LocalDate.of(2026, 12, 31).pada(480)), w)
    private fun jawab(q: String) = Penjawab.jawab(q, d, w).teks

    @Test fun jawaban() {
        assertTrue(jawab("di mana kunci cadangan?").contains("laci kerja")); assertTrue(jawab("kunci cadangannya di mana").contains("laci kerja"))
        assertTrue(jawab("besok ada apa saja").contains("Perpanjang SIM")); assertTrue(jawab("kapan perpanjang SIM?").contains("08.00"))
        assertTrue(jawab("berapa pengeluaran makan bulan ini?").contains("35.000")); assertTrue(jawab("berapa saldo gopay").contains("150.000"))
        assertTrue(jawab("kapan terakhir servis motor").contains("250.000")); assertEquals("Belum pernah dicatat di Clue.", jawab("di mana payung?"))
    }

    @Test fun bukanPertanyaan() {
        listOf("kopi 20 ribu pakai gopay", "besok jam 8 perpanjang SIM", "kunci cadangan ada di laci kerja", "bayar listrik besok").forEach { assertFalse(it, Penjawab.pertanyaan(it)) }
        listOf("di mana kunci cadangan", "besok ada apa saja", "saldo gopay berapa").forEach { assertTrue(it, Penjawab.pertanyaan(it)) }
    }
}
