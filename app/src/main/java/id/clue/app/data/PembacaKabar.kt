package id.clue.app.data

data class HasilKabar(val nama: String, val jumlah: Long, val masuk: Boolean)

/**
 * Mengartikan notifikasi bank dan dompet digital. Hanya transaksi yang sudah terjadi yang diambil.
 * Iklan, kode rahasia, dan tagihan yang belum dibayar dilewati, dan hasilnya selalu ditanyakan dulu.
 */
object PembacaKabar {
    private fun r(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val uang = r("(?:\\brp|\\bidr)\\.?\\s*(\\d{1,3}(?:[.,]\\d{3})+|\\d+)(?:[.,]\\d{2}\\b)?")
    private val rahasia = r("\\b(?:otp|kode verifikasi|kode rahasia|jangan (?:berikan|bagikan))\\b")
    private val iklan = r("\\b(?:promo|diskon|voucher|hingga|s\\.?/?d|mulai dari|klaim|menangkan|undian|gratis|hemat|yuk|buruan|limit|pinjam\\w*|cicilan mulai|ajukan|hadiah menanti|berhadiah)\\b")
    private val belum = r("\\b(?:gagal|dibatalkan|ditolak|belum (?:di)?bayar|menunggu pembayaran|segera bayar|jatuh tempo|tagihan (?:anda|kamu)|selesaikan pembayaran|permintaan)\\b")
    private val masuk = r("\\b(?:menerima|diterima|terima (?:uang|transfer|dana)|dana masuk|uang masuk|transfer masuk|transaksi masuk|dari .{2,40} (?:telah )?masuk|kredit|cr|cashback|refund|pengembalian dana|top ?up (?:\\S+ )?(?:sebesar .{3,20} )?berhasil|isi saldo berhasil|berhasil (?:top ?up|isi saldo))\\b")
    private val keluar = r("\\b(?:bayar|membayar|dibayar|pembayaran|pembelian|transaksi|transfer|mengirim|terkirim|kirim|debit|debet|db|tarik tunai|penarikan|terpotong|qris|belanja|berhasil dibayar)\\b")
    private val tujuan = r("\\b(?:ke|kepada|di|untuk|dari|merchant|pada)\\s+([A-Z0-9][\\w&.'\\-]*(?:\\s+[A-Z0-9][\\w&.'\\-]*){0,4})")

    fun baca(judul: String, isi: String, aplikasi: String): HasilKabar? {
        val s = "$judul. $isi".replace(Regex("\\s+"), " ").trim()
        if (rahasia.containsMatchIn(s) || iklan.containsMatchIn(s) || belum.containsMatchIn(s)) return null
        val m = uang.find(s) ?: return null
        val jumlah = m.groupValues[1].filter(Char::isDigit).toLongOrNull()?.takeIf { it in 100..999_999_999 } ?: return null
        val terima = masuk.containsMatchIn(s)
        if (!terima && !keluar.containsMatchIn(s)) return null
        // Nama tujuan diambil dari teks asli, huruf besar di depan, bukan nama bank atau tanggal.
        val nama = Regex(tujuan.pattern.replaceFirst("(?:ke|kepada|di|untuk|dari|merchant|pada)", "(?i:ke|kepada|di|untuk|dari|merchant|pada)")).findAll(s).map { it.groupValues[1].trim(' ', '.', '-') }
            .firstOrNull { x -> x.count(Char::isLetter) >= 3 && !Regex("^(?:Rp|IDR|Tgl|Rek|Rekening|Saldo|Anda|Kamu)\\b.*", RegexOption.IGNORE_CASE).matches(x) }
        return HasilKabar((nama ?: if (terima) "Uang masuk $aplikasi" else "Bayar pakai $aplikasi").take(60), jumlah, terima)
    }
}
