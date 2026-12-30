package id.clue.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Hasil tebakan dari satu kalimat. Pengguna selalu memeriksa sebelum disimpan. */
sealed interface Tebakan {
    data class Uang(val nama: String, val jumlah: Long, val masuk: Boolean, val kategori: String, val dompet: Long, val waktu: Long) : Tebakan
    data class Ingat(
        val judul: String, val alasan: String, val waktu: Long?, val tingkat: Tingkat, val ulang: Ulang,
        val tiap: Int = 1, val hari: Int = 0, val tempat: Long? = null, val saatPergi: Boolean = false,
    ) : Tebakan
    data class Tulis(val judul: String, val isi: String) : Tebakan
}

/** Membaca kalimat bahasa Indonesia sehari-hari tanpa internet. */
object Pembaca {
    private val satuan = mapOf(
        "nol" to 0L, "satu" to 1L, "dua" to 2L, "tiga" to 3L, "empat" to 4L, "lima" to 5L, "enam" to 6L,
        "tujuh" to 7L, "delapan" to 8L, "sembilan" to 9L, "sepuluh" to 10L, "sebelas" to 11L,
        "seratus" to 100L, "seribu" to 1000L, "sejuta" to 1_000_000L, "setengah" to 0L,
    )
    private val kataAngka = satuan.keys + listOf("belas", "puluh", "ratus", "ribu", "juta")

    private val bulanPola = "jan(?:uari)?|feb(?:ruari)?|mar(?:et)?|apr(?:il)?|mei|jun(?:i)?|jul(?:i)?|agu(?:stus)?|sep(?:tember)?|okt(?:ober)?|nov(?:ember)?|des(?:ember)?"
    private val hariPola = "senin|selasa|rabu|kamis|jumat|jum'at|sabtu|minggu"
    private val kerja = Regex(
        "^(?:tolong |ingatkan |ingetin |jangan lupa |harus |mau |perlu )*(beli|telepon|telpon|hubungi|bayar|kirim|ambil|antar|jemput|servis|perpanjang|balas|cek|periksa|buat|bikin|daftar|kembalikan|bawa|cuci|minum|isi|pesan|booking|temui|ketemu|rapat|meeting|janji|urus|transfer|cetak|siapkan|selesaikan|kerjakan|ganti|perbaiki)\\b"
    )
    private val awalan = Regex("^(?:tolong |clue |ingatkan (?:saya |aku )?(?:untuk |buat )?|ingetin (?:saya |aku )?(?:untuk |buat )?|jangan lupa (?:untuk )?|catat(?:kan)? |catatan |harus )+", RegexOption.IGNORE_CASE)

    fun baca(kalimat: String, data: Data, kini: LocalDateTime = LocalDateTime.now()): List<Tebakan> =
        pecah(kalimat).mapNotNull { bacaSatu(it, data, kini) }

    /** Koma, titik, "lalu", dan "terus" memisahkan hal. Angka seperti 1.650.000 dan 17.00 tidak dipotong. */
    internal fun pecah(kalimat: String): List<String> {
        val potongan = kalimat.replace('\n', ';')
            .split(Regex("\\s*;\\s*|\\s*,(?!\\d)\\s*|\\.(?!\\d)\\s*|\\s+(?:lalu|terus|kemudian|habis itu|dan juga)\\s+", RegexOption.IGNORE_CASE))
            .flatMap { belahDan(it) }
            .map { it.trim() }.filter { it.isNotEmpty() }
        val hasil = mutableListOf<String>()
        for (p in potongan) {
            // Potongan yang hanya keterangan ("besok jam 8", "supaya tidak denda") milik hal sebelumnya.
            val sisa = buangKeterangan(p.lowercase())
            val milikSebelumnya = hasil.isNotEmpty() && (sisa.isBlank() || Regex("^(supaya|agar|biar|karena)\\b").containsMatchIn(p.lowercase()))
            if (milikSebelumnya) hasil[hasil.lastIndex] += " $p" else hasil += p
        }
        // Keterangan di depan ("besok jam 8, perpanjang SIM") menempel ke hal sesudahnya.
        if (hasil.size > 1 && buangKeterangan(hasil[0].lowercase()).isBlank()) {
            val depan = hasil.removeAt(0); hasil[0] = "$depan ${hasil[0]}"
        }
        return hasil
    }

    /** "beli obat 45 ribu dan telepon Andi" dua hal, "beli beras dan minyak" satu hal. */
    private fun belahDan(s: String): List<String> {
        val m = Regex("\\s+dan\\s+", RegexOption.IGNORE_CASE).find(s) ?: return listOf(s)
        val kanan = s.substring(m.range.last + 1)
        val kiri = s.substring(0, m.range.first)
        val duaHal = kerja.containsMatchIn(kanan.lowercase()) || (cariJumlah(kiri) != null && cariJumlah(kanan) != null)
        return if (duaHal) listOf(kiri) + belahDan(kanan) else listOf(s)
    }

    private fun buangKeterangan(s: String): String {
        var t = " $s "
        for (r in polaWaktu + polaUlang) t = t.replace(r, " ")
        return t.replace(Regex("\\b(pada|di|yang|hari|nya|ya|dan|itu)\\b"), " ").replace(Regex("[\\s.,!?]+"), " ").trim()
    }

    private val angkaKecil = "\\d{1,2}|dua|tiga|empat|lima|enam|tujuh|delapan|sembilan|sepuluh"
    private val polaRentang = Regex("\\b(?:setiap|tiap)\\s+(?:hari\\s+)?($hariPola)\\s+(?:sampai|hingga|s/d|sd|-)\\s+($hariPola)\\b")
    private val polaKerja = Regex("\\b(?:setiap|tiap)\\s+hari\\s+kerja\\b")
    private val polaBeberapaHari = Regex("\\b(?:setiap|tiap)\\s+(?:hari\\s+)?(?:$hariPola)(?:(?:\\s+dan\\s+|\\s+)(?:$hariPola))+\\b")
    private val polaTiapN = Regex("\\b(?:(?:setiap|tiap)\\s+($angkaKecil)\\s+(hari|minggu|bulan|tahun)(?:\\s+sekali)?|($angkaKecil)\\s+(hari|minggu|bulan|tahun)\\s+sekali)\\b")

    private val polaUlang = listOf(
        polaRentang, polaKerja, polaBeberapaHari, polaTiapN,
        Regex("\\b(?:setiap|tiap|tiap-tiap)\\s+(?:hari\\s+)?(?:$hariPola)\\b"),
        Regex("\\b(?:setiap|tiap)\\s+(?:tanggal|tgl)\\s+\\d{1,2}\\b"),
        Regex("\\b(?:setiap|tiap)\\s+(?:hari|pagi|siang|sore|malam|minggu|pekan|bulan|tahun)\\b"),
        Regex("\\b(?:harian|mingguan|bulanan|tahunan)\\b"),
    )
    private val polaWaktu = listOf(
        Regex("\\b\\d{1,3}\\s+(?:menit|jam|hari|minggu|bulan)\\s+lagi\\b"),
        Regex("\\b(?:setengah|satu)\\s+jam\\s+lagi\\b"),
        Regex("\\b(?:jam|pukul|pkl)\\s+(?:setengah\\s+)?(?:\\d{1,2}(?:[.:]\\d{2})?|${satuan.keys.joinToString("|")})(?:\\s+(?:lewat|kurang)\\s+\\d{1,2}(?:\\s+menit)?)?(?:\\s+(?:pagi|siang|sore|malam))?\\b"),
        Regex("\\b(?:tanggal|tgl)\\s+\\d{1,2}(?:\\s+(?:$bulanPola))?(?:\\s+20\\d{2})?\\b"),
        Regex("\\b\\d{1,2}\\s+(?:$bulanPola)(?:\\s+20\\d{2})?\\b"),
        Regex("\\b(?:$bulanPola)\\s+20\\d{2}\\b"),
        Regex("\\b(?:hari\\s+)?(?:$hariPola)(?:\\s+(?:depan|besok|ini))?\\b"),
        Regex("\\b(?:minggu|pekan|bulan|tahun)\\s+depan\\b"),
        Regex("\\b(?:besok|lusa|kemarin|tadi|sekarang|hari ini)(?:\\s+(?:pagi|siang|sore|malam))?\\b"),
        Regex("\\b(?:nanti\\s+)?(?:pagi|siang|sore|malam)(?:\\s+(?:ini|nanti))?\\b"),
        Regex("\\bnanti\\b"),
    )

    /** "Makan siang" adalah nama makan, bukan waktu. Disamarkan dulu supaya tidak terbaca sebagai jam 12. */
    private val makan = Regex("\\b(makan|santap)\\s+(pagi|siang|sore|malam)\\b", RegexOption.IGNORE_CASE)
    private fun samar(s: String) = s.replace(makan) { "${it.groupValues[1]}_${it.groupValues[2]}" }
    private fun jelas(s: String) = s.replace(Regex("(makan|santap)_", RegexOption.IGNORE_CASE)) { it.groupValues[1] + " " }

    private fun bacaSatu(mentah: String, data: Data, kini: LocalDateTime): Tebakan? = when (val t = artikan(samar(mentah), data, kini)) {
        is Tebakan.Uang -> t.copy(nama = jelas(t.nama))
        is Tebakan.Ingat -> t.copy(judul = jelas(t.judul), alasan = jelas(t.alasan))
        is Tebakan.Tulis -> Tebakan.Tulis(jelas(t.judul), jelas(t.isi))
        null -> null
    }

    /** "kalau sampai rumah ..." memakai nama tempat yang sudah disimpan. */
    private fun cariTempat(s: String, data: Data): Triple<Long, Boolean, String>? {
        for (t in data.tempat.sortedByDescending { it.nama.length }) {
            val m = Regex("\\b(?:(?:saat|kalau|kalo|pas|begitu|setelah|ketika|nanti)\\s+)+(?:saya\\s+|sudah\\s+|udah\\s+)*(sampai|sampe|nyampe|tiba|pulang|pergi|keluar|meninggalkan)\\s+(?:di\\s+|ke\\s+|dari\\s+)?${Regex.escape(t.nama)}\\b", RegexOption.IGNORE_CASE).find(s) ?: continue
            return Triple(t.id, m.groupValues[1].lowercase() in listOf("pergi", "keluar", "meninggalkan"), m.value)
        }
        return null
    }

    private fun artikan(penuh: String, data: Data, kini: LocalDateTime): Tebakan? {
        val tempat = cariTempat(penuh, data)
        if (tempat != null) {
            val sisa = penuh.replace(tempat.third, " ").trim(' ', ',')
            val t = if (sisa.isBlank()) null else artikan("ingatkan $sisa", data.copy(tempat = emptyList()), kini) as? Tebakan.Ingat
            return Tebakan.Ingat(t?.judul?.ifBlank { null } ?: huruf(penuh), t?.alasan.orEmpty(), null, t?.tingkat ?: Tingkat.BIASA, Ulang.TIDAK, tempat = tempat.first, saatPergi = tempat.second)
        }
        val asli = penuh
        val kecil = asli.lowercase()
        val alasan = Regex("\\b(?:supaya|agar|biar|karena)\\b.*$").find(kecil)
        val badan = if (alasan != null) asli.substring(0, alasan.range.first).trim() else asli
        val b = badan.lowercase()

        val pola = cariUlang(b)
        val ulang = pola.ulang
        val dompet = cariDompet(b, data)
        val tanpaWaktu = polaWaktu.fold(b) { s, r -> s.replace(r, " ") }
        val jumlah = cariJumlah(tanpaWaktu)
        val waktu = if (pola.frasa == null) cariWaktu(b, kini, ulang != Ulang.TIDAK) else {
            var w = cariWaktu(b.replace(pola.frasa, " "), kini, true)
            while (w != null && pola.hari != 0 && pola.hari shr (w.dayOfWeek.value - 1) and 1 == 0) w = w.plusDays(1)
            w
        }
        val tingkatTertulis = when {
            Regex("sangat penting|penting sekali|penting banget|darurat").containsMatchIn(b) -> Tingkat.SANGAT
            Regex("\\b(penting|urgent|mendesak)\\b").containsMatchIn(b) -> Tingkat.PENTING
            else -> null
        }
        val judul = rapikan(badan, dompet?.second, jumlah?.second)
        if (judul.isBlank() && jumlah == null) return if (asli.isBlank()) null else Tebakan.Tulis(huruf(asli), "")

        val nanti = waktu != null && waktu.isAfter(kini)
        val minta = Regex("\\b(ingatkan|ingetin|jangan lupa)\\b").containsMatchIn(b)
        if (jumlah != null && !nanti && !minta && ulang == Ulang.TIDAK) {
            val masuk = Regex("\\b(gaji|gajian|terima|dapat|dapet|masuk|pemasukan|dibayar|bonus|refund|transferan|transfer dari|untung|jual|laku)\\b").containsMatchIn(b)
            val kapan = waktu ?: kini
            return Tebakan.Uang(
                judul.ifBlank { if (masuk) "Uang masuk" else "Belanja" }, jumlah.first, masuk,
                if (masuk) kategoriMasukDari(b) else kategoriDari(b, data),
                dompet?.first ?: data.setelan.dompetUtama, kapan.milis(),
            )
        }
        val adaKerja = kerja.containsMatchIn(b)
        if (waktu != null || minta || adaKerja || tingkatTertulis != null || ulang != Ulang.TIDAK) {
            val saran = tingkatTertulis ?: when {
                Regex("\\b(bayar|tagihan|cicilan|obat|dokter|sim|stnk|paspor|pajak|pesawat|kereta|imunisasi|kontrol|jatuh tempo)\\b").containsMatchIn(b) -> Tingkat.PENTING
                waktu == null && !minta -> Tingkat.KECIL
                else -> Tingkat.BIASA
            }
            val j = if (jumlah != null) "$judul, ${rupiah(jumlah.first)}" else judul
            return Tebakan.Ingat(j, alasan?.let { huruf(asli.substring(it.range.first).trim()) } ?: "", waktu?.milis(), saran, ulang, pola.tiap, pola.hari)
        }
        // "kunci cadangan ada di laci kerja" -> judul "Kunci cadangan", isi "Di laci kerja"
        val letak = Regex("^(.{2,40}?)\\s+(?:ada\\s+|ditaruh\\s+|disimpan\\s+|saya taruh\\s+|taruh\\s+)?((?:di|dalam)\\s.+)$", RegexOption.IGNORE_CASE).find(rapikan(asli, null, null))
        if (letak != null) return Tebakan.Tulis(huruf(letak.groupValues[1]), huruf(letak.groupValues[2]))
        val bersih = huruf(asli.replace(awalan, "").trim())
        return if (bersih.length > 45) Tebakan.Tulis(bersih.take(40).substringBeforeLast(' '), bersih) else Tebakan.Tulis(bersih, "")
    }

    /** Jumlah uang beserta teks yang dipakai, supaya bisa dibuang dari judul. */
    fun cariJumlah(teks: String): Pair<Long, String>? {
        val t = teks.lowercase()
        Regex("(?<![\\d.,])(?:rp\\.?\\s*)?(\\d+(?:[.,]\\d+)*)\\s*(rb|ribu|k|jt|juta)\\b(?:\\s+(\\d{1,3})\\s*(?:rb|ribu)\\b)?").find(t)?.let { m ->
            val kali = if (m.groupValues[2] in listOf("jt", "juta")) 1_000_000.0 else 1_000.0
            val angka = m.groupValues[1].let { a ->
                if (Regex("\\d{1,3}(\\.\\d{3})+").matches(a)) a.replace(".", "") else a.replace(',', '.')
            }.toDoubleOrNull() ?: return null
            val tambah = m.groupValues[3].toLongOrNull()?.times(1000) ?: 0
            return Math.round(angka * kali) + tambah to m.value
        }
        Regex("(?<![\\d.,])rp\\.?\\s*(\\d+(?:[.,]\\d{3})*)").find(t)?.let { return it.groupValues[1].filter(Char::isDigit).toLong() to it.value }
        Regex("(?<![\\d.,:])\\d{1,3}(?:\\.\\d{3})+(?![\\d])").find(t)?.let { return it.value.filter(Char::isDigit).toLong() to it.value }
        Regex("(?<![\\d.,:/-])\\d{4,9}(?![\\d.,:/-])").findAll(t).firstOrNull { it.value.toLong() !in 1990..2100 }?.let { return it.value.toLong() to it.value }
        // "dua puluh lima ribu"
        val pola = Regex("\\b(?:(?:${kataAngka.joinToString("|")})\\s*)+")
        for (m in pola.findAll(t)) {
            val kata = m.value.trim().split(Regex("\\s+"))
            if (kata.none { it in listOf("ribu", "juta", "seribu", "sejuta", "ratus", "seratus") }) continue
            val n = angkaKata(kata)
            if (n >= 100) return n to m.value.trim()
        }
        return null
    }

    internal fun angkaKata(kata: List<String>): Long {
        var total = 0L; var bagian = 0L; var kini = 0L; var setengah = false
        for (k in kata) when (k) {
            "setengah" -> setengah = true
            "belas" -> { bagian += kini + 10; kini = 0 }
            "puluh" -> { bagian += kini * 10; kini = 0 }
            "ratus" -> { bagian += kini * 100; kini = 0 }
            "ribu" -> { total += (bagian + kini).coerceAtLeast(1) * 1000; bagian = 0; kini = 0 }
            "juta" -> { total += if (setengah) 500_000 else (bagian + kini).coerceAtLeast(1) * 1_000_000; bagian = 0; kini = 0; setengah = false }
            "seribu" -> total += 1000
            "sejuta" -> total += 1_000_000
            "sepuluh", "sebelas", "seratus" -> bagian += satuan.getValue(k)
            else -> kini = satuan[k] ?: 0
        }
        return total + bagian + kini
    }

    private fun cariDompet(b: String, data: Data): Pair<Long, String>? {
        val awal = "(?:\\b(?:pakai|pake|dengan|via|lewat|dari|ke|di)\\s+)?"
        for (d in data.dompet.sortedByDescending { it.nama.length }) {
            val alias = buildList {
                add(d.nama.lowercase())
                if (d.jenis == JenisDompet.BANK) add(d.nama.lowercase().removePrefix("bank ").trim())
                if (d.jenis == JenisDompet.TUNAI) addAll(listOf("tunai", "cash", "kes", "uang tunai"))
                add(d.nama.lowercase().replace("-", " ")); add(d.nama.lowercase().replace("-", ""))
                add(d.nama.lowercase().replace(Regex("(pay)$"), " pay"))
            }.filter { it.length > 1 }.distinct().sortedByDescending { it.length }
            for (a in alias) Regex("$awal\\b${Regex.escape(a)}\\b").find(b)?.let { return d.id to it.value }
        }
        return null
    }

    private class Pola(val ulang: Ulang, val tiap: Int = 1, val hari: Int = 0, val frasa: String? = null)
    private val urutHari = listOf("senin", "selasa", "rabu", "kamis", "jumat", "sabtu", "minggu")
    private fun nomorHari(s: String) = urutHari.indexOf(s.replace("'", ""))

    private fun cariUlang(b: String): Pola {
        polaKerja.find(b)?.let { return Pola(Ulang.MINGGUAN, hari = HARI_KERJA, frasa = it.value) }
        polaRentang.find(b)?.let { m ->
            var h = nomorHari(m.groupValues[1]); val akhir = nomorHari(m.groupValues[2]); var isi = 1 shl h
            while (h != akhir) { h = (h + 1) % 7; isi = isi or (1 shl h) }
            return Pola(Ulang.MINGGUAN, hari = isi, frasa = m.value)
        }
        polaBeberapaHari.find(b)?.let { m -> return Pola(Ulang.MINGGUAN, hari = Regex(hariPola).findAll(m.value).fold(0) { x, h -> x or (1 shl nomorHari(h.value)) }, frasa = m.value) }
        polaTiapN.find(b)?.let { m ->
            val n = m.groupValues[1].ifBlank { m.groupValues[3] }; val u = m.groupValues[2].ifBlank { m.groupValues[4] }
            return Pola(when (u) { "hari" -> Ulang.HARIAN; "minggu" -> Ulang.MINGGUAN; "bulan" -> Ulang.BULANAN; else -> Ulang.TAHUNAN }, (n.toIntOrNull() ?: satuan[n]?.toInt() ?: 1).coerceAtLeast(1), frasa = m.value)
        }
        return Pola(ulangBiasa(b))
    }

    private fun ulangBiasa(b: String): Ulang = when {
        Regex("\\b(?:setiap|tiap)\\s+(?:hari\\s+)?(?:$hariPola)\\b").containsMatchIn(b) -> Ulang.MINGGUAN
        Regex("\\b(?:setiap|tiap)\\s+(?:tanggal|tgl|bulan)\\b|\\bbulanan\\b").containsMatchIn(b) -> Ulang.BULANAN
        Regex("\\b(?:setiap|tiap)\\s+(?:hari|pagi|siang|sore|malam)\\b|\\bharian\\b").containsMatchIn(b) -> Ulang.HARIAN
        Regex("\\b(?:setiap|tiap)\\s+pekan\\b|\\bmingguan\\b").containsMatchIn(b) -> Ulang.MINGGUAN
        Regex("\\b(?:setiap|tiap)\\s+tahun\\b|\\btahunan\\b").containsMatchIn(b) -> Ulang.TAHUNAN
        else -> Ulang.TIDAK
    }

    fun cariWaktu(b: String, kini: LocalDateTime, berulang: Boolean = false): LocalDateTime? {
        Regex("\\bsetengah\\s+jam\\s+lagi\\b").find(b)?.let { return kini.plusMinutes(30) }
        Regex("\\bsatu\\s+jam\\s+lagi\\b").find(b)?.let { return kini.plusHours(1) }
        Regex("\\b(\\d{1,3})\\s+(menit|jam|hari|minggu|bulan)\\s+lagi\\b").find(b)?.let {
            val n = it.groupValues[1].toLong()
            when (it.groupValues[2]) {
                "menit" -> return kini.plusMinutes(n)
                "jam" -> return kini.plusHours(n)
            }
        }
        val (jam, adaBagian) = cariJam(b)
        var tanggal: LocalDate? = null
        val h = kini.toLocalDate()
        Regex("\\b(\\d{1,3})\\s+(hari|minggu|bulan)\\s+lagi\\b").find(b)?.let {
            val n = it.groupValues[1].toLong()
            tanggal = when (it.groupValues[2]) { "hari" -> h.plusDays(n); "minggu" -> h.plusWeeks(n); else -> h.plusMonths(n) }
        }
        if (tanggal == null) Regex("\\b(\\d{1,2})\\s+($bulanPola)(?:\\s+(20\\d{2}))?\\b").find(b)?.let { m ->
            val bulan = namaBulan.indexOfFirst { it.lowercase().startsWith(m.groupValues[2].take(3)) } + 1
            tanggal = runCatching {
                val tahun = m.groupValues[3].toIntOrNull()
                val t = LocalDate.of(tahun ?: h.year, bulan, m.groupValues[1].toInt())
                if (tahun == null && t < h) t.plusYears(1) else t
            }.getOrNull()
        }
        if (tanggal == null) Regex("\\b(?:tanggal|tgl)\\s+(\\d{1,2})\\b").find(b)?.let { m ->
            val n = m.groupValues[1].toInt()
            if (n in 1..31) {
                var t = h.withDayOfMonth(1)
                while (t.lengthOfMonth() < n || t.withDayOfMonth(n) < h) t = t.plusMonths(1)
                tanggal = t.withDayOfMonth(n)
            }
        }
        if (tanggal == null) tanggal = when {
            Regex("\\blusa\\b").containsMatchIn(b) -> h.plusDays(2)
            Regex("\\bkemarin\\b").containsMatchIn(b) -> h.minusDays(1)
            Regex("\\b(?:minggu|pekan) depan\\b").containsMatchIn(b) && !Regex("\\b(?:senin|selasa|rabu|kamis|jum'?at|sabtu)\\b").containsMatchIn(b) -> h.plusWeeks(1)
            Regex("\\bbulan depan\\b").containsMatchIn(b) -> h.plusMonths(1)
            Regex("\\btahun depan\\b").containsMatchIn(b) -> h.plusYears(1)
            else -> null
        }
        if (tanggal == null) Regex("\\b($hariPola)\\b").findAll(b).firstOrNull { m ->
            // "setiap minggu" dan "minggu depan/ini/lagi" bukan hari Minggu
            m.value != "minggu" || !Regex("(\\d|(?<!hari )\\b(?:setiap|tiap))\\s+minggu|minggu\\s+(?:lagi|depan|ini)").containsMatchIn(b)
        }?.let { m ->
            val i = listOf("senin", "selasa", "rabu", "kamis", "jumat", "sabtu", "minggu").indexOf(m.value.replace("'", ""))
            tanggal = h.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(i + 1)))
            val lewat = jam != null && tanggal == h && h.atTime(jam) <= kini
            if (lewat || (tanggal == h && jam == null)) tanggal = h.plusWeeks(1)
        }
        if (tanggal == null && Regex("\\bbesok\\b").containsMatchIn(b)) tanggal = h.plusDays(1)
        val sebutHariIni = Regex("\\b(?:hari ini|nanti|tadi|sekarang)\\b").containsMatchIn(b)
        val lampau = Regex("\\b(?:tadi|kemarin)\\b").containsMatchIn(b)

        if (tanggal == null && jam == null) return when {
            lampau || Regex("\\bsekarang\\b").containsMatchIn(b) -> kini
            sebutHariIni -> if (kini.hour < 16) h.atTime(17, 0) else kini.plusHours(1)
            berulang -> h.atTime(9, 0).let { if (it <= kini) it.plusDays(1) else it }
            else -> null
        }
        val j = jam ?: LocalTime.of(9, 0)
        val hariPasti = tanggal
        if (hariPasti != null) return hariPasti.atTime(j)
        // Jam 1 sampai 6 tanpa "pagi" biasanya sore: "jam 5" berarti 17.00 kalau 05.00 sudah lewat.
        val hariIni = h.atTime(j)
        if (lampau) return hariIni
        if (hariIni > kini) return if (!adaBagian && j.hour in 1..5) hariIni.plusHours(12) else hariIni
        if (!adaBagian && j.hour < 12 && hariIni.plusHours(12) > kini) return hariIni.plusHours(12)
        return hariIni.plusDays(1)
    }

    /** Jam yang disebut, dan apakah pagi/siang/sore/malam ikut disebut. */
    private fun cariJam(b: String): Pair<LocalTime?, Boolean> {
        val bagian = Regex("\\b(pagi|siang|sore|malam)\\b").find(b)?.value
        val m = Regex("\\b(?:jam|pukul|pkl)\\s+(setengah\\s+)?(\\d{1,2}|${satuan.keys.joinToString("|")})(?:[.:](\\d{2}))?(?:\\s+(lewat|kurang)\\s+(\\d{1,2}))?").find(b)
            ?: return when (bagian) {
                "pagi" -> LocalTime.of(8, 0) to true
                "siang" -> LocalTime.of(12, 0) to true
                "sore" -> LocalTime.of(16, 0) to true
                "malam" -> LocalTime.of(19, 0) to true
                else -> null to false
            }
        var h = m.groupValues[2].toIntOrNull() ?: satuan.getValue(m.groupValues[2]).toInt()
        var mnt = m.groupValues[3].toIntOrNull() ?: 0
        if (h > 24 || mnt > 59) return null to false
        when (bagian) {
            "pagi" -> if (h == 12) h = 0
            "siang" -> if (h in 1..5) h += 12
            "sore" -> if (h in 1..11) h += 12
            "malam" -> if (h in 5..11) h += 12 else if (h == 12) h = 0
        }
        var menit = (h % 24) * 60 + mnt
        if (m.groupValues[1].isNotBlank()) menit -= 30
        m.groupValues[5].toIntOrNull()?.let { menit += if (m.groupValues[4] == "kurang") -it else it }
        menit = Math.floorMod(menit, 1440)
        return LocalTime.of(menit / 60, menit % 60) to (bagian != null || h > 12)
    }

    private fun rapikan(asli: String, dompet: String?, jumlah: String?): String {
        var s = " $asli "
        val i = RegexOption.IGNORE_CASE
        jumlah?.let { s = s.replace(Regex(Regex.escape(it), i), " ") }
        dompet?.let { s = s.replace(Regex(Regex.escape(it), i), " ") }
        for (r in polaUlang + polaWaktu) s = s.replace(Regex(r.pattern, i), " ")
        s = s.replace(Regex("\\b(sangat penting|penting sekali|penting banget|penting|urgent|mendesak|darurat)\\b", i), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        s = s.replace(awalan, "")
        s = s.replace(Regex("(\\s+(?:seharga|sebesar|senilai|harga|habis|total|pakai|pake|pada|di|dari|dengan|via|lewat|untuk|sampai|sebelum|itu|ya))+$", i), "")
        s = s.replace(Regex("^(?:di|pada|untuk|dan|hari)\\s+", i), "")
        return huruf(s.trim(' ', ',', '.', '-', '!', '?'))
    }

    fun huruf(s: String) = s.trim().replaceFirstChar { it.uppercase() }

    /** Kategori buatan sendiri didahulukan kalau namanya disebut. */
    fun kategoriDari(b: String, data: Data): String =
        data.kategoriSendiri.firstOrNull { Regex("\\b${Regex.escape(it.lowercase())}\\b").containsMatchIn(b) } ?: kategoriDari(b)

    fun kategoriDari(b: String): String = when {
        Regex("\\b(listrik|pulsa|token|internet|wifi|pdam|bpjs|tagihan|cicilan|kuota|kos|kontrakan|sewa|iuran|air pam)\\b").containsMatchIn(b) -> "Tagihan"
        Regex("\\b(bensin|parkir|tol|ojek|gojek|grab|taksi|bus|kereta|servis|oli|ban|pertalite|pertamax|angkot)\\b").containsMatchIn(b) -> "Transportasi"
        Regex("\\b(obat|dokter|apotek|vitamin|klinik|rumah sakit|bidan|usg|periksa)\\b").containsMatchIn(b) -> "Kesehatan"
        Regex("\\b(popok|susu|sekolah|spp|ibu|ayah|anak|istri|suami|arisan|sumbangan|sedekah)\\b").containsMatchIn(b) -> "Keluarga"
        Regex("\\b(film|bioskop|game|netflix|spotify|liburan|tiket|konser)\\b").containsMatchIn(b) -> "Hiburan"
        Regex("\\b(makan(?:_\\w+)?|kopi|sarapan|nasi|jajan|belanja|beras|minyak|sayur|minum|snack|roti|ayam|bakso|mie|teh|sabun|toko|mart|warung|pasar|buah|telur|gula)\\b").containsMatchIn(b) -> "Makan dan belanja"
        else -> "Lainnya"
    }

    private fun kategoriMasukDari(b: String) = when {
        Regex("\\b(gaji|gajian|bonus|thr)\\b").containsMatchIn(b) -> "Gaji"
        Regex("\\b(klien|jual|laku|untung|proyek|usaha)\\b").containsMatchIn(b) -> "Usaha"
        else -> "Lainnya"
    }
}
