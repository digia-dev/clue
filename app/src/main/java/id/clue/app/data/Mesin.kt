package id.clue.app.data

import java.time.LocalDate

/** Sesuatu yang harus disampaikan Clue sekarang. */
sealed interface Kejadian {
    data class Bunyi(val p: Pengingat, val sudahWaktunya: Boolean, val email: Boolean) : Kejadian
    data object Pagi : Kejadian
    data object Malam : Kejadian
    data class TanyaUang(val r: UangRutin, val besok: Boolean) : Kejadian
    data class UangTercatat(val r: UangRutin) : Kejadian
    data class Sisihkan(val t: Tabungan) : Kejadian
    data class IsiCatatan(val c: Catatan) : Kejadian
    data class Penjaga(val hari: Int) : Kejadian
    data class KabariOrang(val p: Pengingat) : Kejadian
}

/**
 * Menentukan kapan Clue harus bersuara. Tidak menyentuh Android, supaya bisa diuji langsung.
 * [jalankan] memproses semua yang sudah waktunya, [bangunBerikut] memberi waktu alarm berikutnya.
 */
object Mesin {
    private const val MENIT = 60_000L
    private const val JAM = 60 * MENIT
    private const val HARI = 24 * JAM

    private fun titik(p: Pengingat): List<Long> {
        val w = p.waktu ?: return emptyList()
        return when (p.tingkat) {
            Tingkat.KECIL -> emptyList()
            Tingkat.BIASA -> listOf(w)
            Tingkat.PENTING, Tingkat.SANGAT -> listOf(w - HARI, w - 30 * MENIT, w)
        }
    }

    fun bunyiPertama(p: Pengingat, kini: Long): Long? =
        if (p.selesaiPada != null) null else titik(p).firstOrNull { it > kini }

    private fun jedaUlang(p: Pengingat, kali: Int, kini: Long, s: Setelan): Long? = when (p.tingkat) {
        Tingkat.KECIL -> null
        // Sekali lagi sejam kemudian, lalu sekali sehari sampai dijawab.
        Tingkat.BIASA -> if (kali <= 1) tenang(kini + JAM, s) else kini.hari().plusDays(1).pada((p.waktu ?: kini).waktuLokal().let { it.hour * 60 + it.minute }.coerceIn(8 * 60, 20 * 60))
        Tingkat.PENTING -> if (kali <= 6) kini + 10 * MENIT else tenang(kini + JAM, s)
        Tingkat.SANGAT -> if (kali <= 12) kini + 5 * MENIT else tenang(kini + 30 * MENIT, s)
    }

    /** Ulangan bunyi pada jam tenang ditahan sampai jam tenang selesai. */
    internal fun tenang(t: Long, s: Setelan): Long {
        if (!s.jamTenang || s.tenangDari == s.tenangSampai) return t
        val m = t.waktuLokal().let { it.hour * 60 + it.minute }
        val lewatMalam = s.tenangDari > s.tenangSampai
        val diam = if (lewatMalam) m >= s.tenangDari || m < s.tenangSampai else m >= s.tenangDari && m < s.tenangSampai
        return if (!diam) t else t.hari().plusDays(if (lewatMalam && m >= s.tenangDari) 1 else 0).pada(s.tenangSampai)
    }

    /** Kapan orang kepercayaan dikabari, kalau pengingat ini sudah berbunyi dan belum dijawab. */
    private fun waktuKabar(p: Pengingat, s: Setelan): Long? =
        if (p.kabari && !p.sudahKabar && p.selesaiPada == null && p.diabaikan > 0 && p.waktu != null) p.waktu + s.orangMenit * MENIT else null

    fun jalankan(awal: Data, kini: Long): Pair<Data, List<Kejadian>> {
        var d = awal
        val hasil = mutableListOf<Kejadian>()
        val hari = kini.hari()
        val s = d.setelan

        d = d.copy(pengingat = d.pengingat.map { p ->
            val b = p.bunyiBerikut
            if (p.selesaiPada != null || b == null || b > kini || p.waktu == null) return@map p
            val tiba = kini >= p.waktu
            if (!tiba) {
                hasil += Kejadian.Bunyi(p, false, false)
                return@map p.copy(bunyiBerikut = titik(p).firstOrNull { it > kini })
            }
            val kirim = s.email && p.email && !p.emailTerkirim && (!s.emailHanyaPenting || p.tingkat >= Tingkat.PENTING)
            val kali = p.diabaikan + 1
            hasil += Kejadian.Bunyi(p.copy(diabaikan = kali), true, kirim)
            p.copy(diabaikan = kali, bunyiBerikut = jedaUlang(p, kali, kini, s), emailTerkirim = p.emailTerkirim || kirim)
        })

        if (s.email && s.orangEmail.isNotBlank()) d = d.copy(pengingat = d.pengingat.map { p ->
            if (waktuKabar(p, s)?.let { it <= kini } == true) { hasil += Kejadian.KabariOrang(p); p.copy(sudahKabar = true) } else p
        })

        for (r in d.uangRutin) {
            // Tagihan yang punya pengingat sendiri tidak ditanyakan dua kali.
            if (!r.otomatis && d.adaPengingatTagihan(r.id)) continue
            if (r.berikut <= kini) {
                if (r.otomatis) {
                    d = d.bayarRutin(r.id, r.berikut)
                    hasil += Kejadian.UangTercatat(r)
                } else if (r.ditanyakan == null || kini - r.ditanyakan >= HARI) {
                    hasil += Kejadian.TanyaUang(r, false)
                    d = d.copy(uangRutin = d.uangRutin.map { if (it.id == r.id) it.copy(ditanyakan = kini) else it })
                }
            } else if (r.ingatkanSehariSebelum && !r.sudahDiingatkan && !r.masuk && r.berikut - HARI <= kini) {
                hasil += Kejadian.TanyaUang(r, true)
                d = d.copy(uangRutin = d.uangRutin.map { if (it.id == r.id) it.copy(sudahDiingatkan = true) else it })
            }
        }

        d = d.copy(tabungan = d.tabungan.map { t ->
            if (!t.rutin || t.berikut == null || t.berikut > kini) t
            else {
                if (t.terkumpul < t.target) hasil += Kejadian.Sisihkan(t)
                t.copy(berikut = tanggalBerikut(t.tanggalRutin, kini))
            }
        })

        d.catatan.filter { it.berikut != null && it.berikut <= kini && it.ulang != Ulang.TIDAK }.forEach { c ->
            hasil += Kejadian.IsiCatatan(c)
            d = d.copy(catatan = d.catatan.map { if (it.id == c.id) it.copy(berikut = berikutnya(c.berikut!!, c.ulang, c.hariAsal, kini), butir = it.butir.map { b -> b.copy(selesai = false) }) else it })
        }

        if (s.sudahMulai) {
            if (d.pagiTerakhir < hari.toEpochDay() && kini >= hari.pada(s.pagi)) {
                // Sapaan yang terlambat lebih dari lima jam tidak lagi berguna.
                if (kini < hari.pada(s.pagi) + 5 * JAM) hasil += Kejadian.Pagi
                d = d.copy(pagiTerakhir = hari.toEpochDay())
            }
            if (d.malamTerakhir < hari.toEpochDay() && kini >= hari.pada(s.malam)) {
                if (d.malamDiisi < hari.toEpochDay()) hasil += Kejadian.Malam
                d = d.copy(malamTerakhir = hari.toEpochDay())
            }
            val lama = ((kini - d.terakhirDibuka) / HARI).toInt()
            if (s.penjagaHari > 0 && d.terakhirDibuka > 0 && lama >= s.penjagaHari && kini - d.penjagaTerakhir >= s.penjagaHari * HARI) {
                hasil += Kejadian.Penjaga(lama)
                d = d.copy(penjagaTerakhir = kini)
            }
        }
        return d to hasil
    }

    fun bangunBerikut(d: Data, kini: Long): Long {
        val s = d.setelan
        val hari = kini.hari()
        fun harian(menit: Int, terakhir: Long): Long =
            if (terakhir < hari.toEpochDay()) hari.pada(menit) else hari.plusDays(1).pada(menit)
        val calon = buildList {
            d.pengingat.forEach { if (it.selesaiPada == null) it.bunyiBerikut?.let(::add) }
            if (s.email && s.orangEmail.isNotBlank()) d.pengingat.forEach { waktuKabar(it, s)?.let(::add) }
            d.uangRutin.filter { it.otomatis || !d.adaPengingatTagihan(it.id) }.forEach { r ->
                if (r.berikut > kini) {
                    add(r.berikut)
                    if (r.ingatkanSehariSebelum && !r.sudahDiingatkan && !r.masuk) add(r.berikut - HARI)
                } else add(r.ditanyakan?.plus(HARI) ?: kini)
            }
            d.tabungan.forEach { t -> if (t.rutin) t.berikut?.let(::add) }
            d.catatan.forEach { c -> if (c.ulang != Ulang.TIDAK) c.berikut?.let(::add) }
            if (s.sudahMulai) {
                add(harian(s.pagi, d.pagiTerakhir)); add(harian(s.malam, d.malamTerakhir))
                if (s.penjagaHari > 0 && d.terakhirDibuka > 0) add(maxOf(d.terakhirDibuka, d.penjagaTerakhir) + s.penjagaHari * HARI)
            }
        }
        return (calon.minOrNull() ?: (kini + HARI)).coerceAtLeast(kini + 1000)
    }

    fun nantiMalam(d: Data, kini: Long): Long =
        kini.hari().pada(19 * 60).let { if (it > kini + 15 * MENIT) it else kini + 2 * JAM }

    fun besokPagi(d: Data, kini: Long): Long = kini.hari().plusDays(1).pada(maxOf(d.setelan.pagi + 60, 8 * 60))
}

/** Tujuh hari terakhir dan apakah catatan harian diisi. */
fun Data.tujuhHari(kini: LocalDate): List<Pair<LocalDate, Boolean>> =
    (6 downTo 0).map { kini.minusDays(it.toLong()) }.map { h -> h to harian.any { it.tanggal == h.toEpochDay() } }
