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
        bunyiBerikut = Mesin.bunyiPertama(p, kini), diabaikan = 0, emailTerkirim = false, sudahKabar = false,
    )
    return d.copy(pengingat = d.pengingat.filter { it.id != id } + baru)
}

fun Data.selesaikan(id: Long, kini: Long, nominal: Long? = null): Data {
    val p = pengingat.firstOrNull { it.id == id && it.selesaiPada == null } ?: return this
    // Tagihan dan pengingatnya satu hal: menyelesaikan yang satu melunasi yang lain.
    if (p.tagihan != null && uangRutin.any { it.id == p.tagihan }) return bayarRutin(p.tagihan, kini, nominal)
    val lanjut = p.waktu?.let { berikutnya(it, p.ulang, p.hariAsal, kini.coerceAtLeast(it), p.tiap, p.hari) }
        ?: return copy(pengingat = pengingat.map { if (it.id == id) it.copy(selesaiPada = kini, bunyiBerikut = null) else it })
    val (d, riwayat) = idBaru()
    val depan = p.copy(waktu = lanjut, diabaikan = 0, emailTerkirim = false, sudahKabar = false)
    return d.copy(pengingat = d.pengingat.filter { it.id != id } +
        depan.copy(bunyiBerikut = Mesin.bunyiPertama(depan, kini)) +
        p.copy(id = riwayat, ulang = Ulang.TIDAK, selesaiPada = kini, bunyiBerikut = null))
}

fun Data.batalSelesai(id: Long, kini: Long): Data = copy(pengingat = pengingat.map {
    if (it.id == id) it.copy(selesaiPada = null, tagihan = null).let { p -> p.copy(bunyiBerikut = Mesin.bunyiPertama(p, kini)) } else it
})

/** Menunda bunyi saja. Jadwal ulangan aslinya tetap. */
fun Data.tunda(id: Long, sampai: Long): Data = copy(pengingat = pengingat.map {
    if (it.id != id) it
    else if (it.ulang == Ulang.TIDAK) it.copy(waktu = sampai, bunyiBerikut = sampai, diabaikan = 0, emailTerkirim = false, sudahKabar = false)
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

fun Tabungan.jenisnya(): JenisTabungan = jenis ?: JenisTabungan.entries.firstOrNull { it != JenisTabungan.LAINNYA && nama.contains(it.label, true) } ?: JenisTabungan.LAINNYA

/** Mengganti jenis. Nama, ikon, dan warna ikut berubah, kecuali yang sudah diatur sendiri. */
fun Tabungan.gantiJenis(j: JenisTabungan): Tabungan {
    val lama = jenisnya()
    return copy(
        jenis = j,
        nama = if (nama.isBlank() || nama == lama.label) namaAwal(j) else nama,
        ikon = if (ikon == lama.ikon) j.ikon else ikon, warna = if (warna == lama.warna) j.warna else warna,
    )
}
fun namaAwal(j: JenisTabungan) = if (j == JenisTabungan.LAINNYA) "" else j.label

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

/** Mencatat uang rutin sebagai transaksi dan memajukan jadwalnya. Nominalnya boleh berbeda kali ini. */
fun Data.bayarRutin(id: Long, kini: Long, nominal: Long? = null): Data {
    val r = uangRutin.firstOrNull { it.id == id } ?: return this
    val t = Transaksi(0, if (r.masuk) JenisUang.MASUK else JenisUang.KELUAR, nominal ?: r.jumlah, r.nama, r.kategori, r.dompet, null, kini)
    return catatUang(t).lewatiRutin(id, kini)
}

fun Data.lewatiRutin(id: Long, kini: Long = System.currentTimeMillis()): Data = copy(pengingat = pengingat.map {
    if (it.tagihan == id && it.selesaiPada == null) it.copy(selesaiPada = kini, bunyiBerikut = null) else it
}, uangRutin = uangRutin.filterNot { it.id == id && it.ulang == Ulang.TIDAK }.map {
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
        is Tebakan.Ingat -> d.simpanPengingat(Pengingat(0, t.judul, t.alasan, t.waktu, t.tingkat, t.ulang, tiap = t.tiap, hari = t.hari, tempat = t.tempat, saatPergi = t.saatPergi), kini)
        is Tebakan.Tulis -> d.simpanCatatan(Catatan(0, t.judul, t.isi, foto = foto), kini)
    }
}

fun Tebakan.ringkas(d: Data): String = when (this) {
    is Tebakan.Uang -> "$nama, ${if (masuk) "+" else ""}${rupiah(jumlah)} (${d.dompet.firstOrNull { it.id == dompet }?.nama ?: "Dompet"})"
    is Tebakan.Ingat -> judul + (waktu?.let { ", ${it.akrab()}" } ?: "")
    is Tebakan.Tulis -> judul
}

/* ---------- Mengurungkan ---------- */

/** Seperti [selesaikan], dan mengingat cara mengembalikannya. */
fun Data.selesaikanIngat(id: Long, kini: Long, nominal: Long? = null): Data {
    val p = pengingat.firstOrNull { it.id == id && it.selesaiPada == null } ?: return this
    val b = selesaikan(id, kini, nominal)
    val lamaP = pengingat.map { it.id }.toSet(); val lamaT = transaksi.map { it.id }.toSet()
    return b.copy(urung = Urungan(p.judul, p, b.pengingat.map { it.id }.filter { it !in lamaP }, b.transaksi.map { it.id }.filter { it !in lamaT }, uangRutin.filter { it.id == p.tagihan }, kini))
}

fun Data.urungkan(): Data {
    val u = urung ?: return this
    return copy(
        urung = null,
        pengingat = pengingat.filter { it.id != u.pengingat.id && it.id !in u.hapusPengingat } + u.pengingat,
        transaksi = transaksi.filter { it.id !in u.hapusTransaksi },
        uangRutin = uangRutin.filter { r -> u.rutin.none { it.id == r.id } } + u.rutin,
    )
}

/* ---------- Draf ---------- */

fun Data.simpanDraf(x: Draf): Data {
    val (d, id) = if (x.id == 0L) idBaru() else this to x.id
    return d.copy(draf = (listOf(x.copy(id = id)) + d.draf.filter { it.id != id }).take(20))
}
fun Draf.judul(): String = when {
    teks.isNotBlank() -> teks
    foto != null -> "Foto yang belum disimpan"
    else -> listOf(nama.ifBlank { "Uang" }, rupiah(jumlah)).joinToString(", ")
}

/* ---------- Usulan dari notifikasi ---------- */

/** Bank sering mengirim notifikasi yang sama dua kali, jadi yang kembar dalam dua menit dilewati. */
fun Data.usulkan(u: Usulan): Data =
    if (usulan.any { it.asal == u.asal && it.jumlah == u.jumlah && it.masuk == u.masuk && kotlin.math.abs(it.waktu - u.waktu) < 120_000 } ||
        transaksi.any { it.dompet == u.dompet && it.jumlah == u.jumlah && (it.jenis == JenisUang.MASUK) == u.masuk && kotlin.math.abs(it.waktu - u.waktu) < 120_000 }) this
    else idBaru().let { (d, id) -> d.copy(usulan = (listOf(u.copy(id = id)) + d.usulan).take(50)) }

fun Data.terimaUsulan(id: Long, kategori: String? = null): Data {
    val u = usulan.firstOrNull { it.id == id } ?: return this
    val dompetnya = if (dompet.any { it.id == u.dompet }) u.dompet else setelan.dompetUtama
    val kat = kategori ?: if (u.masuk) "Lainnya" else Pembaca.kategoriDari(u.nama.lowercase(), this)
    return catatUang(Transaksi(0, if (u.masuk) JenisUang.MASUK else JenisUang.KELUAR, u.jumlah, u.nama, kat, dompetnya, null, u.waktu)).buangUsulan(id)
}
fun Data.buangUsulan(id: Long): Data = copy(usulan = usulan.filter { it.id != id })

/* ---------- Tempat ---------- */

/** Pengingat yang menunggu tempat ini berbunyi sekarang juga. */
fun Data.sampaiDi(tempat: Long, pergi: Boolean, kini: Long): Data = copy(pengingat = pengingat.map {
    if (it.selesaiPada == null && it.menungguTempat && it.tempat == tempat && it.saatPergi == pergi) it.copy(waktu = kini, bunyiBerikut = kini, sudahTiba = true, diabaikan = 0) else it
})

/** "Tidak jadi" untuk yang berulang: maju ke jadwal berikutnya tanpa mencatat pembayaran. */
fun Data.lewatiPengingat(id: Long, kini: Long): Data = copy(pengingat = pengingat.map { if (it.id == id) it.copy(tagihan = null) else it }).selesaikan(id, kini)
