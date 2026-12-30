package id.clue.app.data

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class Tingkat(val label: String) { KECIL("Kecil"), BIASA("Biasa"), PENTING("Penting"), SANGAT("Sangat penting") }
enum class Ulang(val label: String) { TIDAK("Tidak"), HARIAN("Harian"), MINGGUAN("Mingguan"), BULANAN("Bulanan"), TAHUNAN("Tahunan") }

@Serializable
data class Pengingat(
    val id: Long,
    val judul: String,
    val alasan: String = "",
    /** Jadwal dalam milidetik. Null berarti belum punya waktu ("Perlu dirapikan"). */
    val waktu: Long? = null,
    val tingkat: Tingkat = Tingkat.BIASA,
    val ulang: Ulang = Ulang.TIDAK,
    /** Tanggal asli untuk ulangan bulanan, supaya tanggal 31 tidak bergeser menjadi 28. */
    val hariAsal: Int = 0,
    val email: Boolean = true,
    val selesaiPada: Long? = null,
    val dibuat: Long = 0,
    /** Kapan Clue harus bersuara berikutnya, dan sudah berapa kali diabaikan. */
    val bunyiBerikut: Long? = null,
    val diabaikan: Int = 0,
    val emailTerkirim: Boolean = false,
)

enum class JenisDompet(val label: String) { TUNAI("Tunai"), BANK("Bank"), DIGITAL("Digital"), KARTU("Kartu") }

@Serializable
data class Dompet(
    val id: Long,
    val nama: String,
    val jenis: JenisDompet,
    val warna: Long,
    val ikon: String,
    val saldoAwal: Long = 0,
    val batas: Long = 0,
    val dihitung: Boolean = true,
)

enum class JenisUang { KELUAR, MASUK, PINDAH, SESUAI }

@Serializable
data class Transaksi(
    val id: Long,
    val jenis: JenisUang,
    /** Selalu positif, kecuali SESUAI yang boleh negatif. */
    val jumlah: Long,
    val nama: String,
    val kategori: String = "Lainnya",
    val dompet: Long,
    val keDompet: Long? = null,
    val waktu: Long,
    val foto: String? = null,
)

@Serializable
data class Tabungan(
    val id: Long,
    val nama: String,
    val target: Long,
    val terkumpul: Long = 0,
    /** Tanggal dibutuhkan, dalam hari sejak 1970. */
    val tenggat: Long? = null,
    val dompet: Long,
    val warna: Long,
    val ikon: String,
    val rutin: Boolean = true,
    val tanggalRutin: Int = 25,
    val kunci: Boolean = true,
    val berikut: Long? = null,
)

@Serializable
data class UangRutin(
    val id: Long,
    val nama: String,
    val jumlah: Long,
    val masuk: Boolean = false,
    val kategori: String = "Tagihan",
    val dompet: Long,
    val ulang: Ulang = Ulang.BULANAN,
    val hariAsal: Int = 0,
    val berikut: Long,
    val otomatis: Boolean = false,
    val ingatkanSehariSebelum: Boolean = true,
    val sudahDiingatkan: Boolean = false,
    val ditanyakan: Long? = null,
)

@Serializable
data class Butir(val teks: String, val selesai: Boolean = false)

@Serializable
data class Catatan(
    val id: Long,
    val judul: String,
    val isi: String = "",
    val butir: List<Butir> = emptyList(),
    val sematkan: Boolean = false,
    val foto: String? = null,
    val diubah: Long = 0,
    val ulang: Ulang = Ulang.TIDAK,
    val hariAsal: Int = 0,
    val berikut: Long? = null,
)

@Serializable
data class HarianIsi(val tanggal: Long, val jawaban: List<String>)

@Serializable
data class UangCepat(val nama: String, val jumlah: Long, val kategori: String, val dompet: Long)

@Serializable
data class Setelan(
    val nama: String = "",
    val pagi: Int = 7 * 60,
    val malam: Int = 20 * 60,
    val notifikasi: Boolean = true,
    val menetap: Boolean = true,
    val saatDicas: Boolean = true,
    val kunciSidikJari: Boolean = false,
    /** 0 ikuti ponsel, 1 terang, 2 gelap */
    val tema: Int = 0,
    val email: Boolean = false,
    val emailPengirim: String = "",
    val emailTujuan: String = "",
    val emailHanyaPenting: Boolean = true,
    val penjagaHari: Int = 2,
    /** Kalender ponsel tujuan pengingat (Google Calendar). Null berarti tidak dikirim. */
    val kalenderTujuan: Long? = null,
    val kalenderTampil: Boolean = false,
    val dompetUtama: Long = 1,
    val sudahMulai: Boolean = false,
)

@Serializable
data class Data(
    val versi: Int = 1,
    val nomor: Long = 100,
    val pengingat: List<Pengingat> = emptyList(),
    val dompet: List<Dompet> = dompetAwal,
    val transaksi: List<Transaksi> = emptyList(),
    val tabungan: List<Tabungan> = emptyList(),
    val uangRutin: List<UangRutin> = emptyList(),
    val catatan: List<Catatan> = emptyList(),
    val harian: List<HarianIsi> = emptyList(),
    val uangCepat: List<UangCepat> = uangCepatAwal,
    val setelan: Setelan = Setelan(),
    val terakhirDibuka: Long = 0,
    val pagiTerakhir: Long = 0,
    val malamTerakhir: Long = 0,
    val malamDiisi: Long = 0,
    val penjagaTerakhir: Long = 0,
    /** Transaksi sekali ketuk terakhir, supaya widget bisa menawarkan Batalkan. */
    val baruDisimpan: Long? = null,
    val baruPada: Long = 0,
) {
    fun saldo(id: Long): Long {
        val d = dompet.firstOrNull { it.id == id } ?: return 0
        return d.saldoAwal + transaksi.sumOf { t ->
            when (t.jenis) {
                JenisUang.KELUAR -> if (t.dompet == id) -t.jumlah else 0L
                JenisUang.MASUK, JenisUang.SESUAI -> if (t.dompet == id) t.jumlah else 0L
                JenisUang.PINDAH -> (if (t.dompet == id) -t.jumlah else 0L) + (if (t.keDompet == id) t.jumlah else 0L)
            }
        }
    }

    val totalUang: Long get() = dompet.filter { it.dihitung }.sumOf { saldo(it.id) }
    val disisihkan: Long get() = tabungan.sumOf { it.terkumpul }
    val bebas: Long get() = totalUang - disisihkan

    fun aktif() = pengingat.filter { it.selesaiPada == null }
    fun padaHari(hari: LocalDate) = aktif().filter { it.waktu != null && it.waktu.hari() == hari }.sortedBy { it.waktu }
    fun terlewat(hari: LocalDate) = aktif().filter { it.waktu != null && it.waktu.hari() < hari }.sortedBy { it.waktu }
    fun perluDirapikan() = aktif().filter { it.waktu == null && it.tingkat != Tingkat.KECIL }
    fun halKecil() = aktif().filter { it.tingkat == Tingkat.KECIL && (it.waktu == null || it.waktu.hari() <= LocalDate.now()) }
    fun keluarPada(hari: LocalDate) = transaksi.filter { it.jenis == JenisUang.KELUAR && it.waktu.hari() == hari }.sumOf { it.jumlah }
}

val dompetAwal = listOf(
    Dompet(1, "Tunai", JenisDompet.TUNAI, 0xFF248A3D, "tunai"),
    Dompet(2, "Bank BCA", JenisDompet.BANK, 0xFF0A5FB4, "bank"),
    Dompet(3, "E-money", JenisDompet.KARTU, 0xFF5856D6, "kartu"),
    Dompet(4, "GoPay", JenisDompet.DIGITAL, 0xFF0091B3, "ponsel"),
    Dompet(5, "ShopeePay", JenisDompet.DIGITAL, 0xFFE4502B, "ponsel"),
)

val uangCepatAwal = listOf(
    UangCepat("Kopi", 20_000, "Makan dan belanja", 1),
    UangCepat("Makan", 35_000, "Makan dan belanja", 1),
    UangCepat("Parkir", 5_000, "Transportasi", 1),
)

val kategoriKeluar = listOf("Makan dan belanja", "Tagihan", "Transportasi", "Kesehatan", "Keluarga", "Hiburan", "Lainnya")
val kategoriMasuk = listOf("Gaji", "Usaha", "Hadiah", "Lainnya")

val zona: ZoneId get() = ZoneId.systemDefault()
fun Long.waktuLokal(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), zona)
fun Long.hari(): LocalDate = waktuLokal().toLocalDate()
fun LocalDateTime.milis(): Long = atZone(zona).toInstant().toEpochMilli()
fun LocalDate.pada(menit: Int): Long = atTime(LocalTime.of(menit / 60, menit % 60)).milis()

/** Jadwal ulangan berikutnya setelah [sesudah]. */
fun berikutnya(dari: Long, ulang: Ulang, hariAsal: Int, sesudah: Long): Long? {
    if (ulang == Ulang.TIDAK) return null
    var w = dari.waktuLokal()
    repeat(5000) {
        w = when (ulang) {
            Ulang.HARIAN -> w.plusDays(1)
            Ulang.MINGGUAN -> w.plusWeeks(1)
            Ulang.BULANAN, Ulang.TAHUNAN -> {
                val n = if (ulang == Ulang.BULANAN) w.plusMonths(1) else w.plusYears(1)
                val asal = if (hariAsal > 0) hariAsal else w.dayOfMonth
                n.withDayOfMonth(minOf(asal, n.toLocalDate().lengthOfMonth()))
            }
            Ulang.TIDAK -> return null
        }
        if (w.milis() > sesudah) return w.milis()
    }
    return null
}
