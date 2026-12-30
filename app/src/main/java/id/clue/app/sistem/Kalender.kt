package id.clue.app.sistem

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.util.Log
import id.clue.app.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.TimeZone
import java.util.concurrent.Executors

data class KalenderPonsel(val id: Long, val nama: String, val akun: String, val google: Boolean)
data class Acara(val id: Long, val judul: String, val mulai: Long, val seharian: Boolean, val hari: LocalDate, val tempat: String) {
    fun jam() = if (seharian) "Seharian" else mulai.jam()
}

/**
 * Sambungan dengan Google Calendar lewat kalender ponsel. Google sendiri yang menyamakan isinya ke internet,
 * jadi Clue tidak pernah memegang akun atau sandi Google.
 */
object Kalender {
    private const val TANDA = "Dicatat lewat Clue"
    private const val LEWATI = -1L
    private val pekerja = Executors.newSingleThreadExecutor()
    private val arus = MutableStateFlow<List<Acara>>(emptyList())
    val acara: StateFlow<List<Acara>> get() = arus

    /** Pasangan pengingat dan acara, serta isi terakhir yang sama di kedua sisi. Hanya berlaku di ponsel ini. */
    @Serializable
    private data class Pasangan(val acara: Long, val kalender: Long, val waktu: Long, val judul: String, val alasan: String, val ulang: Ulang, val tiap: Int = 1, val hari: Int = 0)

    fun diizinkan(c: Context) = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun daftar(c: Context): List<KalenderPonsel> = if (!diizinkan(c)) emptyList() else buildList {
        c.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE), "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}", null, null)?.use {
            while (it.moveToNext()) add(KalenderPonsel(it.getLong(0), it.getString(1) ?: "Kalender", it.getString(2) ?: "", it.getString(3) == "com.google"))
        }
    }.sortedByDescending { it.google }

    /** Acara dari kalender, tanpa pengingat yang berasal dari Clue. */
    fun baca(c: Context, dari: LocalDate, hari: Int): List<Acara> = if (!diizinkan(c)) emptyList() else try {
        val milikClue = pasangan(c).values.map { it.acara }.toSet()
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, dari.minusDays(1).pada(0)); ContentUris.appendId(it, dari.plusDays(hari + 1L).pada(0)) }.build()
        buildList {
            c.contentResolver.query(uri, arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY, Instances.START_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION), "${Calendars.VISIBLE} = 1", null, "${Instances.BEGIN} ASC")?.use {
                while (it.moveToNext()) {
                    val h = LocalDate.ofEpochDay(it.getLong(4) - 2440588)
                    if (it.getLong(0) in milikClue || it.getString(6)?.contains(TANDA) == true || h < dari || h >= dari.plusDays(hari.toLong())) continue
                    add(Acara(it.getLong(0), it.getString(1) ?: "Tanpa judul", it.getLong(2), it.getInt(3) == 1, h, it.getString(5) ?: ""))
                }
            }
        }
    } catch (e: Exception) { Log.w("Clue", "Kalender tidak terbaca: ${e.javaClass.simpleName}"); emptyList() }

    fun sinkron(c: Context) {
        val s = Gudang.kini.setelan
        if (!s.kalenderTampil && s.kalenderTujuan == null) { if (arus.value.isNotEmpty()) arus.value = emptyList(); return }
        val app = c.applicationContext
        pekerja.execute { sinkronSekarang(app) }
    }

    @Synchronized
    internal fun sinkronSekarang(c: Context) {
        if (!diizinkan(c)) return
        try { samakan(c) } catch (e: Exception) { Log.w("Clue", "Kalender belum tersambung: ${e.javaClass.simpleName}") }
        arus.value = if (Gudang.kini.setelan.kalenderTampil) baca(c, LocalDate.now(), 3) else emptyList()
    }

    private fun pref(c: Context) = c.getSharedPreferences("kalender", Context.MODE_PRIVATE)
    private fun pasangan(c: Context): Map<Long, Pasangan> = pref(c).getString("p", null)?.let { runCatching { Json.decodeFromString<Map<Long, Pasangan>>(it) }.getOrNull() }.orEmpty()

    private fun samakan(c: Context) {
        val d = Gudang.kini
        val tujuan = d.setelan.kalenderTujuan ?: return
        if (daftar(c).none { it.id == tujuan }) return
        val peta = pasangan(c).toMutableMap()
        val tarik = mutableMapOf<Long, Pasangan>()
        val semua = d.pengingat.associateBy { it.id }

        // Yang dihapus atau selesai di Clue.
        for ((id, x) in peta.toMap()) {
            val p = semua[id]
            if (p != null && p.selesaiPada == null && p.waktu != null && p.tingkat != Tingkat.KECIL && x.kalender == tujuan) continue
            if (x.acara != LEWATI) {
                val uri = ContentUris.withAppendedId(Events.CONTENT_URI, x.acara)
                if (p?.selesaiPada != null) c.contentResolver.update(uri, ContentValues().apply { put(Events.TITLE, "✓ ${p.judul}") }, null, null) else c.contentResolver.delete(uri, null, null)
            }
            peta.remove(id)
        }
        for (p in d.aktif()) {
            val w = p.waktu ?: continue
            if (p.tingkat == Tingkat.KECIL) continue
            val kini = Pasangan(0, tujuan, w, p.judul, p.alasan, p.ulang, p.tiap, p.hari)
            val x = peta[p.id]
            when {
                x == null -> peta[p.id] = kini.copy(acara = cariSama(c, p) ?: masukkan(c, tujuan, p))
                x.acara == LEWATI -> Unit
                kini.copy(acara = x.acara) != x -> {
                    val n = c.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, x.acara), nilai(p), null, null)
                    peta[p.id] = kini.copy(acara = if (n == 0) LEWATI else x.acara)
                }
                else -> c.contentResolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, x.acara), arrayOf(Events.TITLE, Events.DTSTART, Events.DELETED), null, null, null).use { q ->
                    if (q == null) return@use
                    // Dihapus di Google Calendar: pengingatnya tetap ada di Clue, hanya tidak dikirim lagi.
                    if (!q.moveToFirst() || q.getInt(2) == 1) peta[p.id] = x.copy(acara = LEWATI)
                    else {
                        val judul = q.getString(0)?.takeIf { it.isNotBlank() } ?: x.judul
                        val mulai = q.getLong(1)
                        if (judul != x.judul || mulai != x.waktu) { val y = x.copy(judul = judul, waktu = mulai); peta[p.id] = y; tarik[p.id] = y }
                    }
                }
            }
        }
        pref(c).edit().putString("p", Json.encodeToString<Map<Long, Pasangan>>(peta)).commit()
        // Jam atau judul yang diubah di Google Calendar ikut berubah di Clue.
        if (tarik.isNotEmpty()) Gudang.ubah(c) { x -> tarik.entries.fold(x) { y, (id, t) ->
            val p = y.pengingat.firstOrNull { it.id == id }
            val lama = semua[id]
            if (p == null || lama == null || p.waktu != lama.waktu || p.judul != lama.judul) y else y.simpanPengingat(p.copy(judul = t.judul, waktu = t.waktu), System.currentTimeMillis())
        } }
    }

    /** Acara yang sama persis: milik Clue dipakai lagi, milik orang tidak disentuh dan tidak digandakan. */
    private fun cariSama(c: Context, p: Pengingat): Long? =
        c.contentResolver.query(Events.CONTENT_URI, arrayOf(Events._ID, Events.DESCRIPTION, Events.CALENDAR_ID), "${Events.TITLE} = ? AND ${Events.DTSTART} = ? AND ${Events.DELETED} = 0", arrayOf(p.judul, p.waktu.toString()), null)?.use {
            if (!it.moveToFirst()) null else if (it.getString(1)?.contains(TANDA) == true && it.getLong(2) == Gudang.kini.setelan.kalenderTujuan) it.getLong(0) else LEWATI
        }

    private fun masukkan(c: Context, tujuan: Long, p: Pengingat): Long =
        c.contentResolver.insert(Events.CONTENT_URI, nilai(p).apply { put(Events.CALENDAR_ID, tujuan) })?.let(ContentUris::parseId) ?: LEWATI

    private fun nilai(p: Pengingat) = ContentValues().apply {
        put(Events.TITLE, p.judul); put(Events.DTSTART, p.waktu); put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        put(Events.DESCRIPTION, listOf(p.alasan, TANDA).filter { it.isNotBlank() }.joinToString("\n\n"))
        val r = aturan(p)
        // Android meminta DURATION untuk acara berulang dan DTEND untuk yang sekali.
        if (r == null) { put(Events.DTEND, p.waktu!! + 30 * 60_000); putNull(Events.DURATION); putNull(Events.RRULE) } else { put(Events.RRULE, r); put(Events.DURATION, "PT30M"); putNull(Events.DTEND) }
    }

    internal fun aturan(p: Pengingat): String? = dasarAturan(p)?.let { it + if (p.tiap > 1) ";INTERVAL=${p.tiap}" else "" }
    private fun dasarAturan(p: Pengingat): String? = when (p.ulang) {
        Ulang.TIDAK -> null
        Ulang.HARIAN -> "FREQ=DAILY"
        Ulang.MINGGUAN -> "FREQ=WEEKLY" + if (p.hari and 127 == 0) "" else ";BYDAY=" + listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU").filterIndexed { i, _ -> p.hari shr i and 1 == 1 }.joinToString(",")
        // Tanggal 29 sampai 31 jatuh di hari terakhir pada bulan yang lebih pendek.
        Ulang.BULANAN -> if (p.hariAsal > 28) "FREQ=MONTHLY;BYMONTHDAY=${(28..p.hariAsal).joinToString(",")};BYSETPOS=-1" else "FREQ=MONTHLY"
        Ulang.TAHUNAN -> "FREQ=YEARLY"
    }
}
