package id.clue.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

val namaHari = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
val namaBulan = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")

fun ribuan(n: Long): String = kotlin.math.abs(n).toString().reversed().chunked(3).joinToString(".").reversed()
fun rupiah(n: Long): String = (if (n < 0) "−" else "") + "Rp" + ribuan(n)
fun rupiahPendek(n: Long): String = when {
    n >= 1_000_000 && n % 100_000 == 0L -> "${n / 1_000_000}${if (n % 1_000_000 != 0L) ",${n % 1_000_000 / 100_000}" else ""}jt"
    n >= 1_000 && n % 1_000 == 0L -> "${n / 1_000}rb"
    else -> ribuan(n)
}

/** Menutup nominal uang di dalam kalimat. */
fun String.samarkan() = replace(Regex("[−-]?Rp\\s?\\d[\\d.]*"), "Rp••••")

fun jam(menit: Int) = "%02d.%02d".format(menit / 60, menit % 60)
fun Long.jam(): String = waktuLokal().let { "%02d.%02d".format(it.hour, it.minute) }
fun LocalDate.panjang() = "${namaHari[dayOfWeek.value - 1]}, $dayOfMonth ${namaBulan[monthValue - 1]}"
fun LocalDate.pendek(kini: LocalDate = LocalDate.now()) =
    "$dayOfMonth ${namaBulan[monthValue - 1].take(3)}" + if (year != kini.year) " $year" else ""

fun LocalDate.akrab(kini: LocalDate = LocalDate.now()): String = when (ChronoUnit.DAYS.between(kini, this)) {
    0L -> "Hari ini"
    1L -> "Besok"
    -1L -> "Kemarin"
    in 2L..6L -> namaHari[dayOfWeek.value - 1]
    else -> pendek(kini)
}

fun Long.akrab(kini: LocalDate = LocalDate.now()) = "${hari().akrab(kini)}, ${jam()}"
