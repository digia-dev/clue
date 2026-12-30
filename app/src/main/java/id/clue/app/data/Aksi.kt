package id.clue.app.data

import java.time.LocalDate

/** Semua perubahan data. Fungsi murni: data lama masuk, data baru keluar. */

fun Data.idBaru(): Pair<Data, Long> = copy(nomor = nomor + 1) to nomor + 1

fun Data.simpanPengingat(p: Pengingat, kini: Long): Data {
    val (d, id) = if (p.id == 0L) idBaru() else this to p.id
    val hari = p.waktu?.waktuLokal()?.dayOfMonth ?: 0
    // Kalau hanya judul yang berubah, tanggal asal 31 tidak boleh hilang.
    val lama = pengingat.firstOrNull { it.id == id }
    val asal = if (lama != null && lama.waktu == p.waktu && lama.hariAsal > 0) lama.hariAsal else hari
    val baru = p.copy(
        id = id, hariAsal = asal, dibuat = if (p.dibuat == 0L) kini else p.dibuat,
        bunyiBerikut = Mesin.bunyiPertama(p, kini), diabaikan = 0, emailTerkirim = false,
    )
    return d.copy(pengingat = d.pengingat.filter { it.id != id } + baru)
}

fun Data.selesaikan(id: Long, kini: Long): Data {
    val p = pengingat.firstOrNull { it.id == id && it.selesaiPada == null } ?: return this
    val lanjut = p.waktu?.let { berikutnya(it, p.ulang, p.hariAsal, kini.coerceAtLeast(it)) }
        ?: return copy(pengingat = pengingat.map { if (it.id == id) it.copy(selesaiPada = kini, bunyiBerikut = null) else it })
    val (d, riwayat) = idBaru()
    val depan = p.copy(waktu = lanjut, diabaikan = 0, emailTerkirim = false)
    return d.copy(pengingat = d.pengingat.filter { it.id != id } +
        depan.copy(bunyiBerikut = Mesin.bunyiPertama(depan, kini)) +
        p.copy(id = riwayat, ulang = Ulang.TIDAK, selesaiPada = kini, bunyiBerikut = null))
}

fun Data.batalSelesai(id: Long, kini: Long): Data = copy(pengingat = pengingat.map {
    if (it.id == id) it.copy(selesaiPada = null).let { p -> p.copy(bunyiBerikut = Mesin.bunyiPertama(p, kini)) } else it
})

/** Menunda bunyi saja. Jadwal ulangan aslinya tetap. */
fun Data.tunda(id: Long, sampai: Long): Data = copy(pengingat = pengingat.map {
    if (it.id != id) it
    else if (it.ulang == Ulang.TIDAK) it.copy(waktu = sampai, bunyiBerikut = sampai, diabaikan = 0, emailTerkirim = false)
    else it.copy(bunyiBerikut = sampai, diabaikan = 0)
})

fun Data.catatUang(t: Transaksi): Data {
    val (d, id) = if (t.id == 0L) idBaru() else this to t.id
    return d.copy(transaksi = (d.transaksi.filter { it.id != id } + t.copy(id = id)).sortedByDescending { it.waktu })
}

fun Data.cocokkan(dompet: Long, saldoNyata: Long, kini: Long): Data {
    val selisih = saldoNyata - saldo(dompet)
    return if (selisih == 0L) this else catatUang(Transaksi(0, JenisUang.SESUAI, selisih, "Cocokkan saldo", "Penyesuaian", dompet, null, kini))
}

fun Data.simpanDompet(w: Dompet): Data {
    val (d, id) = if (w.id == 0L) idBaru() else this to w.id
    val baru = w.copy(id = id)
    return d.copy(dompet = if (d.dompet.any { it.id == id }) d.dompet.map { if (it.id == id) baru else it } else d.dompet + baru)
}

fun Data.dompetDipakai(id: Long) = transaksi.any { it.dompet == id || it.keDompet == id } || tabungan.any { it.dompet == id } || uangRutin.any { it.dompet == id }

fun Data.simpanTabungan(t: Tabungan, kini: Long): Data {
    val (d, id) = if (t.id == 0L) idBaru() else this to t.id
    val baru = t.copy(id = id, berikut = if (t.rutin) tanggalBerikut(t.tanggalRutin, kini) else null)
    return d.copy(tabungan = if (d.tabungan.any { it.id == id }) d.tabungan.map { if (it.id == id) baru else it } else d.tabungan + baru)
}

fun tanggalBerikut(tanggal: Int, kini: Long, menit: Int = 9 * 60): Long {
    var h = kini.hari()
    repeat(3) {
        val w = h.withDayOfMonth(minOf(tanggal.coerceAtLeast(1), h.lengthOfMonth())).pada(menit)
        if (w > kini) return w
        h = h.withDayOfMonth(1).plusMonths(1)
    }
    return kini
}

/** Berapa yang perlu disisihkan tiap bulan supaya tercapai pada tenggat. */
fun Tabungan.perBulan(kini: LocalDate): Long? {
    val sisa = (target - terkumpul).coerceAtLeast(0)
    val akhir = tenggat?.let(LocalDate::ofEpochDay) ?: return null
    if (sisa == 0L) return 0
    val bulan = ((akhir.year - kini.year) * 12 + akhir.monthValue - kini.monthValue).coerceAtLeast(1)
    val mentah = (sisa + bulan - 1) / bulan
    return (mentah + 999) / 1000 * 1000
}

fun Data.sisihkan(id: Long, jumlah: Long): Data = copy(tabungan = tabungan.map {
    if (it.id == id) it.copy(terkumpul = (it.terkumpul + jumlah).coerceAtLeast(0)) else it
})

fun Data.simpanRutin(r: UangRutin): Data {
    val (d, id) = if (r.id == 0L) idBaru() else this to r.id
    val baru = r.copy(id = id, hariAsal = r.berikut.waktuLokal().dayOfMonth, sudahDiingatkan = false, ditanyakan = null)
    return d.copy(uangRutin = d.uangRutin.filter { it.id != id } + baru)
}

/** Mencatat uang rutin sebagai transaksi dan memajukan jadwalnya. */
fun Data.bayarRutin(id: Long, kini: Long): Data {
    val r = uangRutin.firstOrNull { it.id == id } ?: return this
    val t = Transaksi(0, if (r.masuk) JenisUang.MASUK else JenisUang.KELUAR, r.jumlah, r.nama, r.kategori, r.dompet, null, kini)
    return catatUang(t).lewatiRutin(id)
}

fun Data.lewatiRutin(id: Long): Data = copy(uangRutin = uangRutin.map {
    if (it.id == id) it.copy(berikut = berikutnya(it.berikut, it.ulang, it.hariAsal, it.berikut) ?: it.berikut, sudahDiingatkan = false, ditanyakan = null) else it
})

fun Data.simpanCatatan(c: Catatan, kini: Long): Data {
    val (d, id) = if (c.id == 0L) idBaru() else this to c.id
    val lama = d.catatan.firstOrNull { it.id == id }
    val berikut = when {
        c.ulang == Ulang.TIDAK -> null
        lama == null || lama.ulang != c.ulang || c.berikut != lama.berikut -> c.berikut ?: kini.hari().plusDays(1).pada(9 * 60)
        // Mengisi catatan rutin yang sudah waktunya memajukan jadwalnya.
        c.berikut != null && c.berikut <= kini -> berikutnya(c.berikut, c.ulang, c.hariAsal, kini)
        else -> c.berikut
    }
    val asal = if (c.hariAsal > 0 && lama?.berikut == c.berikut) c.hariAsal else berikut?.waktuLokal()?.dayOfMonth ?: 0
    return d.copy(catatan = d.catatan.filter { it.id != id } + c.copy(id = id, diubah = kini, berikut = berikut, hariAsal = asal))
}

fun Data.isiHarian(hari: LocalDate, jawaban: List<String>) =
    copy(harian = harian.filter { it.tanggal != hari.toEpochDay() } + HarianIsi(hari.toEpochDay(), jawaban))

fun Data.simpanTebakan(isi: List<Tebakan>, kini: Long, foto: String? = null): Data = isi.fold(this) { d, t ->
    when (t) {
        is Tebakan.Uang -> d.catatUang(Transaksi(0, if (t.masuk) JenisUang.MASUK else JenisUang.KELUAR, t.jumlah, t.nama, t.kategori, t.dompet, null, t.waktu, foto))
        is Tebakan.Ingat -> d.simpanPengingat(Pengingat(0, t.judul, t.alasan, t.waktu, t.tingkat, t.ulang), kini)
        is Tebakan.Tulis -> d.simpanCatatan(Catatan(0, t.judul, t.isi, foto = foto), kini)
    }
}

fun Tebakan.ringkas(d: Data): String = when (this) {
    is Tebakan.Uang -> "$nama, ${if (masuk) "+" else ""}${rupiah(jumlah)} (${d.dompet.firstOrNull { it.id == dompet }?.nama ?: "Dompet"})"
    is Tebakan.Ingat -> judul + (waktu?.let { ", ${it.akrab()}" } ?: "")
    is Tebakan.Tulis -> judul
}
