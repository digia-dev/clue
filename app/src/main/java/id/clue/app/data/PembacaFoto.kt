package id.clue.app.data

import java.time.LocalDate

data class HasilFoto(
    val toko: String, val total: Long?, val tanggal: LocalDate?, val jatuhTempo: LocalDate?,
    val rincian: List<Pair<String, Long>>, val teks: String,
) { val tagihan: Boolean get() = jatuhTempo != null }

/** Mengartikan teks hasil baca foto struk atau tagihan. */
object PembacaFoto {
    private val uang = Regex("(?:rp\\.?\\s*)?(\\d{1,3}(?:[.,]\\s?\\d{3})+|\\d{4,8})(?:[.,]\\d{2})?(?![\\d/-])", RegexOption.IGNORE_CASE)

    private fun jumlah(s: String): Long? = uang.findAll(s).lastOrNull()?.groupValues?.get(1)?.filter(Char::isDigit)?.toLongOrNull()?.takeIf { it in 100..999_999_999 }

    /** [baris] sudah berurutan dari atas ke bawah, satu baris struk per elemen. */
    fun baca(baris: List<String>, kini: LocalDate = LocalDate.now()): HasilFoto {
        val b = baris.map { it.trim() }.filter { it.isNotEmpty() }
        fun setelah(i: Int) = jumlah(b[i]) ?: b.getOrNull(i + 1)?.takeIf { x -> x.none(Char::isLetter) || x.trim().startsWith("rp", true) }?.let(::jumlah)
        val bukan = Regex("sub\\s*-?total|diskon|total\\s*(?:item|qty|disc|hemat)|kembali|ppn|pajak", RegexOption.IGNORE_CASE)
        val kunci = listOf("grand total", "total bayar", "total tagihan", "total belanja", "jumlah tagihan", "jumlah bayar", "total", "jumlah", "tagihan")
        var total: Long? = null
        for (k in kunci) {
            val i = b.indices.filter { b[it].contains(k, true) && !bukan.containsMatchIn(b[it]) }
            total = i.mapNotNull(::setelah).maxOrNull()
            if (total != null) break
        }
        if (total == null) total = b.filterNot { Regex("tunai|cash|kembali|telp|npwp|bayar", RegexOption.IGNORE_CASE).containsMatchIn(it) || tanggalDi(it, kini) != null }
            .mapNotNull(::jumlah).maxOrNull()

        val tempoI = b.indexOfFirst { Regex("jatuh\\s*tempo|bayar\\s*sebelum|batas\\s*(?:akhir|waktu|bayar)|due\\s*date", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        val tempo = if (tempoI >= 0) tanggalDi(b[tempoI], kini) ?: b.getOrNull(tempoI + 1)?.let { tanggalDi(it, kini) } else null
        val tanggal = b.filterIndexed { i, _ -> tempoI < 0 || i !in tempoI..tempoI + 1 }.firstNotNullOfOrNull { tanggalDi(it, kini) }
        val toko = b.take(5).firstOrNull { x -> x.count(Char::isLetter) >= 3 && jumlah(x) == null && tanggalDi(x, kini) == null } ?: ""
        val batas = b.indexOfFirst { it.contains("total", true) || it.contains("jumlah", true) }.let { if (it < 0) b.size else it }
        val rincian = if (tempo != null) emptyList() else b.take(batas).mapNotNull { x ->
            if (tanggalDi(x, kini) != null || Regex("jl\\.|jalan|telp|npwp|kasir|no\\.", RegexOption.IGNORE_CASE).containsMatchIn(x)) return@mapNotNull null
            val m = uang.findAll(x).lastOrNull() ?: return@mapNotNull null
            val nama = x.substring(0, uang.find(x)!!.range.first).trim(' ', '.', ':', '-', '@')
            val n = jumlah(m.value) ?: return@mapNotNull null
            if (nama.count(Char::isLetter) < 3 || (total != null && n > total)) null else nama to n
        }
        return HasilFoto(rapi(toko), total, tanggal, tempo, rincian, b.joinToString("\n"))
    }

    private fun rapi(s: String) = s.lowercase().split(' ').joinToString(" ") { k -> k.replaceFirstChar { it.uppercase() } }

    fun tanggalDi(s: String, kini: LocalDate): LocalDate? {
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b").find(s)?.let { m ->
            val (h, b, t) = m.destructured
            return runCatching { LocalDate.of(if (t.length == 2) 2000 + t.toInt() else t.toInt(), b.toInt(), h.toInt()) }.getOrNull()?.takeIf { it.year in kini.year - 5..kini.year + 5 }
        }
        Regex("\\b(20\\d{2})-(\\d{2})-(\\d{2})\\b").find(s)?.let { m -> return runCatching { LocalDate.parse(m.value) }.getOrNull() }
        Regex("\\b(\\d{1,2})\\s+([a-z]{3,9})\\s+(20\\d{2})\\b", RegexOption.IGNORE_CASE).find(s)?.let { m ->
            val i = namaBulan.indexOfFirst { it.startsWith(m.groupValues[2].take(3), true) }
            if (i >= 0) return runCatching { LocalDate.of(m.groupValues[3].toInt(), i + 1, m.groupValues[1].toInt()) }.getOrNull()
        }
        return null
    }
}
