package id.clue.app.data

import java.time.LocalDate

/** Jawaban singkat, dan catatan asalnya supaya bisa diperiksa. */
data class Jawaban(
    val teks: String, val pengingat: List<Pengingat> = emptyList(), val transaksi: List<Transaksi> = emptyList(),
    val catatan: List<Catatan> = emptyList(), val harian: List<HarianIsi> = emptyList(), val dompet: List<Dompet> = emptyList(),
) { val ada: Boolean get() = pengingat.isNotEmpty() || transaksi.isNotEmpty() || catatan.isNotEmpty() || harian.isNotEmpty() || dompet.isNotEmpty() }

/** Menjawab pertanyaan sehari-hari dari isi Clue sendiri, tanpa internet. */
object Penjawab {
    private val tanda = Regex("\\?|^(?:clue,? )?(?:di ?mana|dimana|kapan|berapa|apa (?:saja|yang|aja)|ada apa|siapa|kemana|ke mana)\\b|\\b(?:di ?mana|kapan|berapa|ada apa(?: saja| aja)?|apa (?:saja|aja))\\s*\\??$")
    private val buang = setOf("clue", "di", "mana", "dimana", "ke", "kemana", "kapan", "berapa", "apa", "siapa", "saja", "aja", "yang", "ada", "saya", "aku", "ku", "itu", "ini", "ya", "dong", "sih", "nya", "taruh", "ditaruh", "simpan", "disimpan", "menaruh", "menyimpan",
        "letak", "letaknya", "terakhir", "kali", "sudah", "udah", "belum", "harus", "jadwal", "jadwalnya", "untuk", "buat", "pakai", "dengan", "dan", "dari", "habis", "keluar", "pengeluaran", "total", "uang", "masuk", "pemasukan", "belanja", "hari", "minggu", "bulan", "tahun", "lalu", "kemarin", "besok", "lusa", "cari", "carikan", "tolong", "jam", "tanggal", "saldo", "sisa", "aku", "lagi", "sejak")

    fun pertanyaan(s: String) = tanda.containsMatchIn(s.trim().lowercase())

    internal fun kunci(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).map { if (it.length > 5) it.removeSuffix("nya") else it }.filter { it.length > 1 && it !in buang }

    private class Rentang(val dari: LocalDate, val sampai: LocalDate, val nama: String)
    private fun rentang(q: String, h: LocalDate): Rentang? = when {
        "hari ini" in q || "tadi" in q -> Rentang(h, h, "hari ini")
        "kemarin" in q -> Rentang(h.minusDays(1), h.minusDays(1), "kemarin")
        Regex("minggu lalu|pekan lalu").containsMatchIn(q) -> h.minusDays(h.dayOfWeek.value - 1L).let { Rentang(it.minusWeeks(1), it.minusDays(1), "minggu lalu") }
        Regex("minggu ini|pekan ini|seminggu").containsMatchIn(q) -> Rentang(h.minusDays(h.dayOfWeek.value - 1L), h, "minggu ini")
        "bulan lalu" in q -> h.withDayOfMonth(1).let { Rentang(it.minusMonths(1), it.minusDays(1), "bulan lalu") }
        "tahun ini" in q -> Rentang(h.withDayOfYear(1), h, "tahun ini")
        "bulan ini" in q || "sebulan" in q -> Rentang(h.withDayOfMonth(1), h, "bulan ini")
        else -> null
    }

    fun jawab(tanya: String, d: Data, kini: Long = System.currentTimeMillis()): Jawaban {
        val q = tanya.lowercase().trim(); val h = kini.hari(); val kata = kunci(q)
        fun nilai(vararg s: String): Int { val t = s.joinToString(" ").lowercase(); return kata.count { it in t } }
        fun <X> pilih(isi: List<X>, f: (X) -> Int): List<X> {
            if (kata.isEmpty()) return emptyList()
            val n = isi.map { it to f(it) }.filter { it.second > 0 }; val atas = n.maxOfOrNull { it.second } ?: 0
            return n.filter { it.second == atas }.map { it.first }
        }
        val catatan = { pilih(d.catatan) { x -> nilai(x.judul, x.isi, x.butir.joinToString(" ") { it.teks }) }.sortedByDescending { it.diubah }.take(5) }

        // Saldo
        if (Regex("\\bsaldo\\b|\\bsisa uang\\b|\\buang (?:saya|aku|ku)\\b.*berapa|berapa uang (?:saya|aku)").containsMatchIn(q)) {
            val w = d.dompet.filter { x -> Regex("\\b${Regex.escape(x.nama.lowercase().removePrefix("bank "))}\\b").containsMatchIn(q) }
            return if (w.isNotEmpty()) Jawaban(w.joinToString(". ") { "Saldo ${it.nama} ${rupiah(d.saldo(it.id))}" } + ".", dompet = w)
            else Jawaban("Total uang ${rupiah(d.totalUang)}, dan ${rupiah(d.bebas)} bebas dipakai.", dompet = d.dompet.filter { it.dihitung })
        }

        // Pengeluaran dan pemasukan
        if ("berapa" in q || Regex("\\b(?:pengeluaran|pemasukan)\\b").containsMatchIn(q)) {
            val masuk = Regex("\\b(?:pemasukan|uang masuk|dapat|terima)\\b").containsMatchIn(q)
            val r = rentang(q, h) ?: Rentang(h.withDayOfMonth(1), h, "bulan ini")
            val dalam = d.transaksi.filter { it.jenis == (if (masuk) JenisUang.MASUK else JenisUang.KELUAR) && it.waktu.hari() in r.dari..r.sampai }
            val dompet = d.dompet.firstOrNull { x -> Regex("\\b${Regex.escape(x.nama.lowercase().removePrefix("bank "))}\\b").containsMatchIn(q) }
            val sisaKata = kata.filter { k -> dompet == null || k !in dompet.nama.lowercase() }
            val isi = dalam.filter { t -> (dompet == null || t.dompet == dompet.id) && (sisaKata.isEmpty() || sisaKata.any { it in "${t.nama} ${t.kategori}".lowercase() }) }
            val soalUang = masuk || Regex("\\b(?:habis|keluar|pengeluaran|bayar|beli|belanja|uang|jajan)\\b").containsMatchIn(q)
            if (isi.isNotEmpty() || soalUang) {
                val apa = (if (sisaKata.isEmpty()) "" else " untuk ${sisaKata.joinToString(" ")}") + (dompet?.let { " dari ${it.nama}" } ?: "")
                return if (isi.isEmpty()) Jawaban("Belum ada ${if (masuk) "uang masuk" else "pengeluaran"}$apa ${r.nama}.")
                else Jawaban("${if (masuk) "Uang masuk" else "Pengeluaran"}$apa ${r.nama} ${rupiah(isi.sumOf { it.jumlah })}, dari ${isi.size} transaksi.", transaksi = isi.take(10))
            }
        }

        // Jadwal satu hari
        val hari = when { "besok" in q -> h.plusDays(1); "lusa" in q -> h.plusDays(2); "hari ini" in q -> h; else -> null }
        if (hari != null && kata.isEmpty()) {
            val isi = (if (hari == h) d.terlewat(h) else emptyList()) + d.padaHari(hari)
            return if (isi.isEmpty()) Jawaban("${hari.akrab(h)} belum ada yang harus diingat.") else Jawaban("${hari.akrab(h)} ada ${isi.size}: ${isi.take(5).joinToString(", ") { it.judul }}.", pengingat = isi)
        }
        if (Regex("\\b(?:belum selesai|terlewat|belum dikerjakan)\\b").containsMatchIn(q)) {
            val isi = d.aktif().filter { it.waktu != null && it.waktu < kini }.sortedBy { it.waktu }
            return if (isi.isEmpty()) Jawaban("Tidak ada yang terlewat.") else Jawaban("Ada ${isi.size} yang belum selesai.", pengingat = isi)
        }

        // Terakhir kali
        if ("terakhir" in q || Regex("\\bkapan (?:saya |aku )?(?:sudah )?(?:pernah|beli|bayar|ganti|servis)\\b").containsMatchIn(q)) {
            val t = pilih(d.transaksi.filter { it.waktu <= kini }) { nilai(it.nama, it.kategori) }.maxByOrNull { it.waktu }
            val p = pilih(d.pengingat.filter { it.selesaiPada != null }) { nilai(it.judul, it.alasan) }.maxByOrNull { it.selesaiPada!! }
            if (t != null && (p == null || t.waktu >= p.selesaiPada!!)) return Jawaban("${t.nama} terakhir ${t.waktu.hari().akrab(h).lowercase()}, ${rupiah(t.jumlah)}.", transaksi = listOf(t))
            if (p != null) return Jawaban("${p.judul} terakhir selesai ${p.selesaiPada!!.hari().akrab(h).lowercase()}.", pengingat = listOf(p))
        }
        if ("kapan" in q) {
            val p = pilih(d.aktif()) { nilai(it.judul, it.alasan) }.sortedBy { it.waktu ?: Long.MAX_VALUE }
            p.firstOrNull()?.let { x -> return Jawaban(if (x.waktu != null) "${x.judul}: ${x.waktu.akrab(h)}." else "${x.judul} belum punya waktu.", pengingat = p.take(5)) }
        }

        // Letak barang dan hal lain: cari di semua tempat
        val c = catatan(); val l = pilih(d.harian) { x -> nilai(*x.jawaban.toTypedArray()) }.sortedByDescending { it.tanggal }.take(3)
        val p = pilih(d.pengingat) { nilai(it.judul, it.alasan) }.sortedByDescending { it.waktu ?: it.dibuat }.take(5); val t = pilih(d.transaksi) { nilai(it.nama, it.kategori) }.take(5)
        val utama = c.firstOrNull()?.let { x -> listOf(x.judul, x.isi).filter { it.isNotBlank() }.joinToString(": ").take(160) }
            ?: l.firstOrNull()?.let { x -> x.jawaban.maxByOrNull { nilai(it) }?.take(160) }
            ?: p.firstOrNull()?.let { x -> x.judul + (x.waktu?.let { ", ${it.akrab(h)}" } ?: "") } ?: t.firstOrNull()?.let { "${it.nama}, ${rupiah(it.jumlah)}, ${it.waktu.hari().akrab(h).lowercase()}" }
        return if (utama == null) Jawaban("Belum pernah dicatat di Clue.") else Jawaban(utama.trim().trimEnd('.') + ".", p, t, c, l)
    }
}
